$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-form2-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"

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

  Write-Host "Form layout has dictionary sections"
  $form = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/form"
  if ($form.Code -ne 200) { throw "Form layout failed: $($form.Code) $($form.Body)" }
  $layout = $form.Body | ConvertFrom-Json
  if (-not @($layout.sections).Count) { throw "Form has no sections" }
  $first = @($layout.sections)[0]
  if (-not $first.name) { throw "Section missing name" }
  if (-not @($first.fields).Count) { throw "Section missing fields" }

  Write-Host "Related lists available for dedicated tabs"
  $related = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/related-lists"
  if ($related.Code -ne 200) { throw "Related lists failed: $($related.Code)" }

  Write-Host "Source wires unified form workspace tabs"
  $page = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($page -notmatch "data-form-workspace-tabs") { throw "TablePage missing workspace tabs" }
  if ($page -notmatch "data-form-related-panel") { throw "TablePage missing related panel" }
  if ($page -notmatch "form-workspace") { throw "TablePage missing form workspace" }
  if ($page -notmatch "open=") { throw "Related open link missing" }
  $shell = Get-Content "$root\frontend\src\components\RecordFormShell.tsx" -Raw
  if ($shell -notmatch "data-form-section") { throw "RecordFormSection missing section marker" }

  Write-Host "FORM-2 form sections + related tabs live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
