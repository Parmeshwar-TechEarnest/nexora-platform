$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-es2-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as desk admin (agent actions)"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed" }
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $docTable = $all | Where-Object { $_.label -eq "Generated document" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $caseTable = $all | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $templateTable = $all | Where-Object { $_.label -eq "Document template" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $docTable -or -not $caseTable -or -not $templateTable) { throw "HR letter tables missing — install/upgrade HRSD" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $person) {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "emp-person.json" '{"displayName":"Desk Employee","email":"employee@desk.live","username":"desk.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}')
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create desk.employee failed: $($created.Code) $($created.Body)" }
    $person = $created.Body | ConvertFrom-Json
    Write-Host "CREATED_desk.employee"
  }

  $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  $case = @(($cases.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { -not $_.values.parent } | Select-Object -First 1
  if (-not $case) { throw "No parent HR case" }
  $templates = Invoke-Platform -Method GET -Path "/api/tables/$($templateTable.id)/records"
  $template = @(($templates.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $template) { throw "No template" }

  $stamp = Get-Date -Format "HHmmss"
  $letter = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records/$($case.id)/documents" -BodyFile (Write-JsonFile "gen.json" "{`"templateId`":`"$($template.id)`"}")
  if ($letter.Code -ne 200 -and $letter.Code -ne 201) { throw "Generate failed: $($letter.Code) $($letter.Body)" }
  $created = $letter.Body | ConvertFrom-Json
  $letterId = $created.id
  $vals = @{}
  foreach ($key in @($created.values.PSObject.Properties.Name)) { $vals[$key] = [string]$created.values.$key }
  $vals.issue_status = "Issued"
  if (-not $vals.state) { $vals.state = "Open" }
  $vals.opened_for = $person.id
  $issued = Invoke-Platform -Method PUT -Path "/api/tables/$($docTable.id)/records/$letterId" -BodyFile (Write-JsonFile "issued.json" (@{ values = $vals } | ConvertTo-Json -Depth 5 -Compress))
  if ($issued.Code -ne 200) { throw "Mark Issued failed: $($issued.Code) $($issued.Body)" }

  $send = Invoke-Platform -Method POST -Path "/api/esign/letters/$letterId/send" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($send.Code -ne 200) { throw "Agent send failed: $($send.Code) $($send.Body)" }
  $sent = $send.Body | ConvertFrom-Json
  if ($sent.issueStatus -ne "Sent for signature") { throw "Expected Sent for signature" }
  Write-Host "AGENT_SEND_OK envelope=$($sent.envelopeId)"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as employee (My HR visibility)"
  $emp = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp.Code -ne 200) { throw "Employee login failed: $($emp.Code) $($emp.Body)" }

  $empLetters = Invoke-Platform -Method GET -Path "/api/tables/$($docTable.id)/records"
  if ($empLetters.Code -ne 200) { throw "Employee letters failed: $($empLetters.Code)" }
  $mine = @(($empLetters.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $letterId } | Select-Object -First 1
  if (-not $mine) { throw "Employee cannot see the letter (ACL/opened_for)" }
  if ($mine.values.issue_status -ne "Sent for signature") { throw "Employee status mismatch: $($mine.values.issue_status)" }
  Write-Host "EMPLOYEE_SEES_SENT_OK"

  # Employee must not send
  $forbid = Invoke-Platform -Method POST -Path "/api/esign/letters/$letterId/send" -BodyFile (Write-JsonFile "empty2.json" "{}")
  if ($forbid.Code -eq 200) { throw "Employee must not send for signature" }
  Write-Host "EMPLOYEE_SEND_DENIED=$($forbid.Code)"

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $admin2 = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin2.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin2.Code -ne 200) { throw "Admin login 2 failed" }
  $cb = Invoke-Platform -Method POST -Path "/api/esign/callback" -BodyFile (Write-JsonFile "cb.json" (@{
    envelopeId = $sent.envelopeId
    status = "Signed"
  } | ConvertTo-Json -Compress))
  if ($cb.Code -ne 200) { throw "Stub mark signed failed: $($cb.Code) $($cb.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  $emp2 = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "emp2.json" '{"instanceSlug":"desk_live","username":"desk.employee","password":"person12345"}')
  if ($emp2.Code -ne 200) { throw "Employee login 2 failed" }
  $after = Invoke-Platform -Method GET -Path "/api/tables/$($docTable.id)/records/$letterId"
  $row = $after.Body | ConvertFrom-Json
  if ($row.values.issue_status -ne "Signed") { throw "Employee does not see Signed" }
  Write-Host "EMPLOYEE_SEES_SIGNED_OK"
  Write-Host "ES2_ESIGN_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
