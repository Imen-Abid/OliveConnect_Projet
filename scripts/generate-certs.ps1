# ==============================================================================
# OliveConnect - Generate Self-Signed TLS Certificate for Local HTTPS Demo
# Outputs: nginx/certs/oliveconnect.crt and nginx/certs/oliveconnect.key
# ==============================================================================
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$CertDir = Join-Path $RepoRoot "nginx\certs"
$CrtPath = Join-Path $CertDir "oliveconnect.crt"
$KeyPath = Join-Path $CertDir "oliveconnect.key"

New-Item -ItemType Directory -Force -Path $CertDir | Out-Null

$opensslCmd = Get-Command openssl -ErrorAction SilentlyContinue
if ($opensslCmd) {
    & openssl req -x509 -nodes -days 365 -newkey rsa:2048 `
        -keyout $KeyPath `
        -out $CrtPath `
        -subj "/C=TN/ST=Sfax/L=Sfax/O=OliveConnect/CN=localhost" `
        -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
} else {
    Write-Host "Local openssl not found; using mongo:7 container's openssl..."
    docker run --rm -v "${CertDir}:/certs" --entrypoint openssl mongo:7 `
        req -x509 -nodes -days 365 -newkey rsa:2048 `
        -keyout /certs/oliveconnect.key `
        -out /certs/oliveconnect.crt `
        -subj "/C=TN/ST=Sfax/L=Sfax/O=OliveConnect/CN=localhost" `
        -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
}

if ($LASTEXITCODE -ne 0) {
    throw "Certificate generation failed."
}

Write-Host "Generated TLS certificate:"
Write-Host "  - $CrtPath"
Write-Host "  - $KeyPath"
