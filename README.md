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
```
