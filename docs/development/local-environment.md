# Local Development Environment

## Execution model

The supported development environment is Ubuntu. Run backend (Java/Spring Boot) and frontend (Angular/Node.js) directly on the host. Docker Compose runs local infrastructure dependencies only: PostgreSQL 19 and Keycloak. Do not run backend or frontend in containers for the MVP.

Docker is started on demand and does not need to start automatically at system boot. A host PostgreSQL server is not required.

## Current repository status

- Backend: implemented modular monolith with eight business/technical modules, Spring Boot APIs, domain/application/persistence layers, and automated integration coverage.
- Frontend: Angular workspace, package manifest and lockfile are pending.
- Infrastructure: root `compose.yaml` defines PostgreSQL 19 and Keycloak for local development.
- Environment sample: root `.env.example` contains placeholders only; copy it to ignored local `.env` and replace every placeholder before starting services.
- Git ignore: root `.gitignore` excludes populated environment files. Never commit credentials.
- Database initialization creates separate `enterprise_order_platform` and `keycloak` databases with separate login roles.
- Flyway migrations V1–V8 are implemented; PostgreSQL 19 Testcontainers integration verifies the migration chain and backend persistence behavior. Stage 5.7 still requires a fresh consolidated acceptance run.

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


## Java and Docker operational procedure

The host machine uses Java 21 as its global default. This is intentional
and must be preserved. Never change the system-wide Java alternative
solely to execute this project.

The project validation baseline is Java 25. Select it explicitly for
each Maven process:

```bash
JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 \
PATH="/usr/lib/jvm/java-25-openjdk-amd64/bin:$PATH" \
java -version

JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 \
PATH="/usr/lib/jvm/java-25-openjdk-amd64/bin:$PATH" \
./mvnw -B clean verify
```

The Java 25 environment is assigned independently to each process.
It must not change the interactive shell's persistent environment or
the host's global Java 21 default.

Docker is intentionally disabled when not needed to conserve machine
resources. Before executing tests that use Testcontainers, start Docker
on demand:

```bash
sudo systemctl start docker
docker info
docker version
```

A successful Docker server response is required before starting the
Maven validation. Docker may be stopped again after container-dependent
validation is complete, provided no other project activity needs it.

For long-running Maven validations, use `nohup` so closing the terminal
does not terminate the process. Persist logs and exit codes outside
`/tmp`, in:

```text
~/.local/state/enterprise-order-platform/validation/
```

Use a distinct log and exit-code file for each execution. Do not delete
previous validation evidence before inspecting and recording its result.
A validation is successful only when Maven reports `BUILD SUCCESS` and
the persisted process exit code is zero. Inspect test reports to confirm
that integration tests actually ran.

These procedures are mandatory operational conventions for local
validation. They do not authorize changes to application code,
production configuration, or the machine-wide Java default.
