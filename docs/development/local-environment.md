# Local Development Environment

## Execution model

The supported development environment is Ubuntu. Run backend (Java/Spring Boot) and frontend (Angular/Node.js) directly on the host. Docker Compose runs local infrastructure dependencies only: PostgreSQL 19 and Keycloak. Do not run backend or frontend in containers for the MVP.

Docker is started on demand and does not need to start automatically at system boot. A host PostgreSQL server is not required.

## Current repository status

- Backend: initial Maven/Spring Boot foundation is committed under `backend/`.
- Frontend: Angular workspace, package manifest and lockfile are pending.
- Infrastructure: root `compose.yaml` defines PostgreSQL 19 and Keycloak for local development.
- Environment sample: root `.env.example` contains placeholders only; copy it to ignored local `.env` and replace every placeholder before starting services.
- Git ignore: root `.gitignore` excludes populated environment files. Never commit credentials.
- Database initialization creates separate `enterprise_order_platform` and `keycloak` databases with separate login roles.
- Flyway migrations and backend connectivity are pending later stages.

## Approved baseline

- JDK 25, configured project-locally.
- Maven Wrapper implementation 3.3.4; committed distribution URL currently selects Maven 3.10.3. ADR 0003 documents Maven 3.9.x; this mismatch remains open in the decision register.
- Node.js 24.x and npm; exact versions will be pinned when the frontend workspace is initialized.
- Angular 22 and strict TypeScript.
- PostgreSQL image `postgres:19.0-alpine3.25`.
- Keycloak image `quay.io/keycloak/keycloak:26.8.3`, development mode only.
- Flyway for application database migrations.

Do not change the operating system's global Java default solely for this project. Use project-scoped `JAVA_HOME`, Maven toolchains, or IDE project SDK configuration.

## Infrastructure setup

From the repository root:

```bash
cp .env.example .env
```

Edit `.env` and replace every placeholder with a different, strong local-only secret. Then validate and start the infrastructure:

```bash
docker compose config --quiet
docker compose up -d
docker compose ps
```

Expected local endpoints:

- PostgreSQL: `127.0.0.1:5432`.
- Keycloak: `http://localhost:8081`.

Both published ports bind to loopback. Compose includes health checks for PostgreSQL and Keycloak; Keycloak readiness is checked through its internal management endpoint.

The PostgreSQL initialization script runs only on an empty data volume. Editing credentials in `.env` after initialization does not rotate passwords already stored in PostgreSQL. Database reset procedures must be deliberate and account for data loss; do not delete the volume as routine troubleshooting.

## Daily lifecycle

Start Docker on demand, then use:

```bash
docker compose start
docker compose ps
```

To stop services without deleting persistent data:

```bash
docker compose stop
```

Do not use `docker compose down -v` as a routine stop command. It removes the named PostgreSQL volume.

## Verification boundary

Healthy Compose status proves only that infrastructure containers report healthy. It does not prove Flyway migrations, backend connectivity, Keycloak realm/client configuration, Angular integration, or OIDC login. Those are validated in their respective roadmap stages and recorded in the acceptance matrix.
