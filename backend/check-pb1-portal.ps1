$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pb1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"

function Write-JsonFile([string]$Name, [string]$Json) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value $Json -NoNewline
  return $path
}

function Invoke-Platform {
  param([string]$Method, [string]$Path, [string]$BodyFile)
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
  Write-Host "Sign in as operator"
  $op = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile (Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}')
  if ($op.Code -ne 200) { throw "Operator login failed: $($op.Code) $($op.Body)" }

  $listed = Invoke-Platform -Method GET -Path "/api/operator/instances"
  if ($listed.Code -ne 200) { throw "List failed: $($listed.Code)" }
  $desk = ($listed.Body | ConvertFrom-Json) | Where-Object { $_.slug -eq "desk_live" } | Select-Object -First 1
  if (-not $desk) { throw "desk_live missing" }
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"ECENT","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable ECENT failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -eq 401 -and ($admin.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.admin has MFA on; turn it off at /mfa before this proof"
  }
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  if ($apps.Code -ne 200) { throw "Apps failed: $($apps.Code)" }
  $ecent = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "ECENT" } | Select-Object -First 1
  if (-not $ecent) { throw "ECENT missing from applications list" }
  if (-not $ecent.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/ECENT/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $ecent = $install.Body | ConvertFrom-Json
  }
  if ($ecent.latestVersion -gt $ecent.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/ECENT/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $ecent = $upgrade.Body | ConvertFrom-Json
  }
  if ($ecent.version -lt 2) { throw "Expected ECENT version >= 2, got $($ecent.version)" }
  Write-Host "ECENT_VERSION=$($ecent.version)"

  $layout = Invoke-Platform -Method GET -Path "/api/portal/layout"
  if ($layout.Code -ne 200) { throw "Layout failed: $($layout.Code) $($layout.Body)" }
  $pages = ($layout.Body | ConvertFrom-Json).pages
  if ($pages.Count -lt 2) { throw "Expected at least Home and My HR pages, got $($pages.Count)" }
  $homePage = $pages | Where-Object { $_.slug -eq "home" } | Select-Object -First 1
  $myHr = $pages | Where-Object { $_.slug -eq "my-hr" } | Select-Object -First 1
  if (-not $homePage -or -not $myHr) { throw "home or my-hr page missing" }
  $kinds = @($homePage.sections | ForEach-Object { $_.kind })
  foreach ($needed in @("Topics", "Catalog", "Knowledge")) {
    if ($kinds -notcontains $needed) { throw "Home missing section kind $needed" }
  }
  if (-not ($myHr.sections | Where-Object { $_.kind -eq "My HR" })) { throw "My HR page missing My HR section" }
  Write-Host "LAYOUT_OK pages=$($pages.Count) homeSections=$($homePage.sections.Count)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $allTables = $tables.Body | ConvertFrom-Json
  $pageTable = $allTables | Where-Object { $_.label -eq "Portal page" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  $sectionTable = $allTables | Where-Object { $_.label -eq "Portal section" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  if (-not $pageTable -or -not $sectionTable) { throw "Portal tables missing" }

  $announce = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "announce.json" (@{
    values = @{
      page = $homePage.id
      kind = "Announcement"
      title = "PB-1 welcome"
      body = "Portal builder announcement for proof."
      published = "Yes"
      sort_order = "5"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($announce.Code -ne 200 -and $announce.Code -ne 201) {
    throw "Create announcement failed: $($announce.Code) $($announce.Body)"
  }

  $layout2 = Invoke-Platform -Method GET -Path "/api/portal/layout"
  $home2 = (($layout2.Body | ConvertFrom-Json).pages) | Where-Object { $_.slug -eq "home" } | Select-Object -First 1
  $first = $home2.sections | Select-Object -First 1
  if ($first.kind -ne "Announcement" -or $first.title -ne "PB-1 welcome") {
    throw "Announcement not first on home after sort: $($first.kind) $($first.title)"
  }
  Write-Host "ANNOUNCEMENT_OK"

  Write-Host "PB-1 portal builder live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
