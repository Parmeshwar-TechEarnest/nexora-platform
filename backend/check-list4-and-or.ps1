$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-list4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$filterName = "LIST4 or $stamp"
$reportName = "LIST4 report $stamp"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 8 -Compress) -NoNewline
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
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  Write-Host "Save list filter with OR group"
  $saved = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/filters" -BodyFile (Write-JsonFile "filter.json" @{
    name = $filterName
    shared = $false
    conditions = @(
      @{ field = "state"; operator = "is"; value = "New"; "or" = $false }
      @{ field = "state"; operator = "is"; value = "In Progress"; "or" = $true }
      @{ field = "priority"; operator = "is"; value = "1 - Critical"; "or" = $false }
    )
  })
  if ($saved.Code -ne 200 -and $saved.Code -ne 201) { throw "Save filter failed: $($saved.Code) $($saved.Body)" }
  $filter = $saved.Body | ConvertFrom-Json
  if (@($filter.conditions).Count -ne 3) { throw "Expected 3 conditions" }
  if (-not @($filter.conditions)[1].or) { throw "Second condition should be OR" }
  if (@($filter.conditions)[2].or) { throw "Third condition should be AND (new group)" }

  Write-Host "Reload keeps OR flags"
  $listed = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/filters"
  if ($listed.Code -ne 200) { throw "List filters failed: $($listed.Code)" }
  $match = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $filter.id } | Select-Object -First 1
  if (-not $match) { throw "Saved filter missing on reload" }
  if (-not @($match.conditions)[1].or) { throw "Reload lost OR join" }

  Write-Host "Report OR group matches same condition model"
  $report = Invoke-Platform -Method POST -Path "/api/reports" -BodyFile (Write-JsonFile "report.json" @{
    name = $reportName
    tableId = $incident.id
    conditions = @(
      @{ field = "short_description"; operator = "is empty"; value = ""; "or" = $false }
      @{ field = "short_description"; operator = "is not empty"; value = ""; "or" = $true }
    )
  })
  if ($report.Code -ne 200 -and $report.Code -ne 201) { throw "Create report failed: $($report.Code) $($report.Body)" }
  $reportBody = $report.Body | ConvertFrom-Json
  $opened = Invoke-Platform -Method GET -Path "/api/reports/$($reportBody.id)"
  if ($opened.Code -ne 200) { throw "Open report failed: $($opened.Code) $($opened.Body)" }
  $run = $opened.Body | ConvertFrom-Json
  if (-not @($run.conditions)[1].or) { throw "Report lost OR join" }
  if ($run.count -lt 1) { throw "OR report should match rows (got count=$($run.count))" }

  Write-Host "Cleanup"
  Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/filters/$($filter.id)" | Out-Null
  Invoke-Platform -Method DELETE -Path "/api/reports/$($reportBody.id)" | Out-Null

  Write-Host "Source wires AND/OR UI"
  $listView = Get-Content "$root\frontend\src\components\ListView.tsx" -Raw
  if ($listView -notmatch "data-filter-junction") { throw "ListView missing junction control" }
  if ($listView -notmatch "data-filter-breadcrumb") { throw "ListView missing breadcrumb" }
  $listQuery = Get-Content "$root\frontend\src\listQuery.ts" -Raw
  if ($listQuery -notmatch "conditionGroups") { throw "listQuery missing conditionGroups" }
  $evaluator = Get-Content "$root\backend\src\main\java\com\platform\conditions\ConditionEvaluator.java" -Raw
  if ($evaluator -notmatch "orJoin") { throw "ConditionEvaluator missing orJoin groups" }

  Write-Host "LIST-4 AND/OR groups live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
