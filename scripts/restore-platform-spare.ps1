# Restores a dump into a spare database on the same PostgreSQL host.
# Required environment: PLATFORM_DB_USER, PLATFORM_DB_PASSWORD
# Required argument: path to a .dump file from backup-platform.ps1
# Optional: PLATFORM_DB_PORT (default 5433), PLATFORM_SPARE_DB_NAME (default platform_spare)

param(
	[Parameter(Mandatory = $true)]
	[string]$DumpFile
)

$ErrorActionPreference = "Stop"

$user = $env:PLATFORM_DB_USER
$password = $env:PLATFORM_DB_PASSWORD
$port = if ($env:PLATFORM_DB_PORT) { $env:PLATFORM_DB_PORT } else { "5433" }
$spare = if ($env:PLATFORM_SPARE_DB_NAME) { $env:PLATFORM_SPARE_DB_NAME } else { "platform_spare" }
$pgBin = if ($env:PLATFORM_PG_BIN) { $env:PLATFORM_PG_BIN } else { "C:\Program Files\PostgreSQL\16\bin" }

if ([string]::IsNullOrWhiteSpace($user)) {
	Write-Error "Set PLATFORM_DB_USER before running the restore"
}
if ([string]::IsNullOrWhiteSpace($password)) {
	Write-Error "Set PLATFORM_DB_PASSWORD before running the restore"
}
if ($spare -eq "platform") {
	Write-Error "PLATFORM_SPARE_DB_NAME must be a spare name. The live database name stays platform."
}
if (-not (Test-Path -LiteralPath $DumpFile)) {
	Write-Error "Dump file not found: $DumpFile"
}

$psql = Join-Path $pgBin "psql.exe"
$createdb = Join-Path $pgBin "createdb.exe"
$dropdb = Join-Path $pgBin "dropdb.exe"
$pgRestore = Join-Path $pgBin "pg_restore.exe"

$env:PGPASSWORD = $password
try {
	$exists = & $psql -h localhost -p $port -U $user -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$spare'"
	if ($exists -eq "1") {
		& $dropdb -h localhost -p $port -U $user --if-exists $spare
		if ($LASTEXITCODE -ne 0) {
			Write-Error "dropdb failed with exit code $LASTEXITCODE"
		}
	}
	& $createdb -h localhost -p $port -U $user -O $user $spare
	if ($LASTEXITCODE -ne 0) {
		Write-Error "createdb failed with exit code $LASTEXITCODE"
	}
	& $pgRestore -h localhost -p $port -U $user -d $spare --no-owner --role=$user $DumpFile
	# pg_restore can return 1 with warnings; treat only hard failures as fatal when the schema table is missing
	$versionRows = & $psql -h localhost -p $port -U $user -d $spare -tAc "SELECT COUNT(*) FROM flyway_schema_history"
	if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($versionRows)) {
		Write-Error "Restore did not leave a readable flyway_schema_history table"
	}
	$instances = & $psql -h localhost -p $port -U $user -d $spare -tAc "SELECT COUNT(*) FROM customer_instance"
	Write-Host "SPARE $spare flyway_rows=$versionRows instances=$instances"
} finally {
	Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}

Write-Host "RESTORE OK $spare"
