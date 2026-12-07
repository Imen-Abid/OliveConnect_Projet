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

# Use the local openssl only if it supports -addext (OpenSSL >= 1.1.1).
# Old copies bundled with MinGW/Git tools (e.g. OpenSSL 1.0.x) do not.
$opensslCmd = Get-Command openssl -ErrorAction SilentlyContinue
$useLocalOpenssl = $false
if ($opensslCmd) {
    # openssl prints its help on stderr: relax "Stop" so PowerShell 5.1 does
    # not turn those lines into a terminating NativeCommandError.
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $help = (& openssl req -help 2>&1 | Out-String)
    $ErrorActionPreference = $prevPref
    $useLocalOpenssl = $help -match "-addext"
    if (-not $useLocalOpenssl) {
        Write-Host "Local openssl ($($opensslCmd.Source)) is too old (no -addext support)."
    }
}

if ($useLocalOpenssl) {
    & openssl req -x509 -nodes -days 365 -newkey rsa:2048 `
        -keyout $KeyPath `
        -out $CrtPath `
        -subj "/C=TN/ST=Sfax/L=Sfax/O=OliveConnect/CN=localhost" `
        -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
} else {
    Write-Host "Using the mongo:7 container's openssl instead..."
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
