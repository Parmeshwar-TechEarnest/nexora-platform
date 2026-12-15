$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-km4-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$marker = "KM4VPN$stamp"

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

  Write-Host "Find Incident table"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }
  if (-not $incident.extendsTask) { throw "Incident should extend task" }

  Write-Host "Publish searchable IT article"
  $tree = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($tree.Code -ne 200) { throw "Knowledge tree failed: $($tree.Code)" }
  $it = @(($tree.Body | ConvertFrom-Json).bases) | Where-Object { $_.name -eq "IT Knowledge" } | Select-Object -First 1
  if (-not $it) { throw "IT Knowledge missing" }
  $category = @($it.categories) | Select-Object -First 1
  if (-not $category) { throw "IT category missing" }

  $createdArticle = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "article.json" @{
    knowledgeBaseId = $it.id
    categoryId = $category.id
    title = "Reset company VPN $marker"
    body = "Steps to reset the VPN client for KM-4 $marker"
  })
  if ($createdArticle.Code -ne 200) { throw "Create article failed: $($createdArticle.Code) $($createdArticle.Body)" }
  $article = $createdArticle.Body | ConvertFrom-Json
  $toReview = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/state" -BodyFile (Write-JsonFile "review.json" @{ state = "REVIEW" })
  if ($toReview.Code -ne 200) { throw "Review failed: $($toReview.Code) $($toReview.Body)" }
  $toPub = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/state" -BodyFile (Write-JsonFile "pub.json" @{ state = "PUBLISHED" })
  if ($toPub.Code -ne 200) { throw "Publish failed: $($toPub.Code) $($toPub.Body)" }

  Write-Host "Search finds published article"
  $search = Invoke-Platform -Method GET -Path "/api/knowledge/search?q=$marker"
  if ($search.Code -ne 200) { throw "Search failed: $($search.Code) $($search.Body)" }
  $hits = @($search.Body | ConvertFrom-Json)
  $hit = $hits | Where-Object { $_.id -eq $article.id } | Select-Object -First 1
  if (-not $hit) { throw "Search missed published article" }
  if (-not $hit.snippet) { throw "Search hit missing snippet" }

  Write-Host "Draft articles stay out of search"
  $draft = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "draft.json" @{
    knowledgeBaseId = $it.id
    categoryId = $category.id
    title = "Hidden draft $marker"
    body = "Should not search $marker"
  })
  if ($draft.Code -ne 200) { throw "Draft create failed" }
  $draftId = ($draft.Body | ConvertFrom-Json).id
  $search2 = Invoke-Platform -Method GET -Path "/api/knowledge/search?q=$marker"
  $hits2 = @($search2.Body | ConvertFrom-Json)
  if ($hits2 | Where-Object { $_.id -eq $draftId }) { throw "Draft leaked into search" }

  Write-Host "Create incident"
  $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $caller = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile (Write-JsonFile "inc.json" @{
    values = @{
      opened_for = $caller.id
      short_description = "VPN down $stamp"
      description = "Need knowledge attach"
    }
  })
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create incident failed: $($created.Code) $($created.Body)" }
  $recordId = ($created.Body | ConvertFrom-Json).id

  Write-Host "Attach article to incident"
  $attach = Invoke-Platform -Method POST -Path "/api/knowledge/links" -BodyFile (Write-JsonFile "link.json" @{
    tableId = $incident.id
    recordId = $recordId
    articleId = $article.id
  })
  if ($attach.Code -ne 200 -and $attach.Code -ne 201) { throw "Attach failed: $($attach.Code) $($attach.Body)" }
  $link = $attach.Body | ConvertFrom-Json
  if ($link.articleId -ne $article.id) { throw "Link article mismatch" }
  if ($link.number -ne $article.number -and -not $link.number) { throw "Link number missing" }

  Write-Host "List related articles"
  $listed = Invoke-Platform -Method GET -Path "/api/knowledge/links?tableId=$($incident.id)&recordId=$recordId"
  if ($listed.Code -ne 200) { throw "List links failed: $($listed.Code)" }
  $rows = @($listed.Body | ConvertFrom-Json)
  if (-not ($rows | Where-Object { $_.id -eq $link.id })) { throw "Attached link missing from list" }

  Write-Host "Duplicate attach rejected"
  $dup = Invoke-Platform -Method POST -Path "/api/knowledge/links" -BodyFile (Write-JsonFile "dup.json" @{
    tableId = $incident.id
    recordId = $recordId
    articleId = $article.id
  })
  if ($dup.Code -eq 200) { throw "Duplicate attach should fail" }

  Write-Host "Detach article"
  $detach = Invoke-Platform -Method DELETE -Path "/api/knowledge/links/$($link.id)"
  if ($detach.Code -ne 200 -and $detach.Code -ne 204) { throw "Detach failed: $($detach.Code)" }
  $listed2 = Invoke-Platform -Method GET -Path "/api/knowledge/links?tableId=$($incident.id)&recordId=$recordId"
  $rows2 = @($listed2.Body | ConvertFrom-Json)
  if ($rows2 | Where-Object { $_.id -eq $link.id }) { throw "Link still present after detach" }

  Write-Host "Frontend Knowledge tab wired"
  $page = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($page -notmatch "data-form-knowledge-panel") { throw "TablePage knowledge panel missing" }
  if ($page -notmatch "attachTaskKnowledge") { throw "TablePage attach missing" }
  if ($page -notmatch "searchKnowledge") { throw "TablePage search missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "/api/knowledge/search") { throw "API search client missing" }
  if ($api -notmatch "/api/knowledge/links") { throw "API links client missing" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V52__knowledge_task_article.sql" -Raw
  if ($migration -notmatch "knowledge_task_article") { throw "Migration missing knowledge_task_article" }

  Write-Host "KM-4 OK"
}
catch {
  Write-Host "KM-4 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
