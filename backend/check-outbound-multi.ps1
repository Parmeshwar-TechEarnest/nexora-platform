$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-outbound-" + [guid]::NewGuid().ToString("N"))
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
  Write-Host "Sign in as Desk admin"
  $loginFile = Write-JsonFile "login.json" '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}'
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile $loginFile
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Clear any previous outbound settings"
  $clearFile = Write-JsonFile "clear.json" '{"address":""}'
  Invoke-Platform -Method PUT -Path "/api/integration" -BodyFile $clearFile | Out-Null
  $existing = Invoke-Platform -Method GET -Path "/api/integration/endpoints"
  if ($existing.Code -eq 200 -and $existing.Body -ne "[]") {
    ($existing.Body | ConvertFrom-Json) | ForEach-Object {
      Invoke-Platform -Method DELETE -Path "/api/integration/endpoints/$($_.id)" | Out-Null
    }
  }

  Write-Host "Load Incident table"
  $tables = Invoke-Platform -Method GET -Path "/api/tables"
  $table = ($tables.Body | ConvertFrom-Json) | Where-Object { $_.label -eq "Incident" } | Select-Object -First 1
  if (-not $table) { throw "Incident table missing" }

  $people = Invoke-Platform -Method GET -Path "/api/directory/people"
  $parsedPeople = $people.Body | ConvertFrom-Json
  $openedForId = $null
  $openedForName = $null
  foreach ($candidate in $parsedPeople) {
    if ($candidate.username -eq "desk.agent") {
      $openedForId = [string]$candidate.id
      $openedForName = [string]$candidate.username
      break
    }
  }
  if (-not $openedForId) {
    $openedForId = [string]$parsedPeople[0].id
    $openedForName = [string]$parsedPeople[0].username
  }
  if (-not $openedForId) { throw "No people on Desk" }
  Write-Host "Using opened_for $openedForName $openedForId"

  Write-Host "Create incident before addresses are set"
  $createFile = Write-JsonFile "create.json" ('{"values":{"opened_for":"' + $openedForId + '","short_description":"Outbound multi proof"}}')
  $created = Invoke-Platform -Method POST -Path "/api/tables/$($table.id)/records" -BodyFile $createFile
  if ($created.Code -ne 200) { throw "Create failed: $($created.Code) $($created.Body)" }
  $record = $created.Body | ConvertFrom-Json

  $hook = Start-Job -ScriptBlock {
    $listener = [System.Net.HttpListener]::new()
    $listener.Prefixes.Add("http://127.0.0.1:18901/")
    $listener.Start()
    $ctx = $listener.GetContext()
    $reader = New-Object System.IO.StreamReader($ctx.Request.InputStream)
    $payload = $reader.ReadToEnd()
    $bytes = [Text.Encoding]::UTF8.GetBytes("{}")
    $ctx.Response.StatusCode = 200
    $ctx.Response.OutputStream.Write($bytes, 0, $bytes.Length)
    $ctx.Response.Close()
    $listener.Stop()
    $payload
  }
  Start-Sleep -Milliseconds 400

  Write-Host "Set primary and additional addresses"
  $primaryFile = Write-JsonFile "primary.json" '{"address":"http://127.0.0.1:18901/hook"}'
  $primary = Invoke-Platform -Method PUT -Path "/api/integration" -BodyFile $primaryFile
  if ($primary.Code -ne 200) { throw "Primary save failed: $($primary.Code) $($primary.Body)" }
  $endpointFile = Write-JsonFile "endpoint.json" '{"name":"PagerProof","address":"http://127.0.0.1:1/dead"}'
  $endpoint = Invoke-Platform -Method POST -Path "/api/integration/endpoints" -BodyFile $endpointFile
  if ($endpoint.Code -ne 200) { throw "Endpoint create failed: $($endpoint.Code) $($endpoint.Body)" }
  $endpointId = ($endpoint.Body | ConvertFrom-Json).id

  Write-Host "Update incident to fan out calls"
  $updateFile = Write-JsonFile "update.json" ('{"values":{"opened_for":"' + $openedForId + '","state":"Open","short_description":"Outbound multi proof cleared","description":"Proof detail"}}')
  $updated = Invoke-Platform -Method PUT -Path "/api/tables/$($table.id)/records/$($record.id)" -BodyFile $updateFile
  if ($updated.Code -ne 200) { throw "Update failed: $($updated.Code) $($updated.Body)" }

  $waited = Wait-Job -Job $hook -Timeout 15
  if (-not $waited) { throw "Primary hook did not receive a call" }
  $payload = Receive-Job -Job $hook
  if (-not $payload) { throw "Primary hook did not receive a call" }
  if ($payload -notmatch "Outbound multi proof cleared") { throw "Primary payload missing update text" }

  Write-Host "Read call results"
  $calls = Invoke-Platform -Method GET -Path "/api/integration/calls"
  if ($calls.Code -ne 200) { throw "Calls failed: $($calls.Code)" }
  if ($calls.Body -notmatch '"endpointName":"Primary"') { throw "Primary call missing" }
  if ($calls.Body -notmatch '"endpointName":"PagerProof"') { throw "PagerProof call missing" }
  if ($calls.Body -notmatch '"succeeded":true') { throw "Expected a successful call" }
  if ($calls.Body -notmatch '"succeeded":false') { throw "Expected a failed call for the dead endpoint" }

  Write-Host "Remove proof endpoint"
  $deleted = Invoke-Platform -Method DELETE -Path "/api/integration/endpoints/$endpointId"
  if ($deleted.Code -notin 200, 204) { throw "Delete failed: $($deleted.Code)" }

  Invoke-Platform -Method PUT -Path "/api/integration" -BodyFile $clearFile | Out-Null
  Write-Host "US-036 live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
  Get-Job | Where-Object { $_.State -ne "Completed" } | Stop-Job -ErrorAction SilentlyContinue
  Get-Job | Remove-Job -Force -ErrorAction SilentlyContinue
}
