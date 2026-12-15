$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-b8-" + [guid]::NewGuid().ToString("N"))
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

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  if ($tables.Code -ne 200) { throw "List tables failed: $($tables.Code)" }
  $all = $tables.Body | ConvertFrom-Json
  $incident = $all | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) {
    $incident = $all | Where-Object { $_.extendsTask -eq $true } | Select-Object -First 1
  }
  if (-not $incident) { throw "No task table found for client script proof" }
  $tableId = $incident.id
  Write-Host "TABLE=$tableId label=$($incident.label)"

  $detail = Invoke-Platform -Method GET -Path "/api/tables/$tableId"
  $fields = ($detail.Body | ConvertFrom-Json).fields
  $changeField = ($fields | Where-Object { $_.name -eq "priority" -or $_.type -eq "CHOICE" } | Select-Object -First 1)
  if (-not $changeField) {
    $changeField = ($fields | Where-Object { $_.type -ne "JOURNAL" } | Select-Object -First 1)
  }
  if (-not $changeField) { throw "No field for onChange script" }
  $fieldName = $changeField.name
  Write-Host "FIELD=$fieldName"

  $targetField = ($fields | Where-Object { $_.name -eq "short_description" } | Select-Object -First 1)
  if (-not $targetField) {
    $targetField = ($fields | Where-Object { $_.type -eq "TEXT" -and $_.name -ne $fieldName } | Select-Object -First 1)
  }
  if (-not $targetField) { $targetField = $changeField }
  $targetName = $targetField.name
  Write-Host "TARGET=$targetName"

  $stamp = Get-Date -Format "HHmmss"
  $changeScript = "g_form.setValue('$targetName', 'scripted-' + g_form.getValue(control));"
  $onChange = Invoke-Platform -Method POST -Path "/api/tables/$tableId/client-scripts" -BodyFile (Write-JsonFile "onchange.json" (@{
    name = "B8 set on change $stamp"
    whenType = "ON_CHANGE"
    fieldName = $fieldName
    script = $changeScript
    active = $true
  } | ConvertTo-Json -Compress))
  if ($onChange.Code -ne 200) { throw "Create onChange failed: $($onChange.Code) $($onChange.Body)" }
  $changeRow = $onChange.Body | ConvertFrom-Json
  if ($changeRow.whenType -ne "ON_CHANGE") { throw "Expected ON_CHANGE" }
  Write-Host "ON_CHANGE=$($changeRow.id)"

  $submitScript = "if (!g_form.getValue('$targetName')) { g_form.addErrorMessage('Required by script'); return false; }"
  $onSubmit = Invoke-Platform -Method POST -Path "/api/tables/$tableId/client-scripts" -BodyFile (Write-JsonFile "onsubmit.json" (@{
    name = "B8 block empty short $stamp"
    whenType = "ON_SUBMIT"
    script = $submitScript
    active = $true
  } | ConvertTo-Json -Compress))
  if ($onSubmit.Code -ne 200) { throw "Create onSubmit failed: $($onSubmit.Code) $($onSubmit.Body)" }
  Write-Host "ON_SUBMIT=$(($onSubmit.Body | ConvertFrom-Json).id)"

  $blocked = Invoke-Platform -Method POST -Path "/api/tables/$tableId/client-scripts" -BodyFile (Write-JsonFile "blocked.json" (@{
    name = "B8 blocked $stamp"
    whenType = "ON_LOAD"
    script = "fetch('/api/auth/me')"
    active = $true
  } | ConvertTo-Json -Compress))
  if ($blocked.Code -ne 400) { throw "Expected blocked script HTTP 400, got $($blocked.Code) $($blocked.Body)" }
  Write-Host "BLOCKED_OK"

  $listed = Invoke-Platform -Method GET -Path "/api/tables/$tableId/client-scripts"
  if ($listed.Code -ne 200) { throw "List scripts failed: $($listed.Code)" }
  $scripts = $listed.Body | ConvertFrom-Json
  $foundChange = $scripts | Where-Object { $_.id -eq $changeRow.id } | Select-Object -First 1
  if (-not $foundChange) { throw "Created onChange script missing from list" }
  Write-Host "LISTED=$($scripts.Count)"
  Write-Host "B8_CLIENT_SCRIPTS_OK"
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
