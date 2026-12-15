$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-form1-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$templateName = "Password reset $stamp"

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

  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $incident = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $incident) { throw "Incident table missing" }

  Write-Host "Save Password reset template"
  $saved = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/form-templates" -BodyFile (Write-JsonFile "tpl.json" @{
    name = $templateName
    values = @{
      short_description = "Password reset"
      description = "User cannot sign in; reset credentials"
      priority = "3 - Moderate"
    }
  })
  if ($saved.Code -ne 200 -and $saved.Code -ne 201) { throw "Save template failed: $($saved.Code) $($saved.Body)" }
  $template = $saved.Body | ConvertFrom-Json
  if (-not $template.id) { throw "Template missing id" }
  if ($template.values.short_description -ne "Password reset") { throw "Preset short_description missing" }
  if ($template.values.number) { throw "number must not be stored in template" }

  Write-Host "List includes template"
  $listed = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/form-templates"
  if ($listed.Code -ne 200) { throw "List templates failed: $($listed.Code)" }
  $match = @(($listed.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.id -eq $template.id } | Select-Object -First 1
  if (-not $match) { throw "Template missing on reload" }

  Write-Host "Delete template"
  $removed = Invoke-Platform -Method DELETE -Path "/api/tables/$($incident.id)/form-templates/$($template.id)"
  if ($removed.Code -ne 204 -and $removed.Code -ne 200) { throw "Delete failed: $($removed.Code)" }

  Write-Host "Source wires Apply / Save as template"
  $page = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($page -notmatch "data-form-templates") { throw "TablePage missing template bar" }
  if ($page -notmatch "Save as template") { throw "TablePage missing Save as template" }
  if ($page -notmatch "applyFormTemplate") { throw "TablePage missing applyFormTemplate" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V41__form_template.sql" -Raw
  if ($migration -notmatch "form_template") { throw "Migration missing form_template" }

  Write-Host "FORM-1 form templates live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
