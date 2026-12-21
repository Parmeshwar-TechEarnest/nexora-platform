$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-flow2-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$subflowName = "Notify manager $stamp"
$parentA = "FLOW2 Request A $stamp"
$parentB = "FLOW2 Request B $stamp"
$noticeName = "FLOW2 manager notice $stamp"
$noticeSubject = "Notify manager $stamp"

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

  Write-Host "Find Incident and employee"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $employee = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee missing" }

  Write-Host "Save callable notify-manager subflow"
  $savedSub = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "sub.json" @{
    name = $subflowName
    detail = "FLOW-2 shared notify manager"
    table = "Incident"
    when = "SUBFLOW"
    conditionField = ""
    conditionValue = ""
    steps = @(
      @{ action = "NOTIFY"; notification = $noticeName; recipientField = "Opened for" }
    )
    notifications = @(
      @{
        name = $noticeName
        detail = "FLOW-2"
        subject = $noticeSubject
        body = "The manager was notified from a reused subflow."
      }
    )
  })
  if ($savedSub.Code -ne 200) { throw "Save subflow failed: $($savedSub.Code) $($savedSub.Body)" }
  $sub = $savedSub.Body | ConvertFrom-Json
  if ($sub.when -ne "SUBFLOW") { throw "Subflow trigger mismatch" }
  if ($sub.steps[0].action -ne "NOTIFY") { throw "Subflow should notify" }

  Write-Host "Save two parent flows that call the same subflow"
  foreach ($parentName in @($parentA, $parentB)) {
    $saved = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "parent.json" @{
      name = $parentName
      detail = "FLOW-2 parent"
      table = "Incident"
      when = "AFTER_INSERT"
      conditionField = ""
      conditionValue = ""
      steps = @(
        @{ action = "APPROVAL"; approverField = "Opened for" },
        @{ action = "SUBFLOW"; subflow = $subflowName }
      )
    })
    if ($saved.Code -ne 200) { throw "Save parent $parentName failed: $($saved.Code) $($saved.Body)" }
    $flow = $saved.Body | ConvertFrom-Json
    if ($flow.steps[1].action -ne "SUBFLOW") { throw "Parent missing SUBFLOW step" }
    if ($flow.steps[1].subflow -ne $subflowName) { throw "Parent subflow name mismatch" }
  }

  Write-Host "Callable subflow does not start on its own"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $employee.id
      short_description = "FLOW2 incident $stamp"
      description = "Subflow reuse proof"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create incident failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id

  $empJar = Join-Path $work "emp.jar"
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -CookieJar $empJar -BodyFile (Write-JsonFile "emp.json" @{
    instanceSlug = "desk_live"
    username = "desk.employee"
    password = "person12345"
  })
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }

  $approvals = Invoke-Platform -Method GET -Path "/api/approvals" -CookieJar $empJar
  if ($approvals.Code -ne 200) { throw "Approvals failed: $($approvals.Code)" }
  $pending = @(($approvals.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $own = @($pending | Where-Object { $_.flowName -eq $subflowName -and $_.recordId -eq $recordId })
  if ($own.Count -ne 0) { throw "Callable subflow started by itself" }
  $waitA = $pending | Where-Object { $_.flowName -eq $parentA -and $_.recordId -eq $recordId -and $_.decision -eq "PENDING" } | Select-Object -First 1
  $waitB = $pending | Where-Object { $_.flowName -eq $parentB -and $_.recordId -eq $recordId -and $_.decision -eq "PENDING" } | Select-Object -First 1
  if (-not $waitA) { throw "Parent A approval missing" }
  if (-not $waitB) { throw "Parent B approval missing" }

  Write-Host "Approve both parents; shared subflow notifies twice"
  foreach ($approval in @($waitA, $waitB)) {
    $decided = Invoke-Platform -Method POST -Path "/api/approvals/$($approval.id)/decide" -CookieJar $empJar -BodyFile (Write-JsonFile "decide.json" @{
      decision = "APPROVED"
    })
    if ($decided.Code -ne 200) { throw "Decide failed: $($decided.Code) $($decided.Body)" }
  }

  $notes = Invoke-Platform -Method GET -Path "/api/notifications" -CookieJar $empJar
  if ($notes.Code -ne 200) { throw "Notifications failed: $($notes.Code)" }
  $hits = @(@(($notes.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.subject -eq $noticeSubject })
  if ($hits.Count -lt 2) { throw "Shared subflow did not notify from both parent flows" }

  Write-Host "Frontend builder wired for subflows"
  $studio = Get-Content "$root\frontend\src\pages\FlowStudioPage.tsx" -Raw
  if ($studio -notmatch "data-flow-subflow") { throw "Subflow picker missing" }
  if ($studio -notmatch "Callable subflow") { throw "Callable subflow trigger missing" }
  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch "/studio/flows") { throw "Studio flows route missing" }
  if ($app -notmatch "/studio/flow") { throw "Studio flow alias missing" }

  Write-Host "FLOW-2 OK"
}
catch {
  Write-Host "FLOW-2 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
