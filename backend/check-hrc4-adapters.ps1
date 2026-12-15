$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hrc4-" + [guid]::NewGuid().ToString("N"))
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
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRIS","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRIS failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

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
    $hris = $upgrade.Body | ConvertFrom-Json
  }
  if ($hris.version -lt 3) { throw "Expected HRIS >= 3, got $($hris.version)" }
  Write-Host "HRIS_VERSION=$($hris.version)"

  $adapters = Invoke-Platform -Method GET -Path "/api/hris/adapters"
  if ($adapters.Code -ne 200) { throw "List adapters failed: $($adapters.Code) $($adapters.Body)" }
  $list = @(($adapters.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $codes = @($list | ForEach-Object { $_.code })
  foreach ($need in @("Stub", "Workday", "SAP", "SuccessFactors")) {
    if ($codes -notcontains $need) { throw "Missing adapter $need (have: $($codes -join ', '))" }
  }
  $workday = $list | Where-Object { $_.code -eq "Workday" } | Select-Object -First 1
  if (-not $workday.samplePayload.workers) { throw "Workday sample payload missing workers" }
  if (@($workday.authFields) -notcontains "client_id") { throw "Workday authFields missing client_id" }
  Write-Host "ADAPTERS_OK"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $connectorTable = $all | Where-Object { $_.label -eq "HRIS connector" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  if (-not $connectorTable) { throw "HRIS connector table missing" }

  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($connectorTable.id)"
  $fieldNames = @((($detail.Body | ConvertFrom-Json).fields) | ForEach-Object { $_.name })
  foreach ($need in @("client_id", "client_secret", "tenant")) {
    if ($fieldNames -notcontains $need) { throw "Missing connector field $need" }
  }

  $mapTable = $all | Where-Object { $_.label -eq "HRIS field map" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  if (-not $mapTable) { throw "HRIS field map table missing" }

  $stamp = Get-Date -Format "HHmmss"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($connectorTable.id)/records" -BodyFile (Write-JsonFile "wd.json" (@{
    values = @{
      name = "HRC4 Workday $stamp"
      provider = "Workday"
      status = "Running"
      base_url = ""
      client_id = "wd-client-$stamp"
      client_secret = "wd-secret-$stamp"
      tenant = "acme_preview"
      notes = "HRC-4 named adapter proof"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create Workday connector failed: $($created.Code) $($created.Body)" }
  $connectorId = ($created.Body | ConvertFrom-Json).id
  Write-Host "WORKDAY=$connectorId"

  $order = 10
  foreach ($map in @(
    @{ source = "email"; target = "Person.email" },
    @{ source = "full_name"; target = "Person.display_name" },
    @{ source = "job"; target = "Profile.job" },
    @{ source = "department"; target = "Profile.department" },
    @{ source = "location"; target = "Profile.location" },
    @{ source = "start_date"; target = "Profile.start_date" }
  )) {
    $mapped = Invoke-Platform -Method POST -Path "/api/tables/$($mapTable.id)/records" -BodyFile (Write-JsonFile "map-$order.json" (@{
      values = @{
        connector = $connectorId
        source_field = $map.source
        target_field = $map.target
        published = "Yes"
        sort_order = "$order"
      }
    } | ConvertTo-Json -Depth 5 -Compress))
    if ($mapped.Code -ne 200 -and $mapped.Code -ne 201) { throw "Create field map failed: $($mapped.Code) $($mapped.Body)" }
    $order += 10
  }

  $blocked = Invoke-Platform -Method POST -Path "/api/tables/$($connectorTable.id)/records" -BodyFile (Write-JsonFile "wd-bad.json" (@{
    values = @{
      name = "HRC4 Workday bare $stamp"
      provider = "Workday"
      status = "Running"
      base_url = ""
      notes = "missing auth"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($blocked.Code -ne 200 -and $blocked.Code -ne 201) { throw "Create bare Workday failed: $($blocked.Code)" }
  $bareId = ($blocked.Body | ConvertFrom-Json).id
  $failPull = Invoke-Platform -Method POST -Path "/api/hris/connectors/$bareId/pull" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($failPull.Code -eq 200) {
    $failBody = $failPull.Body | ConvertFrom-Json
    if ($failBody.status -ne "Failed") { throw "Bare Workday pull should fail auth, got $($failPull.Body)" }
  } elseif ($failPull.Code -ne 400) {
    throw "Bare Workday pull expected 400 or Failed run, got $($failPull.Code) $($failPull.Body)"
  }
  Write-Host "AUTH_REQUIRED_OK"

  $pull = Invoke-Platform -Method POST -Path "/api/hris/connectors/$connectorId/pull" -BodyFile (Write-JsonFile "pull.json" "{}")
  if ($pull.Code -ne 200) { throw "Workday sample pull failed: $($pull.Code) $($pull.Body)" }
  $result = $pull.Body | ConvertFrom-Json
  if ($result.status -ne "Succeeded") { throw "Expected Succeeded, got $($result.status) $($result.detail)" }
  if (($result.created + $result.updated) -lt 1) { throw "Expected at least one person from Workday sample" }
  Write-Host "WORKDAY_PULL created=$($result.created) updated=$($result.updated)"

  Write-Host "HRC4_ADAPTERS_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
