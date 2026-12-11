# Serves the built web app and the API on one HTTPS customer hostname.
param(
  [string]$HostName = $(if ($env:PLATFORM_PUBLIC_HOST) { $env:PLATFORM_PUBLIC_HOST } else { "platform.local" }),
  [int]$Port = $(if ($env:PLATFORM_PUBLIC_PORT) { [int]$env:PLATFORM_PUBLIC_PORT } else { 8443 })
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$frontend = Join-Path $root "frontend"
$dist = Join-Path $frontend "dist"

$env:PLATFORM_PUBLIC_HOST = $HostName
$env:PLATFORM_PUBLIC_PORT = "$Port"

Write-Host "Preparing certificate for $HostName"
& powershell -NoProfile -File (Join-Path $PSScriptRoot "prepare-customer-tls.ps1") -HostName $HostName
if ($LASTEXITCODE -ne 0) { throw "Certificate prepare failed" }

if (-not (Test-Path (Join-Path $dist "index.html"))) {
  Write-Host "Building the web app"
  Push-Location $frontend
  try {
    npm run build
    if ($LASTEXITCODE -ne 0) { throw "frontend build failed" }
  } finally {
    Pop-Location
  }
}

Write-Host "Starting HTTPS edge on https://${HostName}:${Port}"
Write-Host "API must already listen on http://127.0.0.1:8080"
Set-Location $root
node (Join-Path $PSScriptRoot "serve-customer-https.mjs")
