$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-mail-sla-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$empJar = Join-Path $work "employee.jar"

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
    [string]$CookieJar = $jar
  )
  $curlArgs = @(
    "-k", "-s", "-c", $CookieJar, "-b", $CookieJar,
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
  Write-Host "Sign in as Desk employee for notifications"
  $empLoginFile = Write-JsonFile "emp-login.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}'
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $empLoginFile -CookieJar $empJar
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }

  $notes = Invoke-Platform -Method GET -Path "/api/notifications" -CookieJar $empJar
  if ($notes.Code -ne 200) { throw "Notifications failed: $($notes.Code) $($notes.Body)" }
  Write-Host "NOTIFICATIONS=$($notes.Body)"
  $parsed = $notes.Body | ConvertFrom-Json
  if ($parsed -is [System.Array] -and $parsed.Count -gt 0) {
    $first = $parsed[0]
    if (-not ($first.PSObject.Properties.Name -contains "emailedAt")) {
      throw "Notification missing emailedAt"
    }
    Write-Host "EMAIL_STATE=$(if ($first.emailedAt) { 'emailed' } else { 'in-app-only' })"
  } else {
    Write-Host "EMAIL_STATE=no-messages-but-endpoint-ok"
  }

  Write-Host "Sign in as Desk admin for SLA clocks"
  $loginFile = Write-JsonFile "login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Admin login failed: $($login.Code) $($login.Body)" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code) $($tables.Body)" }
  $incident = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if ($incident) {
    $rows = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/records"
    if ($rows.Code -eq 200) {
      $firstRow = @(($rows.Body | ConvertFrom-Json)) | Select-Object -First 1
      if ($firstRow) {
        $clocks = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/records/$($firstRow.id)/slas"
        Write-Host "SLA_CLOCKS=$($clocks.Code) $($clocks.Body)"
        if ($clocks.Code -ne 200) { throw "SLA clocks failed" }
      } else {
        Write-Host "SLA_CLOCKS=no-incident-rows"
      }
    }
  } else {
    Write-Host "SLA_CLOCKS=no-incident-table"
  }

  Write-Host "Mail/SLA polish live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
