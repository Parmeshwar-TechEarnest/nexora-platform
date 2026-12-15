$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pay1-" + [guid]::NewGuid().ToString("N"))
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
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"PAYR","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable PAYR failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $payr = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "PAYR" } | Select-Object -First 1
  if (-not $payr) { throw "PAYR missing from applications" }
  if (-not $payr.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/PAYR/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $payr = $install.Body | ConvertFrom-Json
  }
  if ($payr.latestVersion -gt $payr.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/PAYR/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $payr = $upgrade.Body | ConvertFrom-Json
  }
  if ($payr.version -lt 1) { throw "Expected PAYR >= 1, got $($payr.version)" }
  Write-Host "PAYR_VERSION=$($payr.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $periodTable = $all | Where-Object { $_.label -eq "Pay period" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  $earningTable = $all | Where-Object { $_.label -eq "Earning code" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  $deductionTable = $all | Where-Object { $_.label -eq "Deduction code" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  if (-not $periodTable -or -not $earningTable -or -not $deductionTable) { throw "Payroll tables missing" }

  $periods = Invoke-Platform -Method GET -Path "/api/tables/$($periodTable.id)/records"
  if ($periods.Code -ne 200) { throw "List periods failed" }
  $periodRows = @(($periods.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if ($periodRows.Count -lt 1) { throw "Expected seeded pay period" }
  $open = $periodRows | Where-Object { $_.values.status -eq "Open" } | Select-Object -First 1
  if (-not $open) { throw "Expected an Open pay period" }
  Write-Host "PERIOD_OK name=$($open.values.name)"

  $earnings = Invoke-Platform -Method GET -Path "/api/tables/$($earningTable.id)/records"
  $earningRows = @(($earnings.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $reg = $earningRows | Where-Object { $_.values.code -eq "REG" } | Select-Object -First 1
  if (-not $reg) { throw "REG earning missing" }

  $deductions = Invoke-Platform -Method GET -Path "/api/tables/$($deductionTable.id)/records"
  $deductionRows = @(($deductions.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $tax = $deductionRows | Where-Object { $_.values.code -eq "TAX" } | Select-Object -First 1
  if (-not $tax) { throw "TAX deduction missing" }

  $stamp = Get-Date -Format "HHmmss"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($periodTable.id)/records" -BodyFile (Write-JsonFile "period.json" (@{
    values = @{
      name = "Proof period $stamp"
      start_date = "2026-12-01"
      end_date = "2026-12-15"
      pay_date = "2026-12-16"
      status = "Open"
      notes = "PAY-1 proof"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create period failed: $($created.Code) $($created.Body)" }
  Write-Host "CREATE_PERIOD_OK id=$(($created.Body | ConvertFrom-Json).id)"
  Write-Host "PAY1_PAYROLL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
