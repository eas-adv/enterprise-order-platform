# Troubleshooting

This guide evolves with the actual build, Compose services, and scripts. Do not treat placeholders as executable commands.

## Java version mismatch
Confirm the project uses JDK 25. Configure JAVA_HOME or IDE project SDK for this repository only. Do not change machine-wide Java alternatives without a separate system reason.

## Node/Angular compatibility
Use approved Node.js 24.x and workspace versions from package manifest. Install from lockfile deterministically. Do not delete the lockfile or upgrade dependencies indiscriminately to fix an error.

## Docker unavailable
Start Docker Engine on demand and verify daemon reachability before Compose. If intentionally stopped, database/Keycloak container tests cannot run.

## PostgreSQL or migration failure
Inspect Compose health and application logs. Verify DB name, credentials, port mapping, and PostgreSQL 19 image. Do not edit Flyway schema history manually to bypass a failed migration; correct the migration or add a forward repair migration.

For a host-run backend, remember that Docker Compose's `.env` loading does not export variables to the Maven process. Before starting Spring Boot, load the repository root `.env` with `set -a && source .env && set +a`, then start Maven with the documented Java 25 and local-profile command in [Local development environment — Starting the backend after a reboot or terminal restart](local-environment.md#starting-the-backend-after-a-reboot-or-terminal-restart). For SQLSTATE `28P01`, verify that the process received `APP_DB_PASSWORD` before changing database credentials or touching the persistent volume.

## Keycloak login failure
Verify container health, realm/client config, redirect URI, issuer URL, client ID, web origins, and backend trusted issuer. Do not disable JWT validation or CORS as a workaround.

## Concurrency test failure
Inspect transaction boundaries, row-lock ordering, conditional predicates, and synchronization. Avoid arbitrary sleeps. Confirm tests use PostgreSQL rather than an in-memory database.

## Build/test failure
Capture complete command and error output. Classify source compilation, dependency resolution, migration, environment, or assertion failure before changing code/versions. Preserve the first reproducible failure.

## Secret exposure
If a credential/token is committed or logged, treat it as compromised: revoke/rotate it and follow repository history remediation policy. Never paste secrets into issues or chat logs.
