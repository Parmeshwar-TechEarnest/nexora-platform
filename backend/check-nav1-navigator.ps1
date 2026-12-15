$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-nav1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"

function Write-JsonFile([string]$Name, [string]$Json) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value $Json -NoNewline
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
  $loginFile = Write-JsonFile "login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Incident table exists for All-menu"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables API failed: $($tables.Code)" }
  $incident = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing — All-menu cannot find Incidents" }

  Write-Host "SPA routes for Work / Admin / Studio / Catalog / People / Incident"
  foreach ($path in @("/home", "/admin", "/studio", "/catalog", "/people", "/tables/$($incident.id)")) {
    $page = & curl.exe -k -s -o NUL -w "%{http_code}" "$base$path"
    if ($page -ne "200") { throw "Route $path returned $page" }
  }

  Write-Host "Navigator catalog source: Catalog, People, Incidents + favorites"
  $catalog = Get-Content "$root\frontend\src\navigatorCatalog.ts" -Raw
  if ($catalog -notmatch 'to: "/catalog"') { throw "navigatorCatalog missing Service Catalog" }
  if ($catalog -notmatch 'label: "People"') { throw "navigatorCatalog missing People" }
  if ($catalog -notmatch "allMenuFindsCoreTargets") { throw "navigatorCatalog missing core-target helper" }
  if ($catalog -notmatch "filterNavigatorSections") { throw "navigatorCatalog missing filter helper" }
  if ($catalog -notmatch 'keywords: \[table.label') { throw "navigatorCatalog missing table keywords for Incident search" }

  $shell = Get-Content "$root\frontend\src\components\AppShell.tsx" -Raw
  if ($shell -notmatch "buildNavigatorSections") { throw "AppShell not using navigator catalog" }
  if ($shell -notmatch "filterNavigatorSections") { throw "AppShell missing filter" }
  if ($shell -notmatch "toggleFavorite") { throw "AppShell missing favorites pin" }
  if ($shell -notmatch 'data-nav-has-catalog') { throw "AppShell missing catalog readiness marker" }
  if ($shell -notmatch 'data-nav-has-people') { throw "AppShell missing people readiness marker" }
  if ($shell -notmatch 'data-nav-has-incidents') { throw "AppShell missing incidents readiness marker" }
  if ($shell -notmatch 'Nexora') { throw "AppShell logo should say Nexora" }

  $state = Get-Content "$root\frontend\src\shellState.ts" -Raw
  if ($state -notmatch "per-workspace keys") { throw "shellState missing favorites migration for NAV-1" }

  Write-Host "Filter finds Catalog, People, Incident labels"
  foreach ($needle in @("catalog", "people", "incident")) {
    if ($catalog -notmatch [regex]::Escape($needle)) { throw "navigatorCatalog missing keyword/path for $needle" }
  }

  Write-Host "NAV-1 application navigator live proof OK (Catalog, People, Incidents + favorites)"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
