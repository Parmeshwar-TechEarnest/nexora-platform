$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-km2-" + [guid]::NewGuid().ToString("N"))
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

  Write-Host "Ensure knowledge tree"
  $tree = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($tree.Code -ne 200) { throw "Tree failed: $($tree.Code) $($tree.Body)" }
  $bases = @(($tree.Body | ConvertFrom-Json).bases)
  $it = $bases | Where-Object { $_.name -eq "IT Knowledge" } | Select-Object -First 1
  if (-not $it) { throw "IT Knowledge missing" }
  $category = @($it.categories) | Select-Object -First 1
  if (-not $category) { throw "IT Knowledge needs a category" }

  Write-Host "Create draft article"
  $created = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "article.json" @{
    knowledgeBaseId = $it.id
    categoryId = $category.id
    title = "Publish proof $stamp"
    body = "Draft body for KM-2 $stamp"
  })
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $article = $created.Body | ConvertFrom-Json
  if ($article.state -ne "DRAFT") { throw "Expected DRAFT, got $($article.state)" }
  if ($article.version -ne 0) { throw "Expected version 0, got $($article.version)" }
  $id = $article.id

  Write-Host "Draft must not appear on published list"
  $pub0 = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  if ($pub0.Code -ne 200) { throw "Published list failed: $($pub0.Code)" }
  $published0 = @($pub0.Body | ConvertFrom-Json)
  if ($published0 | Where-Object { $_.id -eq $id }) { throw "Draft leaked into published list" }

  Write-Host "DRAFT -> REVIEW"
  $review = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "to-review.json" @{
    state = "REVIEW"
  })
  if ($review.Code -ne 200) { throw "Review failed: $($review.Code) $($review.Body)" }
  if (($review.Body | ConvertFrom-Json).state -ne "REVIEW") { throw "Not in REVIEW" }

  Write-Host "Illegal REVIEW -> RETIRED rejected"
  $bad = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "bad.json" @{
    state = "RETIRED"
  })
  if ($bad.Code -eq 200) { throw "Illegal transition should fail" }

  Write-Host "REVIEW -> PUBLISHED (version 1)"
  $pub = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "to-pub.json" @{
    state = "PUBLISHED"
  })
  if ($pub.Code -ne 200) { throw "Publish failed: $($pub.Code) $($pub.Body)" }
  $publishedRow = $pub.Body | ConvertFrom-Json
  if ($publishedRow.state -ne "PUBLISHED") { throw "Not PUBLISHED" }
  if ($publishedRow.version -ne 1) { throw "Expected version 1, got $($publishedRow.version)" }
  if (-not (@($publishedRow.versions) | Where-Object { $_.version -eq 1 })) { throw "Version snapshot missing" }

  Write-Host "Published list includes article"
  $pub1 = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  if ($pub1.Code -ne 200) { throw "Published reload failed" }
  $hit = @($pub1.Body | ConvertFrom-Json) | Where-Object { $_.id -eq $id } | Select-Object -First 1
  if (-not $hit) { throw "Published article missing from portal list" }
  if ($hit.version -ne 1) { throw "Portal version mismatch" }

  Write-Host "Edit published article returns to DRAFT"
  $edit = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "edit.json" @{
    id = $id
    knowledgeBaseId = $it.id
    categoryId = $category.id
    title = "Publish proof $stamp edited"
    body = "Edited body $stamp"
  })
  if ($edit.Code -ne 200) { throw "Edit failed: $($edit.Code) $($edit.Body)" }
  $edited = $edit.Body | ConvertFrom-Json
  if ($edited.state -ne "DRAFT") { throw "Edit should return to DRAFT" }

  Write-Host "After edit, article leaves published list"
  $pub2 = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  $still = @($pub2.Body | ConvertFrom-Json) | Where-Object { $_.id -eq $id }
  if ($still) { throw "Draft still on published list after edit" }

  Write-Host "Re-publish as version 2"
  $null = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "r1.json" @{ state = "REVIEW" })
  $pubAgain = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "r2.json" @{ state = "PUBLISHED" })
  if ($pubAgain.Code -ne 200) { throw "Re-publish failed: $($pubAgain.Code) $($pubAgain.Body)" }
  $v2 = $pubAgain.Body | ConvertFrom-Json
  if ($v2.version -ne 2) { throw "Expected version 2, got $($v2.version)" }
  if ((@($v2.versions)).Count -lt 2) { throw "Expected two version snapshots" }

  Write-Host "PUBLISHED -> RETIRED removes from portal"
  $retire = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$id/state" -BodyFile (Write-JsonFile "retire.json" @{
    state = "RETIRED"
  })
  if ($retire.Code -ne 200) { throw "Retire failed: $($retire.Code) $($retire.Body)" }
  if (($retire.Body | ConvertFrom-Json).state -ne "RETIRED") { throw "Not RETIRED" }
  $pub3 = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  if (@($pub3.Body | ConvertFrom-Json) | Where-Object { $_.id -eq $id }) {
    throw "Retired article still on published list"
  }

  Write-Host "Frontend wired for workflow + portal published feed"
  $studio = Get-Content "$root\frontend\src\pages\KnowledgeStudioPage.tsx" -Raw
  if ($studio -notmatch "data-knowledge-workflow") { throw "Studio workflow marker missing" }
  if ($studio -notmatch "transitionKnowledgeArticle") { throw "Studio transition API missing" }
  $portal = Get-Content "$root\frontend\src\pages\PortalPage.tsx" -Raw
  if ($portal -notmatch "fetchPublishedKnowledge") { throw "Portal published fetch missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "/api/knowledge/published") { throw "API published client missing" }

  Write-Host "KM-2 OK"
}
catch {
  Write-Host "KM-2 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
