$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-form3-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"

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

  Write-Host "Load form sections"
  $form = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)/form"
  if ($form.Code -ne 200) { throw "Form failed: $($form.Code)" }
  $layout = $form.Body | ConvertFrom-Json
  $sections = @($layout.sections)
  if ($sections.Count -lt 1) { throw "Need a section" }
  $first = $sections[0]
  $note = "FORM3 annotation $stamp"

  Write-Host "Save section annotation"
  $saved = Invoke-Platform -Method PUT -Path "/api/tables/$($incident.id)/form" -BodyFile (Write-JsonFile "form.json" @{
    sections = @(
      @{
        name = $first.name
        fields = @($first.fields)
        annotation = $note
      }
    ) + @($sections | Select-Object -Skip 1 | ForEach-Object {
      @{ name = $_.name; fields = @($_.fields); annotation = $_.annotation }
    })
  })
  if ($saved.Code -ne 200) { throw "Save form failed: $($saved.Code) $($saved.Body)" }
  $again = ($saved.Body | ConvertFrom-Json).sections[0]
  if ($again.annotation -ne $note) { throw "Annotation not persisted" }

  Write-Host "Add field with help text"
  $fieldLabel = "Form3 Tip $stamp"
  $added = Invoke-Platform -Method POST -Path "/api/tables/$($incident.id)/fields" -BodyFile (Write-JsonFile "field.json" @{
    fields = @(
      @{
        label = $fieldLabel
        type = "TEXT"
        required = $false
        helpText = "Tip for agents $stamp"
      }
    )
  })
  if ($added.Code -ne 200) { throw "Add field failed: $($added.Code) $($added.Body)" }
  $detail = Invoke-Platform -Method GET -Path "/api/tables/$($incident.id)"
  $match = @(($detail.Body | ConvertFrom-Json).fields) | Where-Object { $_.label -eq $fieldLabel } | Select-Object -First 1
  if (-not $match) { throw "New field missing" }
  if ($match.helpText -ne "Tip for agents $stamp") { throw "helpText not returned" }

  Write-Host "Source wires reasons + coexistence hooks"
  $page = Get-Content "$root\frontend\src\pages\TablePage.tsx" -Raw
  if ($page -notmatch "data-readonly-reason") { throw "Missing read-only reason UI" }
  if ($page -notmatch "data-section-annotation") { throw "Missing section annotation UI" }
  if ($page -notmatch "data-field-annotation") { throw "Missing field annotation UI" }
  if ($page -notmatch "setDisplay") { throw "Missing g_form.setDisplay coexistence" }
  if ($page -notmatch "fieldReadOnly\(field.name\)") { throw "Template/edit coexistence missing" }
  $scripts = Get-Content "$root\frontend\src\clientScripts.ts" -Raw
  if ($scripts -notmatch "setMandatory") { throw "Client script API missing setMandatory" }

  Write-Host "FORM-3 annotations + policy UX live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
