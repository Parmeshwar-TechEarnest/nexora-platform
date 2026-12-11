$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-a2-" + [guid]::NewGuid().ToString("N"))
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
  $loginFile = Write-JsonFile "operator.json" '{"username":"operator","password":"operator123"}'
  $login = Invoke-Platform -Method POST -Path "/api/operator/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Operator login failed: $($login.Code) $($login.Body)" }

  $stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
  $name = "A2 Co $stamp"
  $admin = "a2.admin$stamp"
  $createFile = Write-JsonFile "create.json" (@{
    clientName = $name
    instanceName = $name
    adminUsername = $admin
    adminPassword = "harbor12345"
    adminDisplayName = "A2 Admin"
    products = @("ITSM")
    dedicatedDatabase = $true
  } | ConvertTo-Json -Compress)
  $created = Invoke-Platform -Method POST -Path "/api/operator/instances" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $instance = $created.Body | ConvertFrom-Json
  Write-Host "SLUG=$($instance.slug)"
  Write-Host "DATABASE=$($instance.databaseName)"
  if (-not $instance.databaseName) { throw "Expected a dedicated database name" }
  if ($instance.databaseName -notlike "platform_co_*") { throw "Unexpected database name $($instance.databaseName)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $adminLogin = Write-JsonFile "admin.json" (@{
    instanceSlug = $instance.slug
    username = $admin
    password = "harbor12345"
  } | ConvertTo-Json -Compress)
  $signedIn = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $adminLogin
  if ($signedIn.Code -ne 200) { throw "Admin login failed: $($signedIn.Code) $($signedIn.Body)" }

  $install = Invoke-Platform -Method POST -Path "/api/applications/ITSM/install" -BodyFile $null
  if ($install.Code -ne 200) { throw "ITSM install failed: $($install.Code) $($install.Body)" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed: $($tables.Code) $($tables.Body)" }
  $incident = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  $assignees = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  $caller = @(($assignees.Body | ConvertFrom-Json)) | Select-Object -First 1
  if (-not $caller) { throw "No assignee" }
  $recordFile = Write-JsonFile "incident.json" ("{`"values`":{`"opened_for`":`"$($caller.id)`",`"short_description`":`"A2 dedicated proof $stamp`"}}")
  $record = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/records" -BodyFile $recordFile
  if ($record.Code -ne 200) { throw "Record create failed: $($record.Code) $($record.Body)" }
  Write-Host "RECORD=$(($record.Body | ConvertFrom-Json).id)"

  $pgUser = if ($env:PLATFORM_DB_USER) { $env:PLATFORM_DB_USER } else { "platform" }
  $pgPass = if ($env:PLATFORM_DB_PASSWORD) { $env:PLATFORM_DB_PASSWORD } else { "platform" }
  $pgPort = if ($env:PLATFORM_DB_PORT) { $env:PLATFORM_DB_PORT } else { "5433" }
  $env:PGPASSWORD = $pgPass
  $exists = & psql -h localhost -p $pgPort -U $pgUser -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$($instance.databaseName)'"
  if ($exists.Trim() -ne "1") { throw "Dedicated database missing in PostgreSQL" }

  Write-Host "A2 dedicated database live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
