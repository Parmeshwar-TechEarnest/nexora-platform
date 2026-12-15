$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-list3-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"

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
  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)"
  if ($detail.Code -ne 200) { throw "Table detail failed: $($detail.Code) $($detail.Body)" }
  $table = $detail.Body | ConvertFrom-Json
  $fields = @($table.fields) | ForEach-Object { $_.name }
  if ($fields.Count -lt 2) { throw "Incident needs at least two fields" }
  $colA = $fields[0]
  $colB = $fields[1]
  if ($fields -contains "short_description") { $colA = "short_description" }
  if ($fields -contains "state") { $colB = "state" }
  if ($colA -eq $colB) { $colB = $fields | Where-Object { $_ -ne $colA } | Select-Object -First 1 }

  Write-Host "Reset any prior personal layout"
  $reset = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/personal-list"
  if ($reset.Code -ne 204 -and $reset.Code -ne 200) { throw "Reset failed: $($reset.Code) $($reset.Body)" }

  Write-Host "Default GET is not personalized"
  $empty = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/personal-list"
  if ($empty.Code -ne 200) { throw "GET failed: $($empty.Code) $($empty.Body)" }
  $emptyBody = $empty.Body | ConvertFrom-Json
  if ($emptyBody.personalized) { throw "Expected personalized=false after reset" }

  Write-Host "Save personal columns + width"
  $saved = Invoke-Platform -Method PUT -Path "/api/tables/$($incident.id)/personal-list" -BodyFile (Write-JsonFile "cols.json" @{
    columns = @($colB, $colA)
    widths = @{ $colA = 180 }
  })
  if ($saved.Code -ne 200) { throw "Save failed: $($saved.Code) $($saved.Body)" }
  $savedBody = $saved.Body | ConvertFrom-Json
  if (-not $savedBody.personalized) { throw "Save should mark personalized" }
  if (@($savedBody.columns)[0] -ne $colB) { throw "Column order not persisted" }
  if ($savedBody.widths.$colA -ne 180) { throw "Width not persisted" }

  Write-Host "Reload keeps layout"
  $again = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/personal-list"
  if ($again.Code -ne 200) { throw "Reload GET failed: $($again.Code)" }
  $againBody = $again.Body | ConvertFrom-Json
  if (-not $againBody.personalized) { throw "Reload lost personalization" }
  if ((@($againBody.columns) -join ",") -ne (@($colB, $colA) -join ",")) { throw "Reload column order mismatch" }
  if ($againBody.widths.$colA -ne 180) { throw "Reload width mismatch" }

  Write-Host "Reset restores default"
  $cleared = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/personal-list"
  if ($cleared.Code -ne 204 -and $cleared.Code -ne 200) { throw "Final reset failed: $($cleared.Code)" }
  $after = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/personal-list"
  $afterBody = $after.Body | ConvertFrom-Json
  if ($afterBody.personalized) { throw "Still personalized after reset" }

  Write-Host "Source wires Columns UI"
  $listView = Get-Content "$root\frontend\src\components\ListView.tsx" -Raw
  if ($listView -notmatch "data-column-personalize") { throw "ListView missing Columns control" }
  if ($listView -notmatch "savePersonalListLayout") { throw "ListView missing save personal layout" }
  if ($listView -notmatch "data-list-column-editor") { throw "ListView missing column editor" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V40__personal_list_layout.sql" -Raw
  if ($migration -notmatch "personal_list_layout") { throw "Migration missing personal_list_layout" }

  Write-Host "LIST-3 personal columns live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
