$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-a12-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as Desk admin"
  $loginFile = Write-JsonFile "login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  $stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
  $createFile = Write-JsonFile "job.json" ("{`"name`":`"A12 Run Now $stamp`",`"hour`":23,`"minute`":59,`"action`":`"RECORD_RUN`"}")
  $created = Invoke-Platform -Method POST -Path "/api/jobs" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $job = $created.Body | ConvertFrom-Json
  Write-Host "JOB=$($job.id)"

  $empty = Write-JsonFile "empty.json" "{}"
  $ran = Invoke-Platform -Method POST -Path "/api/jobs/$($job.id)/run" -BodyFile $empty
  if ($ran.Code -ne 200) { throw "Run now failed: $($ran.Code) $($ran.Body)" }
  Write-Host "RUN=$($ran.Body)"
  $result = $ran.Body | ConvertFrom-Json
  if (-not $result.lastSucceeded) { throw "Expected lastSucceeded true" }
  if ($result.runs.Count -lt 1) { throw "Expected at least one run" }
  if ($result.failedRunCount -ne 0) { throw "Expected zero failed runs" }

  Write-Host "A12 live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
