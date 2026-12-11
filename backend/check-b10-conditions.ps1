$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-b10-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$empJar = Join-Path $work "employee.jar"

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
  $loginFile = Write-JsonFile "login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Create table"
  $tableFile = Write-JsonFile "table.json" '{"applicationName":"B10","label":"B10 Shared","groupName":"Desk","fields":[{"label":"Title","type":"TEXT","required":true},{"label":"Category","type":"CHOICE","required":false,"choices":["Hardware","Access"]}]}'
  $created = Invoke-Platform -Method POST -Path "/api/tables" -BodyFile $tableFile
  if ($created.Code -ne 200) { throw "Table failed: $($created.Code) $($created.Body)" }
  $tableId = ($created.Body | ConvertFrom-Json).id
  Write-Host "TABLE=$tableId"

  Write-Host "Save list filter with shared condition language"
  $filterFile = Write-JsonFile "filter.json" '{"name":"Access only","conditions":[{"field":"category","operator":"is","value":"Access"}]}'
  $filter = Invoke-Platform -Method POST -Path "/api/tables/$tableId/filters" -BodyFile $filterFile
  if ($filter.Code -ne 200) { throw "Filter failed: $($filter.Code) $($filter.Body)" }
  Write-Host "FILTER=$($filter.Body)"

  Write-Host "Create Access and Hardware rows"
  $accessFile = Write-JsonFile "access.json" '{"values":{"title":"Door","category":"Access"}}'
  $hardwareFile = Write-JsonFile "hardware.json" '{"values":{"title":"Laptop","category":"Hardware"}}'
  $access = Invoke-Platform -Method POST -Path "/api/tables/$tableId/records" -BodyFile $accessFile
  $hardware = Invoke-Platform -Method POST -Path "/api/tables/$tableId/records" -BodyFile $hardwareFile
  if ($access.Code -ne 200) { throw "Access row failed: $($access.Code) $($access.Body)" }
  if ($hardware.Code -ne 200) { throw "Hardware row failed: $($hardware.Code) $($hardware.Body)" }
  $accessId = ($access.Body | ConvertFrom-Json).id
  $hardwareId = ($hardware.Body | ConvertFrom-Json).id

  Write-Host "Allow EMPLOYEE read, then limit rows with the same condition"
  $allowFile = Write-JsonFile "allow.json" '{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE"}'
  $allow = Invoke-Platform -Method POST -Path "/api/tables/$tableId/access-rules" -BodyFile $allowFile
  if ($allow.Code -ne 200) { throw "Allow failed: $($allow.Code) $($allow.Body)" }
  $rowFile = Write-JsonFile "row.json" '{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE","conditions":[{"field":"category","operator":"is","value":"Access"}]}'
  $row = Invoke-Platform -Method POST -Path "/api/tables/$tableId/access-rules" -BodyFile $rowFile
  if ($row.Code -ne 200) { throw "Row rule failed: $($row.Code) $($row.Body)" }
  Write-Host "RULE=$($row.Body)"

  Write-Host "Sign in as Desk employee"
  $empLoginFile = Write-JsonFile "emp-login.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}'
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $empLoginFile -CookieJar $empJar
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }

  $rows = Invoke-Platform -Method GET -Path "/api/tables/$tableId/records" -CookieJar $empJar
  if ($rows.Code -ne 200) { throw "Employee list failed: $($rows.Code) $($rows.Body)" }
  Write-Host "EMP_ROWS=$($rows.Body)"
  $ids = @(($rows.Body | ConvertFrom-Json) | ForEach-Object { $_.id })
  if ($ids.Count -ne 1 -or $ids[0] -ne $accessId) {
    throw "Expected only Access row $accessId, got $($ids -join ',')"
  }
  $hidden = Invoke-Platform -Method GET -Path "/api/tables/$tableId/records/$hardwareId" -CookieJar $empJar
  if ($hidden.Code -ne 404) { throw "Hardware row should be hidden: $($hidden.Code)" }
  $visible = Invoke-Platform -Method GET -Path "/api/tables/$tableId/records/$accessId" -CookieJar $empJar
  if ($visible.Code -ne 200) { throw "Access row should be visible: $($visible.Code)" }

  Write-Host "B10 live proof OK"
  Write-Host "ACCESS=$accessId HARDWARE=$hardwareId"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
