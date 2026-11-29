param(
  [Parameter(Mandatory=$true)][ValidateSet('Save','Restore')][string]$Mode,
  [string]$Checkpoint,
  [string]$Database = 'municipal_hod_demo_20261128',
  [string]$UploadsPath,
  [string]$PostgresBin = 'C:\Program Files\PostgreSQL\16\bin'
)
$ErrorActionPreference = 'Stop'
if ($Database -notmatch '^municipal_hod_demo_[a-z0-9_]+$') { throw 'Only explicitly named municipal_hod_demo_ databases are supported.' }
$root = Split-Path -Parent $PSScriptRoot
$checkpointRoot = Join-Path $root '.codex-build\demo-checkpoints'
foreach ($line in Get-Content -LiteralPath (Join-Path $root '.env')) {
  if ($line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$' -and -not [Environment]::GetEnvironmentVariable($Matches[1], 'Process')) {
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
  }
}
if (!$env:DB_USERNAME -or !$env:DB_PASSWORD) { throw 'Database credentials are required in the root .env or environment.' }
$oldPgPassword = $env:PGPASSWORD
try {
  $env:PGPASSWORD = $env:DB_PASSWORD
  if ($Mode -eq 'Save') {
    if (!$UploadsPath -or !(Test-Path -LiteralPath $UploadsPath -PathType Container)) { throw 'Provide the existing demo upload folder with -UploadsPath.' }
    $connections = & (Join-Path $PostgresBin 'psql.exe') -h localhost -U $env:DB_USERNAME -d postgres -tAc "SELECT count(*) FROM pg_stat_activity WHERE datname='$Database' AND pid <> pg_backend_pid()"
    if ($LASTEXITCODE -ne 0 -or $connections.Trim() -ne '0') { throw 'Stop the demo backend and close all connections before taking a consistent checkpoint.' }
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss-ffff'
    $dir = Join-Path $checkpointRoot $stamp
    if (Test-Path -LiteralPath $dir) { throw 'Checkpoint already exists.' }
    New-Item -ItemType Directory -Path $dir -Force | Out-Null
    & (Join-Path $PostgresBin 'pg_dump.exe') -h localhost -U $env:DB_USERNAME -Fc -f (Join-Path $dir 'database.dump') $Database
    if ($LASTEXITCODE -ne 0) { throw 'Database backup failed.' }
    $dest = Join-Path $dir 'uploads'
    New-Item -ItemType Directory -Path $dest | Out-Null
    Get-ChildItem -LiteralPath $UploadsPath -Force | Copy-Item -Destination $dest -Recurse -Force
    Write-Output "Checkpoint saved: $dir"
    Write-Output 'Keep this checkpoint private; it contains demo data and uploaded files.'
  } else {
    if (!$Checkpoint) { throw 'Provide -Checkpoint with the saved checkpoint path.' }
    $resolvedRoot = [IO.Path]::GetFullPath($checkpointRoot).TrimEnd('\') + '\'
    $resolved = [IO.Path]::GetFullPath($Checkpoint)
    if (!$resolved.StartsWith($resolvedRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Checkpoint must be inside the demo checkpoint folder.' }
    $dump = Join-Path $resolved 'database.dump'; $uploads = Join-Path $resolved 'uploads'
    if (!(Test-Path -LiteralPath $dump -PathType Leaf) -or !(Test-Path -LiteralPath $uploads -PathType Container)) { throw 'Incomplete checkpoint.' }
    $newDb = 'municipal_hod_demo_restore_' + (Get-Date -Format 'yyyyMMdd_HHmmss_ffff')
    $newUploads = Join-Path $resolved ($newDb + '_uploads')
    if (Test-Path -LiteralPath $newUploads) { throw 'Restore folder already exists.' }
    & (Join-Path $PostgresBin 'createdb.exe') -h localhost -U $env:DB_USERNAME $newDb
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the new database.' }
    & (Join-Path $PostgresBin 'pg_restore.exe') -h localhost -U $env:DB_USERNAME -d $newDb --no-owner --no-acl --exit-on-error $dump
    if ($LASTEXITCODE -ne 0) { throw "Restore failed; partial database $newDb was retained for inspection." }
    New-Item -ItemType Directory -Path $newUploads | Out-Null
    Get-ChildItem -LiteralPath $uploads -Force | Copy-Item -Destination $newUploads -Recurse -Force
    Write-Output "Restored to new database: $newDb"
    Write-Output "Restored uploads: $newUploads"
    Write-Output 'The original demo database and files were not changed. Set SPRING_DATASOURCE_URL and UPLOAD_ROOT to these values when starting the backend.'
  }
} finally { $env:PGPASSWORD = $oldPgPassword }
