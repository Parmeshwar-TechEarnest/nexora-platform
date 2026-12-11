$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-c4-" + [guid]::NewGuid().ToString("N"))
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

  $tableFile = Write-JsonFile "table.json" '{"applicationName":"C4","label":"C4 Access Order","groupName":"Desk","fields":[{"label":"Title","type":"TEXT","required":true},{"label":"Category","type":"CHOICE","required":false,"choices":["Hardware","Access"]},{"label":"Secret","type":"TEXT","required":false}]}'
  $created = Invoke-Platform -Method POST -Path "/api/tables" -BodyFile $tableFile
  if ($created.Code -ne 200) { throw "Table failed: $($created.Code) $($created.Body)" }
  $tableId = ($created.Body | ConvertFrom-Json).id
  Write-Host "TABLE=$tableId"

  $accessFile = Write-JsonFile "access.json" '{"values":{"title":"Door","category":"Access","secret":"hidden"}}'
  $hardwareFile = Write-JsonFile "hardware.json" '{"values":{"title":"Laptop","category":"Hardware","secret":"hidden"}}'
  $access = Invoke-Platform -Method POST -Path "/api/tables/$tableId/records" -BodyFile $accessFile
  $hardware = Invoke-Platform -Method POST -Path "/api/tables/$tableId/records" -BodyFile $hardwareFile
  if ($access.Code -ne 200) { throw "Access row failed: $($access.Code) $($access.Body)" }
  if ($hardware.Code -ne 200) { throw "Hardware row failed: $($hardware.Code) $($hardware.Body)" }
  $accessId = ($access.Body | ConvertFrom-Json).id

  $allowFile = Write-JsonFile "allow.json" '{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE"}'
  $fieldDenyFile = Write-JsonFile "field-deny.json" '{"operation":"READ","decision":"DENY","subjectKind":"ROLE","roleName":"EMPLOYEE","fieldName":"secret"}'
  $rowAllowFile = Write-JsonFile "row-allow.json" '{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE","conditions":[{"field":"category","operator":"is","value":"Access"}]}'
  $rowDenyFile = Write-JsonFile "row-deny.json" '{"operation":"READ","decision":"DENY","subjectKind":"ROLE","roleName":"EMPLOYEE","conditions":[{"field":"title","operator":"is","value":"Door"}]}'
  foreach ($file in @($allowFile, $fieldDenyFile, $rowAllowFile, $rowDenyFile)) {
    $rule = Invoke-Platform -Method POST -Path "/api/tables/$tableId/access-rules" -BodyFile $file
    if ($rule.Code -ne 200) { throw "Rule failed: $($rule.Code) $($rule.Body)" }
  }

  Write-Host "Sign in as Desk employee"
  $empLoginFile = Write-JsonFile "emp-login.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}'
  $empLogin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $empLoginFile -CookieJar $empJar
  if ($empLogin.Code -ne 200) { throw "Employee login failed: $($empLogin.Code) $($empLogin.Body)" }

  $form = Invoke-Platform -Method GET -Path "/api/tables/$tableId/form" -CookieJar $empJar
  if ($form.Code -ne 200) { throw "Form failed: $($form.Code) $($form.Body)" }
  if ($form.Body -match '"secret"') { throw "Field deny failed; secret still on form: $($form.Body)" }
  Write-Host "FIELD_DENY_OK"

  $rows = Invoke-Platform -Method GET -Path "/api/tables/$tableId/records" -CookieJar $empJar
  if ($rows.Code -ne 200) { throw "List failed: $($rows.Code) $($rows.Body)" }
  Write-Host "EMP_ROWS=$($rows.Body)"
  $ids = @(($rows.Body | ConvertFrom-Json) | ForEach-Object { $_.id })
  if ($ids.Count -ne 0) { throw "Row deny should hide Door and Hardware; got $($ids -join ',')" }

  $hidden = Invoke-Platform -Method GET -Path "/api/tables/$tableId/records/$accessId" -CookieJar $empJar
  if ($hidden.Code -ne 404) { throw "Door should be not found after row deny: $($hidden.Code)" }

  Write-Host "C4 live proof OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
