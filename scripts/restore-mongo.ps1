# ==============================================================================
# [PART D - DATA RESTORE] OliveConnect MongoDB Restore Script (Windows)
# Usage: ./scripts/restore-mongo.ps1 -ArchivePath .\backups\oliveconnect-....archive.gz
# Supports BOTH local Docker MongoDB and shared Atlas (when MONGODB_URI is set).
# ==============================================================================
param(
    [Parameter(Mandatory = $true)]
    [string]$ArchivePath
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $ArchivePath)) { throw "Backup file not found: $ArchivePath" }

$RepoRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $RepoRoot ".env.prod"
$MongoUser = "oliveconnect"
$MongoPass = "oliveconnect_prod_password_change_me"
$MongoUri = ""

if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match "^MONGO_USER=(.+)$") { $MongoUser = $Matches[1].Trim() }
        if ($_ -match "^MONGO_PASSWORD=(.+)$") { $MongoPass = $Matches[1].Trim() }
        if ($_ -match "^MONGODB_URI=(.+)$") { $MongoUri = $Matches[1].Trim() }
    }
}

$ResolvedArchive = (Resolve-Path $ArchivePath).Path
$ArchiveDir = Split-Path -Parent $ResolvedArchive
$ArchiveName = Split-Path -Leaf $ResolvedArchive

if ($MongoUri) {
    Write-Host "Restoring $ResolvedArchive into shared MongoDB (MONGODB_URI) ..."
    docker run --rm -v "${ArchiveDir}:/backups:ro" mongo:7 mongorestore `
        --uri="$MongoUri" `
        --drop `
        --archive="/backups/$ArchiveName" `
        --gzip
    if ($LASTEXITCODE -ne 0) { throw "mongorestore failed against MONGODB_URI." }
} else {
    Write-Host "Restoring $ResolvedArchive into oliveconnect-prod-mongo ..."
    docker cp $ResolvedArchive oliveconnect-prod-mongo:/tmp/restore.archive.gz
    docker exec oliveconnect-prod-mongo mongorestore `
        --username $MongoUser `
        --password $MongoPass `
        --authenticationDatabase admin `
        --drop `
        --archive=/tmp/restore.archive.gz `
        --gzip
    if ($LASTEXITCODE -ne 0) { throw "mongorestore failed." }
    docker exec oliveconnect-prod-mongo rm -f /tmp/restore.archive.gz
}

Write-Host "Restore complete."
