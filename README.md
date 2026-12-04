# OliveConnect

Olive harvest management platform (Spring Boot 3, Java 17, Maven, MongoDB).

## Quick start (recommended): VS Code + Dev Container

Requirements: Docker Desktop, VS Code, and the **Dev Containers** extension.

1. `git clone <repo-url>` and open the folder in VS Code
2. Click **Reopen in Container** (or press F1, then *Dev Containers: Reopen in Container*)
3. Wait for the first build (JDK 17, Maven and MongoDB are set up automatically)
4. Run the app: press F5 (*OliveConnect API*) or `mvn spring-boot:run`
5. Open http://localhost:8080/swagger-ui.html and http://localhost:8080/actuator/health

No Docker locally? Open the repo in **GitHub Codespaces** (Code, then Codespaces, then Create) for the same environment in the browser.

## MongoDB tools

- **In VS Code:** the *MongoDB for VS Code* extension is preinstalled. Connection string: `mongodb://oliveconnect:oliveconnect@localhost:27017/?authSource=admin&replicaSet=rs0`
- **MongoDB Compass (desktop):** install it on your machine and use the same connection string (port 27017 is forwarded)
- Mongo runs as a single-node **replica set**, not a plain standalone instance, so the app can use multi-document transactions. A `mongo-init` container initiates it once and exits immediately — seeing it exit right after startup (`docker compose ps`) is expected, not a failure.

### Seed data (`db/seed`)

`db/seed` is a `mongodump` of a development database (users for the six roles, vergers, tournées...). To load it into the project's MongoDB container (no MongoDB tools needed on your machine):

```bash
docker cp db/seed <mongo-container>:/tmp/seed
docker exec <mongo-container> mongorestore -u oliveconnect -p oliveconnect --authenticationDatabase admin --db oliveconnect --drop /tmp/seed
```

`<mongo-container>` is `oliveconnect_devcontainer-mongo-1` with the dev container, `oliveconnect-mongo-1` with the root `docker-compose.yml` (check with `docker ps`). `--drop` **replaces** the collections in the dump with its content; leave it out to only add missing documents.

Then open it with `mongosh` from your machine:

```bash
mongosh "mongodb://oliveconnect:oliveconnect@localhost:27017/oliveconnect?authSource=admin&directConnection=true"
```

`directConnection=true` matters: the replica set calls itself `mongo:27017` inside Docker, a name your machine can't resolve.

> **MongoDB also installed on Windows/macOS?** A local MongoDB service on port 27017 takes over `localhost:27017`, so `mongosh`, Compass and the API end up talking to it instead of the project's container. Stop that service while working on OliveConnect (Windows: `Stop-Service MongoDB` in an admin PowerShell, and set it to *Manual* in `services.msc` so it doesn't come back at boot).

## Emails in development (Mailpit)

Registration sends a 6-digit verification code, and accounts created by an administrator get an invitation link to choose their own password. In development these emails go to **Mailpit**, a fake mail server: nothing is really sent, open http://localhost:8025 to read them. It starts with the dev container, or with `docker compose up -d mailpit`. With the `dev` profile, every email is also printed in the API console.

## Tests

`mvn test` needs the project's MongoDB running. Tests use their own database, **`oliveconnect_test`** (see `src/test/resources/application.properties`), so they never add test data to your `oliveconnect` development database.

## Production

Start the API with `SPRING_PROFILES_ACTIVE=prod` and set at least:

- `JWT_SECRET`: 32+ random characters (`openssl rand -base64 48`). With the `prod` profile the API **refuses to start** without it, instead of falling back to the public development secret.
- `MONGODB_URI`, `APP_CORS_ALLOWED_ORIGINS`, `APP_FRONTEND_URL` (used in invitation links)
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `APP_MAIL_FROM`: a real SMTP server

## Postman

Install the Postman extension (preinstalled in the container) or the desktop app, and import the collections from `/postman`. Export updated collections back into that folder and commit them.

## Without the dev container

Install JDK 17 and Maven, then run `docker compose up -d` (MongoDB only) and `mvn spring-boot:run`.

## Git workflow

- `main`: stable, protected, always deployable
- `dev`: integration branch
- `feature/<short-name>`: one branch per task, merged into `dev` through a pull request reviewed by another member

## Structure

```
src/main/java/com/oliveconnect
  controller/  service/  repository/  entity/  dto/  security/  config/
postman/   docs/   .devcontainer/
db/seed/        MongoDB dump with development data (see "Seed data")
frontend/       Angular application
```
