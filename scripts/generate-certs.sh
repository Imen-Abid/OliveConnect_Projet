#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CERT_DIR="$REPO_ROOT/nginx/certs"
mkdir -p "$CERT_DIR"

# Use the local openssl only if it supports -addext (OpenSSL >= 1.1.1).
if command -v openssl >/dev/null 2>&1 && openssl req -help 2>&1 | grep -q -- '-addext'; then
  openssl req -x509 -nodes -days 365 -newkey rsa:2048 \
    -keyout "$CERT_DIR/oliveconnect.key" \
    -out "$CERT_DIR/oliveconnect.crt" \
    -subj "/C=TN/ST=Sfax/L=Sfax/O=OliveConnect/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
else
  echo "Local openssl missing or too old (no -addext); using mongo:7 container's openssl..."
  docker run --rm -v "$CERT_DIR:/certs" --entrypoint openssl mongo:7 \
    req -x509 -nodes -days 365 -newkey rsa:2048 \
    -keyout /certs/oliveconnect.key \
    -out /certs/oliveconnect.crt \
    -subj "/C=TN/ST=Sfax/L=Sfax/O=OliveConnect/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
fi

echo "Generated TLS certificate in $CERT_DIR"
