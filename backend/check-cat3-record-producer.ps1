$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat3-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$summary = "Broken printer $stamp"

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

  Write-Host "Pick a catalog item"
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

  Write-Host "Clear sets and define producer variables"
  $clearedSets = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/variable-sets" -BodyFile (Write-JsonFile "sets.json" @{ setIds = @() })
  if ($clearedSets.Code -ne 200) { throw "Clear sets failed: $($clearedSets.Code) $($clearedSets.Body)" }
  $vars = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/variables" -BodyFile (Write-JsonFile "vars.json" @{
    variables = @(
      @{ label = "What is broken $stamp"; type = "TEXT"; required = $true },
      @{ label = "Details $stamp"; type = "TEXT"; required = $false }
    )
  })
  if ($vars.Code -ne 200) { throw "Variables failed: $($vars.Code) $($vars.Body)" }

  Write-Host "Configure Incident record producer mappings"
  $producer = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/producer" -BodyFile (Write-JsonFile "producer.json" @{
    targetTable = "Incident"
    mappings = @(
      @{ sourceKind = "VARIABLE"; sourceValue = "What is broken $stamp"; targetField = "short_description" },
      @{ sourceKind = "VARIABLE"; sourceValue = "Details $stamp"; targetField = "description" },
      @{ sourceKind = "OPENED_FOR"; targetField = "opened_for" },
      @{ sourceKind = "CONSTANT"; sourceValue = "Open"; targetField = "state" }
    )
  })
  if ($producer.Code -ne 200) { throw "Producer failed: $($producer.Code) $($producer.Body)" }
  $saved = $producer.Body | ConvertFrom-Json
  if ($saved.targetTable -ne "Incident") { throw "targetTable not Incident" }
  if (@($saved.mappings).Count -lt 3) { throw "Mappings not persisted" }

  Write-Host "Submit catalog item"
  $submitted = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit.json" @{
    answers = @{
      "What is broken $stamp" = $summary
      "Details $stamp" = "Ribbon slipped $stamp"
    }
    comment = "CAT3 proof $stamp"
  })
  if ($submitted.Code -ne 200) { throw "Submit failed: $($submitted.Code) $($submitted.Body)" }
  $result = $submitted.Body | ConvertFrom-Json
  if (-not $result.produced) { throw "produced record missing from submit response" }
  if ($result.produced.tableLabel -ne "Incident") { throw "produced tableLabel wrong" }
  if (-not $result.produced.recordId) { throw "produced recordId missing" }
  if (-not $result.produced.number) { throw "produced number missing" }

  Write-Host "Incident has mapped fields"
  $record = Invoke-Platform -Method GET -Path "/api/tables/$($result.produced.tableId)/records/$($result.produced.recordId)"
  if ($record.Code -ne 200) { throw "Load incident failed: $($record.Code) $($record.Body)" }
  $values = ($record.Body | ConvertFrom-Json).values
  if ($values.short_description -ne $summary) { throw "short_description not mapped: $($values.short_description)" }
  if ($values.description -ne "Ribbon slipped $stamp") { throw "description not mapped" }
  if ($values.state -ne "Open") { throw "state constant not mapped" }
  if (-not $values.opened_for) { throw "opened_for not mapped" }

  Write-Host "Source wires producer open link"
  $form = Get-Content "$root\frontend\src\components\CatalogItemForm.tsx" -Raw
  if ($form -notmatch "data-catalog-produced") { throw "Missing produced record link" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "saveCatalogProducer") { throw "Frontend missing saveCatalogProducer" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V45__catalog_record_producer.sql" -Raw
  if ($migration -notmatch "catalog_record_producer") { throw "Migration missing catalog_record_producer" }
  if ($migration -notmatch "catalog_producer_mapping") { throw "Migration missing catalog_producer_mapping" }

  Write-Host "CAT-3 record producer live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
