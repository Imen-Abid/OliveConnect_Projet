# OliveConnect — Deployment, Web Server Security, Performance & Supervision Guide

This guide explains how **OliveConnect** runs as a complete production-style stack on your machine using **Docker Compose** and **Nginx**, how every security and performance rule works, and how to test and capture proof for your report.

> Looking for how the **database** works (replica set, MongoDB Atlas team sharing, seeding, and test isolation)? See [database-setup.md](./database-setup.md).

---

## 1. How the Architecture Works (Plain-English Overview)

Instead of starting MongoDB, Maven, and `ng serve` manually in separate terminals, **Docker Compose** runs each part in its own isolated container and connects them over a private internal network (`oliveconnect_net`):

| Container | Role | Exposed Outside Docker? |
|---|---|---|
| **`nginx`** | **Frontal Web Server & Reverse Proxy.** Serves the compiled Angular website and forwards `/api/**` calls to Spring Boot. | **Yes:** ports `80` (HTTP) and `443` (HTTPS) |
| **`backend`** | **Spring Boot 3 API (`prod` profile).** Runs all business logic, JWT auth, and MongoDB queries on port `8081`. | **No** (only reachable through Nginx or Prometheus internally) |
| **`mongo` + `mongo-init`** | **MongoDB 7 Replica Set (`rs0`).** Stores all 16 collections (optional if using shared MongoDB Atlas). | **No** (only reachable by `backend` inside Docker) |
| **`mailpit`** | **Demo Email Catcher.** Captures verification codes and invite links in local demos so no real SMTP account is needed. | **Localhost only:** `127.0.0.1:8025` |
| **`nginx-exporter`, `prometheus`, `grafana`** | **Supervision Stack (Part D).** Collects live health, request rate, connection count, and JVM memory metrics. | **Localhost only:** Prometheus `9090`, Grafana `3000` |

```mermaid
flowchart LR
    User["Browser / Phone"] -->|"HTTPS :443 (HTTP :80 -> 301)"| Nginx["Nginx Reverse Proxy\n(nginx:1.27-alpine)"]
    Nginx -->|"Static Angular Files"| SPA["/usr/share/nginx/html"]
    Nginx -->|"/api/** & /actuator/health"| API["Spring Boot API\n(backend:8081, prod)"]
    API -->|"Local rs0 OR Atlas"| Mongo["MongoDB\n(Local container or Atlas)"]
    API -->|"SMTP"| Mail["Mailpit / Real SMTP"]
    Prom["Prometheus (:9090)"] -->|"/actuator/prometheus"| API
    Prom -->|"Nginx metrics"| Exp["nginx-exporter (:9113)"]
    Exp -->|"/stub_status (:8080)"| Nginx
    Graf["Grafana (:3000)"] --> Prom
```

### Why Nginx sits in front of everything
1. **Single entry point (`https://localhost`):** The Angular production config ([environment.ts](../../frontend/src/environments/environment.ts)) uses `apiBaseUrl: ''` (relative URLs). Because Nginx serves both the website and `/api/**` from the same address, there are no CORS issues.
2. **Reduced attack surface:** Neither Spring Boot (`8081`) nor MongoDB (`27017`) is exposed directly to the host/network. Every request must pass through Nginx's HTTPS, rate-limit, and path-blocking rules first.

---

## 2. Step-by-Step Launch Guide

### Prerequisites
- **Docker Desktop** installed and running.
- On Linux/macOS/WSL, use the `.sh` scripts; on Windows PowerShell, use the `.ps1` scripts.

### Step 1: Create your private environment file (`.env.prod`)
Copy the template (`.env.prod` is listed in `.gitignore`, so your secrets are never pushed to GitHub):
```powershell
Copy-Item .env.prod.example .env.prod
```
Open `.env.prod` and set a strong `JWT_SECRET` (at least **32 random characters** — Spring Boot's `prod` profile refuses to start without it).

**Port already in use?** If `docker compose up` fails with `ports are not available` (for example XAMPP/WAMP Apache on `80`/`443`, or the dev container's Mailpit on `8025`), change the host ports in `.env.prod` — `HTTP_PORT`, `HTTPS_PORT`, `MAILPIT_PORT`, `PROMETHEUS_PORT`, `GRAFANA_PORT`. When you change `HTTPS_PORT`, add the port to `APP_CORS_ALLOWED_ORIGINS` and `APP_FRONTEND_URL` too (e.g. `https://localhost:8443`). The HTTP→HTTPS redirect and the verification scripts follow these values automatically.

### Step 2: Generate a local HTTPS certificate
```powershell
.\scripts\generate-certs.ps1
```
*(Linux/macOS: `./scripts/generate-certs.sh`)*  
This creates `nginx/certs/oliveconnect.crt` and `nginx/certs/oliveconnect.key` (valid for `localhost` and `127.0.0.1`). Because it is self-signed for local demo use, your browser will show a one-time security warning the first time you open `https://localhost` — click **Advanced → Proceed**.

### Step 3: Start the stack (choose Mode A or Mode B)

#### Mode A — Local Database (self-contained on your machine)
Leave `MONGODB_URI` commented out in `.env.prod`, then run:
```powershell
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```
*(Optional) Load the sample seed data into your local MongoDB:*
```powershell
docker cp db/seed oliveconnect-prod-mongo:/tmp/seed
docker exec oliveconnect-prod-mongo mongorestore -u oliveconnect -p "<MONGO_PASSWORD>" --authenticationDatabase admin --db oliveconnect --drop /tmp/seed
```

#### Mode B — Shared Team Database (MongoDB Atlas, any device)
If your team uses one shared **MongoDB Atlas** cluster (see [database-setup.md](./database-setup.md) for how to create and seed it):
1. Uncomment and paste `MONGODB_URI=mongodb+srv://...` inside your local `.env.prod`.
2. Start with the Atlas override file (so Docker skips booting an unused local MongoDB container):
   ```powershell
   docker compose --env-file .env.prod -f docker-compose.prod.yml -f docker-compose.atlas.yml up -d --build
   ```

### Step 4: Open the interfaces
- **OliveConnect App:** `https://localhost`
- **Mailpit (captured verification/invite emails):** `http://127.0.0.1:8025`
- **Grafana Supervision Dashboard:** `http://127.0.0.1:3000` *(default login: `admin` / `oliveconnect_grafana`)*
- **Prometheus Metrics Explorer:** `http://127.0.0.1:9090`

To stop everything cleanly:
```powershell
docker compose -f docker-compose.prod.yml down
```

---

## 3. Security & Performance Measures (Where Each Lives & How to Remove It)

Every Nginx rule is stored in its own small file under `nginx/snippets/` and loaded by [nginx.conf](../../nginx/nginx.conf). You can disable or delete any individual measure without affecting the others.

### Web Server Security Measures (5 Implemented, Spec Requires ≥ 3)

| # | Measure & What It Protects Against | Exact File(s) | How to Remove |
|---|---|---|---|
| **S1** | **SSL/TLS + HTTP→HTTPS Redirect:** Encrypts passwords/JWT tokens in transit and sends a `301` redirect from `:80` to `:443`. | [nginx.conf](../../nginx/nginx.conf#L50-L67) + [sec-ssl-tls.conf](../../nginx/snippets/sec-ssl-tls.conf) | Replace the `:443` server block with `:80` in `nginx.conf` and delete `sec-ssl-tls.conf`. |
| **S2** | **Software Signature Hiding:** `server_tokens off` removes the Nginx version from headers/error pages; `proxy_hide_header` strips `X-Powered-By`. | [sec-hide-signature.conf](../../nginx/snippets/sec-hide-signature.conf) | Remove its `include` line in `nginx.conf` and delete the file. |
| **S3** | **Gateway Rate Limiting:** Caps `/api/auth/` (login) at `10 req/min` (anti brute-force), the 3 public registration endpoints (`POST /api/inscriptions`, `/verifier-email`, `/renvoyer-code`) at `10 req/min` in a separate zone (anti-spam, never blocks logins), and the rest of `/api/` — including the admin's own `/api/inscriptions/...` actions — at `30 req/s`, returning HTTP `429` before traffic reaches Java. | [sec-rate-limit-zones.conf](../../nginx/snippets/sec-rate-limit-zones.conf), [sec-rate-limit-auth.conf](../../nginx/snippets/sec-rate-limit-auth.conf), [sec-rate-limit-signup.conf](../../nginx/snippets/sec-rate-limit-signup.conf), [sec-rate-limit-api.conf](../../nginx/snippets/sec-rate-limit-api.conf) | Remove those `include` lines in `nginx.conf` and delete the 4 files. |
| **S4** | **Block Sensitive Paths & Hidden Files:** Returns `403` for `/actuator/prometheus`, `/actuator/metrics`, `/swagger-ui`, `/v3/api-docs`, `/.env`, `/.git`, and `*.yml`/`*.sql` files while keeping `/actuator/health` reachable. | [sec-block-sensitive.conf](../../nginx/snippets/sec-block-sensitive.conf) | Remove its `include` line in `nginx.conf` and delete the file. |
| **S5** | **HTTP Security Headers:** Adds `Strict-Transport-Security`, `X-Frame-Options: SAMEORIGIN`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, and `Content-Security-Policy` (allowing Angular + OpenStreetMap tiles). | [sec-headers.conf](../../nginx/snippets/sec-headers.conf) | Remove its `include` lines in `nginx.conf`, `perf-static-cache.conf`, and `perf-microcache-location.conf`, then delete the file. |

### Web Server Performance Optimizations (4 Implemented, Spec Requires ≥ 3)

| # | Optimization & How It Speeds Things Up | Exact File(s) | How to Remove |
|---|---|---|---|
| **P1** | **HTTP Gzip Compression:** Compresses HTML, JS, CSS, JSON, and SVG responses by ~70–80% for mobile/field users. | [perf-gzip.conf](../../nginx/snippets/perf-gzip.conf) | Remove its `include` line in `nginx.conf` and delete the file. |
| **P2** | **Static Asset Browser Caching:** Caches hashed Angular JS/CSS/images for `1 year` (`immutable`), while `index.html` uses `no-store` so updates apply immediately. | [perf-static-cache.conf](../../nginx/snippets/perf-static-cache.conf) | Remove its `include` line in `nginx.conf` and delete the file. |
| **P3** | **HTTP/2 + TLS Session Cache + Upstream Keepalive (`32`):** Multiplexes browser downloads over one connection, caches TLS handshakes, and reuses TCP connections from Nginx to Spring Boot. | [nginx.conf](../../nginx/nginx.conf#L42-L67), [sec-ssl-tls.conf](../../nginx/snippets/sec-ssl-tls.conf), [proxy-common.conf](../../nginx/snippets/proxy-common.conf) | Remove `http2 on;`, `keepalive 32;`, and `ssl_session_cache`. |
| **P4** | **Proxy Buffering + 15s Micro-Cache on Public Map (`GET /api/vergers/recherche`):** Buffers slow mobile clients and caches public map responses for 15s (`X-Cache-Status: MISS/HIT`). | [perf-microcache-zone.conf](../../nginx/snippets/perf-microcache-zone.conf), [perf-microcache-location.conf](../../nginx/snippets/perf-microcache-location.conf) | Remove the `perf-microcache-*` includes and `location = /api/vergers/recherche` block in `nginx.conf`. |

---

## 4. Part D — Backups, Supervision & Report Proof Checklist

### Automated Backups & Restore
Works automatically with **both** local Docker MongoDB and shared Atlas (`MONGODB_URI`):
- **Backup** (saves timestamped `.archive.gz` under `backups/`, keeps 7 latest):
  ```powershell
  .\scripts\backup-mongo.ps1
  ```
- **Restore** from a backup file:
  ```powershell
  .\scripts\restore-mongo.ps1 -ArchivePath .\backups\oliveconnect-YYYYMMDD-HHMMSS.archive.gz
  ```

### Supervision (Prometheus + Grafana)
To remove supervision completely: delete `monitoring/`, the `:8080` server block in `nginx/nginx.conf`, and the `nginx-exporter`/`prometheus`/`grafana` services at the bottom of `docker-compose.prod.yml`.
- **Grafana (`http://127.0.0.1:3000`):** Pre-provisioned with **OliveConnect - Server & API Supervision** showing backend/Nginx availability, active connections, request rate, JVM heap memory, and average API latency.
- **Logs:** Nginx access and error logs are persisted on your machine in `nginx/logs/`.

### Automated Verification Script & Report Screenshots
Run all 10 automated security, performance, and supervision checks:
```powershell
.\scripts\verify-deployment.ps1
```
*(Linux/macOS: `./scripts/verify-deployment.sh`)*

**Screenshots to include in your Google Classroom report:**
1. Full terminal output of `.\scripts\verify-deployment.ps1` showing `[PASS]` on all checks.
2. `curl.exe -I http://localhost/` showing `301 Moved Permanently` → `https://localhost/`.
3. `curl.exe -k -I -H "Accept-Encoding: gzip" https://localhost/` showing `HTTP/2 200`, `Server: nginx` (no version), `Content-Encoding: gzip`, and the security headers.
4. `curl.exe -k -i https://localhost/actuator/prometheus` and `/.env` returning `403 Forbidden`.
5. Two calls to `curl.exe -k -i https://localhost/api/vergers/recherche` showing `X-Cache-Status: MISS` then `HIT`.
6. Grafana dashboard at `http://127.0.0.1:3000` during usage.
