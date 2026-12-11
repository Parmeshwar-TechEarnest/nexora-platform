$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-workspace-" + [guid]::NewGuid().ToString("N"))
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

  Write-Host "Same API serves people (admin) and tables (studio)"
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  if ($people.Code -ne 200) { throw "People API failed: $($people.Code)" }
  if ($people.Body -notmatch "desk.admin") { throw "People payload unexpected" }
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables API failed: $($tables.Code)" }
  $incident = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  Write-Host "SPA routes for Work, Admin, and Studio"
  foreach ($path in @("/home", "/admin", "/studio", "/people", "/tables", "/studio/tables/$($incident.id)", "/tables/$($incident.id)")) {
    $page = & curl.exe -k -s -o NUL -w "%{http_code}" "$base$path"
    if ($page -ne "200") { throw "Route $path returned $page" }
  }

  Write-Host "Source marks the workspace split"
  $shell = Get-Content "$root\frontend\src\components\AppShell.tsx" -Raw
  if ($shell -notmatch 'workspace === "admin"') { throw "AppShell missing admin workspace" }
  if ($shell -notmatch 'workspace === "studio"') { throw "AppShell missing studio workspace" }
  if ($shell -notmatch 'to="/admin">Admin') { throw "AppShell missing Admin switcher" }
  if ($shell -notmatch 'to="/studio">Studio') { throw "AppShell missing Studio switcher" }
  if ($shell -notmatch '/studio/tables/') { throw "Studio navigator still opens Work table routes" }

  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch 'mode="work"') { throw "App missing Work table route" }
  if ($app -notmatch 'mode="studio"') { throw "App missing Studio table route" }
  if ($app -notmatch '/studio/tables/:tableId') { throw "App missing /studio/tables route" }

  $tablePage = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($tablePage -notmatch 'mode === "studio"') { throw "TablePage missing studio mode gate" }
  if ($tablePage -notmatch 'designing && admin') { throw "TablePage design tools not gated to Studio" }
  if ($tablePage -notmatch "Configure in Studio") { throw "Work table page missing Studio link" }
  if ($tablePage -notmatch "Open records in Work") { throw "Studio table page missing Work link" }

  $labels = Get-Content "$root\frontend\src\workspace.ts" -Raw
  if ($labels -notmatch "Admin Workspace") { throw "workspace.ts missing Admin Workspace label" }
  if ($labels -notmatch "Developer Studio") { throw "workspace.ts missing Developer Studio label" }

  $adminPage = Get-Content "$root\frontend\src\pages\AdminHomePage.tsx" -Raw
  if ($adminPage -notmatch 'workspace="admin"') { throw "Admin home missing admin shell" }
  if ($adminPage -notmatch "Install applications") { throw "Admin home missing install" }

  $studioPage = Get-Content "$root\frontend\src\pages\StudioHomePage.tsx" -Raw
  if ($studioPage -notmatch 'workspace="studio"') { throw "Studio home missing studio shell" }
  if ($studioPage -notmatch "People and install stay in Admin Workspace") { throw "Studio home missing split copy" }
  if ($studioPage -notmatch "/studio/tables/") { throw "Studio home still opens Work table routes" }

  $homePage = Get-Content "$root\frontend\src\pages\HomePage.tsx" -Raw
  if ($homePage -match "installApplication") { throw "Work home still installs applications" }

  Write-Host "Admin / Studio workspace split live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
