$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-form4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"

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
  $allTables = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $incident = $allTables | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  Write-Host "Confirm journal fields on task-extending tables"
  $taskish = @()
  foreach ($row in $allTables) {
    $detail = Invoke-Platform -Method GET -Path "/api/tables/$($row.id)"
    if ($detail.Code -ne 200) { continue }
    $meta = $detail.Body | ConvertFrom-Json
    if (-not $meta.extendsTask) { continue }
    $fields = @($meta.fields)
    $hasComment = @($fields | Where-Object { $_.journalKind -eq "COMMENT" }).Count -gt 0
    $hasWork = @($fields | Where-Object { $_.journalKind -eq "WORK_NOTE" }).Count -gt 0
    if (-not ($hasComment -and $hasWork)) {
      throw "Task table $($meta.label) missing COMMENT/WORK_NOTE journals"
    }
    $taskish += $meta.label
  }
  if ($taskish.Count -lt 1) { throw "No task-extending tables found" }
  Write-Host ("Task tables with journals: " + ($taskish -join ", "))

  Write-Host "Create incident for activity"
  $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($people.Code -ne 200) { throw "Assignees failed: $($people.Code)" }
  $caller = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $caller) { throw "No assignee for opened_for" }

  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "create.json" @{
    values = @{
      opened_for = $caller.id
      short_description = "FORM4 activity $stamp"
      description = "Seed for activity stream"
    }
  })
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $record = $created.Body | ConvertFrom-Json
  if (-not $record.id) { throw "Record id missing" }

  Write-Host "Post work note + comment + field change"
  $note = "FORM4 work note $stamp"
  $comment = "FORM4 comment $stamp"
  $updated = Invoke-Platform -Method PUT -Path "/api/tables/$($incident.id)/records/$($record.id)" -BodyFile (Write-JsonFile "update.json" @{
    values = @{
      opened_for = $caller.id
      state = "Open"
      short_description = "FORM4 activity cleared $stamp"
      description = "Seed for activity stream"
      work_notes = $note
      comments = $comment
    }
  })
  if ($updated.Code -ne 200) { throw "Update failed: $($updated.Code) $($updated.Body)" }

  Write-Host "History returns CREATED / WORK_NOTE / COMMENT / CHANGE"
  $history = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/records/$($record.id)/history"
  if ($history.Code -ne 200) { throw "History failed: $($history.Code) $($history.Body)" }
  $entries = @(($history.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if (-not ($entries | Where-Object { $_.entryKind -eq "CREATED" })) { throw "CREATED missing" }
  if (-not ($entries | Where-Object { $_.entryKind -eq "WORK_NOTE" -and $_.newValue -eq $note })) { throw "WORK_NOTE missing" }
  if (-not ($entries | Where-Object { $_.entryKind -eq "COMMENT" -and $_.newValue -eq $comment })) { throw "COMMENT missing" }
  if (-not ($entries | Where-Object { $_.entryKind -eq "CHANGE" -and $_.fieldName -eq "short_description" })) { throw "Field CHANGE missing" }

  Write-Host "Source wires first-class activity panel"
  $stream = Get-Content "$root\frontend\src\components\ActivityStream.tsx" -Raw
  if ($stream -notmatch 'data-activity-stream') { throw "Missing activity stream root" }
  if ($stream -notmatch 'data-activity-filters') { throw "Missing activity filters" }
  if ($stream -notmatch 'data-activity-compose') { throw "Missing activity compose" }
  if ($stream -notmatch 'Field history') { throw "Missing Field history filter" }
  if ($stream -notmatch 'onPost') { throw "Missing onPost compose hook" }

  $page = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($page -notmatch 'canComment') { throw "TablePage missing canComment" }
  if ($page -notmatch 'canWorkNote') { throw "TablePage missing canWorkNote" }
  if ($page -notmatch 'fetchHistory\(table\.id, editingId\)') { throw "TablePage missing history refresh after post" }
  if ($page -notmatch 'journalKind === "COMMENT"') { throw "TablePage missing COMMENT journal targeting" }

  $shell = Get-Content "$root\frontend\src\components\RecordFormShell.tsx" -Raw
  if ($shell -notmatch 'has-activity') { throw "RecordFormShell missing has-activity layout" }

  $css = Get-Content "$root\frontend\src\index.css" -Raw
  if ($css -notmatch '\.zoho-create-layout\.has-activity') { throw "Missing two-column activity CSS" }
  if ($css -notmatch '\.activity-panel') { throw "Missing activity-panel CSS" }

  Write-Host "FORM-4 activity stream live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
