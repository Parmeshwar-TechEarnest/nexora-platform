$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-km3-" + [guid]::NewGuid().ToString("N"))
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

function Publish-Article([string]$ArticleId) {
  $toReview = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$ArticleId/state" -BodyFile (Write-JsonFile "to-review-$ArticleId.json" @{ state = "REVIEW" })
  if ($toReview.Code -ne 200) { throw "Review failed: $($toReview.Code) $($toReview.Body)" }
  $toPub = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$ArticleId/state" -BodyFile (Write-JsonFile "to-pub-$ArticleId.json" @{ state = "PUBLISHED" })
  if ($toPub.Code -ne 200) { throw "Publish failed: $($toPub.Code) $($toPub.Body)" }
  return ($toPub.Body | ConvertFrom-Json)
}

try {
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Load knowledge tree"
  $tree = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($tree.Code -ne 200) { throw "Tree failed: $($tree.Code) $($tree.Body)" }
  $bases = @(($tree.Body | ConvertFrom-Json).bases)
  $hr = $bases | Where-Object { $_.name -eq "HR Knowledge" } | Select-Object -First 1
  $it = $bases | Where-Object { $_.name -eq "IT Knowledge" } | Select-Object -First 1
  if (-not $hr -or -not $it) { throw "IT/HR knowledge bases missing" }
  $hrCategory = @($hr.categories) | Select-Object -First 1
  $itCategory = @($it.categories) | Select-Object -First 1
  if (-not $hrCategory -or -not $itCategory) { throw "Categories missing" }

  Write-Host "Restrict HR Knowledge to EMPLOYEE role"
  $audience = Invoke-Platform -Method PUT -Path "/api/knowledge/bases/$($hr.id)/audience" -BodyFile (Write-JsonFile "hr-audience.json" @{
    rules = @(@{ subjectKind = "ROLE"; role = "EMPLOYEE" })
  })
  if ($audience.Code -ne 200) { throw "HR audience failed: $($audience.Code) $($audience.Body)" }
  $hrSaved = $audience.Body | ConvertFrom-Json
  if (-not (@($hrSaved.audience) | Where-Object { $_.subjectKind -eq "ROLE" -and $_.role -eq "EMPLOYEE" })) {
    throw "HR audience rule missing"
  }

  Write-Host "Create and publish HR + IT articles"
  $hrArticle = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "hr-article.json" @{
    knowledgeBaseId = $hr.id
    categoryId = $hrCategory.id
    title = "HR benefits $stamp"
    body = "Employee benefits overview $stamp"
  })
  if ($hrArticle.Code -ne 200) { throw "HR article failed: $($hrArticle.Code) $($hrArticle.Body)" }
  $hrRow = $hrArticle.Body | ConvertFrom-Json
  $null = Publish-Article $hrRow.id

  $itArticle = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "it-article.json" @{
    knowledgeBaseId = $it.id
    categoryId = $itCategory.id
    title = "VPN tip $stamp"
    body = "Open IT tip $stamp"
  })
  if ($itArticle.Code -ne 200) { throw "IT article failed: $($itArticle.Code) $($itArticle.Body)" }
  $itRow = $itArticle.Body | ConvertFrom-Json
  $null = Publish-Article $itRow.id

  Write-Host "Article-level audience on IT article (ADMIN only) then clear"
  $locked = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($itRow.id)/audience" -BodyFile (Write-JsonFile "it-lock.json" @{
    rules = @(@{ subjectKind = "ROLE"; role = "ADMIN" })
  })
  if ($locked.Code -ne 200) { throw "Article audience lock failed: $($locked.Code) $($locked.Body)" }

  Write-Host "Ensure contractor person (HR_AGENT only, no EMPLOYEE)"
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  if ($people.Code -ne 200) { throw "People failed: $($people.Code)" }
  $contractorName = "desk.contractor"
  $contractor = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq $contractorName } | Select-Object -First 1
  if (-not $contractor) {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "contractor.json" @{
      displayName = "Desk Contractor"
      email = "contractor@desk.live"
      username = $contractorName
      password = "person12345"
      active = $true
      roles = @("HR_AGENT")
    })
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create contractor failed: $($created.Code) $($created.Body)" }
    $contractor = $created.Body | ConvertFrom-Json
  } else {
    $updated = Invoke-Platform -Method PUT -Path "/api/directory/people/$($contractor.id)" -BodyFile (Write-JsonFile "contractor-upd.json" @{
      displayName = "Desk Contractor"
      email = "contractor@desk.live"
      username = $contractorName
      password = "person12345"
      active = $true
      roles = @("HR_AGENT")
    })
    if ($updated.Code -ne 200) { throw "Update contractor failed: $($updated.Code) $($updated.Body)" }
  }

  Write-Host "Employee sees HR article; not ADMIN-locked IT article"
  $empJar = Join-Path $work "emp.jar"
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -CookieJar $empJar -BodyFile (Write-JsonFile "emp.json" @{
    instanceSlug = "desk_live"
    username = "desk.employee"
    password = "person12345"
  })
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }
  $empPub = Invoke-Platform -Method GET -Path "/api/knowledge/published" -CookieJar $empJar
  if ($empPub.Code -ne 200) { throw "Employee published failed: $($empPub.Code)" }
  $empRows = @($empPub.Body | ConvertFrom-Json)
  if (-not ($empRows | Where-Object { $_.id -eq $hrRow.id })) { throw "Employee should see HR published article" }
  if ($empRows | Where-Object { $_.id -eq $itRow.id }) { throw "Employee should not see ADMIN-only IT article" }

  Write-Host "Contractor must not see HR KB articles"
  $conJar = Join-Path $work "con.jar"
  $conLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -CookieJar $conJar -BodyFile (Write-JsonFile "con.json" @{
    instanceSlug = "desk_live"
    username = $contractorName
    password = "person12345"
  })
  if ($conLogin.Code -ne 200) { throw "Contractor login failed: $($conLogin.Code) $($conLogin.Body)" }
  $conPub = Invoke-Platform -Method GET -Path "/api/knowledge/published" -CookieJar $conJar
  if ($conPub.Code -ne 200) { throw "Contractor published failed: $($conPub.Code)" }
  $conRows = @($conPub.Body | ConvertFrom-Json)
  if ($conRows | Where-Object { $_.id -eq $hrRow.id }) { throw "Contractor still sees HR article" }
  if ($conRows | Where-Object { $_.id -eq $itRow.id }) { throw "Contractor should not see ADMIN-only IT article either" }

  Write-Host "Clear IT article audience; employee and contractor can see open IT; contractor still blocked from HR"
  $openIt = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($itRow.id)/audience" -BodyFile (Write-JsonFile "it-open.json" @{
    rules = @()
  })
  if ($openIt.Code -ne 200) { throw "Clear IT audience failed: $($openIt.Code) $($openIt.Body)" }

  $empPub2 = Invoke-Platform -Method GET -Path "/api/knowledge/published" -CookieJar $empJar
  $empRows2 = @($empPub2.Body | ConvertFrom-Json)
  if (-not ($empRows2 | Where-Object { $_.id -eq $itRow.id })) { throw "Employee should see open IT article" }

  $conPub2 = Invoke-Platform -Method GET -Path "/api/knowledge/published" -CookieJar $conJar
  $conRows2 = @($conPub2.Body | ConvertFrom-Json)
  if (-not ($conRows2 | Where-Object { $_.id -eq $itRow.id })) { throw "Contractor should see open IT article" }
  if ($conRows2 | Where-Object { $_.id -eq $hrRow.id }) { throw "Contractor still sees restricted HR article" }

  Write-Host "Admin still sees restricted articles on published list"
  $adminPub = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  $adminRows = @($adminPub.Body | ConvertFrom-Json)
  if (-not ($adminRows | Where-Object { $_.id -eq $hrRow.id })) { throw "Admin should see HR article" }

  Write-Host "Frontend wired for audience"
  $studio = Get-Content "$root\frontend\src\pages\KnowledgeStudioPage.tsx" -Raw
  if ($studio -notmatch "data-knowledge-base-audience") { throw "Studio KB audience marker missing" }
  if ($studio -notmatch "data-knowledge-article-audience") { throw "Studio article audience marker missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "saveKnowledgeBaseAudience") { throw "API base audience client missing" }
  if ($api -notmatch "saveKnowledgeArticleAudience") { throw "API article audience client missing" }

  Write-Host "KM-3 OK"
}
catch {
  Write-Host "KM-3 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
