$ErrorActionPreference = "Stop"
$base = if ($env:PLATFORM_BASE) { $env:PLATFORM_BASE } else { "https://localhost:5174" }
$work = Join-Path $env:TEMP ("platform-flow4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$dryRunFlow = "FLOW4 dry run $stamp"
$failFlow = "FLOW4 failure $stamp"
$missingNotice = "FLOW4 missing notification $stamp"
$before = "FLOW4 before $stamp"
$after = "FLOW4 after $stamp"
$parkedValue = "FLOW4 parked $stamp"
$script:failFlowId = $null

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  $json = $Object | ConvertTo-Json -Depth 10 -Compress
  [System.IO.File]::WriteAllText($path, $json, [System.Text.UTF8Encoding]::new($false))
  return $path
}

function Invoke-Platform {
  param(
    [string]$Method,
    [string]$Path,
    [string]$BodyFile,
    [string]$CookieJar = $jar
  )
  $curlArgs = @(
    "-k", "-s", "-c", $CookieJar, "-b", $CookieJar,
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

function Convert-FlowSteps($flow) {
  $steps = @()
  foreach ($step in @($flow.steps)) {
    $write = @{ action = $step.action }
    if ($step.approverField) { $write.approverField = $step.approverField }
    if ($step.taskTable) { $write.taskTable = $step.taskTable }
    if ($step.shortDescription) { $write.shortDescription = $step.shortDescription }
    if ($step.assignmentGroup) { $write.assignmentGroup = $step.assignmentGroup }
    if ($step.notification) { $write.notification = $step.notification }
    if ($step.recipientField) { $write.recipientField = $step.recipientField }
    if ($step.matchField) { $write.matchField = $step.matchField }
    if ($step.matchFrom) { $write.matchFrom = $step.matchFrom }
    if ($step.whenField) { $write.whenField = $step.whenField }
    if ($null -ne $step.whenValue) { $write.whenValue = $step.whenValue }
    if ($null -ne $step.createIfMissing) { $write.createIfMissing = $step.createIfMissing }
    if ($null -ne $step.updateExisting) { $write.updateExisting = $step.updateExisting }
    if ($step.subflow) { $write.subflow = $step.subflow }
    if ($step.assignments) { $write.assignments = @($step.assignments) }
    $steps += $write
  }
  return $steps
}

function Save-ParkedFlow($flow, [string]$Reason) {
  $parked = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "park.json" @{
    id = $flow.id
    name = $flow.name
    detail = $flow.detail
    table = $flow.table
    when = $flow.when
    conditionField = "Short description"
    conditionValue = $parkedValue
    steps = @(Convert-FlowSteps $flow)
  })
  if ($parked.Code -ne 200) { throw "Park $($flow.name) failed ($Reason): $($parked.Code) $($parked.Body)" }
}

try {
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Find Incident and employee"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $employee = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee missing" }

  Write-Host "Park leftover FLOW4 failure flows so Incident updates can run"
  $listed = Invoke-Platform -Method GET -Path "/api/flows"
  if ($listed.Code -ne 200) { throw "List flows failed: $($listed.Code) $($listed.Body)" }
  foreach ($flow in @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    if ($flow.name -like "FLOW4 failure*" -and $flow.when -eq "AFTER_UPDATE" -and $flow.table -eq "Incident") {
      if ($flow.conditionField -eq "Short description" -and $flow.conditionValue -like "FLOW4 parked*") { continue }
      Save-ParkedFlow $flow "leftover"
    }
  }

  Write-Host "Create sample incident"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $employee.id
      short_description = $before
      description = "FLOW-4 sample"
      state = "Open"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create incident failed: $($created.Code) $($created.Body)" }
  $record = $created.Body | ConvertFrom-Json
  $recordId = $record.id
  $number = $record.values.number
  $state = $record.values.state
  if (-not $state) { $state = "Open" }

  Write-Host "Save dry-run flow that would set a field"
  $saved = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "dry.json" @{
    name = $dryRunFlow
    detail = "FLOW-4 dry run"
    table = "Incident"
    when = "INBOUND_EMAIL"
    conditionField = ""
    conditionValue = ""
    steps = @(
      @{
        action = "SET"
        taskTable = "Incident"
        matchField = "Number"
        matchFrom = "Number"
        updateExisting = $true
        assignments = @(@{ field = "Short description"; value = $after })
      }
    )
  })
  if ($saved.Code -ne 200) { throw "Save dry-run flow failed: $($saved.Code) $($saved.Body)" }
  $flow = $saved.Body | ConvertFrom-Json

  Write-Host "Dry run previews the set without changing the record"
  $tested = Invoke-Platform -Method POST -Path "/api/flows/$($flow.id)/test-run" -BodyFile (Write-JsonFile "test.json" @{
    recordId = $recordId
  })
  if ($tested.Code -ne 200) { throw "Test run failed: $($tested.Code) $($tested.Body)" }
  $result = $tested.Body | ConvertFrom-Json
  if ($result.status -ne "PASSED") { throw "Dry run status $($result.status): $($result.message)" }
  $step = @($result.steps)[0]
  if ($step.status -ne "PASSED") { throw "Dry run step failed: $($step.error)" }
  if ($step.detail -notmatch "Would update") { throw "Dry run detail missing preview: $($step.detail)" }
  if ($result.message -notmatch "without changing") { throw "Dry run message mismatch: $($result.message)" }

  $again = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/records/$recordId"
  if ($again.Code -ne 200) { throw "Reload incident failed: $($again.Code)" }
  $unchanged = ($again.Body | ConvertFrom-Json).values.short_description
  if ($unchanged -ne $before) { throw "Dry run changed the sample record to $unchanged" }

  Write-Host "Runtime notify failure is stored in the error log"
  $failing = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "fail.json" @{
    name = $failFlow
    detail = "FLOW-4 error log"
    table = "Incident"
    when = "AFTER_UPDATE"
    conditionField = "Short description"
    conditionValue = $before
    steps = @(
      @{ action = "NOTIFY"; notification = $missingNotice; recipientField = "Opened for" }
    )
  })
  if ($failing.Code -ne 200) { throw "Save failing flow failed: $($failing.Code) $($failing.Body)" }
  $bad = $failing.Body | ConvertFrom-Json
  $script:failFlowId = $bad.id

  $updated = Invoke-Platform -Method PUT -Path "/api/tables/$($incident.id)/records/$recordId" -BodyFile (Write-JsonFile "upd.json" @{
    values = @{
      opened_for = $employee.id
      short_description = $before
      description = "FLOW-4 trigger failure"
      state = $state
    }
  })
  if ($updated.Code -ne 400) { throw "Expected runtime failure, got $($updated.Code) $($updated.Body)" }
  if ($updated.Body -notmatch [regex]::Escape($missingNotice)) { throw "Runtime failure was not this flow: $($updated.Body)" }

  $errors = Invoke-Platform -Method GET -Path "/api/flows/$($bad.id)/errors"
  if ($errors.Code -ne 200) { throw "Error log failed: $($errors.Code) $($errors.Body)" }
  $rows = @(($errors.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $hit = $rows | Where-Object { $_.recordId -eq $recordId -and $_.action -eq "NOTIFY" } | Select-Object -First 1
  if (-not $hit) { throw "Error log missing NOTIFY failure" }
  if ($hit.message -notmatch [regex]::Escape($missingNotice)) { throw "Error log message mismatch: $($hit.message)" }

  Write-Host "Frontend dry run and error log wired"
  $studio = Get-Content "$root\frontend\src\pages\FlowStudioPage.tsx" -Raw
  if ($studio -notmatch "data-flow-test-run") { throw "Dry run panel missing" }
  if ($studio -notmatch "data-flow-error-log") { throw "Error log panel missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "/test-run") { throw "Test run client missing" }
  if ($api -notmatch "/errors") { throw "Error log client missing" }

  Write-Host "FLOW-4 OK $number"
}
catch {
  Write-Host "FLOW-4 FAILED: $_"
  exit 1
}
finally {
  if ($script:failFlowId) {
    try {
      $current = Invoke-Platform -Method GET -Path "/api/flows/$($script:failFlowId)"
      if ($current.Code -eq 200) {
        Save-ParkedFlow ($current.Body | ConvertFrom-Json) "proof cleanup"
      }
    } catch {
      Write-Host "FLOW-4 cleanup warning: $_"
    }
  }
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
