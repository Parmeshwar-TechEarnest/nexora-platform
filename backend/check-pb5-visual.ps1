$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pb5-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $pageTable = $all | Where-Object { $_.label -eq "Portal page" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  $sectionTable = $all | Where-Object { $_.label -eq "Portal section" -and $_.applicationName -eq "Employee Center" } | Select-Object -First 1
  if (-not $pageTable -or -not $sectionTable) { throw "Portal tables missing" }

  $stamp = Get-Date -Format "HHmmss"
  $slug = "pb5-$stamp"
  $page = Invoke-Platform -Method POST -Path "/api/tables/$($pageTable.id)/records" -BodyFile (Write-JsonFile "page.json" (@{
    values = @{
      title = "PB5 Visual $stamp"
      slug = $slug
      nav_label = "PB5"
      published = "Yes"
      sort_order = "15"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($page.Code -ne 200 -and $page.Code -ne 201) { throw "Create page failed: $($page.Code) $($page.Body)" }
  $pageId = ($page.Body | ConvertFrom-Json).id

  $first = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "s1.json" (@{
    values = @{
      page = $pageId
      kind = "Announcement"
      title = "PB5 First"
      body = "First block"
      published = "Yes"
      sort_order = "10"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($first.Code -ne 200 -and $first.Code -ne 201) { throw "Create first section failed: $($first.Code) $($first.Body)" }
  $firstRow = $first.Body | ConvertFrom-Json

  $second = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "s2.json" (@{
    values = @{
      page = $pageId
      kind = "Announcement"
      title = "PB5 Second"
      body = "Second block"
      published = "Yes"
      sort_order = "20"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($second.Code -ne 200 -and $second.Code -ne 201) { throw "Create second section failed: $($second.Code) $($second.Body)" }
  $secondRow = $second.Body | ConvertFrom-Json

  $aside = Invoke-Platform -Method POST -Path "/api/tables/$($sectionTable.id)/records" -BodyFile (Write-JsonFile "s3.json" (@{
    values = @{
      page = $pageId
      kind = "Requests"
      title = "PB5 Requests"
      body = ""
      published = "Yes"
      sort_order = "30"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($aside.Code -ne 200 -and $aside.Code -ne 201) { throw "Create aside section failed: $($aside.Code) $($aside.Body)" }

  $before = Invoke-Platform -Method GET -Path "/api/portal/layout"
  if ($before.Code -ne 200) { throw "Layout before failed: $($before.Code)" }
  $beforePage = @((($before.Body | ConvertFrom-Json).pages) | ForEach-Object { $_ }) | Where-Object { $_.slug -eq $slug } | Select-Object -First 1
  if (-not $beforePage) { throw "PB5 page missing from layout before reorder" }
  $beforeTitles = @($beforePage.sections | ForEach-Object { $_.title })
  if ($beforeTitles[0] -ne "PB5 First" -or $beforeTitles[1] -ne "PB5 Second") {
    throw "Expected First then Second before reorder, got $($beforeTitles -join ', ')"
  }

  # Simulate designer drag-drop: swap section order via sort_order persist
  $swapFirst = Invoke-Platform -Method PUT -Path "/api/tables/$($sectionTable.id)/records/$($firstRow.id)" -BodyFile (Write-JsonFile "swap1.json" (@{
    values = @{
      page = $pageId
      kind = "Announcement"
      title = "PB5 First"
      body = "First block"
      published = "Yes"
      sort_order = "20"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($swapFirst.Code -ne 200) { throw "Reorder first failed: $($swapFirst.Code) $($swapFirst.Body)" }

  $swapSecond = Invoke-Platform -Method PUT -Path "/api/tables/$($sectionTable.id)/records/$($secondRow.id)" -BodyFile (Write-JsonFile "swap2.json" (@{
    values = @{
      page = $pageId
      kind = "Announcement"
      title = "PB5 Second"
      body = "Second block"
      published = "Yes"
      sort_order = "10"
      audience_role = ""
      audience_group = ""
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($swapSecond.Code -ne 200) { throw "Reorder second failed: $($swapSecond.Code) $($swapSecond.Body)" }

  $after = Invoke-Platform -Method GET -Path "/api/portal/layout"
  if ($after.Code -ne 200) { throw "Layout after failed: $($after.Code)" }
  $afterPage = @((($after.Body | ConvertFrom-Json).pages) | ForEach-Object { $_ }) | Where-Object { $_.slug -eq $slug } | Select-Object -First 1
  $afterTitles = @($afterPage.sections | ForEach-Object { $_.title })
  if ($afterTitles[0] -ne "PB5 Second" -or $afterTitles[1] -ne "PB5 First") {
    throw "Expected Second then First after reorder, got $($afterTitles -join ', ')"
  }
  if ($afterTitles -notcontains "PB5 Requests") { throw "Aside section missing after reorder" }
  Write-Host "REORDER_OK $($afterTitles -join ' -> ')"

  Write-Host "PB5_VISUAL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
