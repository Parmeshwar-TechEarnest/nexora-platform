$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat2-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$setName = "Location $stamp"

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

  Write-Host "Create shared Location variable set"
  $created = Invoke-Platform -Method PUT -Path "/api/catalogs/variable-sets" -BodyFile (Write-JsonFile "set.json" @{
    name = $setName
    variables = @(
      @{ label = "Building $stamp"; type = "TEXT"; required = $true },
      @{ label = "Floor $stamp"; type = "CHOICE"; required = $true; choices = @("1", "2", "3") }
    )
  })
  if ($created.Code -ne 200) { throw "Create set failed: $($created.Code) $($created.Body)" }
  $set = $created.Body | ConvertFrom-Json
  if (-not $set.id) { throw "Set id missing" }
  if (@($set.variables).Count -ne 2) { throw "Set variables missing" }

  Write-Host "List includes Location set"
  $listed = Invoke-Platform -Method GET -Path "/api/catalogs/variable-sets"
  if ($listed.Code -ne 200) { throw "List sets failed: $($listed.Code)" }
  $match = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $set.id } | Select-Object -First 1
  if (-not $match) { throw "Set missing from list" }

  Write-Host "Clear item-local variables so shared set is the source"
  foreach ($target in @($first, $second)) {
    $cleared = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($target.id)/variables" -BodyFile (Write-JsonFile "clear-$($target.id).json" @{
      variables = @()
    })
    if ($cleared.Code -ne 200) { throw "Clear variables failed for $($target.name): $($cleared.Code) $($cleared.Body)" }
  }

  Write-Host "Attach Location set to both items"
  $attach1 = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($first.id)/variable-sets" -BodyFile (Write-JsonFile "a1.json" @{
    setIds = @($set.id)
  })
  if ($attach1.Code -ne 200) { throw "Attach first failed: $($attach1.Code) $($attach1.Body)" }
  $attach2 = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($second.id)/variable-sets" -BodyFile (Write-JsonFile "a2.json" @{
    setIds = @($set.id)
  })
  if ($attach2.Code -ne 200) { throw "Attach second failed: $($attach2.Code) $($attach2.Body)" }

  Write-Host "Catalog list merges set variables onto both items"
  $again = Invoke-Platform -Method GET -Path "/api/catalogs"
  $allItems = @()
  foreach ($catalog in @(($again.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($row in @($catalog.items)) { $allItems += $row }
  }
  $one = $allItems | Where-Object { $_.id -eq $first.id } | Select-Object -First 1
  $two = $allItems | Where-Object { $_.id -eq $second.id } | Select-Object -First 1
  $label = "Building $stamp"
  if (-not (@($one.questions) | Where-Object { $_.label -eq $label })) { throw "First item missing Location vars" }
  if (-not (@($two.questions) | Where-Object { $_.label -eq $label })) { throw "Second item missing Location vars" }

  Write-Host "Submit both items with shared Location answers"
  $submit1 = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($first.id)/submit" -BodyFile (Write-JsonFile "s1.json" @{
    answers = @{
      "Building $stamp" = "North wing"
      "Floor $stamp" = "2"
    }
    comment = "CAT2 first $stamp"
  })
  if ($submit1.Code -ne 200) { throw "Submit first failed: $($submit1.Code) $($submit1.Body)" }
  $req1 = ($submit1.Body | ConvertFrom-Json).requestId

  $submit2 = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($second.id)/submit" -BodyFile (Write-JsonFile "s2.json" @{
    answers = @{
      "Building $stamp" = "South wing"
      "Floor $stamp" = "3"
    }
    comment = "CAT2 second $stamp"
  })
  if ($submit2.Code -ne 200) { throw "Submit second failed: $($submit2.Code) $($submit2.Body)" }
  $req2 = ($submit2.Body | ConvertFrom-Json).requestId

  $stored1 = Invoke-Platform -Method GET -Path "/api/catalogs/requests/$req1/variables"
  $stored2 = Invoke-Platform -Method GET -Path "/api/catalogs/requests/$req2/variables"
  if ($stored1.Code -ne 200 -or $stored2.Code -ne 200) { throw "Stored answers failed" }
  $v1 = @(($stored1.Body | ConvertFrom-Json).variables)
  $v2 = @(($stored2.Body | ConvertFrom-Json).variables)
  if (-not ($v1 | Where-Object { $_.label -eq $label -and $_.value -eq "North wing" })) { throw "First answers missing" }
  if (-not ($v2 | Where-Object { $_.label -eq $label -and $_.value -eq "South wing" })) { throw "Second answers missing" }

  Write-Host "Source wires variable-set APIs"
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "saveCatalogVariableSet") { throw "Frontend missing saveCatalogVariableSet" }
  if ($api -notmatch "saveCatalogItemVariableSets") { throw "Frontend missing saveCatalogItemVariableSets" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V44__catalog_variable_sets.sql" -Raw
  if ($migration -notmatch "catalog_variable_set") { throw "Migration missing catalog_variable_set" }
  if ($migration -notmatch "catalog_item_variable_set") { throw "Migration missing catalog_item_variable_set" }

  Write-Host "CAT-2 variable sets live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
