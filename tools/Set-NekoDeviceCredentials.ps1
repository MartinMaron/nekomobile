# Provision a debuggable Neko Mobile installation from the NEKO_* variables.
[CmdletBinding()]
param([string]$Serial, [string]$Adb = "adb")

$ErrorActionPreference = 'Stop'
$device = @()
if ($Serial) { $device = @('-s', $Serial) }
$settings = [ordered]@{}
foreach ($entry in @{user='NEKO_FTP_USER'; password='NEKO_FTP_PASSWORD'; token='NEKO_SONTEX_TOKEN'}.GetEnumerator()) {
    $value = [Environment]::GetEnvironmentVariable($entry.Value)
    if ([string]::IsNullOrEmpty($value)) { $value = [Environment]::GetEnvironmentVariable($entry.Value, 'User') }
    if ([string]::IsNullOrEmpty($value)) { throw "Umgebungsvariable $($entry.Value) fehlt." }
    $settings[$entry.Key] = $value
}

$nekoToken = [Environment]::GetEnvironmentVariable('NEKO_API_TOKEN')
if ([string]::IsNullOrEmpty($nekoToken)) { $nekoToken = [Environment]::GetEnvironmentVariable('NEKO_API_TOKEN', 'User') }
if (![string]::IsNullOrEmpty($nekoToken)) { $settings['nekoApiToken'] = $nekoToken }

# Send via stdin. A complete private file is published atomically for startup import.
$OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$remote = "run-as de.eneko.nekomobile sh -c 'umask 077 && mkdir -p no_backup && cat > no_backup/credentials.pending && mv no_backup/credentials.pending no_backup/credentials.import'"
($settings | ConvertTo-Json -Compress) | & $Adb @device shell -T $remote
if ($LASTEXITCODE -ne 0) { throw 'Einrichtung fehlgeschlagen. Debug-App und Geräteauswahl prüfen.' }
Write-Output 'Zugangsdaten zur Übernahme bereit. Neko Mobile neu starten.'
