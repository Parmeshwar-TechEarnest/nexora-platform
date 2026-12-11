$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr814-" + [guid]::NewGuid().ToString("N"))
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

$transferTasks = @(
  "Confirm new role and department",
  "Update employee profile for transfer",
  "Update payroll for transfer",
  "Adjust IT access",
  "Facilities move or desk change",
  "Notify current and new manager"
)
$leaveTasks = @(
  "Record leave dates and type",
  "Arrange cover while away",
  "Update benefits while on leave",
  "Pause payroll adjustments"
)
$offboardTasks = @(
  "Collect equipment and badge",
  "Revoke IT access and accounts",
  "Close payroll and final pay",
  "Complete benefits exit",
  "Exit interview",
  "Prepare relieving letter"
)
$templatesNeeded = @(
  "Employment verification",
  "Offer",
  "Experience letter",
  "Relieving letter",
  "Salary structure summary",
  "No objection certificate"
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
  if ($hrsd.version -lt 12) { throw "Expected HRSD version >= 12, got $($hrsd.version)" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $allTables = $tables.Body | ConvertFrom-Json
  $lifecycle = $allTables | Where-Object { $_.label -eq "Lifecycle event" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $caseTable = $allTables | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $profileTable = $allTables | Where-Object { $_.label -eq "Employee profile" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $templateTable = $allTables | Where-Object { $_.label -eq "Document template" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $documentTable = $allTables | Where-Object { $_.label -eq "Generated document" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $lifecycle -or -not $caseTable -or -not $profileTable -or -not $templateTable -or -not $documentTable) {
    throw "HR tables missing"
  }

  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($assignees.Code -ne 200) { throw "Assignees failed: $($assignees.Code)" }
  $people = $assignees.Body | ConvertFrom-Json
  $employee = $people | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  $adminPerson = $people | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  if (-not $employee -or -not $adminPerson) { throw "desk.employee or desk.admin missing from assignees" }

  $profiles = Invoke-Platform -Method GET -Path "/api/tables/$($profileTable.id)/records"
  if ($profiles.Code -ne 200) { throw "Profiles failed: $($profiles.Code)" }
  $own = ($profiles.Body | ConvertFrom-Json) | Where-Object { $_.values.opened_for -eq $employee.id } | Select-Object -First 1
  if (-not $own) {
    $stamp = Get-Date -Format "HHmmss"
    $createdProfile = Invoke-Platform -Method POST -Path "/api/tables/$($profileTable.id)/records" -BodyFile (Write-JsonFile "profile.json" (@{
      values = @{
        short_description = "desk.employee"
        opened_for = $employee.id
        department = "Operations"
        job = "Analyst"
        location = "Pune"
        start_date = "2025-01-15"
        manager = $adminPerson.id
        status = "Active"
      }
    } | ConvertTo-Json -Depth 5 -Compress))
    if ($createdProfile.Code -ne 200 -and $createdProfile.Code -ne 201) {
      throw "Create profile failed: $($createdProfile.Code) $($createdProfile.Body)"
    }
  } elseif (-not $own.values.manager) {
    $profileValues = @{}
    foreach ($prop in $own.values.PSObject.Properties) {
      if ($null -ne $prop.Value -and "$($prop.Value)" -ne "") {
        $profileValues[$prop.Name] = "$($prop.Value)"
      }
    }
    $profileValues["manager"] = $adminPerson.id
    $patch = Invoke-Platform -Method PUT -Path "/api/tables/$($profileTable.id)/records/$($own.id)" -BodyFile (Write-JsonFile "profile-mgr.json" (@{
      values = $profileValues
    } | ConvertTo-Json -Depth 5 -Compress))
    if ($patch.Code -ne 200) { throw "Set manager failed: $($patch.Code) $($patch.Body)" }
  }

  $stamp = Get-Date -Format "HHmmss"

  function Assert-Tasks([string]$Event, [string[]]$Needed, [string]$ManagerId) {
    $payload = @{
      values = @{
        short_description = "HR-8 $Event $stamp"
        description = "$Event journey proof"
        event = $Event
        opened_for = $employee.id
      }
    }
    if ($ManagerId) { $payload.values.manager = $ManagerId }
    if ($Event -eq "Transfer") {
      $payload.values.job = "Lead Analyst"
      $payload.values.department = "Operations"
      $payload.values.location = "Pune"
      $payload.values.start_date = "2026-04-01"
    }
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($lifecycle.id)/records" -BodyFile (Write-JsonFile "$Event.json" ($payload | ConvertTo-Json -Depth 5 -Compress))
    if ($created.Code -ne 200 -and $created.Code -ne 201) {
      throw "Create $Event failed: $($created.Code) $($created.Body)"
    }
    $row = $created.Body | ConvertFrom-Json
    Write-Host "$Event=$($row.values.number) id=$($row.id)"
    if ($Event -eq "Leave") {
      Write-Host "Leave waits on manager approval; tasks after approve"
      return $row
    }
    $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
    if ($cases.Code -ne 200) { throw "Cases failed: $($cases.Code)" }
    foreach ($task in $Needed) {
      if ($cases.Body -notmatch [regex]::Escape($task)) { throw "Missing $Event task: $task" }
    }
    $parentHits = ([regex]::Matches($cases.Body, [regex]::Escape($row.id))).Count
    if ($parentHits -lt $Needed.Count) {
      throw "Expected child cases for $Event, parent hits $parentHits"
    }
    Write-Host "$Event tasks OK ($($Needed.Count))"
    return $row
  }

  Assert-Tasks -Event "Transfer" -Needed $transferTasks -ManagerId $null | Out-Null
  $leave = Assert-Tasks -Event "Leave" -Needed $leaveTasks -ManagerId $adminPerson.id
  Assert-Tasks -Event "Offboarding" -Needed $offboardTasks -ManagerId $null | Out-Null

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $mgr = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "mgr.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($mgr.Code -ne 200) { throw "Manager re-login failed: $($mgr.Code)" }
  $approvals = Invoke-Platform -Method GET -Path "/api/approvals"
  if ($approvals.Code -ne 200) { throw "Approvals failed: $($approvals.Code)" }
  $pending = ($approvals.Body | ConvertFrom-Json) | Where-Object { $_.decision -eq "PENDING" } | Select-Object -First 1
  if (-not $pending) { throw "No pending leave approval for desk.admin" }
  $decided = Invoke-Platform -Method POST -Path "/api/approvals/$($pending.id)/decide" -BodyFile (Write-JsonFile "approve.json" '{"decision":"APPROVED"}')
  if ($decided.Code -ne 200) { throw "Approve leave failed: $($decided.Code) $($decided.Body)" }
  $casesAfter = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  foreach ($task in $leaveTasks) {
    if ($casesAfter.Body -notmatch [regex]::Escape($task)) { throw "Missing leave task after approval: $task" }
  }
  Write-Host "Leave tasks after approval OK"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code)" }
  $catalogs = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($catalogs.Code -ne 200) { throw "Catalog failed: $($catalogs.Code)" }
  $hr = ($catalogs.Body | ConvertFrom-Json) | Where-Object { $_.name -eq "HR services" } | Select-Object -First 1
  $leaveItem = $hr.items | Where-Object { $_.name -eq "Start leave journey" } | Select-Object -First 1
  if (-not $leaveItem) { throw "Start leave journey catalog item missing" }
  $submit = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($leaveItem.id)/submit" -BodyFile (Write-JsonFile "leave-cat.json" (@{
    answers = @{
      "Leave type" = "Annual"
      "Start date" = "2026-06-01"
      "End date" = "2026-06-10"
      "Cover plan" = "Peer coverage"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($submit.Code -ne 200 -and $submit.Code -ne 201) {
    throw "Catalog leave submit failed: $($submit.Code) $($submit.Body)"
  }
  Write-Host "CATALOG_LEAVE_OK=$($submit.Body)"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $admin2 = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin2.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin2.Code -ne 200) { throw "Admin login 2 failed" }

  $templates = Invoke-Platform -Method GET -Path "/api/tables/$($templateTable.id)/records"
  if ($templates.Code -ne 200) { throw "Templates failed" }
  foreach ($name in $templatesNeeded) {
    if ($templates.Body -notmatch [regex]::Escape($name)) { throw "Missing template: $name" }
  }
  Write-Host "TEMPLATES_OK=6"

  $casesList = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  $parentCase = ($casesList.Body | ConvertFrom-Json) | Where-Object { -not $_.values.parent -and $_.values.opened_for -eq $employee.id } | Select-Object -First 1
  if (-not $parentCase) { throw "No parent HR case for letter" }
  $templateId = (($templates.Body | ConvertFrom-Json) | Where-Object { $_.values.name -eq "Relieving letter" } | Select-Object -First 1).id
  $letter = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records/$($parentCase.id)/documents" -BodyFile (Write-JsonFile "gen.json" "{`"templateId`":`"$templateId`"}")
  if ($letter.Code -ne 200 -and $letter.Code -ne 201) { throw "Generate letter failed: $($letter.Code) $($letter.Body)" }
  $doc = $letter.Body | ConvertFrom-Json
  if ($doc.values.issue_status -ne "Draft") { throw "Expected Draft letter, got $($doc.values.issue_status)" }
  if (-not $doc.values.approver) { throw "Letter approver missing" }
  Write-Host "LETTER=$($doc.values.number) status=$($doc.values.issue_status)"

  $print = Invoke-Platform -Method GET -Path "/api/tables/$($documentTable.id)/records/$($doc.id)/letter"
  if ($print.Code -ne 200) { throw "Print letter failed: $($print.Code)" }
  if ($print.Body -notmatch "<!DOCTYPE html>") { throw "Print HTML missing doctype" }
  if ($print.Body -notmatch [regex]::Escape($doc.values.subject)) { throw "Print HTML missing subject" }
  Write-Host "PRINT_OK"

  Write-Host "HR-8..HR-14 live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
