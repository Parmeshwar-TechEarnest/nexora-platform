$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-a5-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"

function Write-JsonFile([string]$Name, [string]$Json) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value $Json -NoNewline
  return $path
}

function Get-TotpCode([string]$Secret) {
  $alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
  $cleaned = ($Secret.Trim().ToUpperInvariant() -replace "=", "" -replace " ", "")
  $buffer = 0
  $bitsLeft = 0
  $bytes = New-Object System.Collections.Generic.List[byte]
  foreach ($ch in $cleaned.ToCharArray()) {
    $value = $alphabet.IndexOf($ch)
    if ($value -lt 0) { throw "Invalid secret character" }
    $buffer = ($buffer -shl 5) -bor $value
    $bitsLeft += 5
    if ($bitsLeft -ge 8) {
      $bytes.Add([byte](($buffer -shr ($bitsLeft - 8)) -band 0xFF))
      $bitsLeft -= 8
    }
  }
  $key = $bytes.ToArray()
  $counter = [int64][Math]::Floor(([DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) / 30)
  $data = [BitConverter]::GetBytes([IPAddress]::HostToNetworkOrder($counter))
  $hmac = New-Object System.Security.Cryptography.HMACSHA1 (,$key)
  $hash = $hmac.ComputeHash($data)
  $offset = $hash[$hash.Length - 1] -band 0x0F
  $binary = (($hash[$offset] -band 0x7F) -shl 24) -bor (($hash[$offset + 1] -band 0xFF) -shl 16) -bor (($hash[$offset + 2] -band 0xFF) -shl 8) -bor ($hash[$offset + 3] -band 0xFF)
  return ("{0:D6}" -f ($binary % 1000000))
}

function Invoke-Platform {
  param(
    [string]$Method,
    [string]$Path,
    [string]$BodyFile
  )
  $curlArgs = @(
    "-k", "-s", "-c", $jar, "-b", $jar,
    "-H", "Content-Type: application/json",
    "-w", "`n%{http_code}",
    "-X", $Method,
    "$base$Path"
  )
  if (-not [string]::IsNullOrWhiteSpace($BodyFile)) {
    $curlArgs += @("--data-binary", "@$BodyFile")
  }
  $raw = & curl.exe @curlArgs
  $lines = $raw -split "`n"
  $code = [int]$lines[-1]
  $text = ($lines[0..([Math]::Max(0, $lines.Length - 2))] -join "`n").Trim()
  return @{ Code = $code; Body = $text }
}

try {
  Write-Host "Sign in as desk admin"
  $loginFile = Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $signedIn = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($signedIn.Code -eq 401 -and ($signedIn.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.admin already has MFA on; turn it off in /mfa before this proof"
  }
  if ($signedIn.Code -ne 200) { throw "Admin login failed: $($signedIn.Code) $($signedIn.Body)" }

  $setup = Invoke-Platform -Method POST -Path "/api/auth/mfa/setup" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($setup.Code -ne 200) { throw "Setup failed: $($setup.Code) $($setup.Body)" }
  $secret = ($setup.Body | ConvertFrom-Json).secret
  if (-not $secret) { throw "Expected secret" }
  Write-Host "SECRET_PREFIX=$($secret.Substring(0, [Math]::Min(4, $secret.Length)))"

  $confirmFile = Write-JsonFile "confirm.json" ("{`"code`":`"$(Get-TotpCode $secret)`"}")
  $confirmed = Invoke-Platform -Method POST -Path "/api/auth/mfa/confirm" -BodyFile $confirmFile
  if ($confirmed.Code -ne 200) { throw "Confirm failed: $($confirmed.Code) $($confirmed.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $challenged = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($challenged.Code -ne 401) { throw "Expected MFA challenge, got $($challenged.Code)" }
  $challengeBody = $challenged.Body | ConvertFrom-Json
  if (-not $challengeBody.mfaRequired) { throw "Expected mfaRequired" }

  $verifyFile = Write-JsonFile "verify.json" ("{`"code`":`"$(Get-TotpCode $secret)`"}")
  $verified = Invoke-Platform -Method POST -Path "/api/auth/mfa/verify" -BodyFile $verifyFile
  if ($verified.Code -ne 200) { throw "Verify failed: $($verified.Code) $($verified.Body)" }
  if (($verified.Body | ConvertFrom-Json).username -ne "desk.admin") { throw "Expected desk.admin" }

  $disableFile = Write-JsonFile "disable.json" ("{`"code`":`"$(Get-TotpCode $secret)`"}")
  $disabled = Invoke-Platform -Method POST -Path "/api/auth/mfa/disable" -BodyFile $disableFile
  if ($disabled.Code -ne 200) { throw "Disable failed: $($disabled.Code) $($disabled.Body)" }

  Write-Host "A5 MFA live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
