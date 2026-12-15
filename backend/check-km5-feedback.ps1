$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-km5-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$marker = "KM5FB$stamp"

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

  Write-Host "Publish article for feedback"
  $tree = Invoke-Platform -Method GET -Path "/api/knowledge"
  if ($tree.Code -ne 200) { throw "Tree failed: $($tree.Code)" }
  $it = @(($tree.Body | ConvertFrom-Json).bases) | Where-Object { $_.name -eq "IT Knowledge" } | Select-Object -First 1
  if (-not $it) { throw "IT Knowledge missing" }
  $category = @($it.categories) | Select-Object -First 1
  if (-not $category) { throw "Category missing" }

  $created = Invoke-Platform -Method PUT -Path "/api/knowledge/articles" -BodyFile (Write-JsonFile "article.json" @{
    knowledgeBaseId = $it.id
    categoryId = $category.id
    title = "Feedback proof $marker"
    body = "How to rate this article $marker"
  })
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $article = $created.Body | ConvertFrom-Json
  $null = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/state" -BodyFile (Write-JsonFile "r.json" @{ state = "REVIEW" })
  $pub = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/state" -BodyFile (Write-JsonFile "p.json" @{ state = "PUBLISHED" })
  if ($pub.Code -ne 200) { throw "Publish failed: $($pub.Code) $($pub.Body)" }

  Write-Host "Record views"
  $v1 = Invoke-Platform -Method POST -Path "/api/knowledge/articles/$($article.id)/view"
  if ($v1.Code -ne 200) { throw "View1 failed: $($v1.Code) $($v1.Body)" }
  if (($v1.Body | ConvertFrom-Json).viewCount -lt 1) { throw "viewCount not incremented" }
  $v2 = Invoke-Platform -Method POST -Path "/api/knowledge/articles/$($article.id)/view"
  if ($v2.Code -ne 200) { throw "View2 failed" }
  $afterViews = $v2.Body | ConvertFrom-Json
  if ($afterViews.viewCount -lt 2) { throw "Expected at least 2 views, got $($afterViews.viewCount)" }

  Write-Host "Mark helpful"
  $help = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/feedback" -BodyFile (Write-JsonFile "help.json" @{
    helpful = $true
  })
  if ($help.Code -ne 200) { throw "Helpful failed: $($help.Code) $($help.Body)" }
  $helped = $help.Body | ConvertFrom-Json
  if ($helped.helpfulCount -lt 1) { throw "helpfulCount missing" }
  if ($helped.myFeedback -ne $true) { throw "myFeedback should be true" }

  Write-Host "Switch to not helpful"
  $bad = Invoke-Platform -Method PUT -Path "/api/knowledge/articles/$($article.id)/feedback" -BodyFile (Write-JsonFile "bad.json" @{
    helpful = $false
  })
  if ($bad.Code -ne 200) { throw "Not helpful failed: $($bad.Code) $($bad.Body)" }
  $switched = $bad.Body | ConvertFrom-Json
  if ($switched.myFeedback -ne $false) { throw "myFeedback should be false" }
  if ($switched.notHelpfulCount -lt 1) { throw "notHelpfulCount missing after switch" }
  if ($switched.helpfulCount -gt $helped.helpfulCount) { throw "helpfulCount should not increase on switch" }

  Write-Host "Top articles report includes this article"
  $top = Invoke-Platform -Method GET -Path "/api/knowledge/top?sort=views&limit=20"
  if ($top.Code -ne 200) { throw "Top failed: $($top.Code) $($top.Body)" }
  $rows = @(($top.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $hit = $rows | Where-Object { $_.id -eq $article.id } | Select-Object -First 1
  if (-not $hit) { throw "Top report missing article" }
  if ([int]$hit.viewCount -lt 2) { throw "Top report viewCount stale: $($hit.viewCount)" }

  $topHelpful = Invoke-Platform -Method GET -Path "/api/knowledge/top?sort=helpful&limit=20"
  if ($topHelpful.Code -ne 200) { throw "Top helpful failed" }

  Write-Host "Published list carries stats"
  $published = Invoke-Platform -Method GET -Path "/api/knowledge/published"
  if ($published.Code -ne 200) { throw "Published failed" }
  $pubHit = @(($published.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $article.id } | Select-Object -First 1
  if (-not $pubHit) { throw "Published missing article" }
  if ($null -eq $pubHit.viewCount) { throw "Published missing viewCount" }

  Write-Host "Frontend wired"
  $portal = Get-Content "$root\frontend\src\pages\PortalPage.tsx" -Raw
  if ($portal -notmatch "data-knowledge-feedback") { throw "Portal feedback UI missing" }
  if ($portal -notmatch "recordKnowledgeView") { throw "Portal view recording missing" }
  $studio = Get-Content "$root\frontend\src\pages\KnowledgeStudioPage.tsx" -Raw
  if ($studio -notmatch "data-knowledge-top-report") { throw "Studio top report missing" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch "/api/knowledge/top") { throw "API top client missing" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V53__knowledge_feedback.sql" -Raw
  if ($migration -notmatch "knowledge_article_feedback") { throw "Migration missing feedback table" }

  Write-Host "KM-5 OK"
}
catch {
  Write-Host "KM-5 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
