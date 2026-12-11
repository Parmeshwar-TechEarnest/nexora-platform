$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hr5-" + [guid]::NewGuid().ToString("N"))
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
  if ($hrsd.version -lt 8) { throw "Expected HRSD version >= 8, got $($hrsd.version) (latest $($hrsd.latestVersion))" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code)" }
  $caseTable = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $caseTable) { throw "HR case table missing" }

  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)"
  if ($detail.Code -ne 200) { throw "Table detail failed: $($detail.Code)" }
  $fields = @(($detail.Body | ConvertFrom-Json).fields)
  $names = @($fields | ForEach-Object { $_.name })
  foreach ($needed in @("intake_notes", "resolution", "resolution_notes", "lifecycle_event", "catalog_request", "confidential")) {
    if ($names -notcontains $needed) { throw "Missing field $needed" }
  }
  Write-Host "FIELDS=intake_notes,resolution,lifecycle_event,catalog_request"

  $form = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/form"
  if ($form.Code -ne 200) { throw "Form failed: $($form.Code)" }
  $sections = @(($form.Body | ConvertFrom-Json).sections)
  $sectionNames = @($sections | ForEach-Object { $_.name })
  Write-Host ("SECTIONS=" + ($sectionNames -join ","))
  foreach ($needed in @("Intake", "People", "Links", "Resolution", "Notes")) {
    if ($sectionNames -notcontains $needed) { throw "Missing form section $needed" }
  }

  $list = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/list"
  if ($list.Code -ne 200) { throw "List failed: $($list.Code)" }
  $columns = @(($list.Body | ConvertFrom-Json).columns)
  if ($columns -notcontains "confidential") { throw "List missing confidential column" }
  Write-Host ("LIST_COLS=" + ($columns -join ","))

  Write-Host "HR-5 playbook live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
