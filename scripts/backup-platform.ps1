# Writes a PostgreSQL dump outside the database data directory.
# Required environment: PLATFORM_DB_USER, PLATFORM_DB_PASSWORD
# Optional: PLATFORM_DB_PORT (default 5433), PLATFORM_DB_NAME (default platform),
#           PLATFORM_BACKUP_DIR (default C:\Users\ParmeshwarSuryawansh\platform-backups)

$ErrorActionPreference = "Stop"

$user = $env:PLATFORM_DB_USER
$password = $env:PLATFORM_DB_PASSWORD
$port = if ($env:PLATFORM_DB_PORT) { $env:PLATFORM_DB_PORT } else { "5433" }
$name = if ($env:PLATFORM_DB_NAME) { $env:PLATFORM_DB_NAME } else { "platform" }
$backupDir = if ($env:PLATFORM_BACKUP_DIR) { $env:PLATFORM_BACKUP_DIR } else { "C:\Users\ParmeshwarSuryawansh\platform-backups" }
$pgBin = if ($env:PLATFORM_PG_BIN) { $env:PLATFORM_PG_BIN } else { "C:\Program Files\PostgreSQL\16\bin" }

if ([string]::IsNullOrWhiteSpace($user)) {
	Write-Error "Set PLATFORM_DB_USER before running the backup"
}
if ([string]::IsNullOrWhiteSpace($password)) {
	Write-Error "Set PLATFORM_DB_PASSWORD before running the backup"
}

$dataDir = "C:\Users\ParmeshwarSuryawansh\platform-live-pg"
$fullBackup = [System.IO.Path]::GetFullPath($backupDir)
$fullData = [System.IO.Path]::GetFullPath($dataDir)
if ($fullBackup.StartsWith($fullData, [System.StringComparison]::OrdinalIgnoreCase)) {
	Write-Error "PLATFORM_BACKUP_DIR must be outside the database data directory ($dataDir)"
}

New-Item -ItemType Directory -Force -Path $backupDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$target = Join-Path $backupDir "platform-$stamp.dump"

$env:PGPASSWORD = $password
try {
	& (Join-Path $pgBin "pg_dump.exe") -h localhost -p $port -U $user -d $name -Fc -f $target
	if ($LASTEXITCODE -ne 0) {
		Write-Error "pg_dump failed with exit code $LASTEXITCODE"
	}
} finally {
	Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}

Write-Host "BACKUP $target"
Write-Output $target
