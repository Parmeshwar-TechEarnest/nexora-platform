$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hrc3-" + [guid]::NewGuid().ToString("N"))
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

function Login-Admin {
  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin-login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($login.Code -ne 200) { throw "Admin login failed: $($login.Code) $($login.Body)" }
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

  Login-Admin
  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $hris = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "HRIS" } | Select-Object -First 1
  if (-not $hris) { throw "HRIS missing" }
  if (-not $hris.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/HRIS/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $hris = $install.Body | ConvertFrom-Json
  }
  if ($hris.latestVersion -gt $hris.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/HRIS/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
  }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $connectorTable = $all | Where-Object { $_.label -eq "HRIS connector" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  if (-not $connectorTable) { throw "HRIS connector table missing" }
  $connectors = Invoke-Platform -Method GET -Path "/api/tables/$($connectorTable.id)/records"
  $stub = @(($connectors.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.values.name -eq "Stub HRIS" } | Select-Object -First 1
  if (-not $stub) { throw "Stub HRIS missing" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $adminPerson = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  $key = Invoke-Platform -Method POST -Path "/api/api-keys" -BodyFile (Write-JsonFile "key.json" "{`"name`":`"HRC3 proof`",`"userId`":`"$($adminPerson.id)`"}")
  if ($key.Code -ne 200) { throw "API key create failed: $($key.Code) $($key.Body)" }
  $token = ($key.Body | ConvertFrom-Json).token

  $stamp = Get-Date -Format "HHmmss"
  $extKeep = "HRC3-KEEP-$stamp"
  $orphanExt = "HRC3-ORPHAN-$stamp"
  $emailKeep = "hrc3.keep.$stamp@example.test"
  $emailClash = "hrc3.clash.$stamp@example.test"

  $clash = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "clash.json" (@{
    displayName = "Clash Person $stamp"
    email = $emailClash
    username = "hrc3.clash.$stamp"
    password = "person12345"
    active = $true
    roles = @("EMPLOYEE")
  } | ConvertTo-Json -Compress))
  if ($clash.Code -ne 200 -and $clash.Code -ne 201) { throw "Create clash person failed: $($clash.Code) $($clash.Body)" }

  $createdKeep = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "keep-create.json" (@{
    externalId = $extKeep
    values = @{
      email = $emailKeep
      full_name = "Keep Person $stamp"
      username = "hrc3.keep.$stamp"
      job = "Analyst"
      department = "Ops"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($createdKeep.Code -ne 200) { throw "Create keep person failed: $($createdKeep.Code) $($createdKeep.Body)" }

  $null = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "keep-conflict.json" (@{
    externalId = $extKeep
    values = @{
      email = $emailClash
      full_name = "Keep Person $stamp"
      username = "hrc3.keep.$stamp"
      job = "Analyst"
      department = "Ops"
    }
  } | ConvertTo-Json -Depth 5 -Compress))

  Login-Admin
  $open = Invoke-Platform -Method GET -Path "/api/hris/conflicts"
  if ($open.Code -ne 200) { throw "List conflicts failed: $($open.Code) $($open.Body)" }
  $keepConflict = @(($open.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.externalId -eq $extKeep -and $_.field -eq "Person.email" } | Select-Object -First 1
  if (-not $keepConflict) { throw "Expected Open Person.email conflict for keep path" }

  $keep = Invoke-Platform -Method POST -Path "/api/hris/conflicts/$($keepConflict.id)/resolve" -BodyFile (Write-JsonFile "keep.json" '{"decision":"KEEP_LOCAL"}')
  if ($keep.Code -ne 200) { throw "Keep local failed: $($keep.Code) $($keep.Body)" }
  Write-Host "KEEP_LOCAL_OK"

  $orphan = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/inbound" -ApiKey $token -BodyFile (Write-JsonFile "orphan.json" (@{
    externalId = $orphanExt
    values = @{
      email = $emailClash
      full_name = "Orphan $stamp"
      username = "hrc3.orphan.$stamp"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($orphan.Code -ne 409) { throw "Expected 409 for orphan email clash, got $($orphan.Code) $($orphan.Body)" }

  Login-Admin
  $open2 = Invoke-Platform -Method GET -Path "/api/hris/conflicts"
  $orphanConflict = @(($open2.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.externalId -eq $orphanExt -and $_.field -eq "Person.email" } | Select-Object -First 1
  if (-not $orphanConflict) { throw "Expected Open Person.email conflict for take path" }

  $take = Invoke-Platform -Method POST -Path "/api/hris/conflicts/$($orphanConflict.id)/resolve" -BodyFile (Write-JsonFile "take.json" '{"decision":"TAKE_INBOUND"}')
  if ($take.Code -ne 200) { throw "Take inbound failed: $($take.Code) $($take.Body)" }
  $takeBody = $take.Body | ConvertFrom-Json
  if ($takeBody.detail -notlike "*Linked*") { throw "Expected link detail, got $($takeBody.detail)" }
  Write-Host "TAKE_INBOUND_OK detail=$($takeBody.detail)"

  $openFinal = Invoke-Platform -Method GET -Path "/api/hris/conflicts"
  $still = @(($openFinal.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $keepConflict.id -or $_.id -eq $orphanConflict.id }
  if ($still.Count -gt 0) { throw "Resolved conflicts still open" }
  Write-Host "HRC3_CONFLICTS_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
