$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-jd2-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $journeys = Invoke-Platform -Method GET -Path "/api/journeys"
  if ($journeys.Code -ne 200) { throw "List journeys failed: $($journeys.Code)" }
  $list = @(($journeys.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $leave = $list | Where-Object { $_.name -eq "Leave" } | Select-Object -First 1
  if (-not $leave) { throw "Leave journey missing" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $lifecycle = $all | Where-Object { $_.label -eq "Lifecycle event" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $lifecycle) { throw "Lifecycle table missing" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $allPeople = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $employee = $allPeople | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  $manager = $allPeople | Where-Object { $_.username -eq "desk.admin" } | Select-Object -First 1
  if (-not $employee) {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "emp.json" '{"displayName":"Desk Employee","email":"employee@desk.live","username":"desk.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}')
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create desk.employee failed: $($created.Code) $($created.Body)" }
    $employee = $created.Body | ConvertFrom-Json
  }
  if (-not $manager) { throw "desk.admin person missing for Manager" }

  $stamp = Get-Date -Format "HHmmss"
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($lifecycle.id)/records" -BodyFile (Write-JsonFile "leave.json" (@{
    values = @{
      short_description = "JD-2 leave $stamp"
      description = "Leave run overlay proof"
      event = "Leave"
      opened_for = $employee.id
      manager = $manager.id
      state = "Open"
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create Leave failed: $($created.Code) $($created.Body)" }
  $leaveRecord = $created.Body | ConvertFrom-Json
  Write-Host "LEAVE=$($leaveRecord.id)"

  $runs = Invoke-Platform -Method GET -Path "/api/journeys/$($leave.id)/runs"
  if ($runs.Code -ne 200) { throw "List runs failed: $($runs.Code) $($runs.Body)" }
  $runList = @(($runs.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $run = $runList | Where-Object { $_.recordId -eq $leaveRecord.id } | Select-Object -First 1
  if (-not $run) { throw "Expected flow run for Leave record" }
  if ($run.status -ne "WAITING") { throw "Expected WAITING leave run, got $($run.status)" }
  Write-Host "RUN=$($run.id) status=$($run.status)"

  $overlay = Invoke-Platform -Method GET -Path "/api/journeys/runs/$($run.id)"
  if ($overlay.Code -ne 200) { throw "Overlay failed: $($overlay.Code) $($overlay.Body)" }
  $body = $overlay.Body | ConvertFrom-Json
  if ($body.status -ne "WAITING") { throw "Overlay status mismatch" }
  $steps = @($body.steps | ForEach-Object { $_ })
  if ($steps.Count -lt 1) { throw "Overlay has no steps" }
  if ($steps[0].state -ne "WAITING") { throw "Expected first step WAITING, got $($steps[0].state)" }
  if ($steps.Count -gt 1 -and $steps[1].state -ne "PENDING") { throw "Expected later step PENDING, got $($steps[1].state)" }
  Write-Host "OVERLAY_OK waiting=$($steps[0].label)"
  Write-Host "JD2_RUN_OVERLAY_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
