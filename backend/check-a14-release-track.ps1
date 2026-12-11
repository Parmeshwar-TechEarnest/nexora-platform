$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-a14-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"

function Write-JsonFile([string]$Name, [string]$Json) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value $Json -NoNewline
  return $path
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
  Write-Host "Sign in as operator"
  $loginFile = Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}'
  $login = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Operator login failed: $($login.Code) $($login.Body)" }

  $listed = Invoke-Platform -Method GET -Path "/api/operator/instances"
  if ($listed.Code -ne 200) { throw "List failed: $($listed.Code)" }
  $desk = ($listed.Body | ConvertFrom-Json) | Where-Object { $_.slug -eq "desk_live" } | Select-Object -First 1
  if (-not $desk) { throw "desk_live missing" }
  Write-Host "DESK_TRACK=$($desk.releaseTrack)"
  if (-not $desk.releaseTrack) { throw "Expected releaseTrack on instance" }

  $trackFile = Write-JsonFile "track.json" '{"releaseTrack":"STABLE"}'
  $saved = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/release-track" -BodyFile $trackFile
  if ($saved.Code -ne 200) { throw "Set track failed: $($saved.Code) $($saved.Body)" }
  $after = $saved.Body | ConvertFrom-Json
  if ($after.releaseTrack -ne "STABLE") { throw "Expected STABLE, got $($after.releaseTrack)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $adminLogin = Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $signedIn = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $adminLogin
  if ($signedIn.Code -ne 200) { throw "Admin login failed: $($signedIn.Code) $($signedIn.Body)" }

  $history = Invoke-Platform -Method GET -Path "/api/applications/upgrades"
  if ($history.Code -ne 200) { throw "Upgrade history failed: $($history.Code) $($history.Body)" }
  Write-Host "HISTORY_LEN=$(($history.Body | ConvertFrom-Json).Count)"

  Write-Host "A14 release track live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
