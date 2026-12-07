#!/usr/bin/env bash
# ==============================================================================
# [PART D - VALIDATION] OliveConnect Deployment Verification Script (Linux/macOS)
# Verifies every Security (5), Performance (4), and Supervision check.
# ==============================================================================
set -u
PASSED=0
FAILED=0

check() {
  local name="$1" ok="$2" detail="$3"
  if [[ "$ok" == "1" ]]; then
    PASSED=$((PASSED + 1))
    printf "\033[32m[PASS]\033[0m %s — %s\n" "$name" "$detail"
  else
    FAILED=$((FAILED + 1))
    printf "\033[31m[FAIL]\033[0m %s — %s\n" "$name" "$detail"
  fi
}

# Host ports: read from .env.prod (same file docker compose uses), else defaults.
ENV_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/.env.prod"
env_port() {
  local key="$1" def="$2" val=""
  if [[ -f "$ENV_FILE" ]]; then
    val=$(grep -E "^[[:space:]]*${key}[[:space:]]*=[[:space:]]*[0-9]+[[:space:]]*$" "$ENV_FILE" | tail -n1 | sed -E 's/.*=[[:space:]]*([0-9]+).*/\1/' | tr -d '\r')
  fi
  echo "${val:-$def}"
}
HTTP_PORT=$(env_port HTTP_PORT 80)
HTTPS_PORT=$(env_port HTTPS_PORT 443)
PROMETHEUS_PORT=$(env_port PROMETHEUS_PORT 9090)
GRAFANA_PORT=$(env_port GRAFANA_PORT 3000)
if [[ "$HTTP_PORT" == "80" ]]; then HTTP_BASE="http://localhost"; else HTTP_BASE="http://localhost:$HTTP_PORT"; fi
if [[ "$HTTPS_PORT" == "443" ]]; then HTTPS_BASE="https://localhost"; else HTTPS_BASE="https://localhost:$HTTPS_PORT"; fi

echo -e "\n=== OliveConnect Security & Performance Verification ===\n"
echo -e "Target: $HTTPS_BASE (HTTP: $HTTP_BASE)\n"

# 1. Security #1: HTTP -> HTTPS redirect
http_hdr=$(curl -s -I ${HTTP_BASE}/ || true)
if grep -qi "301 Moved Permanently" <<<"$http_hdr" && grep -qi "^location: *https://" <<<"$http_hdr"; then
  check "Security #1 (HTTP -> HTTPS redirect)" 1 "301 redirect to https://"
else
  check "Security #1 (HTTP -> HTTPS redirect)" 0 "Missing 301 HTTPS redirect"
fi

# 2. Security #2: Hidden Nginx version
https_hdr=$(curl -k -s -I ${HTTPS_BASE}/ || true)
if grep -qiE "^server: *nginx[[:space:]]*$" <<<"$https_hdr"; then
  check "Security #2 (Hide Server version)" 1 "Server header hides version"
else
  check "Security #2 (Hide Server version)" 0 "Server header missing or exposes version"
fi

# 3. Security #5: Security headers
if grep -qi "^strict-transport-security:" <<<"$https_hdr" \
   && grep -qi "^x-frame-options: *SAMEORIGIN" <<<"$https_hdr" \
   && grep -qi "^x-content-type-options: *nosniff" <<<"$https_hdr" \
   && grep -qi "^content-security-policy:" <<<"$https_hdr"; then
  check "Security #5 (HTTP security headers)" 1 "HSTS, X-Frame-Options, nosniff, CSP"
else
  check "Security #5 (HTTP security headers)" 0 "One or more security headers missing"
fi

# 4. Security #4: Blocked sensitive paths
prom=$(curl -k -s -o /dev/null -w "%{http_code}" ${HTTPS_BASE}/actuator/prometheus)
swag=$(curl -k -s -o /dev/null -w "%{http_code}" ${HTTPS_BASE}/swagger-ui/index.html)
envc=$(curl -k -s -o /dev/null -w "%{http_code}" ${HTTPS_BASE}/.env)
hlth=$(curl -k -s -o /dev/null -w "%{http_code}" ${HTTPS_BASE}/actuator/health)
if [[ "$prom" == "403" && "$swag" == "403" && "$envc" == "403" && "$hlth" == "200" ]]; then
  check "Security #4 (Block sensitive paths)" 1 "/actuator/prometheus=403, /swagger-ui=403, /.env=403, /actuator/health=200"
else
  check "Security #4 (Block sensitive paths)" 0 "prom=$prom swag=$swag env=$envc health=$hlth"
fi

# 5. Performance #1: Gzip compression
gzip_hdr=$(curl -k -s -I -H "Accept-Encoding: gzip" ${HTTPS_BASE}/ || true)
if grep -qi "^content-encoding: *gzip" <<<"$gzip_hdr"; then
  check "Performance #1 (Gzip compression)" 1 "Content-Encoding: gzip present"
else
  check "Performance #1 (Gzip compression)" 0 "Gzip header missing"
fi

# 6. Performance #2: Static asset cache
js_asset=$(curl -k -s ${HTTPS_BASE}/ | grep -oE 'src="[^"]+\.js"' | head -n1 | sed -E 's/src="([^"]+)"/\1/')
if [[ -n "$js_asset" ]]; then
  [[ "$js_asset" == /* ]] || js_asset="/$js_asset"
  asset_hdr=$(curl -k -s -I "${HTTPS_BASE}${js_asset}" || true)
  if grep -qi "max-age=31536000" <<<"$asset_hdr" && grep -qi "no-store" <<<"$https_hdr"; then
    check "Performance #2 (Static asset cache)" 1 "$js_asset cached 1y; index.html no-store"
  else
    check "Performance #2 (Static asset cache)" 0 "Cache-Control mismatch on $js_asset"
  fi
else
  check "Performance #2 (Static asset cache)" 0 "Could not locate JS bundle in index.html"
fi

# 7. Performance #3: HTTP/2
# If the local curl has no HTTP/2 support (e.g. Git Bash on Windows), probe
# from inside the backend container instead, like verify-deployment.ps1 does.
if curl --version | grep -qi 'http2'; then
  h2_line=$(curl -k -s -I --http2 "${HTTPS_BASE}/" | head -n1 || true)
else
  h2_line=$(docker exec oliveconnect-prod-backend curl -k -s -I --http2 https://nginx/ 2>/dev/null | head -n1 || true)
fi
h2_line=${h2_line%$'\r'}
if [[ "$h2_line" == HTTP/2* ]]; then
  check "Performance #3 (HTTP/2 multiplexing)" 1 "$h2_line"
else
  check "Performance #3 (HTTP/2 multiplexing)" 0 "Got: $h2_line"
fi

# 8. Performance #4: Public map micro-cache
MAP_URL="${HTTPS_BASE}/api/vergers/recherche?longitude=10.76&latitude=34.74&rayonKm=50"
curl -k -s -o /dev/null "$MAP_URL"
cache_hdr=$(curl -k -s -I "$MAP_URL" || true)
if grep -qi "^x-cache-status: *HIT" <<<"$cache_hdr"; then
  check "Performance #4 (Public map micro-cache)" 1 "X-Cache-Status: HIT"
else
  check "Performance #4 (Public map micro-cache)" 0 "Expected X-Cache-Status: HIT"
fi

# 9. Security #3: Rate limiting
got429=0
for _ in $(seq 1 12); do
  code=$(curl -k -s -o /dev/null -w "%{http_code}" -X POST ${HTTPS_BASE}/api/auth/login \
    -H "Content-Type: application/json" -d '{"email":"test@test.tn","motDePasse":"wrong"}')
  if [[ "$code" == "429" ]]; then got429=1; break; fi
done
if [[ "$got429" == "1" ]]; then
  check "Security #3 (Gateway rate limit -> 429)" 1 "HTTP 429 triggered on /api/auth/login"
else
  check "Security #3 (Gateway rate limit -> 429)" 0 "Did not trigger 429"
fi

# 10. Part D: Supervision
# Grafana needs ~20-30s after its container starts: retry for up to 60s.
for _ in $(seq 1 12); do
  prom_up=$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:${PROMETHEUS_PORT}/-/healthy" || true)
  graf_up=$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:${GRAFANA_PORT}/api/health" || true)
  if [[ "$prom_up" == "200" && "$graf_up" == "200" ]]; then break; fi
  sleep 5
done
if [[ "$prom_up" == "200" && "$graf_up" == "200" ]]; then
  check "Part D (Prometheus & Grafana supervision)" 1 "Prometheus=200, Grafana=200"
else
  check "Part D (Prometheus & Grafana supervision)" 0 "Prometheus=$prom_up, Grafana=$graf_up"
fi

echo -e "\nSummary: $PASSED passed, $FAILED failed.\n"
[[ "$FAILED" -eq 0 ]]
