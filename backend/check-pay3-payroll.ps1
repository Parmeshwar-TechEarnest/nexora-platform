$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-pay3-" + [guid]::NewGuid().ToString("N"))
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
    [string]$BodyFile,
    [string]$OutFile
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
  if (-not [string]::IsNullOrWhiteSpace($OutFile)) {
    $curlArgs = @(
      "-k", "-s", "-c", $jar, "-b", $jar,
      "-D", (Join-Path $work "headers.txt"),
      "-o", $OutFile,
      "-w", "%{http_code}",
      "-X", $Method,
      "$base$Path"
    )
    $code = [int](& curl.exe @curlArgs)
    return @{ Code = $code; Body = ""; OutFile = $OutFile }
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

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $payr = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "PAYR" } | Select-Object -First 1
  if (-not $payr -or -not $payr.installed -or $payr.version -lt 2) { throw "PAYR v2 required" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $periodTable = $all | Where-Object { $_.label -eq "Pay period" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  $payslipTable = $all | Where-Object { $_.label -eq "Payslip" -and $_.applicationName -eq "Payroll engine" } | Select-Object -First 1
  if (-not $periodTable -or -not $payslipTable) { throw "Payroll tables missing" }

  $periods = Invoke-Platform -Method GET -Path "/api/tables/$($periodTable.id)/records"
  $period = @(($periods.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $period) { throw "No pay period" }

  $gen = Invoke-Platform -Method POST -Path "/api/payroll/periods/$($period.id)/generate" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($gen.Code -ne 200) { throw "Generate failed: $($gen.Code) $($gen.Body)" }

  $csvPath = Join-Path $work "payslips.csv"
  $export = Invoke-Platform -Method GET -Path "/api/payroll/periods/$($period.id)/export.csv" -OutFile $csvPath
  if ($export.Code -ne 200) { throw "Export failed: $($export.Code)" }
  if (-not (Test-Path $csvPath)) { throw "CSV file missing" }
  $lines = Get-Content $csvPath
  if ($lines.Count -lt 2) { throw "CSV should have header + at least one row" }
  $header = $lines[0]
  foreach ($col in @("number", "person_name", "gross_amount", "net_amount", "status")) {
    if ($header -notlike "*$col*") { throw "Missing column $col in $header" }
  }
  $headers = Get-Content (Join-Path $work "headers.txt") -Raw
  if ($headers -notmatch "text/csv") { throw "Expected text/csv content type" }
  if ($headers -notmatch "attachment") { throw "Expected attachment disposition" }
  Write-Host "CSV_OK rows=$($lines.Count - 1) header=$header"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code) $($emp.Body)" }
  $forbidPath = Join-Path $work "forbid.csv"
  $forbid = Invoke-Platform -Method GET -Path "/api/payroll/periods/$($period.id)/export.csv" -OutFile $forbidPath
  if ($forbid.Code -eq 200) { throw "Employee must not export CSV" }
  Write-Host "EMPLOYEE_EXPORT_DENIED=$($forbid.Code)"
  Write-Host "PAY3_PAYROLL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
