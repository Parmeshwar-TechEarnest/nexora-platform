$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-flow1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$flowName = "FLOW1 Ask opener $stamp"
$noticeName = "FLOW1 notice $stamp"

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

try {
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "List existing engine flows"
  $listed = Invoke-Platform -Method GET -Path "/api/flows"
  if ($listed.Code -ne 200) { throw "List flows failed: $($listed.Code) $($listed.Body)" }
  $before = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if ($before.Count -lt 1) { throw "Expected existing package flows" }

  Write-Host "Find Incident and employee"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $employee = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee missing" }

  Write-Host "Save approval+notify flow from builder API"
  $saved = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "flow.json" @{
    name = $flowName
    detail = "FLOW-1 visual builder proof"
    table = "Incident"
    when = "AFTER_INSERT"
    conditionField = ""
    conditionValue = ""
    steps = @(
      @{ action = "APPROVAL"; approverField = "Opened for" },
      @{ action = "NOTIFY"; notification = $noticeName; recipientField = "Opened for" }
    )
    notifications = @(
      @{
        name = $noticeName
        detail = "FLOW-1"
        subject = "Approve incident $stamp"
        body = "Please approve the new incident."
      }
    )
  })
  if ($saved.Code -ne 200) { throw "Save flow failed: $($saved.Code) $($saved.Body)" }
  $flow = $saved.Body | ConvertFrom-Json
  if ($flow.name -ne $flowName) { throw "Saved flow name mismatch" }
  if (@($flow.steps).Count -ne 2) { throw "Expected two steps" }
  if ($flow.steps[0].action -ne "APPROVAL") { throw "First step should be APPROVAL" }
  if ($flow.steps[1].action -ne "NOTIFY") { throw "Second step should be NOTIFY" }

  Write-Host "Reload flow by id"
  $got = Invoke-Platform -Method GET -Path "/api/flows/$($flow.id)"
  if ($got.Code -ne 200) { throw "Get flow failed: $($got.Code)" }
  $again = $got.Body | ConvertFrom-Json
  if ($again.table -ne "Incident") { throw "Flow table mismatch" }
  if ($again.when -ne "AFTER_INSERT") { throw "Flow trigger mismatch" }

  Write-Host "Create incident starts flow"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $employee.id
      short_description = "FLOW1 incident $stamp"
      description = "Builder flow proof"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create incident failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id

  Write-Host "Employee receives approval"
  $empJar = Join-Path $work "emp.jar"
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -CookieJar $empJar -BodyFile (Write-JsonFile "emp.json" @{
    instanceSlug = "desk_live"
    username = "desk.employee"
    password = "person12345"
  })
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }
  $approvals = Invoke-Platform -Method GET -Path "/api/approvals" -CookieJar $empJar
  if ($approvals.Code -ne 200) { throw "Approvals failed: $($approvals.Code)" }
  $pending = @(($approvals.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object {
    $_.flowName -eq $flowName -and $_.recordId -eq $recordId -and $_.decision -eq "PENDING"
  } | Select-Object -First 1
  if (-not $pending) { throw "Employee approval missing for builder flow" }

  Write-Host "Approve then notification is sent"
  $decided = Invoke-Platform -Method POST -Path "/api/approvals/$($pending.id)/decide" -CookieJar $empJar -BodyFile (Write-JsonFile "decide.json" @{
    decision = "APPROVED"
  })
  if ($decided.Code -ne 200) { throw "Decide failed: $($decided.Code) $($decided.Body)" }

  $notes = Invoke-Platform -Method GET -Path "/api/notifications" -CookieJar $empJar
  if ($notes.Code -ne 200) { throw "Notifications failed: $($notes.Code)" }
  $hit = @(($notes.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.subject -eq "Approve incident $stamp" } | Select-Object -First 1
  if (-not $hit) { throw "Notify step did not deliver notification" }

  Write-Host "Frontend builder wired"
  $studio = Get-Content "$root\frontend\src\pages\FlowStudioPage.tsx" -Raw
  if ($studio -notmatch "data-flow-builder") { throw "Flow builder marker missing" }
  if ($studio -notmatch "data-flow-trigger") { throw "Trigger card missing" }
  if ($studio -notmatch "data-flow-logic") { throw "Logic card missing" }
  if ($studio -notmatch "data-flow-actions") { throw "Actions card missing" }
  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch "/studio/flows") { throw "Studio flows route missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "/api/flows") { throw "API flows client missing" }

  Write-Host "FLOW-1 OK"
}
catch {
  Write-Host "FLOW-1 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
