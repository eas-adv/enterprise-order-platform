# Local Development Environment

## Approved baseline
Java 25, Maven Wrapper 3.9.x, Node.js 24.x, Angular 22, PostgreSQL 19, and Keycloak as local OIDC provider. Exact patch versions are pinned in manifests/lockfiles when introduced. Use project-scoped Java configuration; do not change the operating system's global Java default for this repository.

## Required tools
Git, JDK 25, Maven Wrapper, Node.js 24/npm, Docker Engine, and Docker Compose. PostgreSQL server and Keycloak run as Compose dependencies; a separate host PostgreSQL server is not required.

## Docker lifecycle
Docker may be started on demand when database or identity dependencies are needed. The local environment does not require Docker to start automatically at boot. Start/stop commands must follow contributor permissions and actual Compose configuration.

## First-time setup
Once manifests and Compose configuration exist:
1. Clone repository and check out the active development branch.
2. Verify Java 25 and Node 24.
3. Start required Compose dependencies.
4. Wait for PostgreSQL and Keycloak health checks.
5. Run Flyway migrations through the documented application/task.
6. Install frontend dependencies deterministically from committed lockfile.
7. Run backend and frontend tests.
8. Start applications using documented scripts.

Do not invent commands before actual Maven/Angular scripts and Compose service names are committed; keep this guide synchronized with them.

## Secrets and verification
Example environment files contain placeholders only. Never commit credentials, private keys, tokens, or personal data. A clean setup succeeds only when backend starts, migrations complete, frontend builds, tests pass, and local OIDC login can be exercised.
