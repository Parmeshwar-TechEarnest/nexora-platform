$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-reports-" + [guid]::NewGuid().ToString("N"))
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

  Write-Host "Clear prior proof report if present"
  $existing = Invoke-Platform -Method GET -Path "/api/reports"
  if ($existing.Code -eq 200) {
    ($existing.Body | ConvertFrom-Json) | Where-Object { $_.name -eq "Desk incident count" } | ForEach-Object {
      Invoke-Platform -Method DELETE -Path "/api/reports/$($_.id)" | Out-Null
    }
  }

  Write-Host "Save report"
  $createFile = Write-JsonFile "create.json" ('{"name":"Desk incident count","tableId":"' + $incident.id + '"}')
  $created = Invoke-Platform -Method POST -Path "/api/reports" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $report = $created.Body | ConvertFrom-Json

  Write-Host "Open report and count readable rows"
  $opened = Invoke-Platform -Method GET -Path "/api/reports/$($report.id)"
  if ($opened.Code -ne 200) { throw "Open failed: $($opened.Code) $($opened.Body)" }
  $run = $opened.Body | ConvertFrom-Json
  if ($run.name -ne "Desk incident count") { throw "Unexpected report name" }
  if ($run.tableLabel -ne "Incident") { throw "Unexpected table label" }
  if ($null -eq $run.count) { throw "Count missing" }
  Write-Host "Count=$($run.count)"

  Write-Host "List still contains the saved report"
  $listed = Invoke-Platform -Method GET -Path "/api/reports"
  if ($listed.Body -notmatch "Desk incident count") { throw "Saved report missing from list" }

  Write-Host "Employee cannot open reports"
  $empJar = Join-Path $work "emp.jar"
  $empLogin = Write-JsonFile "emp-login.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}'
  $empArgs = @("-k","-s","-c",$empJar,"-b",$empJar,"-H","Content-Type: application/json","-w","`n%{http_code}","-X","POST","$base/api/auth/login","--data-binary","@$empLogin")
  $empRaw = & curl.exe @empArgs
  $empCode = [int](($empRaw -split "`n")[-1])
  if ($empCode -ne 200) { throw "Employee login failed: $empCode" }
  $empOpen = & curl.exe -k -s -c $empJar -b $empJar -w "`n%{http_code}" "$base/api/reports/$($report.id)"
  $empOpenCode = [int](($empOpen -split "`n")[-1])
  if ($empOpenCode -ne 403) { throw "Employee should be forbidden, got $empOpenCode" }

  Write-Host "Remove proof report"
  $deleted = Invoke-Platform -Method DELETE -Path "/api/reports/$($report.id)"
  if ($deleted.Code -notin 200, 204) { throw "Delete failed: $($deleted.Code)" }

  Write-Host "US-072 live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
