$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hrc1-" + [guid]::NewGuid().ToString("N"))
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
    [string]$ApiKey
  )
  $curlArgs = @(
    "-k", "-s", "-c", $jar, "-b", $jar,
    "-H", "Content-Type: application/json",
    "-w", "`n%{http_code}",
    "-X", $Method,
    "$base$Path"
  )
  if (-not [string]::IsNullOrWhiteSpace($ApiKey)) {
    $curlArgs += @("-H", "X-Platform-Api-Key: $ApiKey")
  }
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
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRIS","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRIS failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $hris = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "HRIS" } | Select-Object -First 1
  if (-not $hris) { throw "HRIS missing from applications" }
  if (-not $hris.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/HRIS/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $hris = $install.Body | ConvertFrom-Json
  }
  if ($hris.latestVersion -gt $hris.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/HRIS/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $hris = $upgrade.Body | ConvertFrom-Json
  }
  if ($hris.version -lt 1) { throw "Expected HRIS >= 1, got $($hris.version)" }
  Write-Host "HRIS_VERSION=$($hris.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $allTables = $tables.Body | ConvertFrom-Json
  $connectorTable = $allTables | Where-Object { $_.label -eq "HRIS connector" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  $conflictTable = $allTables | Where-Object { $_.label -eq "HRIS sync conflict" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  $profileTable = $allTables | Where-Object { $_.label -eq "Employee profile" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $connectorTable -or -not $conflictTable) { throw "HRIS tables missing" }

  $connectors = Invoke-Platform -Method GET -Path "/api/tables/$($connectorTable.id)/records"
  $stub = ($connectors.Body | ConvertFrom-Json) | Where-Object { $_.values.name -eq "Stub HRIS" } | Select-Object -First 1
  if (-not $stub) { throw "Stub HRIS connector missing" }
  Write-Host "CONNECTOR=$($stub.id)"

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $adminPerson = ($people.Body | ConvertFrom-Json) | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  $key = Invoke-Platform -Method POST -Path "/api/api-keys" -BodyFile (Write-JsonFile "key.json" "{`"name`":`"HRIS proof`",`"userId`":`"$($adminPerson.id)`"}")
  if ($key.Code -ne 200) { throw "API key create failed: $($key.Code) $($key.Body)" }
  $token = ($key.Body | ConvertFrom-Json).token
  if (-not $token) { throw "API key token missing" }

  $stamp = Get-Date -Format "HHmmss"
  $ext = "STUB-$stamp"
  $email = "hris.$stamp@example.test"
  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $created = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "inbound.json" (@{
    externalId = $ext
    values = @{
      email = $email
      full_name = "Hris Person $stamp"
      job = "Analyst"
      department = "Operations"
      location = "Pune"
      start_date = "2026-01-15"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($created.Code -ne 200 -and $created.Code -ne 201) {
    throw "Inbound create failed: $($created.Code) $($created.Body)"
  }
  $row = $created.Body | ConvertFrom-Json
  if ($row.action -ne "created") { throw "Expected created, got $($row.action)" }
  Write-Host "CREATED person=$($row.personId) user=$($row.username)"

  $updated = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "inbound2.json" (@{
    externalId = $ext
    values = @{
      email = $email
      full_name = "Hris Person Updated $stamp"
      job = "Lead Analyst"
      department = "Operations"
      location = "Pune"
      start_date = "2026-01-15"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($updated.Code -ne 200) { throw "Inbound update failed: $($updated.Code) $($updated.Body)" }
  $row2 = $updated.Body | ConvertFrom-Json
  if ($row2.action -ne "updated") { throw "Expected updated, got $($row2.action)" }
  Write-Host "UPDATED ok"

  if ($profileTable) {
    $adminLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin2.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
    if ($adminLogin.Code -ne 200) { throw "Re-login failed" }
    $profiles = Invoke-Platform -Method GET -Path "/api/tables/$($profileTable.id)/records"
    if ($profiles.Body -notmatch "Lead Analyst") { throw "Profile job not updated from inbound" }
    Write-Host "PROFILE_OK"
  }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $conflict = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "inbound3.json" (@{
    externalId = "OTHER-$stamp"
    values = @{
      email = $email
      full_name = "Collision Person"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($conflict.Code -ne 409) { throw "Expected 409 conflict, got $($conflict.Code) $($conflict.Body)" }

  $adminLogin2 = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin3.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($adminLogin2.Code -ne 200) { throw "Re-login 2 failed" }
  $conflicts = Invoke-Platform -Method GET -Path "/api/tables/$($conflictTable.id)/records"
  if ($conflicts.Body -notmatch [regex]::Escape("OTHER-$stamp")) { throw "Conflict row missing" }
  Write-Host "CONFLICT_OK"

  Write-Host "HRC-1 inbound live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
