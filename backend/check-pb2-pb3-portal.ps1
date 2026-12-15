$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pb23-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"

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
  Write-Host "Sign in as operator"
  $op = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile (Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}')
  if ($op.Code -ne 200) { throw "Operator login failed: $($op.Code) $($op.Body)" }
  $listed = Invoke-Platform -Method GET -Path "/api/operator/instances"
  $desk = ($listed.Body | ConvertFrom-Json) | Where-Object { $_.slug -eq "desk_live" } | Select-Object -First 1
  if (-not $desk) { throw "desk_live missing" }
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"ECENT","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable ECENT failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $ecent = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "ECENT" } | Select-Object -First 1
  if (-not $ecent) { throw "ECENT missing" }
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
  if ($ecent.version -lt 3) { throw "Expected ECENT >= 3, got $($ecent.version)" }
  Write-Host "ECENT_VERSION=$($ecent.version)"

  $layout = Invoke-Platform -Method GET -Path "/api/portal/layout"
  if ($layout.Code -ne 200) { throw "Layout failed: $($layout.Code) $($layout.Body)" }
  $pages = ($layout.Body | ConvertFrom-Json).pages
  $homePage = $pages | Where-Object { $_.slug -eq "home" } | Select-Object -First 1
  if (-not $homePage) { throw "Home page missing from layout" }
  $kinds = @($homePage.sections | ForEach-Object { $_.kind })
  foreach ($need in @("Requests", "Approvals", "Notifications")) {
    if ($kinds -notcontains $need) { throw "Home layout missing aside kind $need (have: $($kinds -join ', '))" }
  }
  Write-Host "ASIDE_KINDS_OK"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = $tables.Body | ConvertFrom-Json
  $pageTable = $all | Where-Object { $_.label -eq "Portal page" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  $sectionTable = $all | Where-Object { $_.label -eq "Portal section" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  if (-not $pageTable -or -not $sectionTable) { throw "Portal tables missing" }

  $stamp = Get-Date -Format "HHmmss"
  $slug = "pb23-$stamp"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($pageTable.id)/records" -BodyFile (Write-JsonFile "page.json" (@{
    values = @{
      title = "PB23 $stamp"
      slug = $slug
      nav_label = "PB23"
      published = "Yes"
      sort_order = "90"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create page failed: $($created.Code) $($created.Body)" }
  $pageId = ($created.Body | ConvertFrom-Json).id
  Write-Host "PAGE=$pageId"

  $section = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "section.json" (@{
    values = @{
      page = $pageId
      kind = "Announcement"
      title = "Builder note"
      body = "PB-3 admin path proof"
      published = "Yes"
      sort_order = "10"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($section.Code -ne 200 -and $section.Code -ne 201) { throw "Create section failed: $($section.Code) $($section.Body)" }

  $hide = Invoke-Platform -Method PUT -Path "/api/tables/$($sectionTable.id)/records/$(($section.Body | ConvertFrom-Json).id)" -BodyFile (Write-JsonFile "hide.json" (@{
    values = @{
      page = $pageId
      kind = "Requests"
      title = "Hidden requests"
      body = ""
      published = "No"
      sort_order = "110"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($hide.Code -ne 200) { throw "Update section to Requests failed: $($hide.Code) $($hide.Body)" }

  $layout2 = Invoke-Platform -Method GET -Path "/api/portal/layout"
  $page2 = (($layout2.Body | ConvertFrom-Json).pages) | Where-Object { $_.slug -eq $slug } | Select-Object -First 1
  if (-not $page2) { throw "New page missing from layout" }
  $publishedKinds = @($page2.sections | ForEach-Object { $_.kind })
  if ($publishedKinds -contains "Requests") { throw "Unpublished Requests section should not appear in layout" }
  Write-Host "ADMIN_RECORDS_OK"
  Write-Host "PB2_PB3_PORTAL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
