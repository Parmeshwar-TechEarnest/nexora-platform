$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-cat1-" + [guid]::NewGuid().ToString("N"))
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

  Write-Host "People for reference variable"
  $people = Invoke-Platform -Method GET -Path "/api/directory/assignees"
  if ($people.Code -ne 200) { throw "Assignees failed: $($people.Code)" }
  $person = @(($people.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Select-Object -First 1
  if (-not $person) { throw "No person for REFERENCE" }

  Write-Host "Define CAT-1 variable types on item"
  $saved = Invoke-Platform -Method PUT -Path "/api/catalogs/items/$($item.id)/variables" -BodyFile (Write-JsonFile "vars.json" @{
    variables = @(
      @{ label = "Summary $stamp"; type = "TEXT"; required = $true },
      @{ label = "Priority $stamp"; type = "CHOICE"; required = $true; choices = @("Low", "High") },
      @{ label = "Contact $stamp"; type = "REFERENCE"; required = $true; referenceTable = "Person" },
      @{ label = "Urgent $stamp"; type = "BOOLEAN"; required = $false },
      @{ label = "Needed by $stamp"; type = "DATE"; required = $true }
    )
  })
  if ($saved.Code -ne 200) { throw "Save variables failed: $($saved.Code) $($saved.Body)" }
  $vars = @(($saved.Body | ConvertFrom-Json).variables)
  if ($vars.Count -ne 5) { throw "Expected 5 variables, got $($vars.Count)" }
  $types = @($vars | ForEach-Object { $_.type })
  foreach ($need in @("TEXT", "CHOICE", "REFERENCE", "BOOLEAN", "DATE")) {
    if ($types -notcontains $need) { throw "Missing type $need" }
  }
  $ref = $vars | Where-Object { $_.type -eq "REFERENCE" } | Select-Object -First 1
  if ($ref.referenceTable -ne "Person") { throw "REFERENCE missing referenceTable" }

  Write-Host "Submit request with answers"
  $needed = (Get-Date).ToString("yyyy-MM-dd")
  $submitted = Invoke-Platform -Method POST -Path "/api/catalogs/items/$($item.id)/submit" -BodyFile (Write-JsonFile "submit.json" @{
    answers = @{
      "Summary $stamp" = "Laptop loan"
      "Priority $stamp" = "High"
      "Contact $stamp" = $person.id
      "Urgent $stamp" = "true"
      "Needed by $stamp" = $needed
    }
    comment = "CAT1 proof $stamp"
  })
  if ($submitted.Code -ne 200) { throw "Submit failed: $($submitted.Code) $($submitted.Body)" }
  $result = $submitted.Body | ConvertFrom-Json
  if (-not $result.requestId) { throw "requestId missing" }

  Write-Host "Structured answers stored on request"
  $stored = Invoke-Platform -Method GET -Path "/api/catalogs/requests/$($result.requestId)/variables"
  if ($stored.Code -ne 200) { throw "Load answers failed: $($stored.Code) $($stored.Body)" }
  $answers = @(($stored.Body | ConvertFrom-Json).variables)
  $byLabel = @{}
  foreach ($row in $answers) { $byLabel[$row.label] = $row }
  if ($byLabel["Summary $stamp"].value -ne "Laptop loan") { throw "TEXT not stored" }
  if ($byLabel["Priority $stamp"].value -ne "High") { throw "CHOICE not stored" }
  if ($byLabel["Contact $stamp"].value -ne $person.id) { throw "REFERENCE not stored" }
  if ($byLabel["Urgent $stamp"].value -ne "true") { throw "BOOLEAN not stored" }
  if ($byLabel["Needed by $stamp"].value -ne $needed) { throw "DATE not stored" }

  Write-Host "Request description still flattened"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $requestTable = @(($tables.Body | ConvertFrom-Json) | ForEach-Object { $_ }) | Where-Object { $_.label -eq "Request" } | Select-Object -First 1
  if (-not $requestTable) { throw "Request table missing" }
  $record = Invoke-Platform -Method GET -Path "/api/tables/$($requestTable.id)/records/$($result.requestId)"
  if ($record.Code -ne 200) { throw "Request record failed: $($record.Code)" }
  $description = ($record.Body | ConvertFrom-Json).values.description
  if ($description -notmatch "Laptop loan") { throw "description missing TEXT" }
  if ($description -notmatch "High") { throw "description missing CHOICE" }

  Write-Host "Source wires typed catalog form"
  $form = Get-Content "$root\frontend\src\components\CatalogItemForm.tsx" -Raw
  if ($form -notmatch "data-catalog-variables") { throw "Missing catalog variables form marker" }
  if ($form -notmatch 'type="checkbox"') { throw "BOOLEAN checkbox missing" }
  if ($form -notmatch "REFERENCE") { throw "REFERENCE widget missing" }
  if ($form -notmatch 'question\.type === "DATE" \? "date"') { throw "DATE input missing" }
  $migration = Get-Content "$root\backend\src\main\resources\db\migration\V43__catalog_variables.sql" -Raw
  if ($migration -notmatch "catalog_request_answer") { throw "Migration missing catalog_request_answer" }
  if ($migration -notmatch "reference_table") { throw "Migration missing reference_table" }

  Write-Host "CAT-1 catalog variables live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
