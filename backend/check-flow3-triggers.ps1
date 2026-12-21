$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-flow3-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$catalogFlow = "FLOW3 Fulfilment $stamp"
$scheduleFlow = "FLOW3 Schedule $stamp"
$emailFlow = "FLOW3 Inbound $stamp"
$catalogSubject = "Catalog fulfilment $stamp"
$scheduleSubject = "Scheduled flow $stamp"
$emailSubject = "Inbound flow $stamp"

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

function Save-NotifyFlow([string]$Name, [string]$Table, [string]$When, [string]$Notice, [string]$Subject) {
  $saved = Invoke-Platform -Method PUT -Path "/api/flows" -BodyFile (Write-JsonFile "flow.json" @{
    name = $Name
    detail = "FLOW-3 $When"
    table = $Table
    when = $When
    conditionField = ""
    conditionValue = ""
    steps = @(
      @{ action = "NOTIFY"; notification = $Notice; recipientField = "Opened for" }
    )
    notifications = @(
      @{
        name = $Notice
        detail = "FLOW-3"
        subject = $Subject
        body = "FLOW-3 trigger $When"
      }
    )
  })
  if ($saved.Code -ne 200) { throw "Save $Name failed: $($saved.Code) $($saved.Body)" }
  $flow = $saved.Body | ConvertFrom-Json
  if ($flow.when -ne $When) { throw "$Name trigger mismatch" }
  return $flow
}

function Find-Notice([string]$Subject, [string]$CookieJar = $jar) {
  $notes = Invoke-Platform -Method GET -Path "/api/notifications" -CookieJar $CookieJar
  if ($notes.Code -ne 200) { throw "Notifications failed: $($notes.Code)" }
  return @(($notes.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.subject -eq $Subject } | Select-Object -First 1
}

function Answer-Item($item) {
  $answers = @{}
  foreach ($question in @($item.questions)) {
    if (-not $question.required) { continue }
    $type = [string]$question.type
    if ($type -eq "CHOICE") {
      $answers[$question.label] = @($question.choices)[0]
    } elseif ($type -eq "BOOLEAN") {
      $answers[$question.label] = "true"
    } elseif ($type -eq "DATE") {
      $answers[$question.label] = (Get-Date).ToString("yyyy-MM-dd")
    } elseif ($type -eq "REFERENCE") {
      $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
      $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
      if (-not $person) { throw "No person for catalog reference" }
      $answers[$question.label] = $person.id
    } else {
      $answers[$question.label] = "FLOW3 $stamp"
    }
  }
  return $answers
}

try {
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  $me = Invoke-Platform -Method GET -Path "/api/auth/me"
  if ($me.Code -ne 200) { throw "Me failed: $($me.Code)" }
  $admin = $me.Body | ConvertFrom-Json

  Write-Host "Save catalog, schedule, and inbound flows"
  Save-NotifyFlow $catalogFlow "Request" "CATALOG_SUBMIT" "FLOW3 catalog notice $stamp" $catalogSubject | Out-Null
  Save-NotifyFlow "FLOW3 Task fulfilment $stamp" "Fulfillment" "CATALOG_SUBMIT" "FLOW3 task notice $stamp" "Fulfilment task $stamp" | Out-Null
  Save-NotifyFlow $scheduleFlow "Incident" "SCHEDULE" "FLOW3 schedule notice $stamp" $scheduleSubject | Out-Null
  Save-NotifyFlow $emailFlow "Incident" "INBOUND_EMAIL" "FLOW3 email notice $stamp" $emailSubject | Out-Null

  Write-Host "Creating a Request row does not start the catalog trigger"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $requestTable = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Request" } | Select-Object -First 1
  if (-not $requestTable) { throw "Request table missing" }
  $plain = Invoke-Platform -Method POST -Path "/api/tables/$($requestTable.id)/records" -BodyFile (Write-JsonFile "plain.json" @{
    values = @{
      opened_for = $admin.id
      short_description = "FLOW3 plain request $stamp"
    }
  })
  if ($plain.Code -ne 200 -and $plain.Code -ne 201) { throw "Plain request create failed: $($plain.Code) $($plain.Body)" }
  if (Find-Notice $catalogSubject) { throw "Catalog trigger ran on a plain Request create" }

  Write-Host "Catalog submit starts fulfilment flow"
  $catalogs = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($catalogs.Code -ne 200) { throw "Catalogs failed: $($catalogs.Code)" }
  $item = $null
  foreach ($catalog in @(($catalogs.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($row in @($catalog.items)) {
      if ($row.id) { $item = $row; break }
    }
    if ($item) { break }
  }
  if (-not $item) { throw "No catalog item found" }
  $submitted = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit.json" @{
    answers = Answer-Item $item
    comment = "FLOW3 catalog $stamp"
  })
  if ($submitted.Code -ne 200) { throw "Catalog submit failed: $($submitted.Code) $($submitted.Body)" }
  $order = $submitted.Body | ConvertFrom-Json
  if (-not $order.requestId) { throw "Catalog submit missing requestId" }
  if (-not (Find-Notice $catalogSubject)) { throw "Catalog submit did not start the Request fulfilment flow" }
  if (@($order.fulfillment).Count -gt 0 -and -not (Find-Notice "Fulfilment task $stamp")) {
    throw "Catalog submit did not start the Fulfillment flow"
  }

  Write-Host "Schedule run starts scheduled flow"
  $ran = Invoke-Platform -Method POST -Path "/api/flows/schedule/run"
  if ($ran.Code -ne 200) { throw "Schedule run failed: $($ran.Code) $($ran.Body)" }
  $started = ($ran.Body | ConvertFrom-Json).started
  if ($started -lt 1) { throw "Schedule run started no flows" }
  if (-not (Find-Notice $scheduleSubject)) { throw "Scheduled flow did not notify" }

  Write-Host "Inbound email stub starts email flow"
  $inbound = Invoke-Platform -Method POST -Path "/api/flows/inbound-email" -BodyFile (Write-JsonFile "email.json" @{
    from = "desk.employee@desk.live"
    subject = "FLOW3 mail $stamp"
    body = "Printer is jammed"
    table = "Incident"
  })
  if ($inbound.Code -ne 200) { throw "Inbound email failed: $($inbound.Code) $($inbound.Body)" }
  $mail = $inbound.Body | ConvertFrom-Json
  if (-not $mail.recordId) { throw "Inbound email did not create a record" }
  if (-not (Find-Notice $emailSubject)) { throw "Inbound email did not start the flow" }

  Write-Host "Frontend trigger choices wired"
  $studio = Get-Content "$root\frontend\src\pages\FlowStudioPage.tsx" -Raw
  if ($studio -notmatch "CATALOG_SUBMIT") { throw "Catalog submit trigger missing" }
  if ($studio -notmatch "SCHEDULE") { throw "Schedule trigger missing" }
  if ($studio -notmatch "INBOUND_EMAIL") { throw "Inbound email trigger missing" }
  if ($studio -notmatch "data-flow-trigger-catalog") { throw "Catalog trigger marker missing" }

  Write-Host "FLOW-3 OK"
}
catch {
  Write-Host "FLOW-3 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
