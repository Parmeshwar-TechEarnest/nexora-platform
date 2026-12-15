$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-jd4-" + [guid]::NewGuid().ToString("N"))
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
  if ($journeys.Code -ne 200) { throw "List journeys failed: $($journeys.Code) $($journeys.Body)" }
  $list = @(($journeys.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $leave = $list | Where-Object {
    $_.name -eq "Leave" -and (@($_.steps | ForEach-Object { $_.action }) -contains "APPROVAL")
  } | Select-Object -First 1
  if (-not $leave) { throw "Leave journey with APPROVAL missing" }

  $stamp = Get-Date -Format "HHmmss"
  $name = "JD-4 Leave $stamp"
  $exported = Invoke-Platform -Method POST -Path "/api/journeys/$($leave.id)/export" -BodyFile (Write-JsonFile "export.json" (@{ name = $name } | ConvertTo-Json -Compress))
  if ($exported.Code -ne 200) { throw "Export failed: $($exported.Code) $($exported.Body)" }
  $result = $exported.Body | ConvertFrom-Json
  if ($result.updateSetName -ne $name) { throw "Unexpected update set name $($result.updateSetName)" }
  if ($result.stepCount -lt 1) { throw "Export reported no steps" }
  $flow = @($result.changes | Where-Object { $_.kind -eq "FLOW" -and $_.target -eq "Leave" })
  if ($flow.Count -lt 1) { throw "FLOW Leave missing from export response changes" }
  Write-Host "UPDATE_SET=$($result.updateSetId) steps=$($result.stepCount)"

  $loaded = Invoke-Platform -Method GET -Path "/api/update-sets/$($result.updateSetId)"
  if ($loaded.Code -ne 200) { throw "Get update set failed: $($loaded.Code) $($loaded.Body)" }
  $set = $loaded.Body | ConvertFrom-Json
  $setFlow = @($set.changes | Where-Object { $_.kind -eq "FLOW" -and $_.target -eq "Leave" })
  if ($setFlow.Count -lt 1) { throw "FLOW Leave missing on stored update set" }

  $again = Invoke-Platform -Method POST -Path "/api/journeys/$($leave.id)/export" -BodyFile (Write-JsonFile "reexport.json" (@{ updateSetId = $result.updateSetId } | ConvertTo-Json -Compress))
  if ($again.Code -ne 200) { throw "Re-export failed: $($again.Code) $($again.Body)" }
  $re = $again.Body | ConvertFrom-Json
  $flowCount = @($re.changes | Where-Object { $_.kind -eq "FLOW" -and $_.target -eq "Leave" }).Count
  if ($flowCount -ne 1) { throw "Re-export should replace FLOW Leave once, got $flowCount" }

  Write-Host "JD4_EXPORT_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
