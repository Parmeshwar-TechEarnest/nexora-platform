$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pay2-" + [guid]::NewGuid().ToString("N"))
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
  foreach ($code in @("HRSD", "PAYR")) {
    $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "mod-$code.json" "{`"code`":`"$code`",`"enabled`":true}")
    if ($mod.Code -ne 200) { throw "Enable $code failed: $($mod.Code) $($mod.Body)" }
  }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  foreach ($code in @("HRSD", "PAYR")) {
    $apps = Invoke-Platform -Method GET -Path "/api/applications"
    $app = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq $code } | Select-Object -First 1
    if (-not $app) { throw "$code missing" }
    if (-not $app.installed) {
      $install = Invoke-Platform -Method POST -Path "/api/applications/$code/install"
      if ($install.Code -ne 200) { throw "Install $code failed: $($install.Code) $($install.Body)" }
      $app = $install.Body | ConvertFrom-Json
    }
    if ($app.latestVersion -gt $app.version) {
      $upgrade = Invoke-Platform -Method POST -Path "/api/applications/$code/upgrade"
      if ($upgrade.Code -ne 200) { throw "Upgrade $code failed: $($upgrade.Code) $($upgrade.Body)" }
      $app = $upgrade.Body | ConvertFrom-Json
    }
    Write-Host "$code version=$($app.version)"
    if ($code -eq "PAYR" -and $app.version -lt 2) { throw "Expected PAYR >= 2, got $($app.version)" }
  }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $periodTable = $all | Where-Object { $_.label -eq "Pay period" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  $payslipTable = $all | Where-Object { $_.label -eq "Payslip" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  $profileTable = $all | Where-Object { $_.label -eq "Employee profile" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $periodTable -or -not $payslipTable -or -not $profileTable) { throw "Payroll/HR tables missing" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $person) {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "emp.json" '{"displayName":"Desk Employee","email":"employee@desk.live","username":"desk.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}')
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create desk.employee failed: $($created.Code) $($created.Body)" }
    $person = $created.Body | ConvertFrom-Json
  }

  $profiles = Invoke-Platform -Method GET -Path "/api/tables/$($profileTable.id)/records"
  $profile = @(($profiles.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.values.opened_for -eq $person.id } | Select-Object -First 1
  if (-not $profile) {
    $made = Invoke-Platform -Method POST -Path "/api/tables/$($profileTable.id)/records" -BodyFile (Write-JsonFile "profile.json" (@{
      values = @{
        opened_for = $person.id
        short_description = "Desk Employee"
        state = "Open"
        department = "Operations"
        job = "Analyst"
        start_date = "2026-01-01"
      }
    } | ConvertTo-Json -Depth 5 -Compress))
    if ($made.Code -ne 200 -and $made.Code -ne 201) { throw "Create profile failed: $($made.Code) $($made.Body)" }
    Write-Host "PROFILE_CREATED"
  }

  $periods = Invoke-Platform -Method GET -Path "/api/tables/$($periodTable.id)/records"
  $period = @(($periods.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.values.status -eq "Open" } | Select-Object -First 1
  if (-not $period) { throw "No Open pay period" }

  $gen = Invoke-Platform -Method POST -Path "/api/payroll/periods/$($period.id)/generate" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($gen.Code -ne 200) { throw "Generate failed: $($gen.Code) $($gen.Body)" }
  $result = $gen.Body | ConvertFrom-Json
  if ($result.created -lt 1 -and $result.skipped -lt 1) { throw "Expected created or skipped payslips" }
  Write-Host "GENERATE_OK created=$($result.created) skipped=$($result.skipped)"

  $again = Invoke-Platform -Method POST -Path "/api/payroll/periods/$($period.id)/generate" -BodyFile (Write-JsonFile "empty2.json" "{}")
  if ($again.Code -ne 200) { throw "Idempotent generate failed: $($again.Code) $($again.Body)" }
  $againBody = $again.Body | ConvertFrom-Json
  if ($againBody.created -ne 0) { throw "Second generate should create 0, got $($againBody.created)" }
  Write-Host "IDEMPOTENT_OK skipped=$($againBody.skipped)"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as employee"
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp-login.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code) $($emp.Body)" }

  $mine = Invoke-Platform -Method GET -Path "/api/tables/$($payslipTable.id)/records"
  if ($mine.Code -ne 200) { throw "Employee payslips failed: $($mine.Code)" }
  $rows = @(($mine.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $own = $rows | Where-Object { $_.values.opened_for -eq $person.id } | Select-Object -First 1
  if (-not $own) { throw "Employee cannot see own payslip" }
  if ($own.values.status -ne "Issued") { throw "Expected Issued status" }
  if (-not $own.values.net_amount) { throw "Missing net amount" }
  Write-Host "EMPLOYEE_SEES_PAYSLIP_OK net=$($own.values.net_amount)"

  $forbid = Invoke-Platform -Method POST -Path "/api/payroll/periods/$($period.id)/generate" -BodyFile (Write-JsonFile "empty3.json" "{}")
  if ($forbid.Code -eq 200) { throw "Employee must not generate payslips" }
  Write-Host "EMPLOYEE_GENERATE_DENIED=$($forbid.Code)"
  Write-Host "PAY2_PAYROLL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
