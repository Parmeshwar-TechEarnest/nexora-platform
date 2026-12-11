$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-h2-" + [guid]::NewGuid().ToString("N"))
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
  $needle = "h2report$stamp"
  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $caller = @(($assignees.Body | ConvertFrom-Json)) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }

  $hitFile = Write-JsonFile "hit.json" ("{`"values`":{`"opened_for`":`"$($caller.id)`",`"short_description`":`"Desk $needle match`"}}")
  $missFile = Write-JsonFile "miss.json" ("{`"values`":{`"opened_for`":`"$($caller.id)`",`"short_description`":`"Desk other $stamp`"}}")
  $hit = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile $hitFile
  if ($hit.Code -ne 200) { throw "Hit create failed: $($hit.Code) $($hit.Body)" }
  $miss = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile $missFile
  if ($miss.Code -ne 200) { throw "Miss create failed: $($miss.Code) $($miss.Body)" }

  $reportFile = Write-JsonFile "report.json" (@{
    name = "H2 $stamp"
    tableId = $incident.id
    conditions = @(@{ field = "short_description"; operator = "contains"; value = $needle })
  } | ConvertTo-Json -Compress -Depth 5)
  $created = Invoke-Platform -Method POST -Path "/api/reports" -BodyFile $reportFile
  if ($created.Code -ne 200) { throw "Report create failed: $($created.Code) $($created.Body)" }
  $report = $created.Body | ConvertFrom-Json
  Write-Host "REPORT=$($report.id)"

  $opened = Invoke-Platform -Method GET -Path "/api/reports/$($report.id)"
  if ($opened.Code -ne 200) { throw "Open failed: $($opened.Code) $($opened.Body)" }
  $run = $opened.Body | ConvertFrom-Json
  if ($run.count -lt 1) { throw "Expected filtered count >= 1, got $($run.count)" }
  Write-Host "COUNT=$($run.count)"

  $csvArgs = @(
    "-k", "-s", "-c", $jar, "-b", $jar,
    "-w", "`n%{http_code}",
    "$base/api/reports/$($report.id)/export.csv"
  )
  $csvRaw = & curl.exe @csvArgs
  $csvLines = $csvRaw -split "`n"
  $csvCode = [int]$csvLines[-1]
  $csvBody = ($csvLines[0..([Math]::Max(0, $csvLines.Length - 2))] -join "`n")
  if ($csvCode -ne 200) { throw "CSV export failed: $csvCode $csvBody" }
  if ($csvBody -notmatch [regex]::Escape($needle)) { throw "CSV missing filtered needle" }
  if ($csvBody -match "Desk other $stamp") { throw "CSV included unfiltered row" }
  Write-Host "CSV_BYTES=$($csvBody.Length)"

  Write-Host "H2 report depth live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
