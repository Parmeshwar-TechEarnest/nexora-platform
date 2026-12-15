$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-es3-" + [guid]::NewGuid().ToString("N"))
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

  Write-Host "Configure DocuSign adapter shell"
  $cfg = Invoke-Platform -Method PUT -Path "/api/esign/config" -BodyFile (Write-JsonFile "cfg.json" (@{
    provider = "DocuSign"
    docusignAccountId = "acct-es3-demo"
    docusignBaseUrl = "https://demo.docusign.net"
    docusignIntegrationKey = "integ-key-es3-proof"
  } | ConvertTo-Json -Compress))
  if ($cfg.Code -ne 200) { throw "Config save failed: $($cfg.Code) $($cfg.Body)" }
  $saved = $cfg.Body | ConvertFrom-Json
  if ($saved.provider -ne "DocuSign") { throw "Provider not DocuSign" }
  if (-not $saved.docusignReady) { throw "DocuSign should be ready" }
  if ($saved.docusignIntegrationKeyMasked -notmatch "\*\*\*\*") { throw "Key should be masked" }
  Write-Host "CONFIG_OK ready=$($saved.docusignReady) masked=$($saved.docusignIntegrationKeyMasked)"

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "Tables failed" }
  $all = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  $docTable = $all | Where-Object { $_.label -eq "Generated document" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $caseTable = $all | Where-Object { $_.label -eq "HR case" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  $templateTable = $all | Where-Object { $_.label -eq "Document template" -and $_.applicationName -eq "HR Service Delivery" } | Select-Object -First 1
  if (-not $docTable -or -not $caseTable -or -not $templateTable) { throw "HR letter tables missing" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.username -eq "desk.employee" } | Select-Object -First 1
  if (-not $person) {
    $created = Invoke-Platform -Method POST -Path "/api/directory/people" -BodyFile (Write-JsonFile "emp-person.json" '{"displayName":"Desk Employee","email":"employee@desk.live","username":"desk.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}')
    if ($created.Code -ne 200 -and $created.Code -ne 201) { throw "Create desk.employee failed: $($created.Code) $($created.Body)" }
    $person = $created.Body | ConvertFrom-Json
  }

  $cases = Invoke-Platform -Method GET -Path "/api/tables/$($caseTable.id)/records"
  $case = @(($cases.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { -not $_.values.parent } | Select-Object -First 1
  if (-not $case) { throw "No parent HR case" }
  $templates = Invoke-Platform -Method GET -Path "/api/tables/$($templateTable.id)/records"
  $template = @(($templates.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $template) { throw "No template" }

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
  if ($send.Code -ne 200) { throw "DocuSign send failed: $($send.Code) $($send.Body)" }
  $sent = $send.Body | ConvertFrom-Json
  if ($sent.provider -ne "DocuSign") { throw "Expected provider DocuSign, got $($sent.provider)" }
  if ($sent.envelopeId -notlike "docusign-*") { throw "Expected docusign- envelope id: $($sent.envelopeId)" }
  if (-not $sent.outbound) { throw "Missing outbound shape" }
  if ($sent.outbound.provider -ne "DocuSign") { throw "Outbound provider mismatch" }
  if ($sent.outbound.oauth -ne "not_configured") { throw "Expected oauth=not_configured shell" }
  if ($sent.outbound.path -notmatch "/restapi/v2.1/accounts/acct-es3-demo/envelopes") { throw "Unexpected path: $($sent.outbound.path)" }
  if (-not $sent.outbound.envelopeDefinition) { throw "Missing envelopeDefinition" }
  if (-not $sent.outbound.envelopeDefinition.documents) { throw "Missing documents in shape" }
  if (-not $sent.outbound.envelopeDefinition.recipients.signers) { throw "Missing signers in shape" }
  Write-Host "DOCUSIGN_SEND_OK envelope=$($sent.envelopeId) path=$($sent.outbound.path)"

  Write-Host "Restore Stub provider"
  $restore = Invoke-Platform -Method PUT -Path "/api/esign/config" -BodyFile (Write-JsonFile "stub.json" '{"provider":"Stub"}')
  if ($restore.Code -ne 200) { throw "Restore Stub failed: $($restore.Code) $($restore.Body)" }
  Write-Host "ES3_ESIGN_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
