# ==============================================================================
# [PART D - VALIDATION] OliveConnect Deployment Verification Script (Windows)
# Verifies every Security (5), Performance (4), and Supervision check against
# the running Nginx + Docker stack and prints clear PASS/FAIL results.
# ==============================================================================
$ErrorActionPreference = "Continue"
$Passed = 0
$Failed = 0

function Check-Result {
    param([string]$Name, [bool]$Ok, [string]$Detail)
    if ($Ok) {
        $script:Passed++
        Write-Host "[PASS] $Name - $Detail" -ForegroundColor Green
    } else {
        $script:Failed++
        Write-Host "[FAIL] $Name - $Detail" -ForegroundColor Red
    }
}

# Host ports: read from .env.prod (same file docker compose uses), else defaults.
$EnvFile = Join-Path (Split-Path -Parent $PSScriptRoot) ".env.prod"
function Get-EnvPort {
    param([string]$Key, [string]$Default)
    if (Test-Path $EnvFile) {
        $line = Get-Content $EnvFile | Where-Object { $_ -match "^\s*$Key\s*=\s*(\d+)\s*$" } | Select-Object -Last 1
        if ($line -and $line -match "=\s*(\d+)") { return $Matches[1] }
    }
    return $Default
}
$HttpPort       = Get-EnvPort "HTTP_PORT" "80"
$HttpsPort      = Get-EnvPort "HTTPS_PORT" "443"
$PrometheusPort = Get-EnvPort "PROMETHEUS_PORT" "9090"
$GrafanaPort    = Get-EnvPort "GRAFANA_PORT" "3000"
$HttpBase  = if ($HttpPort -eq "80") { "http://localhost" } else { "http://localhost:$HttpPort" }
$HttpsBase = if ($HttpsPort -eq "443") { "https://localhost" } else { "https://localhost:$HttpsPort" }

Write-Host "`n=== OliveConnect Security & Performance Verification ===`n" -ForegroundColor Cyan
Write-Host "Target: $HttpsBase (HTTP: $HttpBase)`n"

# 1. Security #1: HTTP -> HTTPS 301 redirect
$httpHeaders = (curl.exe -s -I "$HttpBase/" | Out-String)
Check-Result "Security #1 (HTTP -> HTTPS redirect)" `
    ($httpHeaders -match "301 Moved Permanently" -and $httpHeaders -match "Location:\s*https://") `
    "Expected 301 Location: https://..."

# 2. Security #2: Hidden Nginx version signature
$httpsHeaders = (curl.exe -k -s -I "$HttpsBase/" | Out-String)
$hasServerNginxOnly = ($httpsHeaders -match "(?im)^server:\s*nginx\s*$") -and ($httpsHeaders -notmatch "(?im)^server:\s*nginx/")
Check-Result "Security #2 (Hide Server version)" `
    $hasServerNginxOnly `
    "Header 'Server' must not expose version number"

# 3. Security #5: Security HTTP headers
$hasSecHeaders = ($httpsHeaders -match "(?im)^strict-transport-security:") `
    -and ($httpsHeaders -match "(?im)^x-frame-options:\s*SAMEORIGIN") `
    -and ($httpsHeaders -match "(?im)^x-content-type-options:\s*nosniff") `
    -and ($httpsHeaders -match "(?im)^content-security-policy:")
Check-Result "Security #5 (HTTP security headers)" `
    $hasSecHeaders `
    "HSTS, X-Frame-Options, X-Content-Type-Options, CSP"

# 4. Security #4: Blocked sensitive endpoints + public health allowed
$promCode = curl.exe -k -s -o NUL -w "%{http_code}" "$HttpsBase/actuator/prometheus"
$swagCode = curl.exe -k -s -o NUL -w "%{http_code}" "$HttpsBase/swagger-ui/index.html"
$envCode  = curl.exe -k -s -o NUL -w "%{http_code}" "$HttpsBase/.env"
$healthCode = curl.exe -k -s -o NUL -w "%{http_code}" "$HttpsBase/actuator/health"
Check-Result "Security #4 (Block sensitive paths)" `
    ($promCode -eq "403" -and $swagCode -eq "403" -and $envCode -eq "403" -and $healthCode -eq "200") `
    "/actuator/prometheus=$promCode, /swagger-ui=$swagCode, /.env=$envCode, /actuator/health=$healthCode"

# 5. Performance #1: Gzip compression
$gzipHeaders = (curl.exe -k -s -I -H "Accept-Encoding: gzip" "$HttpsBase/" | Out-String)
Check-Result "Performance #1 (Gzip compression)" `
    ($gzipHeaders -match "(?im)^content-encoding:\s*gzip") `
    "Response includes Content-Encoding: gzip"

# 6. Performance #2: Static asset caching vs index.html no-cache
$indexHtml = (curl.exe -k -s "$HttpsBase/" | Out-String)
$jsAsset = if ($indexHtml -match 'src="([^"]+\.js)"') { $Matches[1] } else { "" }
if ($jsAsset) {
    $assetPath = if ($jsAsset.StartsWith("/")) { $jsAsset } else { "/$jsAsset" }
    $assetHeaders = (curl.exe -k -s -I "$HttpsBase$assetPath" | Out-String)
    $cacheOk = ($assetHeaders -match "max-age=31536000") -and ($httpsHeaders -match "no-store")
    Check-Result "Performance #2 (Static asset cache)" $cacheOk "Asset $assetPath cached 1y; index.html no-store"
} else {
    Check-Result "Performance #2 (Static asset cache)" $false "Could not locate JS bundle in index.html"
}

# 7. Performance #3: HTTP/2 enabled (Windows built-in curl lacks nghttp2, so probe via Alpine curl inside backend container)
$http2Out = (docker exec oliveconnect-prod-backend curl -k -s -I --http2 https://nginx/ 2>$null | Out-String)
$http2Line = ($http2Out -split "`r?`n")[0]
Check-Result "Performance #3 (HTTP/2 multiplexing)" `
    ([bool]($http2Line -match "^HTTP/2")) `
    "Status line: $http2Line"

# 8. Performance #4: Public orchard map micro-cache (MISS -> HIT)
$urlSame = "$HttpsBase/api/vergers/recherche?longitude=10.76&latitude=34.74&rayonKm=50"
$null = curl.exe -k -s -o NUL $urlSame
$cache2 = (curl.exe -k -s -I $urlSame | Out-String)
Check-Result "Performance #4 (Public map micro-cache)" `
    ($cache2 -match "(?im)^x-cache-status:\s*HIT") `
    "Second GET /api/vergers/recherche returned X-Cache-Status: HIT"

# 9. Security #3: Rate limiting on /api/auth/login (triggers 429)
$got429 = $false
for ($i = 1; $i -le 12; $i++) {
    $code = curl.exe -k -s -o NUL -w "%{http_code}" -X POST "$HttpsBase/api/auth/login" `
        -H "Content-Type: application/json" -d '{"email":"test@test.tn","motDePasse":"wrong"}'
    if ($code -eq "429") { $got429 = $true; break }
}
Check-Result "Security #3 (Gateway rate limit -> 429)" `
    $got429 `
    "Bursting /api/auth/login triggered HTTP 429 Too Many Requests"

# 10. Part D: Supervision endpoints (Prometheus + Grafana)
# Grafana needs ~20-30s after its container starts: retry for up to 60s.
$promUrl = "http://127.0.0.1:$PrometheusPort"
$grafUrl = "http://127.0.0.1:$GrafanaPort"
for ($i = 0; $i -lt 12; $i++) {
    $promUp = curl.exe -s -o NUL -w "%{http_code}" "$promUrl/-/healthy"
    $grafUp = curl.exe -s -o NUL -w "%{http_code}" "$grafUrl/api/health"
    if ($promUp -eq "200" -and $grafUp -eq "200") { break }
    Start-Sleep -Seconds 5
}
Check-Result "Part D (Prometheus & Grafana supervision)" `
    ($promUp -eq "200" -and $grafUp -eq "200") `
    "Prometheus=$promUp ($promUrl), Grafana=$grafUp ($grafUrl)"

Write-Host "`nSummary: $Passed passed, $Failed failed.`n" -ForegroundColor Cyan
if ($Failed -gt 0) { exit 1 }
