$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-km1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"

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

  Write-Host "Load knowledge tree (seeds IT + HR if empty)"
  $tree = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($tree.Code -ne 200) { throw "Tree failed: $($tree.Code) $($tree.Body)" }
  $bases = @(($tree.Body | ConvertFrom-Json).bases)
  if ($bases.Count -lt 2) { throw "Expected at least IT and HR knowledge bases, got $($bases.Count)" }
  $names = @($bases | ForEach-Object { $_.name })
  if ($names -notcontains "IT Knowledge") { throw "IT Knowledge missing" }
  if ($names -notcontains "HR Knowledge") { throw "HR Knowledge missing" }

  $it = $bases | Where-Object { $_.name -eq "IT Knowledge" } | Select-Object -First 1
  $hr = $bases | Where-Object { $_.name -eq "HR Knowledge" } | Select-Object -First 1
  if (@($it.categories).Count -lt 1) { throw "IT Knowledge needs categories" }
  if (@($hr.categories).Count -lt 1) { throw "HR Knowledge needs categories" }

  Write-Host "Add category on IT Knowledge"
  $existingCats = @($it.categories | ForEach-Object {
    @{ id = $_.id; name = $_.name; detail = $_.detail; position = $_.position }
  })
  $existingCats += @{ name = "Network $stamp"; detail = "KM1"; position = 99 }
  $cats = Invoke-Platform -Method PUT -Path "/api/knowledge/bases/$($it.id)/categories" -BodyFile (Write-JsonFile "cats.json" @{
    categories = $existingCats
  })
  if ($cats.Code -ne 200) { throw "Save categories failed: $($cats.Code) $($cats.Body)" }
  $itSaved = $cats.Body | ConvertFrom-Json
  $network = @($itSaved.categories) | Where-Object { $_.name -eq "Network $stamp" } | Select-Object -First 1
  if (-not $network) { throw "Network category missing" }

  Write-Host "Create IT article owned by IT Knowledge"
  $itArticle = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "it-article.json" @{
    knowledgeBaseId = $it.id
    categoryId = $network.id
    title = "Reset VPN $stamp"
    body = "Steps to reset the company VPN client."
  })
  if ($itArticle.Code -ne 200) { throw "IT article failed: $($itArticle.Code) $($itArticle.Body)" }
  $itRow = $itArticle.Body | ConvertFrom-Json
  if ($itRow.knowledgeBaseId -ne $it.id) { throw "IT article not owned by IT Knowledge" }
  if ($itRow.categoryId -ne $network.id) { throw "IT article category mismatch" }
  if (-not $itRow.number) { throw "Article number missing" }

  Write-Host "Create HR article owned by HR Knowledge"
  $hrCategory = @($hr.categories) | Select-Object -First 1
  $hrArticle = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "hr-article.json" @{
    knowledgeBaseId = $hr.id
    categoryId = $hrCategory.id
    title = "Leave balance $stamp"
    body = "How leave balances update after approval."
  })
  if ($hrArticle.Code -ne 200) { throw "HR article failed: $($hrArticle.Code) $($hrArticle.Body)" }
  $hrRow = $hrArticle.Body | ConvertFrom-Json
  if ($hrRow.knowledgeBaseId -ne $hr.id) { throw "HR article not owned by HR Knowledge" }

  Write-Host "Reload tree and confirm ownership"
  $again = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($again.Code -ne 200) { throw "Reload failed" }
  $bases2 = @(($again.Body | ConvertFrom-Json).bases)
  $it2 = $bases2 | Where-Object { $_.id -eq $it.id } | Select-Object -First 1
  $hr2 = $bases2 | Where-Object { $_.id -eq $hr.id } | Select-Object -First 1
  if (-not (@($it2.articles) | Where-Object { $_.id -eq $itRow.id })) { throw "IT article missing from IT base" }
  if (-not (@($hr2.articles) | Where-Object { $_.id -eq $hrRow.id })) { throw "HR article missing from HR base" }
  if (@($it2.articles) | Where-Object { $_.id -eq $hrRow.id }) { throw "HR article leaked into IT base" }

  Write-Host "Fetch article by id"
  $got = Invoke-Platform -Method GET -Path "/api/knowledge/articles/$($itRow.id)"
  if ($got.Code -ne 200) { throw "Get article failed: $($got.Code)" }
  $gotRow = $got.Body | ConvertFrom-Json
  if ($gotRow.knowledgeBaseName -ne "IT Knowledge") { throw "Get article wrong KB name" }

  Write-Host "Studio page is wired"
  $studio = Get-Content "$root\frontend\src\pages\KnowledgeStudioPage.tsx" -Raw
  if ($studio -notmatch "data-knowledge-bases") { throw "Studio bases marker missing" }
  if ($studio -notmatch "data-knowledge-categories") { throw "Studio categories marker missing" }
  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch '/studio/knowledge') { throw "Studio knowledge route missing" }

  Write-Host "KM-1 OK"
}
catch {
  Write-Host "KM-1 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
