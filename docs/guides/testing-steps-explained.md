# OliveConnect — What Each Testing Step Actually Does (Plain-English Guide)

This file explains, in simple terms, what happens behind the scenes for each step when you build, run, and test **OliveConnect** on your computer.

---

## Step 1 — Start Docker Desktop (and set `JWT_SECRET` in `.env.prod`)

- **What Docker Desktop is:** Docker lets your computer run isolated "mini-computers" (containers)—one for Nginx, one for Spring Boot, one for Grafana, etc.—so you don't have to install and configure Nginx, Prometheus, or Grafana directly on Windows.
- **Why it must be running:** All `docker ...` commands talk to Docker Desktop's background engine. If Docker Desktop is closed, those commands fail immediately.
- **Why `JWT_SECRET` in `.env.prod` matters:** When a user logs into OliveConnect, Spring Boot creates a signed login badge (a **JWT token**) using `JWT_SECRET`. In `prod` mode, Spring Boot refuses to start if `JWT_SECRET` is missing, and using a random 32+ character secret prevents anyone from faking an Admin login badge.

---

## Step 2 — Seed Your MongoDB Atlas Database (`mongorestore`)

```powershell
docker run --rm -v "${PWD}\db\seed:/seed:ro" mongo:7 mongorestore --uri="mongodb+srv://<USER>:<PASSWORD>@<CLUSTER>.mongodb.net/oliveconnect" --drop /seed
```

- **`docker run --rm ... mongo:7`:** Starts a temporary MongoDB container just to run one command, then **deletes the container automatically** (`--rm`) as soon as it finishes.
- **`-v "${PWD}\db\seed:/seed:ro"`:** Shares your local `db/seed` folder with that temporary container as read-only (`ro`), so it can read the 16 `.bson` sample data files.
- **`mongorestore --uri="..." --drop /seed`:** Connects to your cloud MongoDB Atlas database (`oliveconnect`), clears any old versions of those collections (`--drop`), and uploads the sample users, orchards, tours, and presses.
- **Why you only do this once:** Because Atlas is a shared cloud database, once one person uploads the sample data, everyone on the team sees it.

---

## Step 3 — Generate Local HTTPS Certificates (`.\scripts\generate-certs.ps1`)

```powershell
.\scripts\generate-certs.ps1
```

- **What it does:** Creates two files inside `nginx/certs/`:
  - `oliveconnect.crt` (the public certificate / "ID card" for `localhost`)
  - `oliveconnect.key` (the private encryption key)
- **Why it's needed:** Nginx is configured to encrypt all traffic with **HTTPS** (port `443`) and redirect plain HTTP (port `80`) to HTTPS. Without these two files, Nginx cannot start HTTPS.
- **Why your browser warns you once:** Real websites buy/get certificates from public authorities (like Let's Encrypt) for real domain names. For `localhost`, this script creates a **self-signed** certificate just for local testing—so your browser asks you to confirm once that you trust it.

---

## Step 4 — Build & Start the Full Stack

```powershell
docker compose --env-file .env.prod -f docker-compose.prod.yml -f docker-compose.atlas.yml up -d --build
```

- **`--env-file .env.prod`:** Tells Docker Compose to read your private settings (`JWT_SECRET`, `MONGODB_URI`, etc.) from `.env.prod`. *(Without this flag, Docker Compose only looks for a file named `.env` and complains that `JWT_SECRET` is missing.)*
- **`-f docker-compose.prod.yml -f docker-compose.atlas.yml`:** Loads the main production setup, then applies the Atlas override so Docker **skips** starting a local MongoDB container (since you're using Atlas in the cloud).
- **`--build`:** Compiles the Java Spring Boot backend (`Dockerfile.backend`) and the Angular frontend + Nginx (`Dockerfile.frontend`) into fresh images.
- **`up -d`:** Starts all containers in the background (`-d` = detached mode, so your PowerShell window stays free).

Then checking status:
```powershell
docker compose --env-file .env.prod -f docker-compose.prod.yml ps
```
- **`ps`:** Lists every container and shows whether it is `Up` and `(healthy)` (meaning Spring Boot's `/actuator/health` and Nginx are responding).

---

## Step 5 — Run the Automated Verification Suite (`.\scripts\verify-deployment.ps1`)

```powershell
.\scripts\verify-deployment.ps1
```

This script acts like an automated security & performance auditor and runs **10 tests**:

1. **Security #1 (HTTP → HTTPS redirect):** Calls `http://localhost/` and checks that Nginx replies `301 Moved Permanently` pointing to `https://`.
2. **Security #2 (Hide Server version):** Checks that the `Server` response header only says `nginx` (never `nginx/1.27.x`), hiding the version number from scanners.
3. **Security #5 (HTTP security headers):** Verifies `Strict-Transport-Security`, `X-Frame-Options`, `X-Content-Type-Options`, and `Content-Security-Policy` are present.
4. **Security #4 (Block sensitive paths):** Checks that `/actuator/prometheus`, `/swagger-ui/index.html`, and `/.env` return `403 Forbidden`, while `/actuator/health` returns `200 OK`.
5. **Performance #1 (Gzip compression):** Asks for a compressed page (`Accept-Encoding: gzip`) and checks that Nginx replies with `Content-Encoding: gzip`.
6. **Performance #2 (Static asset cache):** Checks that compiled `.js` bundles have a 1-year browser cache (`max-age=31536000`), while `index.html` has `no-store` so updates appear immediately.
7. **Performance #3 (HTTP/2):** Confirms Nginx negotiates `HTTP/2` over HTTPS (sending multiple files in parallel over one connection).
8. **Performance #4 (Public map micro-cache):** Calls `GET /api/vergers/recherche?...` twice and verifies the second call returns `X-Cache-Status: HIT` (served from Nginx's 15-second cache without hitting MongoDB again).
9. **Security #3 (Gateway rate limit):** Rapidly sends login requests to `/api/auth/login` until Nginx blocks the flood with `429 Too Many Requests`.
10. **Part D (Supervision):** Verifies Prometheus (`127.0.0.1:9090`) and Grafana (`127.0.0.1:3000`) are alive.

---

## Step 6 — Test MongoDB Backup (`.\scripts\backup-mongo.ps1`)

```powershell
.\scripts\backup-mongo.ps1
```

- **What it does:** Reads `MONGODB_URI` from `.env.prod`, connects to your Atlas database using `mongodump`, and saves a single compressed backup file inside `backups/` (named `oliveconnect-YYYYMMDD-HHMMSS.archive.gz`).
- **Auto-cleanup:** Automatically keeps only the **7 most recent** backup files so your `backups/` folder doesn't grow forever.
- **Why it matters:** Fulfills the project requirement for regular data backups; if data is ever deleted by mistake, `.\scripts\restore-mongo.ps1` can restore it from that file.

---

## Step 7 — Test Visually in Your Browser

- **`https://localhost` (OliveConnect App):** Opens the real Angular website served by Nginx. Every `/api/...` call the website makes goes through Nginx to Spring Boot, which reads/writes to Atlas.
- **`http://127.0.0.1:3000` (Grafana):** Visual supervision dashboard (**OliveConnect - Server & API Supervision**) showing live graphs of backend uptime, Nginx active connections, requests/second, API response time, and JVM memory usage.
- **`http://127.0.0.1:9090/targets` (Prometheus):** The metrics collector behind Grafana; confirms `oliveconnect-backend` and `oliveconnect-nginx` are `UP` and being scraped every 15 seconds.
- **`http://127.0.0.1:8025` (Mailpit):** A safe local inbox that catches every verification code and invitation email sent by Spring Boot so you can test registration without sending real emails.

---

## Stopping the Stack

```powershell
docker compose --env-file .env.prod -f docker-compose.prod.yml down
```

- **What `down` does:** Gracefully stops and removes the running containers and private Docker network, freeing your RAM/ports—while **keeping** your Atlas data, your `backups/` files, and your `nginx/certs/` safe for next time.
