$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-a7-" + [guid]::NewGuid().ToString("N"))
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
    [string]$BodyFile,
    [string]$ApiKey
  )
  $curlArgs = @(
    "-k", "-s", "-c", $jar, "-b", $jar,
    "-H", "Content-Type: application/json",
    "-w", "`n%{http_code}",
    "-X", $Method,
    "$base$Path"
  )
  if (-not [string]::IsNullOrWhiteSpace($ApiKey)) {
    $curlArgs += @("-H", "X-Platform-Api-Key: $ApiKey")
  }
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
  if ($signedIn.Code -ne 200) { throw "Admin login failed: $($signedIn.Code) $($signedIn.Body)" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  if ($people.Code -ne 200) { throw "People failed: $($people.Code)" }
  $admin = ($people.Body | ConvertFrom-Json) | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  if (-not $admin) { throw "desk.admin missing" }

  $createFile = Write-JsonFile "key.json" ("{`"name`":`"Live proof`",`"userId`":`"$($admin.id)`"}")
  $created = Invoke-Platform -Method POST -Path "/api/api-keys" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $key = $created.Body | ConvertFrom-Json
  if (-not $key.token) { throw "Expected one-time token" }
  Write-Host "PREFIX=$($key.tokenPrefix)"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $me = Invoke-Platform -Method GET -Path "/api/auth/me" -ApiKey $key.token
  if ($me.Code -ne 200) { throw "API key auth failed: $($me.Code) $($me.Body)" }
  $who = $me.Body | ConvertFrom-Json
  if ($who.username -ne "desk.admin") { throw "Expected desk.admin, got $($who.username)" }

  $adminLogin = Write-JsonFile "admin2.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $again = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $adminLogin
  if ($again.Code -ne 200) { throw "Re-login failed: $($again.Code)" }

  $revoked = Invoke-Platform -Method DELETE -Path "/api/api-keys/$($key.id)"
  if ($revoked.Code -ne 204) { throw "Revoke failed: $($revoked.Code) $($revoked.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $blocked = Invoke-Platform -Method GET -Path "/api/auth/me" -ApiKey $key.token
  if ($blocked.Code -ne 401) { throw "Expected 401 after revoke, got $($blocked.Code)" }

  Write-Host "A7 API keys live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
