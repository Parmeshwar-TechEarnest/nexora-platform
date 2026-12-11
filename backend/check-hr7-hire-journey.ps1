$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr7-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"

function Write-JsonFile([string]$Name, [string]$Json) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value $Json -NoNewline
  return $path
}

function Invoke-Platform {
  param([string]$Method, [string]$Path, [string]$BodyFile)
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

$neededTasks = @(
  "Confirm start date and job offer",
  "Complete employee profile",
  "Enroll benefits",
  "Set up payroll and bank details",
  "Provision IT access",
  "Issue laptop and accounts",
  "Prepare desk and badge",
  "Manager welcome and goals",
  "Schedule orientation"
)

try {
  Write-Host "Sign in as operator"
  $op = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile (Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}')
  if ($op.Code -ne 200) { throw "Operator login failed: $($op.Code) $($op.Body)" }

  $listed = Invoke-Platform -Method GET -Path "/api/operator/instances"
  if ($listed.Code -ne 200) { throw "List failed: $($listed.Code)" }
  $desk = ($listed.Body | ConvertFrom-Json) | Where-Object { $_.slug -eq "desk_live" } | Select-Object -First 1
  if (-not $desk) { throw "desk_live missing" }
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRSD","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRSD failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -eq 401 -and ($admin.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.admin has MFA on; turn it off at /mfa before this proof"
  }
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  if ($apps.Code -ne 200) { throw "Apps failed: $($apps.Code)" }
  $hrsd = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "HRSD" } | Select-Object -First 1
  if (-not $hrsd) { throw "HRSD missing" }
  if (-not $hrsd.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/HRSD/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $hrsd = $install.Body | ConvertFrom-Json
  }
  if ($hrsd.latestVersion -gt $hrsd.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/HRSD/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $hrsd = $upgrade.Body | ConvertFrom-Json
    Write-Host "UPGRADED_TO=$($hrsd.version)"
  }
  if ($hrsd.version -lt 11) { throw "Expected HRSD version >= 11, got $($hrsd.version)" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $allTables = $tables.Body | ConvertFrom-Json
  $lifecycle = $allTables | Where-Object { $_.label -eq "Lifecycle event" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $caseTable = $allTables | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $lifecycle -or -not $caseTable) { throw "Lifecycle or HR case table missing" }

  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($assignees.Code -ne 200) { throw "Assignees failed: $($assignees.Code)" }
  $employee = ($assignees.Body | ConvertFrom-Json) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee missing" }

  $stamp = Get-Date -Format "HHmmss"
  $body = Write-JsonFile "hire.json" (@{
    values = @{
      short_description = "HR-7 hire $stamp"
      description = "Hire journey proof"
      event = "Hire"
      opened_for = $employee.id
    }
  } | ConvertTo-Json -Depth 5 -Compress)
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($lifecycle.id)/records" -BodyFile $body
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create Hire failed: $($created.Code) $($created.Body)" }
  $hire = $created.Body | ConvertFrom-Json
  Write-Host "HIRE=$($hire.values.number) id=$($hire.id)"

  $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  if ($cases.Code -ne 200) { throw "Cases failed: $($cases.Code)" }
  $childCount = 0
  foreach ($task in $neededTasks) {
    $escaped = [regex]::Escape($task)
    if ($cases.Body -notmatch $escaped) { throw "Missing hire task: $task" }
    $childCount++
  }
  # Parent link: child cases reference the lifecycle id
  $parentHits = ([regex]::Matches($cases.Body, [regex]::Escape($hire.id))).Count
  Write-Host "TASK_TITLES=$childCount PARENT_HITS=$parentHits"
  if ($parentHits -lt 9) { throw "Expected child cases linked to hire lifecycle, got parent hits $parentHits" }

  Write-Host "HR-7 hire journey live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
