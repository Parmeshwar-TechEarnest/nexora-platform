$ErrorActionPreference = "Stop"
$hostName = "platform.local"
$port = 8443
$base = "https://${hostName}:${port}"
$resolve = "${hostName}:${port}:127.0.0.1"
$work = Join-Path $env:TEMP ("platform-customer-tls-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$loginFile = Join-Path $work "login.json"
Set-Content -Path $loginFile -Value '{"instanceSlug":"desk_live","username":"desk.admin","password":"harbor12345"}' -NoNewline

try {
  Write-Host "Health on customer HTTPS hostname"
  $health = & curl.exe -k --resolve $resolve -s -w "`n%{http_code}" "$base/api/health"
  $healthCode = [int](($health -split "`n")[-1])
  $healthBody = (($health -split "`n")[0..([Math]::Max(0, ($health -split "`n").Length - 2))] -join "`n").Trim()
  if ($healthCode -ne 200) { throw "Health failed: $healthCode $healthBody" }
  if ($healthBody -notmatch '"status":"up"') { throw "Unexpected health body: $healthBody" }

  Write-Host "Web app index on the same host"
  $page = & curl.exe -k --resolve $resolve -s -o NUL -w "%{http_code}" "$base/"
  if ($page -ne "200") { throw "Index failed: $page" }

  Write-Host "Sign-in sets a Secure session cookie on that host"
  $login = & curl.exe -k --resolve $resolve -s -c $jar -b $jar -H "Content-Type: application/json" -w "`n%{http_code}" -X POST "$base/api/auth/login" --data-binary "@$loginFile"
  $loginCode = [int](($login -split "`n")[-1])
  if ($loginCode -ne 200) { throw "Login failed: $loginCode $login" }
  $cookie = Get-Content $jar -Raw
  if ($cookie -notmatch "JSESSIONID") { throw "Session cookie missing" }
  if ($cookie -notmatch "`tTRUE`t") { throw "Session cookie is not marked Secure" }

  Write-Host "Authenticated call through the same host"
  $meRaw = & curl.exe -k --resolve $resolve -s -c $jar -b $jar -w "`n%{http_code}" "$base/api/auth/me"
  $meLines = @($meRaw)
  if ($meRaw -is [string]) { $meLines = $meRaw -split "`n" }
  $meCode = [int]$meLines[-1]
  $meBody = ($meLines[0..([Math]::Max(0, $meLines.Length - 2))] -join "`n").Trim()
  if ($meCode -ne 200) { throw "Me failed: $meCode $meBody" }
  if ($meBody -notmatch "desk.admin") { throw "Unexpected me body: $meBody" }

  Write-Host "US-060 live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
