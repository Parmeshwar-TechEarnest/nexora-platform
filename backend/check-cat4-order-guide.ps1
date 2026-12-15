$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$guideName = "New hire kit $stamp"
$setName = "Location guide $stamp"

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

  Write-Host "Pick two catalog items"
  $catalogs = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($catalogs.Code -ne 200) { throw "Catalogs failed: $($catalogs.Code)" }
  $items = @()
  foreach ($catalog in @(($catalogs.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($row in @($catalog.items)) {
      if ($row.id) { $items += $row }
    }
  }
  if ($items.Count -lt 2) { throw "Need at least two catalog items" }
  $first = $items[0]
  $second = $items[1]

  Write-Host "Create shared Location set for the guide"
  $set = Invoke-Platform -Method PUT -Path "/api/catalogs/variable-sets" -BodyFile (Write-JsonFile "set.json" @{
    name = $setName
    variables = @(
      @{ label = "Building $stamp"; type = "TEXT"; required = $true },
      @{ label = "Floor $stamp"; type = "CHOICE"; required = $true; choices = @("1", "2", "3") }
    )
  })
  if ($set.Code -ne 200) { throw "Create set failed: $($set.Code) $($set.Body)" }
  $shared = $set.Body | ConvertFrom-Json

  Write-Host "Prepare both items with shared set only"
  foreach ($target in @($first, $second)) {
    $cleared = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($target.id)/variables" -BodyFile (Write-JsonFile "clear-$($target.id).json" @{ variables = @() })
    if ($cleared.Code -ne 200) { throw "Clear vars failed: $($cleared.Code)" }
    $attached = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($target.id)/variable-sets" -BodyFile (Write-JsonFile "attach-$($target.id).json" @{
      setIds = @($shared.id)
    })
    if ($attached.Code -ne 200) { throw "Attach set failed: $($attached.Code) $($attached.Body)" }
    $producer = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($target.id)/producer" -BodyFile (Write-JsonFile "prod-$($target.id).json" @{
      targetTable = "Incident"
      mappings = @(
        @{ sourceKind = "ITEM_NAME"; targetField = "short_description" },
        @{ sourceKind = "ANSWERS"; targetField = "description" },
        @{ sourceKind = "OPENED_FOR"; targetField = "opened_for" }
      )
    })
    if ($producer.Code -ne 200) { throw "Producer remap failed: $($producer.Code) $($producer.Body)" }
  }

  Write-Host "Create order guide bundling both items"
  $guide = Invoke-Platform -Method PUT -Path "/api/catalogs/order-guides" -BodyFile (Write-JsonFile "guide.json" @{
    name = $guideName
    detail = "Shared location for multiple requests"
    sharedSetId = $shared.id
    itemIds = @($first.id, $second.id)
  })
  if ($guide.Code -ne 200) { throw "Create guide failed: $($guide.Code) $($guide.Body)" }
  $saved = $guide.Body | ConvertFrom-Json
  if (@($saved.items).Count -ne 2) { throw "Guide should list 2 items" }
  if (@($saved.sharedVariables).Count -ne 2) { throw "Guide shared variables missing" }

  Write-Host "Submit guide once for N requests"
  $submitted = Invoke-Platform -Method POST -Path "/api/catalogs/order-guides/$($saved.id)/submit" -BodyFile (Write-JsonFile "submit.json" @{
    answers = @{
      "Building $stamp" = "Tower A"
      "Floor $stamp" = "2"
    }
    comment = "CAT4 proof $stamp"
  })
  if ($submitted.Code -ne 200) { throw "Guide submit failed: $($submitted.Code) $($submitted.Body)" }
  $result = $submitted.Body | ConvertFrom-Json
  if (@($result.requests).Count -ne 2) { throw "Expected 2 requests, got $(@($result.requests).Count)" }
  $numbers = @($result.requests | ForEach-Object { $_.result.requestNumber })
  if (($numbers | Select-Object -Unique).Count -ne 2) { throw "Request numbers not unique: $($numbers -join ', ')" }

  Write-Host "Each request stored shared answers"
  foreach ($entry in @($result.requests)) {
    $stored = Invoke-Platform -Method GET -Path "/api/catalogs/requests/$($entry.result.requestId)/variables"
    if ($stored.Code -ne 200) { throw "Stored answers failed for $($entry.itemName)" }
    $vars = @(($stored.Body | ConvertFrom-Json).variables)
    if (-not ($vars | Where-Object { $_.label -eq "Building $stamp" -and $_.value -eq "Tower A" })) {
      throw "Shared building missing on $($entry.itemName)"
    }
  }

  Write-Host "Source wires order guide UI"
  $page = Get-Content "$root\frontend\src\pages\CatalogPage.tsx" -Raw
  if ($page -notmatch "data-order-guides") { throw "CatalogPage missing order guides list" }
  $form = Get-Content "$root\frontend\src\components\OrderGuideForm.tsx" -Raw
  if ($form -notmatch "data-order-guide") { throw "OrderGuideForm missing marker" }
  if ($form -notmatch "submitCatalogOrderGuide") { throw "OrderGuideForm missing submit" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V46__catalog_order_guide.sql" -Raw
  if ($migration -notmatch "catalog_order_guide") { throw "Migration missing catalog_order_guide" }

  Write-Host "CAT-4 order guide live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
