$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-hrc2-" + [guid]::NewGuid().ToString("N"))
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
  if ($hris.version -lt 2) { throw "Expected HRIS >= 2, got $($hris.version)" }
  Write-Host "HRIS_VERSION=$($hris.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $allTables = $tables.Body | ConvertFrom-Json
  $connectorTable = $allTables | Where-Object { $_.label -eq "HRIS connector" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  $runTable = $allTables | Where-Object { $_.label -eq "HRIS sync run" -and $_.applicationName -eq "HRIS connectors" } | Select-Object -First 1
  if (-not $connectorTable -or -not $runTable) { throw "HRIS connector or sync run table missing" }

  $connectors = Invoke-Platform -Method GET -Path "/api/tables/$($connectorTable.id)/records"
  $stub = ($connectors.Body | ConvertFrom-Json) | Where-Object { $_.values.name -eq "Stub HRIS" } | Select-Object -First 1
  if (-not $stub) { throw "Stub HRIS connector missing" }
  Write-Host "CONNECTOR=$($stub.id)"

  $stamp = Get-Date -Format "HHmmss"
  $tcp = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
  $tcp.Start()
  $port = ($tcp.LocalEndpoint).Port
  $tcp.Stop()
  $feedBody = (@{
    people = @(
      @{
        externalId = "HTTP-PULL-$stamp"
        values = @{
          email = "http.pull.$stamp@example.test"
          full_name = "Http Pull $stamp"
          job = "Specialist"
          department = "People"
          location = "Pune"
          start_date = "2026-02-01"
        }
      }
    )
  } | ConvertTo-Json -Depth 6 -Compress)

  $http = [System.Net.HttpListener]::new()
  $http.Prefixes.Add("http://127.0.0.1:$port/")
  $http.Start()
  $runspace = [runspacefactory]::CreateRunspace()
  $runspace.Open()
  $runspace.SessionStateProxy.SetVariable("http", $http)
  $runspace.SessionStateProxy.SetVariable("feedBody", $feedBody)
  $ps = [powershell]::Create()
  $ps.Runspace = $runspace
  [void]$ps.AddScript({
    $ctx = $http.GetContext()
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($feedBody)
    $ctx.Response.StatusCode = 200
    $ctx.Response.ContentType = "application/json; charset=utf-8"
    $ctx.Response.OutputStream.Write($bytes, 0, $bytes.Length)
    $ctx.Response.Close()
  })
  $async = $ps.BeginInvoke()

  Start-Sleep -Milliseconds 200
  $update = Invoke-Platform -Method PUT -Path "/api/tables/$($connectorTable.id)/records/$($stub.id)" -BodyFile (Write-JsonFile "connector.json" (@{
    values = @{
      name = "Stub HRIS"
      provider = "Stub"
      status = "Running"
      base_url = "http://127.0.0.1:$port/"
      notes = "HRC-2 proof feed"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($update.Code -ne 200) {
    throw "Update connector Base URL failed: $($update.Code) $($update.Body)"
  }

  $pull = Invoke-Platform -Method POST -Path "/api/hris/connectors/$($stub.id)/pull" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($pull.Code -ne 200) { throw "Manual pull failed: $($pull.Code) $($pull.Body)" }
  $pullRow = $pull.Body | ConvertFrom-Json
  if ($pullRow.status -ne "Succeeded") { throw "Expected Succeeded pull, got $($pullRow.status) $($pullRow.detail)" }
  if (-not $pullRow.syncRunId) { throw "syncRunId missing" }
  Write-Host "MANUAL_RUN=$($pullRow.syncRunId) created=$($pullRow.created) updated=$($pullRow.updated)"
  [void]$ps.EndInvoke($async)
  $ps.Dispose()
  $runspace.Close()
  $http.Stop()
  $http.Close()

  $clear = Invoke-Platform -Method PUT -Path "/api/tables/$($connectorTable.id)/records/$($stub.id)" -BodyFile (Write-JsonFile "connector2.json" (@{
    values = @{
      name = "Stub HRIS"
      provider = "Stub"
      status = "Running"
      base_url = ""
      notes = "HRC-2 stub pull"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($clear.Code -ne 200) { throw "Clear Base URL failed: $($clear.Code) $($clear.Body)" }

  $beforeRuns = Invoke-Platform -Method GET -Path "/api/tables/$($runTable.id)/records"
  $beforeIds = @( ($beforeRuns.Body | ConvertFrom-Json) | ForEach-Object { $_.id } )

  $job = Invoke-Platform -Method POST -Path "/api/jobs" -BodyFile (Write-JsonFile "job.json" (@{
    name = "HRC-2 HRIS pull $stamp"
    scheduleKind = "DAILY"
    hour = 2
    minute = 0
    action = "HRIS_PULL"
    actionDetail = $stub.id
  } | ConvertTo-Json -Compress))
  if ($job.Code -ne 200) { throw "Create job failed: $($job.Code) $($job.Body)" }
  $jobId = ($job.Body | ConvertFrom-Json).id
  Write-Host "JOB=$jobId"

  $ran = Invoke-Platform -Method POST -Path "/api/jobs/$jobId/run" -BodyFile (Write-JsonFile "run.json" "{}")
  if ($ran.Code -ne 200) { throw "Run job failed: $($ran.Code) $($ran.Body)" }
  $result = $ran.Body | ConvertFrom-Json
  if (-not $result.lastSucceeded) { throw "Expected job lastSucceeded true: $($ran.Body)" }
  if ($result.runs[0].detail -notmatch "HRIS pull") { throw "Expected HRIS pull detail: $($result.runs[0].detail)" }

  $afterRuns = Invoke-Platform -Method GET -Path "/api/tables/$($runTable.id)/records"
  $after = @( ($afterRuns.Body | ConvertFrom-Json) )
  $newRuns = @($after | Where-Object { $beforeIds -notcontains $_.id })
  if ($newRuns.Count -lt 1) { throw "Expected a new HRIS sync run row (before=$($beforeIds.Count) after=$($after.Count))" }
  $latest = $newRuns | Sort-Object { $_.values.started_at } -Descending | Select-Object -First 1
  if ($latest.values.connector -ne $stub.id) { throw "Sync run connector mismatch" }
  if ($latest.values.status -ne "Succeeded") { throw "Expected sync run Succeeded, got $($latest.values.status)" }
  Write-Host "JOB_RUN=$($latest.id) status=$($latest.values.status)"
  Write-Host "HRC2_PULL_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
