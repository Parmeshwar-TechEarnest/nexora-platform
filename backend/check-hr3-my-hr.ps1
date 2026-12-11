$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr3-" + [guid]::NewGuid().ToString("N"))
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
    Write-Host "UPGRADED_TO=$(($upgrade.Body | ConvertFrom-Json).version)"
  }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $all = $tables.Body | ConvertFrom-Json
  $profileTable = $all | Where-Object { $_.label -eq "Employee profile" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $historyTable = $all | Where-Object { $_.label -eq "Employment history" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $caseTable = $all | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $profileTable -or -not $historyTable -or -not $caseTable) { throw "HR tables missing" }

  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($assignees.Code -ne 200) { throw "Assignees failed: $($assignees.Code)" }
  $employee = ($assignees.Body | ConvertFrom-Json) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee assignee missing" }

  $profiles = Invoke-Platform -Method GET -Path "/api/tables/$($profileTable.id)/records"
  if ($profiles.Code -ne 200) { throw "Admin profile list failed: $($profiles.Code)" }
  $ownProfile = ($profiles.Body | ConvertFrom-Json) | Where-Object { $_.values.opened_for -eq $employee.id } | Select-Object -First 1
  if (-not $ownProfile) {
    Write-Host "Create employee profile for desk.employee"
    $body = Write-JsonFile "profile.json" (@{
      values = @{
        short_description = "Desk employee"
        department = "Operations"
        job = "Support associate"
        location = "Remote"
        start_date = "2024-01-15"
        status = "Active"
        opened_for = $employee.id
      }
    } | ConvertTo-Json -Depth 5 -Compress)
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($profileTable.id)/records" -BodyFile $body
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create profile failed: $($created.Code) $($created.Body)" }
    $ownProfile = $created.Body | ConvertFrom-Json
  }
  Write-Host "PROFILE=$($ownProfile.values.number)"

  $histories = Invoke-Platform -Method GET -Path "/api/tables/$($historyTable.id)/records"
  if ($histories.Code -ne 200) { throw "Admin history list failed: $($histories.Code)" }
  $ownHistory = ($histories.Body | ConvertFrom-Json) | Where-Object { $_.values.opened_for -eq $employee.id } | Select-Object -First 1
  if (-not $ownHistory) {
    Write-Host "Create employment history for desk.employee"
    $body = Write-JsonFile "history.json" (@{
      values = @{
        short_description = "Support associate"
        job = "Support associate"
        department = "Operations"
        location = "Remote"
        start_date = "2024-01-15"
        opened_for = $employee.id
        profile = $ownProfile.id
      }
    } | ConvertTo-Json -Depth 5 -Compress)
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($historyTable.id)/records" -BodyFile $body
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create history failed: $($created.Code) $($created.Body)" }
  }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk.employee"
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "employee.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -eq 401 -and ($emp.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.employee has MFA on; turn it off at /mfa before this proof"
  }
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code) $($emp.Body)" }

  $empTables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($empTables.Code -ne 200) { throw "Employee tables failed: $($empTables.Code)" }
  $empAll = $empTables.Body | ConvertFrom-Json
  $empProfile = $empAll | Where-Object { $_.label -eq "Employee profile" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $empHistory = $empAll | Where-Object { $_.label -eq "Employment history" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $empCase = $empAll | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $empProfile -or -not $empHistory -or -not $empCase) { throw "Employee cannot see HR tables" }

  $empProfiles = Invoke-Platform -Method GET -Path "/api/tables/$($empProfile.id)/records"
  if ($empProfiles.Code -ne 200) { throw "Employee profile read failed: $($empProfiles.Code) $($empProfiles.Body)" }
  $visibleProfiles = @($empProfiles.Body | ConvertFrom-Json)
  if ($visibleProfiles.Count -lt 1) { throw "Employee sees no profile" }
  foreach ($row in $visibleProfiles) {
    if ($row.values.opened_for -ne $employee.id) { throw "Employee saw another profile $($row.id)" }
  }
  Write-Host "EMPLOYEE_PROFILES=$($visibleProfiles.Count)"

  $empJobs = Invoke-Platform -Method GET -Path "/api/tables/$($empHistory.id)/records"
  if ($empJobs.Code -ne 200) { throw "Employee history read failed: $($empJobs.Code)" }
  $visibleJobs = @($empJobs.Body | ConvertFrom-Json)
  foreach ($row in $visibleJobs) {
    if ($row.values.opened_for -ne $employee.id) { throw "Employee saw another history $($row.id)" }
  }
  Write-Host "EMPLOYEE_HISTORY=$($visibleJobs.Count)"

  $empCases = Invoke-Platform -Method GET -Path "/api/tables/$($empCase.id)/records"
  if ($empCases.Code -ne 200) { throw "Employee cases read failed: $($empCases.Code)" }
  $visibleCases = @($empCases.Body | ConvertFrom-Json)
  foreach ($row in $visibleCases) {
    if ($row.values.opened_for -and $row.values.opened_for -ne $employee.id) {
      throw "Employee saw another case $($row.id)"
    }
  }
  Write-Host "EMPLOYEE_CASES=$($visibleCases.Count)"

  $portal = Invoke-Platform -Method GET -Path "/portal"
  if ($portal.Code -ne 200) { throw "Portal page failed: $($portal.Code)" }
  if ($portal.Body -notmatch "Employee Center|root") { throw "Portal HTML unexpected" }

  Write-Host "HR-3 My HR live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
