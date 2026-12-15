$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-jd3-" + [guid]::NewGuid().ToString("N"))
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

function Step-Write($step) {
  return [ordered]@{
    action = $step.action
    approverField = $step.approverField
    taskTable = $step.taskTable
    shortDescription = $step.shortDescription
    assignmentGroup = $step.assignmentGroup
    notification = $step.notification
    recipientField = $step.recipientField
    matchField = $step.matchField
    matchFrom = $step.matchFrom
    whenField = $step.whenField
    whenValue = $step.whenValue
    createIfMissing = $step.createIfMissing
    updateExisting = $step.updateExisting
    assignments = @(
      if ($step.assignments) {
        @($step.assignments | ForEach-Object { @{ field = $_.field; value = $_.value } })
      }
    )
  }
}

try {
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $journeys = Invoke-Platform -Method GET -Path "/api/journeys"
  if ($journeys.Code -ne 200) { throw "List journeys failed: $($journeys.Code) $($journeys.Body)" }
  $list = @(($journeys.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $leave = $list | Where-Object {
    $_.name -eq "Leave" -and (@($_.steps | ForEach-Object { $_.action }) -contains "APPROVAL")
  } | Select-Object -First 1
  if (-not $leave) { throw "Leave journey with APPROVAL missing" }

  $original = @($leave.steps | ForEach-Object { Step-Write $_ })
  $before = $original.Count
  $stamp = Get-Date -Format "HHmmss"
  $extra = [ordered]@{
    action = "TASK"
    taskTable = "HR case"
    shortDescription = "JD-3 cover note $stamp"
    assignmentGroup = "HR General"
    assignments = @()
  }
  $edited = @($original + $extra)

  $saved = Invoke-Platform -Method PUT -Path "/api/journeys/$($leave.id)/steps" -BodyFile (Write-JsonFile "save.json" (@{ steps = $edited } | ConvertTo-Json -Depth 8 -Compress))
  if ($saved.Code -ne 200) { throw "Save steps failed: $($saved.Code) $($saved.Body)" }
  $after = $saved.Body | ConvertFrom-Json
  $labels = @($after.steps | ForEach-Object { $_.label })
  if ($after.steps.Count -ne ($before + 1)) { throw "Expected $($before + 1) steps, got $($after.steps.Count)" }
  if ($labels -notcontains "JD-3 cover note $stamp") { throw "Added task missing from response labels=$($labels -join ', ')" }
  Write-Host "ADDED_TASK=$stamp steps=$($after.steps.Count)"

  $reload = Invoke-Platform -Method GET -Path "/api/journeys"
  if ($reload.Code -ne 200) { throw "Reload journeys failed: $($reload.Code)" }
  $again = @(($reload.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $leave.id } | Select-Object -First 1
  if (-not $again) { throw "Leave journey missing after save" }
  $againLabels = @($again.steps | ForEach-Object { $_.label })
  if ($againLabels -notcontains "JD-3 cover note $stamp") { throw "Persisted task missing after reload" }

  $restore = Invoke-Platform -Method PUT -Path "/api/journeys/$($leave.id)/steps" -BodyFile (Write-JsonFile "restore.json" (@{ steps = $original } | ConvertTo-Json -Depth 8 -Compress))
  if ($restore.Code -ne 200) { throw "Restore steps failed: $($restore.Code) $($restore.Body)" }
  $restored = $restore.Body | ConvertFrom-Json
  if ($restored.steps.Count -ne $before) { throw "Restore expected $before steps, got $($restored.steps.Count)" }

  Write-Host "JD3_EDIT_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
