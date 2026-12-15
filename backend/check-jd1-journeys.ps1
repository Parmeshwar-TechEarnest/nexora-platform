$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-jd1-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as operator"
  $op = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile (Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}')
  if ($op.Code -ne 200) { throw "Operator login failed: $($op.Code) $($op.Body)" }
  $listed = Invoke-Platform -Method GET -Path "/api/operator/instances"
  $desk = ($listed.Body | ConvertFrom-Json) | Where-Object { $_.slug -eq "desk_live" } | Select-Object -First 1
  if (-not $desk) { throw "desk_live missing" }
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRSD","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRSD failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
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
  }
  if ($hrsd.version -lt 12) { throw "Expected HRSD >= 12 for journey packs, got $($hrsd.version)" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $journeys = Invoke-Platform -Method GET -Path "/api/journeys"
  if ($journeys.Code -ne 200) { throw "List journeys failed: $($journeys.Code) $($journeys.Body)" }
  $list = @($journeys.Body | ConvertFrom-Json | ForEach-Object { $_ })
  if ($list.Count -lt 4) { throw "Expected at least 4 lifecycle journeys, got $($list.Count) body=$($journeys.Body.Substring(0, [Math]::Min(200, $journeys.Body.Length)))" }
  $names = @($list | ForEach-Object { $_.name })
  foreach ($need in @("Hire", "Transfer", "Leave", "Offboarding")) {
    if ($names -notcontains $need) { throw "Missing journey $need (have: $($names -join ', '))" }
  }
  $hire = $list | Where-Object { $_.name -eq "Hire" } | Select-Object -First 1
  $hireSteps = @($hire.steps | ForEach-Object { $_ })
  if ($hireSteps.Count -lt 5) { throw "Hire journey expected checklist steps, got $($hireSteps.Count)" }
  $leave = $list | Where-Object { $_.name -eq "Leave" } | Select-Object -First 1
  $leaveActions = @($leave.steps | ForEach-Object { $_.action })
  if ($leaveActions -notcontains "APPROVAL") { throw "Leave journey should start with APPROVAL" }
  $leaveSteps = @($leave.steps | ForEach-Object { $_ })
  Write-Host "HIRE_STEPS=$($hireSteps.Count) LEAVE_STEPS=$($leaveSteps.Count)"
  Write-Host "JD1_JOURNEYS_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
