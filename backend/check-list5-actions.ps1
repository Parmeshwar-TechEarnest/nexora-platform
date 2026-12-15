$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-list5-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$tagName = "Bulk$stamp"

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

  $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $assignees = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $caller = $assignees | Select-Object -First 1
  $assignee = $assignees | Select-Object -Skip 1 -First 1
  if (-not $caller) { throw "No assignee" }
  if (-not $assignee) { $assignee = $caller }

  Write-Host "Create two incidents for bulk actions"
  $ids = @()
  foreach ($n in 1..2) {
    $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc$n.json" @{
      values = @{
        opened_for = $caller.id
        short_description = "LIST5 bulk $stamp-$n"
        description = "Bulk action proof"
      }
    })
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create failed: $($created.Code) $($created.Body)" }
    $ids += ($created.Body | ConvertFrom-Json).id
  }

  Write-Host "Bulk assign"
  $assigned = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records/actions" -BodyFile (Write-JsonFile "assign.json" @{
    action = "ASSIGN"
    recordIds = $ids
    assignedTo = $assignee.id
  })
  if ($assigned.Code -ne 200) { throw "Assign failed: $($assigned.Code) $($assigned.Body)" }
  $assignBody = $assigned.Body | ConvertFrom-Json
  if ($assignBody.updated -ne 2) { throw "Expected 2 assigned, got $($assignBody.updated)" }
  foreach ($row in @($assignBody.records)) {
    if ($row.values.assigned_to -ne $assignee.id) { throw "assigned_to not set on $($row.id)" }
  }

  Write-Host "Bulk tag"
  $tagged = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records/actions" -BodyFile (Write-JsonFile "tag.json" @{
    action = "TAG"
    recordIds = $ids
    tagName = $tagName
  })
  if ($tagged.Code -ne 200) { throw "Tag failed: $($tagged.Code) $($tagged.Body)" }
  $tagBody = $tagged.Body | ConvertFrom-Json
  if ($tagBody.updated -ne 2) { throw "Expected 2 tagged, got $($tagBody.updated)" }

  $map = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/tags"
  $payload = $map.Body | ConvertFrom-Json
  foreach ($id in $ids) {
    $onRecord = $payload.byRecord.$id
    if (-not $onRecord) { throw "Tag map missing $id" }
    $hit = @($onRecord) | Where-Object { $_.name -eq $tagName } | Select-Object -First 1
    if (-not $hit) { throw "Tag $tagName missing on $id" }
  }

  Write-Host "CSV helper still exports filtered columns"
  $listQuery = Get-Content "$root\frontend\src\listQuery.ts" -Raw
  if ($listQuery -notmatch "export function toCsv") { throw "toCsv missing" }
  $listView = Get-Content "$root\frontend\src\components\ListView.tsx" -Raw
  if ($listView -notmatch "data-list-actions") { throw "ListView missing actions menu" }
  if ($listView -notmatch "export-filtered") { throw "ListView missing filtered CSV export" }
  if ($listView -notmatch "data-list-bulk-assign") { throw "ListView missing bulk assign panel" }
  if ($listView -notmatch "data-list-bulk-tag") { throw "ListView missing bulk tag panel" }
  if ($listView -notmatch "runBulkListAction") { throw "ListView missing bulk API call" }

  Write-Host "LIST-5 list actions live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
