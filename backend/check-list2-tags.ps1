$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-list2-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$tagName = "Urgent$stamp"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 6 -Compress) -NoNewline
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
  $caller = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }

  Write-Host "Create incident to tag"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $caller.id
      short_description = "LIST2 tag proof $stamp"
      description = "Tag me"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id

  Write-Host "Add tag to record"
  $tagged = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records/$recordId/tags" -BodyFile (Write-JsonFile "tag.json" @{
    name = $tagName
  })
  if ($tagged.Code -ne 200 -and $tagged.Code -ne 201) { throw "Tag add failed: $($tagged.Code) $($tagged.Body)" }
  $tag = $tagged.Body | ConvertFrom-Json
  if (-not $tag.id) { throw "Tag response missing id" }

  Write-Host "Tag map includes record for filter"
  $map = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/tags"
  if ($map.Code -ne 200) { throw "Tag map failed: $($map.Code) $($map.Body)" }
  $payload = $map.Body | ConvertFrom-Json
  $listed = @($payload.tags) | Where-Object { $_.id -eq $tag.id } | Select-Object -First 1
  if (-not $listed) { throw "Tag missing from catalog" }
  $onRecord = $payload.byRecord.$recordId
  if (-not $onRecord) { throw "byRecord missing tagged record (cannot filter by tag)" }
  $match = @($onRecord) | Where-Object { $_.id -eq $tag.id } | Select-Object -First 1
  if (-not $match) { throw "Record not linked to tag" }

  Write-Host "Remove tag"
  $removed = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/records/$recordId/tags/$($tag.id)"
  if ($removed.Code -ne 204 -and $removed.Code -ne 200) { throw "Tag remove failed: $($removed.Code)" }

  Write-Host "Source wires list tag UI + filter"
  $listView = Get-Content "$root\frontend\src\components\ListView.tsx" -Raw
  if ($listView -notmatch "data-tag-filter") { throw "ListView missing tag filter" }
  if ($listView -notmatch "addRecordTag") { throw "ListView missing add tag" }
  if ($listView -notmatch "module-tag-row") { throw "ListView missing tag chips" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V39__record_tag.sql" -Raw
  if ($migration -notmatch "record_tag_link") { throw "Migration missing tag link table" }

  Write-Host "LIST-2 record tags live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
