$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-es1-" + [guid]::NewGuid().ToString("N"))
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
  $mod = Invoke-Platform -Method PUT -Path "/api/operator/instances/$($desk.id)/module" -BodyFile (Write-JsonFile "module.json" '{"code":"HRSD","enabled":true}')
  if ($mod.Code -ne 200) { throw "Enable HRSD failed: $($mod.Code) $($mod.Body)" }

  Remove-Item -Force $jar -ErrorAction SilentlyContinue
  Write-Host "Sign in as desk admin"
  $admin = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "admin.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}')
  if ($admin.Code -ne 200) { throw "Admin login failed: $($admin.Code) $($admin.Body)" }

  $apps = Invoke-Platform -Method GET -Path "/api/applications"
  $hrsd = ($apps.Body | ConvertFrom-Json) | Where-Object { $_.code -eq "HRSD" } | Select-Object -First 1
  if (-not $hrsd) { throw "HRSD missing" }
  if (-not $hrsd.installed) {
    $install = Invoke-Platform -Method POST -Path "/api/applications/HRSD/install"
    if ($install.Code -ne 200) { throw "Install failed: $($install.Code) $($install.Body)" }
    $hrsd = $install.Body | ConvertFrom-Json
  }
  if ($hrsd.latestVersion -gt $hrsd.version) {
    $upgrade = Invoke-Platform -Method POST -Path "/api/applications/HRSD/upgrade"
    if ($upgrade.Code -ne 200) { throw "Upgrade failed: $($upgrade.Code) $($upgrade.Body)" }
    $hrsd = $upgrade.Body | ConvertFrom-Json
  }
  if ($hrsd.version -lt 13) { throw "Expected HRSD >= 13, got $($hrsd.version)" }
  Write-Host "HRSD_VERSION=$($hrsd.version)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $all = $tables.Body | ConvertFrom-Json
  $caseTable = $all | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $docTable = $all | Where-Object { $_.label -eq "Generated document" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $templateTable = $all | Where-Object { $_.label -eq "Document template" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $caseTable -or -not $docTable -or -not $templateTable) { throw "HR letter tables missing" }

  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($docTable.id)"
  $fields = @(($detail.Body | ConvertFrom-Json).fields | ForEach-Object { $_.name })
  foreach ($need in @("envelope_id", "provider", "issue_status")) {
    if ($fields -notcontains $need) { throw "Missing field $need on Generated document" }
  }
  Write-Host "FIELDS_OK"

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $person) {
    $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  }
  if (-not $person) { throw "No person for letter" }

  $stamp = Get-Date -Format "HHmmss"
  $case = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records" -BodyFile (Write-JsonFile "case.json" (@{
    values = @{
      short_description = "ES1 letter case $stamp"
      center = "General"
      state = "Open"
      opened_for = $person.id
    }
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($case.Code -ne 200 -and $case.Code -ne 201) { throw "Create case failed: $($case.Code) $($case.Body)" }
  $caseId = ($case.Body | ConvertFrom-Json).id

  $templates = Invoke-Platform -Method GET -Path "/api/tables/$($templateTable.id)/records"
  $template = @(($templates.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $template) { throw "No document template" }

  $letter = Invoke-Platform -Method POST -Path "/api/tables/$($caseTable.id)/records/$caseId/documents" -BodyFile (Write-JsonFile "gen.json" "{`"templateId`":`"$($template.id)`"}")
  if ($letter.Code -ne 200 -and $letter.Code -ne 201) {
    # fallback: create letter row directly
    $letter = Invoke-Platform -Method POST -Path "/api/tables/$($docTable.id)/records" -BodyFile (Write-JsonFile "letter.json" (@{
      values = @{
        subject = "ES1 letter $stamp"
        body = "Please sign this letter."
        short_description = "ES1 letter $stamp"
        hr_case = $caseId
        opened_for = $person.id
        template = $template.id
        issue_status = "Issued"
      }
    } | ConvertTo-Json -Depth 5 -Compress))
  }
  if ($letter.Code -ne 200 -and $letter.Code -ne 201) { throw "Create letter failed: $($letter.Code) $($letter.Body)" }
  $created = $letter.Body | ConvertFrom-Json
  $letterId = $created.id
  $vals = @{}
  foreach ($key in @($created.values.PSObject.Properties.Name)) {
    $vals[$key] = [string]$created.values.$key
  }
  $vals.issue_status = "Issued"
  if (-not $vals.state) { $vals.state = "Open" }
  if (-not $vals.subject) { $vals.subject = "ES1 letter $stamp" }
  if (-not $vals.body) { $vals.body = "Please sign this letter." }
  if (-not $vals.short_description) { $vals.short_description = "ES1 letter $stamp" }
  if (-not $vals.hr_case) { $vals.hr_case = $caseId }
  if (-not $vals.opened_for) { $vals.opened_for = $person.id }
  if (-not $vals.template) { $vals.template = $template.id }

  $issued = Invoke-Platform -Method PUT -Path "/api/tables/$($docTable.id)/records/$letterId" -BodyFile (Write-JsonFile "issued.json" (@{
    values = $vals
  } | ConvertTo-Json -Depth 5 -Compress))
  if ($issued.Code -ne 200) { throw "Mark Issued failed: $($issued.Code) $($issued.Body)" }
  Write-Host "LETTER=$letterId"

  $send = Invoke-Platform -Method POST -Path "/api/esign/letters/$letterId/send" -BodyFile (Write-JsonFile "empty.json" "{}")
  if ($send.Code -ne 200) { throw "Send failed: $($send.Code) $($send.Body)" }
  $sent = $send.Body | ConvertFrom-Json
  if ($sent.issueStatus -ne "Sent for signature") { throw "Expected Sent for signature, got $($sent.issueStatus)" }
  if (-not $sent.envelopeId) { throw "envelopeId missing" }
  if ($sent.provider -ne "Stub") { throw "Expected Stub provider" }
  Write-Host "ENVELOPE=$($sent.envelopeId)"

  $cb = Invoke-Platform -Method POST -Path "/api/esign/callback" -BodyFile (Write-JsonFile "cb.json" (@{
    envelopeId = $sent.envelopeId
    status = "Signed"
  } | ConvertTo-Json -Compress))
  if ($cb.Code -ne 200) { throw "Callback failed: $($cb.Code) $($cb.Body)" }
  $done = $cb.Body | ConvertFrom-Json
  if ($done.issueStatus -ne "Signed") { throw "Expected Signed, got $($done.issueStatus)" }

  $check = Invoke-Platform -Method GET -Path "/api/tables/$($docTable.id)/records/$letterId"
  $row = $check.Body | ConvertFrom-Json
  if ($row.values.issue_status -ne "Signed") { throw "Stored status not Signed" }
  Write-Host "ES1_ESIGN_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
