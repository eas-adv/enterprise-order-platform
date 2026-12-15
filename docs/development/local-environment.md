# Local Development Environment

## Execution model

The supported development environment is Ubuntu. Run the backend (Java/Spring Boot) and frontend (Angular/Node.js) directly on the host. Use Docker Compose only for local infrastructure dependencies: PostgreSQL 19 and Keycloak. Do not run backend or frontend in containers for the MVP.

Docker is started on demand and does not need to start automatically at system boot. A host PostgreSQL server is not required. The planned PostgreSQL container will host the application database and a separate logical database for Keycloak.

## Current repository status

- Backend: initial Maven/Spring Boot foundation is committed under `backend/`.
- Frontend: Angular workspace, package manifest and lockfile are pending.
- Infrastructure: root `compose.yaml`, PostgreSQL initialization and Keycloak configuration are pending.
- Environment sample: root `.env.example` is pending.
- Git ignore: root `.gitignore` is already committed and excludes populated environment files. Keep actual local credentials in an ignored `.env`; never commit them.
- Database migrations and application startup against PostgreSQL are pending.

Do not create a populated `.env` until the placeholder-only `.env.example` and Compose variable contract have been committed and reviewed.

## Approved baseline

- JDK 25 for this repository, configured project-locally.
- Maven Wrapper implementation 3.3.4; committed distribution URL currently selects Maven 3.10.3. ADR 0003 documents Maven 3.9.x; this mismatch is an open decision recorded in the decision register.
- Node.js 24.x and npm, with exact versions pinned by project files when the frontend workspace is initialized.
- Angular 22 and strict TypeScript.
- PostgreSQL 19 and Keycloak through Compose.
- Flyway for application database migrations.

Do not change the operating system's global Java default solely for this project. Use project-scoped `JAVA_HOME`, Maven toolchains, or IDE project SDK configuration.

## Required tools

Git, JDK 25, Maven Wrapper, Node.js 24/npm, Docker Engine, and Docker Compose. PostgreSQL server and Keycloak will run as Compose dependencies; a separate host PostgreSQL server is not required.

## First-time setup

The exact commands must be taken from the committed Compose file, Maven Wrapper, Angular package scripts, and environment example. Until the Angular and Compose foundations are committed, do not infer service names, ports, credentials, or startup commands.

Once the executable files exist:

1. Clone the repository and check out `main`.
2. Verify the project-scoped Java 25 and Node.js 24 runtimes.
3. Create the local environment file from the committed example and supply local-only credentials.
4. Start Docker on demand and launch PostgreSQL and Keycloak with the committed Compose configuration.
5. Wait for health checks and verify both logical databases are available.
6. Run application Flyway migrations; never run application migrations against Keycloak's database.
7. Install frontend dependencies deterministically from the committed lockfile.
8. Run backend and frontend tests.
9. Start backend and frontend using the actual scripts documented by their manifests.

Keep this guide synchronized with executable manifests in the same change.

## Daily lifecycle

Start Docker only when database or identity dependencies are needed. Stop the Compose services and Docker when finished, following the committed Compose configuration. Do not enable Docker at boot as a project prerequisite.

## Verification

A clean setup succeeds only when backend starts, migrations complete against the application database, frontend builds, tests pass, and local OIDC login can be exercised. Record reproducible evidence in the acceptance matrix. A Maven compilation without executable tests is only build evidence, not end-to-end environment verification.
