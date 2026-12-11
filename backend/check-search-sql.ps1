$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-search-" + [guid]::NewGuid().ToString("N"))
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

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  $stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
  $needle = "sqlsearch$stamp"
  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $caller = @(($assignees.Body | ConvertFrom-Json)) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }
  $createFile = Write-JsonFile "incident.json" ("{`"values`":{`"opened_for`":`"$($caller.id)`",`"short_description`":`"Desk $needle proof`",`"description`":`"Find me $needle`"}}")
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id
  Write-Host "RECORD=$recordId"

  $hits = Invoke-Platform -Method GET -Path "/api/search?q=$needle"
  if ($hits.Code -ne 200) { throw "Search failed: $($hits.Code) $($hits.Body)" }
  Write-Host "HITS=$($hits.Body)"
  $parsed = @(($hits.Body | ConvertFrom-Json))
  $match = $parsed | Where-Object { $_.recordId -eq $recordId } | Select-Object -First 1
  if (-not $match) { throw "Expected SQL search hit for $recordId" }

  Write-Host "Search SQL live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
