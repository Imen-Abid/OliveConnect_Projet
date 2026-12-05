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

Write-Host "`n=== OliveConnect Security & Performance Verification ===`n" -ForegroundColor Cyan

# 1. Security #1: HTTP -> HTTPS 301 redirect
$httpHeaders = (curl.exe -s -I http://localhost/ | Out-String)
Check-Result "Security #1 (HTTP -> HTTPS redirect)" `
    ($httpHeaders -match "301 Moved Permanently" -and $httpHeaders -match "Location:\s*https://") `
    "Expected 301 Location: https://..."

# 2. Security #2: Hidden Nginx version signature
$httpsHeaders = (curl.exe -k -s -I https://localhost/ | Out-String)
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
$promCode = curl.exe -k -s -o NUL -w "%{http_code}" https://localhost/actuator/prometheus
$swagCode = curl.exe -k -s -o NUL -w "%{http_code}" https://localhost/swagger-ui/index.html
$envCode  = curl.exe -k -s -o NUL -w "%{http_code}" https://localhost/.env
$healthCode = curl.exe -k -s -o NUL -w "%{http_code}" https://localhost/actuator/health
Check-Result "Security #4 (Block sensitive paths)" `
    ($promCode -eq "403" -and $swagCode -eq "403" -and $envCode -eq "403" -and $healthCode -eq "200") `
    "/actuator/prometheus=$promCode, /swagger-ui=$swagCode, /.env=$envCode, /actuator/health=$healthCode"

# 5. Performance #1: Gzip compression
$gzipHeaders = (curl.exe -k -s -I -H "Accept-Encoding: gzip" https://localhost/ | Out-String)
Check-Result "Performance #1 (Gzip compression)" `
    ($gzipHeaders -match "(?im)^content-encoding:\s*gzip") `
    "Response includes Content-Encoding: gzip"

# 6. Performance #2: Static asset caching vs index.html no-cache
$indexHtml = (curl.exe -k -s https://localhost/ | Out-String)
$jsAsset = if ($indexHtml -match 'src="([^"]+\.js)"') { $Matches[1] } else { "" }
if ($jsAsset) {
    $assetPath = if ($jsAsset.StartsWith("/")) { $jsAsset } else { "/$jsAsset" }
    $assetHeaders = (curl.exe -k -s -I "https://localhost$assetPath" | Out-String)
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
$urlSame = "https://localhost/api/vergers/recherche?longitude=10.76&latitude=34.74&rayonKm=50"
$null = curl.exe -k -s -o NUL $urlSame
$cache2 = (curl.exe -k -s -I $urlSame | Out-String)
Check-Result "Performance #4 (Public map micro-cache)" `
    ($cache2 -match "(?im)^x-cache-status:\s*HIT") `
    "Second GET /api/vergers/recherche returned X-Cache-Status: HIT"

# 9. Security #3: Rate limiting on /api/auth/login (triggers 429)
$got429 = $false
for ($i = 1; $i -le 12; $i++) {
    $code = curl.exe -k -s -o NUL -w "%{http_code}" -X POST https://localhost/api/auth/login `
        -H "Content-Type: application/json" -d '{"email":"test@test.tn","motDePasse":"wrong"}'
    if ($code -eq "429") { $got429 = $true; break }
}
Check-Result "Security #3 (Gateway rate limit -> 429)" `
    $got429 `
    "Bursting /api/auth/login triggered HTTP 429 Too Many Requests"

# 10. Part D: Supervision endpoints (Prometheus + Grafana)
$promUp = curl.exe -s -o NUL -w "%{http_code}" http://127.0.0.1:9090/-/healthy
$grafUp = curl.exe -s -o NUL -w "%{http_code}" http://127.0.0.1:3000/api/health
Check-Result "Part D (Prometheus & Grafana supervision)" `
    ($promUp -eq "200" -and $grafUp -eq "200") `
    "Prometheus=$promUp (http://127.0.0.1:9090), Grafana=$grafUp (http://127.0.0.1:3000)"

Write-Host "`nSummary: $Passed passed, $Failed failed.`n" -ForegroundColor Cyan
if ($Failed -gt 0) { exit 1 }
