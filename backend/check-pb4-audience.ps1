$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pb4-" + [guid]::NewGuid().ToString("N"))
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

function Layout-Slugs {
  $layout = Invoke-Platform -Method GET -Path "/api/portal/layout"
  if ($layout.Code -ne 200) { throw "Layout failed: $($layout.Code) $($layout.Body)" }
  $pages = @((($layout.Body | ConvertFrom-Json).pages) | ForEach-Object { $_ })
  return @{ Pages = $pages; Slugs = @($pages | ForEach-Object { $_.slug }) }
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
  if ($ecent.version -lt 4) { throw "Expected ECENT >= 4, got $($ecent.version)" }
  Write-Host "ECENT_VERSION=$($ecent.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $pageTable = $all | Where-Object { $_.label -eq "Portal page" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  $sectionTable = $all | Where-Object { $_.label -eq "Portal section" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  if (-not $pageTable -or -not $sectionTable) { throw "Portal tables missing" }

  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($pageTable.id)"
  if ($detail.Code -ne 200) { throw "Page table detail failed" }
  $fieldNames = @((($detail.Body | ConvertFrom-Json).fields) | ForEach-Object { $_.name })
  if ($fieldNames -notcontains "audience_role" -or $fieldNames -notcontains "audience_group") {
    throw "Audience fields missing on Portal page: $($fieldNames -join ', ')"
  }

  $stamp = Get-Date -Format "HHmmss"
  $empSlug = "pb4-emp-$stamp"
  $adminSlug = "pb4-admin-$stamp"
  $sharedSlug = "pb4-shared-$stamp"
  $groupName = "PB4 Audience $stamp"

  $empPage = Invoke-Platform -Method POST -Path "/api/tables/$($pageTable.id)/records" -BodyFile (Write-JsonFile "emp-page.json" (@{
    values = @{
      title = "PB4 Employee $stamp"
      slug = $empSlug
      nav_label = "PB4 Emp"
      published = "Yes"
      sort_order = "5"
      audience_role = "EMPLOYEE"
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($empPage.Code -ne 200 -and $empPage.Code -ne 201) { throw "Create emp page failed: $($empPage.Code) $($empPage.Body)" }

  $adminPage = Invoke-Platform -Method POST -Path "/api/tables/$($pageTable.id)/records" -BodyFile (Write-JsonFile "admin-page.json" (@{
    values = @{
      title = "PB4 Admin $stamp"
      slug = $adminSlug
      nav_label = "PB4 Admin"
      published = "Yes"
      sort_order = "6"
      audience_role = "ADMIN"
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($adminPage.Code -ne 200 -and $adminPage.Code -ne 201) { throw "Create admin page failed: $($adminPage.Code) $($adminPage.Body)" }

  $sharedPage = Invoke-Platform -Method POST -Path "/api/tables/$($pageTable.id)/records" -BodyFile (Write-JsonFile "shared-page.json" (@{
    values = @{
      title = "PB4 Shared $stamp"
      slug = $sharedSlug
      nav_label = "PB4 Shared"
      published = "Yes"
      sort_order = "7"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($sharedPage.Code -ne 200 -and $sharedPage.Code -ne 201) { throw "Create shared page failed: $($sharedPage.Code) $($sharedPage.Body)" }
  $sharedId = ($sharedPage.Body | ConvertFrom-Json).id

  $createdGroup = Invoke-Platform -Method POST -Path "/api/directory/groups" -BodyFile (Write-JsonFile "group.json" (@{ name = $groupName } | ConvertTo-Json -Compress))
  if ($createdGroup.Code -ne 200 -and $createdGroup.Code -ne 201) { throw "Create group failed: $($createdGroup.Code) $($createdGroup.Body)" }
  $group = $createdGroup.Body | ConvertFrom-Json

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $employee = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $employee) { throw "desk.employee missing" }

  $members = Invoke-Platform -Method PUT -Path "/api/directory/groups/$($group.id)" -BodyFile (Write-JsonFile "members.json" (@{
    members = @($employee.username)
    roles = @()
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($members.Code -ne 200) { throw "Set group members failed: $($members.Code) $($members.Body)" }

  $section = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "section.json" (@{
    values = @{
      page = $sharedId
      kind = "Announcement"
      title = "PB4 group only"
      body = "Visible to PB4 Audience group"
      published = "Yes"
      sort_order = "10"
      audience_role = ""
      audience_group = $groupName
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($section.Code -ne 200 -and $section.Code -ne 201) { throw "Create section failed: $($section.Code) $($section.Body)" }

  $adminLayout = Layout-Slugs
  if ($adminLayout.Slugs -notcontains $adminSlug) { throw "Admin layout missing admin page" }
  if ($adminLayout.Slugs -contains $empSlug) { throw "Admin layout should hide employee-only page" }
  if ($adminLayout.Slugs -notcontains $sharedSlug) { throw "Admin layout missing shared page" }
  $adminShared = $adminLayout.Pages | Where-Object { $_.slug -eq $sharedSlug } | Select-Object -First 1
  $adminTitles = @($adminShared.sections | ForEach-Object { $_.title })
  if ($adminTitles -contains "PB4 group only") { throw "Admin should not see group-only section" }
  Write-Host "ADMIN_AUDIENCE_OK"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }

  $empLayout = Layout-Slugs
  if ($empLayout.Slugs -notcontains $empSlug) { throw "Employee layout missing employee page" }
  if ($empLayout.Slugs -contains $adminSlug) { throw "Employee layout should hide admin-only page" }
  $empShared = $empLayout.Pages | Where-Object { $_.slug -eq $sharedSlug } | Select-Object -First 1
  if (-not $empShared) { throw "Employee layout missing shared page" }
  $empTitles = @($empShared.sections | ForEach-Object { $_.title })
  if ($empTitles -notcontains "PB4 group only") { throw "Employee should see group-only section" }

  Write-Host "PB4_AUDIENCE_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
