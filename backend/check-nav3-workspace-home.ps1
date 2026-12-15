$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-nav3-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 5 -Compress) -NoNewline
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
  Write-Host "Admin workspace home is agent persona"
  $adminJar = Join-Path $work "admin.jar"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  }) -CookieJar $adminJar
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $homeResp = Invoke-Platform -Method GET -Path "/api/workspace/home" -CookieJar $adminJar
  if ($homeResp.Code -ne 200) { throw "Workspace home failed: $($homeResp.Code) $($homeResp.Body)" }
  $payload = $homeResp.Body | ConvertFrom-Json
  if ($payload.persona -ne "agent") { throw "Expected agent persona for admin, got $($payload.persona)" }
  if ($null -eq $payload.myWorkCount) { throw "Missing myWorkCount" }
  if ($null -eq $payload.unassignedCount) { throw "Missing unassignedCount" }
  if ($null -eq $payload.pendingApprovalCount) { throw "Missing pendingApprovalCount" }
  if ($null -eq $payload.myRequestsCount) { throw "Missing myRequestsCount" }

  Write-Host "Employee persona via dedicated nav3.employee user"
  $people = Invoke-Platform -Method GET -Path "/api/directory/people" -CookieJar $adminJar
  if ($people.Code -ne 200) { throw "People list failed" }
  $existing = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) |
    Where-Object { $_.username -eq "nav3.employee" } |
    Select-Object -First 1
  $employeeBody = @{
    displayName = "NAV3 Employee"
    email = "nav3.employee@local"
    username = "nav3.employee"
    password = "harbor12345"
    active = $true
    managerId = $null
    roles = @("EMPLOYEE")
  }
  if ($existing) {
    $saved = Invoke-Platform -Method PUT -Path "/api/directory/people/$($existing.id)" -BodyFile (Write-JsonFile "employee-update.json" $employeeBody) -CookieJar $adminJar
    if ($saved.Code -ne 200) { throw "Update nav3.employee failed: $($saved.Code) $($saved.Body)" }
  } else {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "employee.json" $employeeBody) -CookieJar $adminJar
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create nav3.employee failed: $($created.Code) $($created.Body)" }
  }

  $empJar = Join-Path $work "emp.jar"
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp.json" @{
    instanceSlug = "desk_live"
    username = "nav3.employee"
    password = "harbor12345"
  }) -CookieJar $empJar
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }
  $empHome = Invoke-Platform -Method GET -Path "/api/workspace/home" -CookieJar $empJar
  if ($empHome.Code -ne 200) { throw "Employee workspace home failed: $($empHome.Code) $($empHome.Body)" }
  $empPayload = $empHome.Body | ConvertFrom-Json
  if ($empPayload.persona -ne "employee") { throw "Expected employee persona, got $($empPayload.persona)" }
  if ($empPayload.unassignedCount -ne 0) { throw "Employee should not see unassigned queue count" }

  Write-Host "SPA home route + source wiring"
  $page = & curl.exe -k -s -o NUL -w "%{http_code}" "$base/home"
  if ($page -ne "200") { throw "Home route returned $page" }
  $homeSrc = Get-Content "$root\frontend\src\pages\HomePage.tsx" -Raw
  if ($homeSrc -notmatch "fetchWorkspaceHome") { throw "HomePage missing workspace home fetch" }
  if ($homeSrc -notmatch 'data-home-persona') { throw "HomePage missing persona marker" }
  if ($homeSrc -notmatch "Agent summary|My summary") { throw "HomePage missing role-based summary" }
  if ($homeSrc -match "HrAgentQueues") { throw "HomePage still hard-codes HR agent queues" }
  $api = Get-Content "$root\frontend\src\api.ts" -Raw
  if ($api -notmatch '/api/workspace/home') { throw "api.ts missing workspace home" }
  $svc = Get-Content "$root\backend\src\main\java\com\platform\workspace\WorkspaceHomeService.java" -Raw
  if ($svc -notmatch '"agent"') { throw "WorkspaceHomeService missing agent persona" }
  if ($svc -notmatch "assigned_to") { throw "WorkspaceHomeService missing assigned_to my-work" }
  if ($svc -notmatch "opened_for") { throw "WorkspaceHomeService missing opened_for requests" }

  Write-Host "NAV-3 role-based workspace home live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
