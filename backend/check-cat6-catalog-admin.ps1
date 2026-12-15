$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat6-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$categoryName = "Hardware $stamp"
$topicName = "Laptops $stamp"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  $json = $Object | ConvertTo-Json -Depth 8 -Compress
  [System.IO.File]::WriteAllText($path, $json, [System.Text.UTF8Encoding]::new($false))
  return $path
}

function Invoke-Platform {
  param(
    [string]$Method,
    [string]$Path,
    [string]$BodyFile,
    [string]$CookieJar = $jar
  )
  $curlArgs = @(
    "-k", "-s", "-c", $CookieJar, "-b", $CookieJar,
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

  Write-Host "Admin catalog view"
  $admin = Invoke-Platform -Method GET -Path "/api/catalogs/admin"
  if ($admin.Code -ne 200) { throw "Admin list failed: $($admin.Code) $($admin.Body)" }
  $adminBody = $admin.Body | ConvertFrom-Json
  $catalog = @($adminBody.catalogs) | Select-Object -First 1
  if (-not $catalog) { throw "No catalog for admin" }
  $item = @($catalog.items) | Select-Object -First 1
  if (-not $item) { throw "No catalog item for admin" }

  Write-Host "Create category on catalog"
  $cats = Invoke-Platform -Method PUT -Path "/api/catalogs/$($catalog.id)/categories" -BodyFile (Write-JsonFile "cats.json" @{
    categories = @(
      @{ name = $categoryName; detail = "CAT6 category"; position = 1 }
    )
  })
  if ($cats.Code -ne 200) { throw "Save categories failed: $($cats.Code) $($cats.Body)" }
  $savedCatalog = $cats.Body | ConvertFrom-Json
  $category = @($savedCatalog.categories) | Where-Object { $_.name -eq $categoryName } | Select-Object -First 1
  if (-not $category) { throw "Category missing after save" }

  Write-Host "Set item topic + category"
  $meta = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/meta" -BodyFile (Write-JsonFile "meta.json" @{
    name = [string]$item.name
    detail = "CAT6 detail $stamp"
    topic = $topicName
    categoryId = [string]$category.id
  })
  if ($meta.Code -ne 200) { throw "Save meta failed: $($meta.Code) $($meta.Body)" }
  $metaBody = $meta.Body | ConvertFrom-Json
  if ($metaBody.topic -ne $topicName) { throw "Topic not saved" }
  if ($metaBody.categoryId -ne $category.id) { throw "Category not saved" }

  Write-Host "Restrict item to ADMIN role"
  $avail = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/availability" -BodyFile (Write-JsonFile "avail.json" @{
    rules = @(
      @{ subjectKind = "ROLE"; role = "ADMIN" }
    )
  })
  if ($avail.Code -ne 200) { throw "Save availability failed: $($avail.Code) $($avail.Body)" }

  Write-Host "Admin still sees item in portal list"
  $adminList = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($adminList.Code -ne 200) { throw "Admin catalogs failed" }
  $adminItems = @()
  foreach ($row in @(($adminList.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($entry in @($row.items)) { if ($entry.id) { $adminItems += $entry } }
  }
  if (-not ($adminItems | Where-Object { $_.id -eq $item.id })) { throw "Admin lost restricted item" }
  $seen = $adminItems | Where-Object { $_.id -eq $item.id } | Select-Object -First 1
  if ($seen.categoryName -ne $categoryName) { throw "Portal list missing categoryName" }
  if ($seen.topic -ne $topicName) { throw "Portal list missing topic" }

  Write-Host "Employee must not see restricted item"
  $empJar = Join-Path $work "emp.jar"
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -CookieJar $empJar -BodyFile (Write-JsonFile "emp.json" @{
    instanceSlug = "desk_live"
    username = "desk.employee"
    password = "person12345"
  })
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }
  $empList = Invoke-Platform -Method GET -Path "/api/catalogs" -CookieJar $empJar
  if ($empList.Code -ne 200) { throw "Employee catalogs failed: $($empList.Code)" }
  $empItems = @()
  foreach ($row in @(($empList.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($entry in @($row.items)) { if ($entry.id) { $empItems += $entry } }
  }
  if ($empItems | Where-Object { $_.id -eq $item.id }) { throw "Employee still sees ADMIN-only item" }

  Write-Host "Employee submit blocked"
  $blocked = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -CookieJar $empJar -BodyFile (Write-JsonFile "submit.json" @{
    answers = @{}
    comment = "CAT6 should fail"
  })
  if ($blocked.Code -ne 403) { throw "Expected 403 for employee submit, got $($blocked.Code) $($blocked.Body)" }

  Write-Host "Open availability again"
  $open = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/availability" -BodyFile (Write-JsonFile "open.json" @{
    rules = @()
  })
  if ($open.Code -ne 200) { throw "Clear availability failed: $($open.Code) $($open.Body)" }

  $empList2 = Invoke-Platform -Method GET -Path "/api/catalogs" -CookieJar $empJar
  if ($empList2.Code -ne 200) { throw "Employee re-list failed" }
  $empItems2 = @()
  foreach ($row in @(($empList2.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($entry in @($row.items)) { if ($entry.id) { $empItems2 += $entry } }
  }
  if (-not ($empItems2 | Where-Object { $_.id -eq $item.id })) { throw "Employee should see open item" }

  Write-Host "Studio page is wired"
  $root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
  $studio = Get-Content "$root\frontend\src\pages\CatalogStudioPage.tsx" -Raw
  if ($studio -notmatch "data-catalog-studio-categories") { throw "Studio categories marker missing" }
  if ($studio -notmatch "availability") { throw "Studio availability UI missing" }
  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch '/studio/catalog') { throw "Studio catalog route missing" }

  Write-Host "CAT-6 OK"
}
catch {
  Write-Host "CAT-6 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
