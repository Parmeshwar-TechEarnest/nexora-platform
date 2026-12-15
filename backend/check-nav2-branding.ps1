$ErrorActionPreference = "Stop"
$base = "https://localhost:5173"
$work = Join-Path $env:TEMP ("platform-nav2-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work | Out-Null
$jar = Join-Path $work "cookies.jar"
$root = "c:\Users\ParmeshwarSuryawansh\ServiceNowRepo"
$stamp = Get-Date -Format "HHmmss"
$logo = "Nav2Logo$stamp"
$color = "#0f766e"
$banner = "NAV-2 banner $stamp"
$defaultHome = "/catalog"

function Write-JsonFile([string]$Name, [object]$Object) {
  $path = Join-Path $work $Name
  Set-Content -Path $path -Value ($Object | ConvertTo-Json -Depth 5 -Compress) -NoNewline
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
  Write-Host "Public branding for desk_live"
  $public = Invoke-Platform -Method GET -Path "/api/branding?instance=desk_live"
  if ($public.Code -ne 200) { throw "Public branding failed: $($public.Code) $($public.Body)" }
  $before = $public.Body | ConvertFrom-Json
  if (-not $before.logoText) { throw "Public branding missing logoText" }

  Write-Host "Sign in as Desk admin"
  $login = Invoke-Platform -Method POST -Path "/api/auth/login" -BodyFile (Write-JsonFile "login.json" @{
    instanceSlug = "desk_live"
    username = "desk.admin"
    password = "harbor12345"
  })
  if ($login.Code -ne 200) { throw "Login failed: $($login.Code) $($login.Body)" }

  Write-Host "Save instance branding"
  $saved = Invoke-Platform -Method PUT -Path "/api/branding" -BodyFile (Write-JsonFile "branding.json" @{
    logoText = $logo
    primaryColor = $color
    loginBanner = $banner
    defaultHome = $defaultHome
  })
  if ($saved.Code -ne 200) { throw "Save branding failed: $($saved.Code) $($saved.Body)" }
  $brand = $saved.Body | ConvertFrom-Json
  if ($brand.logoText -ne $logo) { throw "Saved logo mismatch" }
  if ($brand.primaryColor -ne $color) { throw "Saved color mismatch" }
  if ($brand.loginBanner -ne $banner) { throw "Saved banner mismatch" }
  if ($brand.defaultHome -ne $defaultHome) { throw "Saved default home mismatch" }

  Write-Host "Authenticated branding matches"
  $auth = Invoke-Platform -Method GET -Path "/api/branding"
  if ($auth.Code -ne 200) { throw "Auth branding failed: $($auth.Code)" }
  $again = $auth.Body | ConvertFrom-Json
  if ($again.logoText -ne $logo) { throw "Auth branding logo mismatch" }

  Write-Host "Public branding reflects save"
  $public2 = Invoke-Platform -Method GET -Path "/api/branding?instance=desk_live"
  if ($public2.Code -ne 200) { throw "Public branding after save failed" }
  $pub = $public2.Body | ConvertFrom-Json
  if ($pub.logoText -ne $logo) { throw "Public logo not updated" }
  if ($pub.loginBanner -ne $banner) { throw "Public banner not updated" }

  Write-Host "Branding admin route"
  $page = & curl.exe -k -s -o NUL -w "%{http_code}" "$base/admin/branding"
  if ($page -ne "200") { throw "Branding route returned $page" }

  Write-Host "Source wires login + shell"
  $loginSrc = Get-Content "$root\frontend\src\pages\LoginPage.tsx" -Raw
  if ($loginSrc -notmatch "fetchBranding") { throw "LoginPage missing branding fetch" }
  if ($loginSrc -notmatch "data-login-banner") { throw "LoginPage missing banner marker" }
  $shell = Get-Content "$root\frontend\src\components\AppShell.tsx" -Raw
  if ($shell -notmatch "data-brand-logo") { throw "AppShell missing brand logo marker" }
  if ($shell -notmatch "applyBrandingToDocument") { throw "AppShell missing color apply" }
  $app = Get-Content "$root\frontend\src\App.tsx" -Raw
  if ($app -notmatch "resolveDefaultHome") { throw "App missing default home" }
  if ($app -notmatch "/admin/branding") { throw "App missing branding route" }

  Write-Host "Restore prior branding logo text (keep instance usable)"
  $restore = Invoke-Platform -Method PUT -Path "/api/branding" -BodyFile (Write-JsonFile "restore.json" @{
    logoText = $(if ($before.logoText) { $before.logoText } else { "Nexora" })
    primaryColor = $(if ($before.primaryColor) { $before.primaryColor } else { "#1d4ed8" })
    loginBanner = $(if ($null -ne $before.loginBanner) { $before.loginBanner } else { "" })
    defaultHome = $(if ($null -ne $before.defaultHome) { $before.defaultHome } else { "" })
  })
  if ($restore.Code -ne 200) { throw "Restore branding failed: $($restore.Code) $($restore.Body)" }

  Write-Host "NAV-2 instance branding live proof OK"
}
finally {
  Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
