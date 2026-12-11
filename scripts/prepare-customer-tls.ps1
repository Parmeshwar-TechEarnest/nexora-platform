# Creates a local TLS certificate for the customer hostname used by serve-customer-https.
param(
  [string]$HostName = $(if ($env:PLATFORM_PUBLIC_HOST) { $env:PLATFORM_PUBLIC_HOST } else { "platform.local" }),
  [string]$CertDir = ""
)

$ErrorActionPreference = "Stop"
if (-not $CertDir) {
  $CertDir = Join-Path (Split-Path $PSScriptRoot -Parent) "platform-certs"
}
New-Item -ItemType Directory -Force -Path $CertDir | Out-Null

$pfxPath = Join-Path $CertDir "$HostName.pfx"
$passPath = Join-Path $CertDir "$HostName.pass.txt"
$markerPath = Join-Path $CertDir "$HostName.host.txt"
$passwordText = "platform-tls-local"

if ((Test-Path $pfxPath) -and (Test-Path $passPath) -and (Test-Path $markerPath) -and ((Get-Content $markerPath -Raw).Trim() -eq $HostName)) {
  Write-Host "Using existing certificate for $HostName at $pfxPath"
  exit 0
}

Write-Host "Creating certificate for $HostName"
$cert = New-SelfSignedCertificate `
  -DnsName $HostName `
  -CertStoreLocation "Cert:\CurrentUser\My" `
  -NotAfter (Get-Date).AddYears(2) `
  -KeyExportPolicy Exportable `
  -KeySpec KeyExchange `
  -HashAlgorithm SHA256

$secure = ConvertTo-SecureString -String $passwordText -Force -AsPlainText
Export-PfxCertificate -Cert $cert -FilePath $pfxPath -Password $secure | Out-Null
Set-Content -Path $passPath -Value $passwordText -NoNewline
Set-Content -Path $markerPath -Value $HostName -NoNewline
Write-Host "Wrote $pfxPath"
Write-Host "Add a hosts line if you open a browser: 127.0.0.1  $HostName"
