# OliveConnect — Database Architecture, Setup & Team Sharing Guide

This document explains **what** was built for the OliveConnect database, **how** it is configured and shared across your team's devices, and **why** each technical decision was made.

---

## 1. What We Did (Big Picture)

The database setup has two complementary layers:

1. **Application & Schema Layer (Spring Data MongoDB):**
   - Uses **MongoDB 7** (`spring-boot-starter-data-mongodb`) storing **16 collections** (`utilisateurs`, `roles`, `demandes_inscription`, `vergers`, `demandes_recolte`, `alertes`, `notifications`, `ressources`, `tournees`, `affectations`, `incidents`, `pressoirs`, `receptions`, `sources_externes`, `mesures_meteo`, `mesures_maturite`).
   - Registers `MongoTransactionManager` ([MongoConfig.java](../../src/main/java/com/oliveconnect/config/MongoConfig.java)) so multi-document `@Transactional` operations execute atomically.
   - Creates indexes automatically on startup (`auto-index-creation: true` in [application.yml](../../src/main/resources/application.yml)) plus a partial unique index on `ressources.immatriculation` ([RessourceIndexInitializer.java](../../src/main/java/com/oliveconnect/config/RessourceIndexInitializer.java)).
   - Isolates automated JUnit tests into a separate `oliveconnect_test` database ([src/test/resources/application.properties](../../src/test/resources/application.properties)).

2. **Deployment, Security & Team-Sharing Layer (this branch):**
   - **Network isolation:** In [docker-compose.prod.yml](../../docker-compose.prod.yml), the local `mongo` container exposes **no host ports** (`27017` is reachable only inside the private `oliveconnect_net` Docker network by `backend`).
   - **Single-variable switching (`MONGODB_URI`):** `backend` reads `${MONGODB_URI:-...}` from your private `.env.prod` file—defaulting to the local Docker `mongo` container, or connecting to a **shared MongoDB Atlas cluster** if `MONGODB_URI` is provided.
   - **Zero-waste Atlas override:** [docker-compose.atlas.yml](../../docker-compose.atlas.yml) disables the local `mongo` and `mongo-init` containers when your team runs against Atlas.
   - **Cross-mode Backup & Restore:** [backup-mongo.ps1](../../scripts/backup-mongo.ps1) / `.sh` and [restore-mongo.ps1](../../scripts/restore-mongo.ps1) / `.sh` work seamlessly against **either** local Docker MongoDB or shared Atlas (`MONGODB_URI`).

---

## 2. Why We Did It (Design Justifications)

| Decision | Why It Was Needed |
|---|---|
| **NoSQL (MongoDB) instead of SQL** | Required by the project spec for fast-growing harvest data (maturity/weather time-series, nested weighings `Pesee` embedded inside `Reception`, polymorphic `Utilisateur` & `Ressource` hierarchies, and `2dsphere` geospatial queries for the interactive orchard map). |
| **Replica Set (`rs0`) instead of standalone `mongod`** | MongoDB only supports multi-document ACID transactions (`@Transactional`) on a replica set. Without `rs0`, `MongoTransactionManager` throws *"Transaction numbers are only allowed on a replica set member or mongos"* at runtime. |
| **Partial unique index on `ressources.immatriculation`** | `Ouvrier`, `Tracteur`, `Benne`, and `Equipement` all live in one `ressources` collection. Only tractors have a license plate; a plain unique index would reject a second worker/equipment whose `immatriculation` is `null`. |
| **No `ports: 27017:27017` in `docker-compose.prod.yml`** | In production/deployment, exposing MongoDB directly on the host widens the attack surface. Keeping it internal forces all access through authenticated Spring Boot endpoints behind Nginx. |
| **Separate `oliveconnect_test` DB for `mvn test`** | Integration tests create/modify documents. Setting `spring.data.mongodb.database=oliveconnect_test` prevents `mvn test` from polluting or corrupting the team's shared `oliveconnect` data. |
| **MongoDB Atlas (`M0` Free Tier) for multi-device team sharing** | Local Docker MongoDB only lives on one laptop. Atlas gives the team one always-online, free 512 MB MongoDB **replica set** in the cloud so every teammate sees the same live data from any device. |
| **Secrets in `.env.prod` (gitignored), template in `.env.prod.example`** | Pushing `MONGODB_URI` (which contains your DB password) to GitHub would expose your database to the public internet. Each teammate keeps their own `.env.prod` locally. |

---

## 3. How It Works & Step-by-Step Setup

### Mode A: Local MongoDB (Default — Single Machine)
1. In `docker-compose.prod.yml`, `mongo` (`mongo:7`) starts with `--replSet rs0 --keyFile /tmp/keyfile` and root credentials `MONGO_USER` / `MONGO_PASSWORD`.
2. `mongo-init` waits for `mongo` to pass its healthcheck, then runs `rs.initiate({_id: 'rs0', members: [{_id: 0, host: 'mongo:27017'}]})` once and exits cleanly.
3. `backend` waits until `mongo-init` finishes (`condition: service_completed_successfully`) and connects to `mongodb://...@mongo:27017/oliveconnect?authSource=admin&replicaSet=rs0`.
4. To load the initial dataset from `db/seed/` into local `oliveconnect-prod-mongo`:
   ```powershell
   docker cp db/seed oliveconnect-prod-mongo:/tmp/seed
   docker exec oliveconnect-prod-mongo mongorestore -u oliveconnect -p "<MONGO_PASSWORD>" --authenticationDatabase admin --db oliveconnect --drop /tmp/seed
   ```

### Mode B: Shared Team Database via MongoDB Atlas (Step-by-Step)

#### Step 1 — Create the shared cluster (one teammate does this once)
1. Sign up (free) at [MongoDB Atlas](https://www.mongodb.com/atlas) and create a **Free (`M0`)** cluster (choose a nearby region such as Paris/Frankfurt).
2. Under **Database Access**, create a database user (e.g., username `oliveconnect`, strong password — avoid special characters like `@`, `:`, `/` in the password, or URL-encode them). Give it **Read and write to any database** (so `oliveconnect` and `oliveconnect_test` both work).
3. Under **Network Access**, add your teammates' IP addresses (or `0.0.0.0/0` temporarily during team development/demo so anyone on any Wi-Fi/4G can connect).
4. Click **Connect → Drivers** on the cluster and copy the connection string. Add `/oliveconnect` before the `?`:
   ```text
   mongodb+srv://oliveconnect:<PASSWORD>@<cluster-name>.mongodb.net/oliveconnect?retryWrites=true&w=majority
   ```

#### Step 2 — Seed Atlas once (optional, so everyone starts with demo data)
Run this once from any machine with Docker running:
```powershell
docker run --rm -v "${PWD}\db\seed:/seed:ro" mongo:7 mongorestore --uri="mongodb+srv://oliveconnect:<PASSWORD>@<cluster-name>.mongodb.net/oliveconnect" --drop /seed
```
*(On Linux/macOS, replace `${PWD}\db\seed` with `"$PWD/db/seed"`.)*

#### Step 3 — Connect from every teammate's laptop
1. Pull the latest branch from GitHub.
2. Copy `.env.prod.example` to `.env.prod` (never commit `.env.prod`):
   ```powershell
   Copy-Item .env.prod.example .env.prod
   ```
3. Paste the shared `MONGODB_URI=...` and a `JWT_SECRET` inside `.env.prod`.
4. Generate local TLS certs (`.\scripts\generate-certs.ps1`) and start the stack using `docker-compose.atlas.yml`:
   ```powershell
   docker compose --env-file .env.prod -f docker-compose.prod.yml -f docker-compose.atlas.yml up -d --build
   ```
5. Every teammate now runs **Nginx + Angular + Spring Boot** locally on their own machine while reading and writing to the **exact same MongoDB Atlas database**.

---

## 4. Backups & Recovery (Local or Atlas)

- **Create a compressed backup** (`backups/oliveconnect-YYYYMMDD-HHMMss.archive.gz`, retains the 7 most recent):
  ```powershell
  .\scripts\backup-mongo.ps1
  ```
  - If `MONGODB_URI` is **empty** in `.env.prod`, the script dumps from the local `oliveconnect-prod-mongo` container.
  - If `MONGODB_URI` is **set** in `.env.prod`, the script automatically dumps from your shared Atlas cluster using a transient `mongo:7` container.
- **Restore a backup:**
  ```powershell
  .\scripts\restore-mongo.ps1 -ArchivePath .\backups\oliveconnect-YYYYMMDD-HHMMSS.archive.gz
  ```

---

## 5. How to Remove or Revert the Shared-DB Changes

If you ever want to go back to strictly local MongoDB only:
1. Delete [docker-compose.atlas.yml](../../docker-compose.atlas.yml).
2. Remove the `MONGODB_URI=` comment block from [.env.prod.example](../../.env.prod.example) (and remove `MONGODB_URI` from your `.env.prod`).
3. Keep or simplify `MONGODB_URI` in [docker-compose.prod.yml](../../docker-compose.prod.yml).
