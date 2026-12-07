#!/usr/bin/env bash
# ==============================================================================
# [PART D - DATA BACKUP] OliveConnect MongoDB Backup Script (Linux/macOS/WSL)
# Supports BOTH local Docker MongoDB and shared Atlas (via MONGODB_URI).
# ==============================================================================
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="$REPO_ROOT/backups"
mkdir -p "$BACKUP_DIR"

MONGO_USER="oliveconnect"
MONGO_PASSWORD="oliveconnect_prod_password_change_me"
MONGODB_URI=""
if [[ -f "$REPO_ROOT/.env.prod" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$REPO_ROOT/.env.prod"
  set +a
fi

TIMESTAMP="$(date +%Y%m%d-%H%M%S)"
FILENAME="oliveconnect-$TIMESTAMP.archive.gz"
ARCHIVE_FILE="$BACKUP_DIR/$FILENAME"

if [[ -n "$MONGODB_URI" ]]; then
  echo "Backing up shared MongoDB (MONGODB_URI) to $ARCHIVE_FILE ..."
  docker run --rm -v "$BACKUP_DIR:/backups" mongo:7 mongodump \
    --uri="$MONGODB_URI" \
    --archive="/backups/$FILENAME" \
    --gzip
else
  echo "Backing up local MongoDB container 'oliveconnect-prod-mongo' to $ARCHIVE_FILE ..."
  docker exec oliveconnect-prod-mongo mongodump \
    --username "$MONGO_USER" \
    --password "$MONGO_PASSWORD" \
    --authenticationDatabase admin \
    --db oliveconnect \
    --archive=/tmp/backup.archive.gz \
    --gzip
  docker cp oliveconnect-prod-mongo:/tmp/backup.archive.gz "$ARCHIVE_FILE"
  docker exec oliveconnect-prod-mongo rm -f /tmp/backup.archive.gz
fi

ls -1t "$BACKUP_DIR"/oliveconnect-*.archive.gz 2>/dev/null | tail -n +8 | xargs -r rm -f

echo "Backup complete: $ARCHIVE_FILE"
