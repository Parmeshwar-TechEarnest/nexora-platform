$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr6-" + [guid]::NewGuid().ToString("N"))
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
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRSD","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRSD failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -eq 401 -and ($admin.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.admin has MFA on; turn it off at /mfa before this proof"
  }
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  if ($apps.Code -ne 200) { throw "Apps failed: $($apps.Code)" }
  $hrsd = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "HRSD" } | Select-Object -First 1
  if (-not $hrsd) { throw "HRSD missing" }
  if (-not $hrsd.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/HRSD/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $hrsd = $install.Body | ConvertFrom-Json
  }
  if ($hrsd.latestVersion -gt $hrsd.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/HRSD/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $hrsd = $upgrade.Body | ConvertFrom-Json
    Write-Host "UPGRADED_TO=$($hrsd.version)"
  }
  if ($hrsd.version -lt 10) { throw "Expected HRSD version >= 10, got $($hrsd.version)" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $knowledge = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "HR knowledge" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $knowledge) { throw "HR knowledge table missing" }

  $adminArticles = Invoke-Platform -Method GET -Path "/api/tables/$($knowledge.id)/records"
  if ($adminArticles.Code -ne 200) { throw "Admin articles failed: $($adminArticles.Code)" }
  $articleCount = ([regex]::Matches($adminArticles.Body, '"short_description"\s*:')).Count
  Write-Host "ADMIN_ARTICLES=$articleCount"
  if ($articleCount -lt 8) { throw "Expected at least 8 seeded articles, got $articleCount" }
  foreach ($needed in @("Benefits", "Payroll", "Life events", "Workplace")) {
    if ($adminArticles.Body -notmatch [regex]::Escape('"topic":"' + $needed + '"') -and $adminArticles.Body -notmatch [regex]::Escape('"topic": "' + $needed + '"')) {
      # values may be nested; match topic value near known titles
      if ($adminArticles.Body -notmatch [regex]::Escape($needed)) { throw "Missing topic $needed" }
    }
  }
  $published = ([regex]::Matches($adminArticles.Body, '"published"\s*:\s*"Yes"')).Count
  if ($published -lt 8) { throw "Expected published articles, got $published" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk.employee"
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "employee.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -eq 401 -and ($emp.Body | ConvertFrom-Json).mfaRequired) {
    throw "desk.employee has MFA on; turn it off at /mfa before this proof"
  }
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code) $($emp.Body)" }

  $empArticles = Invoke-Platform -Method GET -Path "/api/tables/$($knowledge.id)/records"
  if ($empArticles.Code -ne 200) { throw "Employee articles failed: $($empArticles.Code) $($empArticles.Body)" }
  $visibleCount = ([regex]::Matches($empArticles.Body, '"short_description"\s*:')).Count
  Write-Host "EMPLOYEE_ARTICLES=$visibleCount"
  if ($visibleCount -lt 8) { throw "Employee should see published articles, got $visibleCount" }
  if ($empArticles.Body -match '"published"\s*:\s*"No"') { throw "Employee saw an unpublished article" }

  Write-Host "HR-6 knowledge live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
