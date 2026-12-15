$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-list1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$personalName = "My open incidents $stamp"
$sharedName = "Shared open $stamp"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 6 -Compress) -NoNewline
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
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }
  $me = $login.Body | ConvertFrom-Json
  if (-not $me.id) { throw "Login response missing user id" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  Write-Host "Save personal filter My open incidents"
  $personal = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/filters" -BodyFile (Write-JsonFile "personal.json" @{
    name = $personalName
    shared = $false
    conditions = @(
      @{ field = "state"; operator = "is not"; value = "Closed" }
      @{ field = "assigned_to"; operator = "is"; value = "__me__" }
    )
  })
  if ($personal.Code -ne 200 -and $personal.Code -ne 201) { throw "Personal save failed: $($personal.Code) $($personal.Body)" }
  $personalFilter = $personal.Body | ConvertFrom-Json
  if ($personalFilter.shared) { throw "Personal filter marked shared" }
  if (-not $personalFilter.owned) { throw "Personal filter not owned" }
  if ($personalFilter.conditions.Count -lt 2) { throw "Personal filter missing conditions" }

  Write-Host "Save shared filter"
  $shared = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/filters" -BodyFile (Write-JsonFile "shared.json" @{
    name = $sharedName
    shared = $true
    conditions = @(
      @{ field = "state"; operator = "is not"; value = "Closed" }
    )
  })
  if ($shared.Code -ne 200 -and $shared.Code -ne 201) { throw "Shared save failed: $($shared.Code) $($shared.Body)" }
  $sharedFilter = $shared.Body | ConvertFrom-Json
  if (-not $sharedFilter.shared) { throw "Shared filter not marked shared" }

  Write-Host "List returns both; reopen personal by id"
  $listed = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/filters"
  if ($listed.Code -ne 200) { throw "List filters failed: $($listed.Code)" }
  $all = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $foundPersonal = $all | Where-Object { $_.id -eq $personalFilter.id } | Select-Object -First 1
  $foundShared = $all | Where-Object { $_.id -eq $sharedFilter.id } | Select-Object -First 1
  if (-not $foundPersonal) { throw "Personal filter missing from list (cannot reopen)" }
  if (-not $foundShared) { throw "Shared filter missing from list" }
  if ($foundPersonal.conditions.Count -lt 2) { throw "Reopened personal filter lost conditions" }

  Write-Host "Employee can see shared filter"
  $empJar = Join-Path $work "emp.jar"
  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $existing = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "nav3.employee" } | Select-Object -First 1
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
    $null = Invoke-Platform -Method PUT -Path "/api/directory/people/$($existing.id)" -BodyFile (Write-JsonFile "emp-up.json" $employeeBody)
  } else {
    $null = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "emp.json" $employeeBody)
  }
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp-login.json" @{
    instanceSlug = "desk_live"
    username = "nav3.employee"
    password = "harbor12345"
  }) -CookieJar $empJar
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }
  $empFilters = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/filters" -CookieJar $empJar
  if ($empFilters.Code -ne 200) { throw "Employee filter list failed: $($empFilters.Code) $($empFilters.Body)" }
  $empAll = @(($empFilters.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if (-not ($empAll | Where-Object { $_.id -eq $sharedFilter.id })) { throw "Employee cannot see shared filter" }
  if ($empAll | Where-Object { $_.id -eq $personalFilter.id }) { throw "Employee should not see admin personal filter" }

  Write-Host "Source has condition builder + shared UI"
  $listView = Get-Content "$root\frontend\src\components\ListView.tsx" -Raw
  if ($listView -notmatch "Condition builder") { throw "ListView missing condition builder label" }
  if ($listView -notmatch "shareFilter") { throw "ListView missing shared checkbox" }
  if ($listView -notmatch "__me__") { throw "ListView missing Me value" }
  if ($listView -notmatch "Personal") { throw "ListView missing personal group" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V38__saved_list_filter_shared.sql" -Raw
  if ($migration -notmatch "shared") { throw "Migration missing shared column" }

  Write-Host "Cleanup filters"
  $null = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/filters/$($personalFilter.id)"
  $null = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/filters/$($sharedFilter.id)"

  Write-Host "LIST-1 saved filters live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
