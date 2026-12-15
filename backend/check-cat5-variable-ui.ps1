$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat5-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$stamp = Get-Date -Format "HHmmss"
$needExtra = "Need laptop $stamp"
$reason = "Reason $stamp"
$priority = "Priority $stamp"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 8 -Compress) -NoNewline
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
  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Pick a catalog item"
  $catalogs = Invoke-Platform -Method GET -Path "/api/catalogs"
  if ($catalogs.Code -ne 200) { throw "Catalogs failed: $($catalogs.Code)" }
  $item = $null
  foreach ($catalog in @(($catalogs.Body | ConvertFrom-Json) | ForEach-Object { $_ })) {
    foreach ($row in @($catalog.items)) {
      if ($row.id) { $item = $row; break }
    }
    if ($item) { break }
  }
  if (-not $item) { throw "No catalog item found" }

  Write-Host "Define variables for hide/require policy"
  $saved = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/variables" -BodyFile (Write-JsonFile "vars.json" @{
    variables = @(
      @{ label = $needExtra; type = "CHOICE"; required = $true; choices = @("No", "Yes") },
      @{ label = $reason; type = "TEXT"; required = $false },
      @{ label = $priority; type = "CHOICE"; required = $false; choices = @("Low", "High") }
    )
  })
  if ($saved.Code -ne 200) { throw "Save variables failed: $($saved.Code) $($saved.Body)" }

  Write-Host "Clear attached variable sets so only item vars apply"
  $clearedSets = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/variable-sets" -BodyFile (Write-JsonFile "sets.json" @{
    setIds = @()
  })
  if ($clearedSets.Code -ne 200) { throw "Clear sets failed: $($clearedSets.Code) $($clearedSets.Body)" }

  Write-Host "Policy: when Need laptop is Yes, require Reason"
  $requirePolicy = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/ui-policies" -BodyFile (Write-JsonFile "require.json" @{
    whenField = $needExtra
    whenValue = "Yes"
    thenField = $reason
    effect = "REQUIRE"
  })
  if ($requirePolicy.Code -ne 200) { throw "Require policy failed: $($requirePolicy.Code) $($requirePolicy.Body)" }

  Write-Host "Policy: when Need laptop is No, hide Reason"
  $hidePolicy = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/ui-policies" -BodyFile (Write-JsonFile "hide.json" @{
    whenField = $needExtra
    whenValue = "No"
    thenField = $reason
    effect = "HIDE"
  })
  if ($hidePolicy.Code -ne 200) { throw "Hide policy failed: $($hidePolicy.Code) $($hidePolicy.Body)" }

  Write-Host "Client script: when Priority is High, make Reason mandatory"
  $script = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/client-scripts" -BodyFile (Write-JsonFile "script.json" @{
    name = "CAT5 priority $stamp"
    whenType = "ON_CHANGE"
    fieldName = $priority
    script = "if (g_form.getValue('$priority') === 'High') { g_form.setMandatory('$reason', true); } else { g_form.setMandatory('$reason', false); }"
  })
  if ($script.Code -ne 200) { throw "Client script failed: $($script.Code) $($script.Body)" }

  Write-Host "List policies and scripts"
  $listed = Invoke-Platform -Method GET -Path "/api/catalogs/items/$($item.id)/ui-policies"
  if ($listed.Code -ne 200) { throw "List policies failed: $($listed.Code)" }
  $policyRows = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if ($policyRows.Count -lt 2) { throw "Expected at least 2 policies, got $($policyRows.Count)" }

  $scripts = Invoke-Platform -Method GET -Path "/api/catalogs/items/$($item.id)/client-scripts"
  if ($scripts.Code -ne 200) { throw "List scripts failed: $($scripts.Code)" }
  $scriptRows = @(($scripts.Body | ConvertFrom-Json) | ForEach-Object { $_ })
  if ($scriptRows.Count -lt 1) { throw "Expected at least 1 client script" }

  Write-Host "Submit with Need=No omits Reason (hidden) — must succeed"
  $hideAnswers = @{}
  $hideAnswers[$needExtra] = "No"
  $hideAnswers[$priority] = "Low"
  $hiddenOk = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit-hide.json" @{
    answers = $hideAnswers
    comment = "CAT5 hide $stamp"
  })
  if ($hiddenOk.Code -ne 200) { throw "Hidden submit failed: $($hiddenOk.Code) $($hiddenOk.Body)" }

  Write-Host "Submit with Need=Yes without Reason — must 400"
  $missingAnswers = @{}
  $missingAnswers[$needExtra] = "Yes"
  $missingAnswers[$priority] = "Low"
  $missing = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit-missing.json" @{
    answers = $missingAnswers
    comment = "CAT5 missing $stamp"
  })
  if ($missing.Code -ne 400) { throw "Expected 400 for required Reason, got $($missing.Code) $($missing.Body)" }
  if ($missing.Body -notmatch [regex]::Escape($reason)) { throw "Expected Reason in error: $($missing.Body)" }

  Write-Host "Submit with Need=Yes and Reason — must succeed"
  $okAnswers = @{}
  $okAnswers[$needExtra] = "Yes"
  $okAnswers[$reason] = "Loaner for travel"
  $okAnswers[$priority] = "High"
  $ok = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit-ok.json" @{
    answers = $okAnswers
    comment = "CAT5 require $stamp"
  })
  if ($ok.Code -ne 200) { throw "Required submit failed: $($ok.Code) $($ok.Body)" }
  $result = $ok.Body | ConvertFrom-Json
  if (-not $result.requestId) { throw "requestId missing" }

  $answers = Invoke-Platform -Method GET -Path "/api/catalogs/requests/$($result.requestId)/variables"
  if ($answers.Code -ne 200) { throw "Answers failed: $($answers.Code)" }
  $stored = @(($answers.Body | ConvertFrom-Json).variables)
  $labels = @($stored | ForEach-Object { $_.label })
  if ($labels -notcontains $reason) { throw "Stored answers missing Reason" }
  if ($labels -notcontains $needExtra) { throw "Stored answers missing Need laptop" }

  Write-Host "CAT-5 OK"
}
catch {
  Write-Host "CAT-5 FAILED: $_"
  exit 1
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
