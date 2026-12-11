$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr4-" + [guid]::NewGuid().ToString("N"))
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
  $adminUser = $admin.Body | ConvertFrom-Json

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
  $caseTable = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $caseTable) { throw "HR case table missing" }

  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($assignees.Code -ne 200) { throw "Assignees failed: $($assignees.Code)" }
  $people = $assignees.Body | ConvertFrom-Json
  $adminPerson = $people | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  $employee = $people | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $adminPerson -or -not $employee) { throw "desk.admin or desk.employee missing from assignees" }

  $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  if ($cases.Code -ne 200) { throw "Cases failed: $($cases.Code)" }
  $all = @($cases.Body | ConvertFrom-Json)
  $parents = @($all | Where-Object { -not $_.values.parent })

  $unassigned = $null
  $mine = $null
  foreach ($row in $parents) {
    if ($row.values.state -eq "Closed") { continue }
    if (-not $row.values.assigned_to) { $unassigned = $row }
    if ($row.values.assigned_to -eq $adminPerson.id) { $mine = $row }
  }

  if (-not $unassigned) {
    Write-Host "Create unassigned open case"
    $body = Write-JsonFile "unassigned.json" (@{
      values = @{
        short_description = "HR-4 unassigned queue"
        description = "Proof case with no assignee"
        center = "General"
        state = "Open"
        opened_for = $employee.id
      }
    } | ConvertTo-Json -Depth 5 -Compress)
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records" -BodyFile $body
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create unassigned failed: $($created.Code) $($created.Body)" }
    $unassigned = $created.Body | ConvertFrom-Json
  }

  if (-not $mine) {
    Write-Host "Create my-work open case"
    $body = Write-JsonFile "mine.json" (@{
      values = @{
        short_description = "HR-4 my work queue"
        description = "Proof case assigned to admin"
        center = "Payroll"
        state = "Open"
        opened_for = $employee.id
        assigned_to = $adminPerson.id
      }
    } | ConvertTo-Json -Depth 5 -Compress)
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records" -BodyFile $body
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create my-work failed: $($created.Code) $($created.Body)" }
    $mine = $created.Body | ConvertFrom-Json
  }

  $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  $parents = @(($cases.Body | ConvertFrom-Json) | Where-Object { -not $_.values.parent -and $_.values.state -ne "Closed" })
  $myWorkCount = @($parents | Where-Object { $_.values.assigned_to -eq $adminPerson.id }).Count
  $unassignedCount = @($parents | Where-Object { -not $_.values.assigned_to }).Count
  $generalCount = @($parents | Where-Object { $_.values.center -eq "General" }).Count
  $payrollCount = @($parents | Where-Object { $_.values.center -eq "Payroll" }).Count
  Write-Host "MY_WORK=$myWorkCount UNASSIGNED=$unassignedCount GENERAL=$generalCount PAYROLL=$payrollCount"
  if ($myWorkCount -lt 1) { throw "Expected at least one my-work case" }
  if ($unassignedCount -lt 1) { throw "Expected at least one unassigned case" }

  $sample = $parents | Select-Object -First 1
  $slas = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records/$($sample.id)/slas"
  if ($slas.Code -ne 200) { throw "SLA clocks failed: $($slas.Code) $($slas.Body)" }
  $clocks = @($slas.Body | ConvertFrom-Json)
  Write-Host "SLA_CLOCKS=$($clocks.Count)"
  if ($clocks.Count -lt 1) { throw "Expected reply SLA clock on open HR case" }
  if (-not $clocks[0].breachAt) { throw "SLA clock missing breachAt" }

  $roles = @($adminUser.roles)
  if ($roles -notcontains "ADMIN" -and $roles -notcontains "HR_AGENT") {
    throw "Admin session lacks agent roles"
  }

  $page = Invoke-Platform -Method GET -Path "/apps/hrsd"
  if ($page.Code -ne 200) { throw "HRSD page failed: $($page.Code)" }

  Write-Host "HR-4 agent home live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
