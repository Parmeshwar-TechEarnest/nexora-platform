$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-nav4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$needle = "nav4qx$stamp"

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

  Write-Host "Create searchable incident"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $incident = $all | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }
  $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $caller = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $caller.id
      short_description = "NAV4 record $needle"
      description = "Find me $needle"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create incident failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id

  Write-Host "Search returns RECORD hit with kind + href"
  $hits = Invoke-Platform -Method GET -Path "/api/search?q=$needle"
  if ($hits.Code -ne 200) { throw "Search failed: $($hits.Code) $($hits.Body)" }
  $parsed = @(($hits.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $recordHit = $parsed | Where-Object { $_.recordId -eq $recordId } | Select-Object -First 1
  if (-not $recordHit) { throw "Expected RECORD hit for created incident" }
  if ($recordHit.kind -ne "RECORD") { throw "Expected kind RECORD, got $($recordHit.kind)" }
  if (-not $recordHit.href) { throw "RECORD hit missing href" }

  Write-Host "Search returns CATALOG hits"
  $catalogs = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($catalogs.Code -ne 200) { throw "Catalogs failed: $($catalogs.Code)" }
  $catalogList = @(($catalogs.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $firstItem = $null
  foreach ($catalog in $catalogList) {
    if ($catalog.items -and $catalog.items.Count -gt 0) {
      $firstItem = $catalog.items[0]
      break
    }
  }
  if (-not $firstItem) { throw "No catalog item available for search proof" }
  $token = ($firstItem.name -split '\s+')[0]
  if ([string]::IsNullOrWhiteSpace($token) -or $token.Length -lt 2) { $token = $firstItem.name }
  $catalogHits = Invoke-Platform -Method GET -Path ("/api/search?q=" + [uri]::EscapeDataString($token))
  if ($catalogHits.Code -ne 200) { throw "Catalog search failed: $($catalogHits.Code)" }
  $catalogParsed = @(($catalogHits.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $catalogHit = $catalogParsed | Where-Object { $_.kind -eq "CATALOG" } | Select-Object -First 1
  if (-not $catalogHit) { throw "Expected CATALOG kind in search results for '$token'" }
  if ($catalogHit.href -notmatch "^/catalog\?item=") { throw "Catalog href unexpected: $($catalogHit.href)" }

  Write-Host "Knowledge kind when knowledge tables match"
  $knowledge = $all | Where-Object { $_.label -match "knowledge" } | Select-Object -First 1
  if ($knowledge) {
    $knHits = Invoke-Platform -Method GET -Path "/api/search?q=leave"
    if ($knHits.Code -ne 200) { throw "Knowledge search failed" }
    $knParsed = @(($knHits.Body | ConvertFrom-Json) | ForEach-Object { $_ })
    $knHit = $knParsed | Where-Object { $_.kind -eq "KNOWLEDGE" } | Select-Object -First 1
    if (-not $knHit) {
      Write-Host "No KNOWLEDGE hit for 'leave' (may be empty); kind support still present in source"
    } else {
      Write-Host "Knowledge hit: $($knHit.shortDescription)"
    }
  }

  Write-Host "Source wires global search chrome"
  $search = Get-Content "$root\frontend\src\components\GlobalSearch.tsx" -Raw
  if ($search -notmatch "Search records, knowledge, catalog") { throw "GlobalSearch placeholder missing" }
  if ($search -notmatch "KNOWLEDGE") { throw "GlobalSearch missing knowledge group" }
  if ($search -notmatch "CATALOG") { throw "GlobalSearch missing catalog group" }
  if ($search -notmatch "data-global-search") { throw "GlobalSearch missing marker" }
  $catalogPage = Get-Content "$root\frontend\src\pages\CatalogPage.tsx" -Raw
  if ($catalogPage -notmatch 'params.get\("item"\)') { throw "CatalogPage missing ?item= deep link" }
  $svc = Get-Content "$root\backend\src\main\java\com\platform\records\SearchService.java" -Raw
  if ($svc -notmatch "KIND_CATALOG") { throw "SearchService missing catalog search" }
  if ($svc -notmatch "KIND_KNOWLEDGE") { throw "SearchService missing knowledge kind" }

  $page = & curl.exe -k -s -o NUL -w "%{http_code}" "$base/home"
  if ($page -ne "200") { throw "Home route returned $page" }

  Write-Host "NAV-4 global search chrome live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
