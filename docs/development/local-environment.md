# Local Development Environment

## Execution model
The supported development environment is Ubuntu. Run the backend (Java/Spring Boot) and frontend (Angular/Node.js) directly on the host. Use Docker Compose only for local infrastructure dependencies: PostgreSQL 19 and Keycloak. Do not run backend or frontend in containers for the MVP.

Docker is started on demand and does not need to start automatically at system boot. A host PostgreSQL server is not required. The PostgreSQL container will host the application database and a separate logical database for Keycloak when the Compose foundation is implemented.

## Approved baseline
- JDK 25 for this repository, configured project-locally.
- Maven Wrapper 3.9.x line.
- Node.js 24.x and npm, with exact versions pinned by project files when initialized.
- Angular 22 and strict TypeScript.
- PostgreSQL 19 and Keycloak through Compose.
- Flyway for application database migrations.

Do not change the operating system's global Java default solely for this project. Use project-scoped JAVA_HOME, Maven toolchains, or IDE project SDK configuration.

## Required tools
Git, JDK 25, Maven Wrapper, Node.js 24/npm, Docker Engine, and Docker Compose. PostgreSQL server and Keycloak will run as Compose dependencies; a separate host PostgreSQL server is not required.

## Configuration and secrets
The approved foundation will provide a placeholder-only .env.example. At present, the root .env.example and root .gitignore have not yet been created. Before creating a populated local .env, introduce and verify a committed Git ignore rule for it. Never commit credentials, private keys, tokens, personal data, or populated local environment files. Use separate database names/credentials for the application and Keycloak. Spring configuration supports local and test profiles; production is future scope.

## First-time setup
The exact commands must be taken from the committed Compose file, Maven Wrapper, Angular package scripts, and environment example. Those executable foundation files are not yet present. Once they exist:
1. Clone the repository and check out the intended development branch.
2. Verify the project-scoped Java 25 and Node.js 24 runtimes.
3. Create the local environment file from the example and supply local-only credentials.
4. Start Docker on demand and launch PostgreSQL and Keycloak with the committed Compose configuration.
5. Wait for health checks and verify both logical databases are available.
6. Run application Flyway migrations; never run application migrations against Keycloak's database.
7. Install frontend dependencies deterministically from the committed lockfile.
8. Run backend and frontend tests.
9. Start backend and frontend using the actual scripts documented by their manifests.

Do not invent commands, Compose service names, ports, or credentials before the executable files establish them. Keep this guide synchronized with those files in the same change.

## Daily lifecycle
Start Docker only when database or identity dependencies are needed. Stop the Compose services and Docker when finished, following the committed Compose configuration. Do not enable Docker at boot as a project prerequisite.

## Verification
A clean setup succeeds only when backend starts, migrations complete against the application database, frontend builds, tests pass, and local OIDC login can be exercised. Record reproducible evidence in the acceptance matrix.
