#!/usr/bin/env bash
# ==============================================================================
# [PART D - DATA RESTORE] OliveConnect MongoDB Restore Script (Linux/macOS/WSL)
# Usage: ./scripts/restore-mongo.sh ./backups/oliveconnect-....archive.gz
# Supports BOTH local Docker MongoDB and shared Atlas (via MONGODB_URI).
# ==============================================================================
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <path-to-archive.gz>" >&2
  exit 1
fi

ARCHIVE_PATH="$1"
if [[ ! -f "$ARCHIVE_PATH" ]]; then
  echo "Backup file not found: $ARCHIVE_PATH" >&2
  exit 1
fi

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MONGO_USER="oliveconnect"
MONGO_PASSWORD="oliveconnect_prod_password_change_me"
MONGODB_URI=""
if [[ -f "$REPO_ROOT/.env.prod" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$REPO_ROOT/.env.prod"
  set +a
fi

ARCHIVE_DIR="$(cd "$(dirname "$ARCHIVE_PATH")" && pwd)"
ARCHIVE_NAME="$(basename "$ARCHIVE_PATH")"

if [[ -n "$MONGODB_URI" ]]; then
  echo "Restoring $ARCHIVE_PATH into shared MongoDB (MONGODB_URI) ..."
  docker run --rm -v "$ARCHIVE_DIR:/backups:ro" mongo:7 mongorestore \
    --uri="$MONGODB_URI" \
    --drop \
    --archive="/backups/$ARCHIVE_NAME" \
    --gzip
else
  echo "Restoring $ARCHIVE_PATH into oliveconnect-prod-mongo ..."
  docker cp "$ARCHIVE_PATH" oliveconnect-prod-mongo:/tmp/restore.archive.gz
  docker exec oliveconnect-prod-mongo mongorestore \
    --username "$MONGO_USER" \
    --password "$MONGO_PASSWORD" \
    --authenticationDatabase admin \
    --drop \
    --archive=/tmp/restore.archive.gz \
    --gzip
  docker exec oliveconnect-prod-mongo rm -f /tmp/restore.archive.gz
fi

echo "Restore complete."
