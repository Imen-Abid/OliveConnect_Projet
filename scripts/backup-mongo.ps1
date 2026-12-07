# ==============================================================================
# [PART D - DATA BACKUP] OliveConnect MongoDB Backup Script (Windows)
# Supports BOTH:
#   - Local Docker MongoDB container (oliveconnect-prod-mongo)
#   - Shared MongoDB Atlas (when MONGODB_URI is set in .env.prod)
# Creates a gzipped mongodump archive in ./backups/ and keeps the 7 latest.
# ==============================================================================
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $RepoRoot ".env.prod"
$BackupDir = Join-Path $RepoRoot "backups"
New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null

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

$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$FileName = "oliveconnect-$Timestamp.archive.gz"
$ArchiveFile = Join-Path $BackupDir $FileName

if ($MongoUri) {
    Write-Host "Backing up shared MongoDB (MONGODB_URI) to $ArchiveFile ..."
    docker run --rm -v "${BackupDir}:/backups" mongo:7 mongodump `
        --uri="$MongoUri" `
        --archive="/backups/$FileName" `
        --gzip
    if ($LASTEXITCODE -ne 0) { throw "mongodump failed against MONGODB_URI." }
} else {
    Write-Host "Backing up local MongoDB container 'oliveconnect-prod-mongo' to $ArchiveFile ..."
    docker exec oliveconnect-prod-mongo mongodump `
        --username $MongoUser `
        --password $MongoPass `
        --authenticationDatabase admin `
        --db oliveconnect `
        --archive=/tmp/backup.archive.gz `
        --gzip
    if ($LASTEXITCODE -ne 0) { throw "mongodump failed." }

    docker cp oliveconnect-prod-mongo:/tmp/backup.archive.gz $ArchiveFile
    docker exec oliveconnect-prod-mongo rm -f /tmp/backup.archive.gz
}

# Keep only the 7 most recent backups
Get-ChildItem -Path $BackupDir -Filter "oliveconnect-*.archive.gz" |
    Sort-Object LastWriteTime -Descending |
    Select-Object -Skip 7 |
    Remove-Item -Force

Write-Host "Backup complete: $ArchiveFile"
