# Registers a daily Windows task that runs backup-platform.ps1.
# Put database credentials in C:\Users\ParmeshwarSuryawansh\platform-backups\backup-env.ps1
# (that file stays outside the repository).

$ErrorActionPreference = "Stop"

$backupDir = "C:\Users\ParmeshwarSuryawansh\platform-backups"
$envFile = Join-Path $backupDir "backup-env.ps1"
$backupScript = Join-Path $PSScriptRoot "backup-platform.ps1"
$wrapper = Join-Path $backupDir "run-backup.ps1"
$taskName = "PlatformDatabaseBackup"

New-Item -ItemType Directory -Force -Path $backupDir | Out-Null

if (-not (Test-Path -LiteralPath $envFile)) {
	@"
# Filled in once on this machine. Keep this file outside the repository.
`$env:PLATFORM_DB_USER = "platform"
`$env:PLATFORM_DB_PASSWORD = "CHANGE_ME"
`$env:PLATFORM_DB_PORT = "5433"
`$env:PLATFORM_DB_NAME = "platform"
`$env:PLATFORM_BACKUP_DIR = "$backupDir"
"@ | Set-Content -LiteralPath $envFile -Encoding UTF8
	Write-Host "Created $envFile — set PLATFORM_DB_PASSWORD there before the first scheduled run."
}

@"
`$ErrorActionPreference = "Stop"
. "$envFile"
& "$backupScript"
"@ | Set-Content -LiteralPath $wrapper -Encoding UTF8

$action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$wrapper`""
$trigger = New-ScheduledTaskTrigger -Daily -At 2:15AM
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
Write-Host "SCHEDULED $taskName daily at 02:15"
Get-ScheduledTask -TaskName $taskName | Format-List TaskName, State
