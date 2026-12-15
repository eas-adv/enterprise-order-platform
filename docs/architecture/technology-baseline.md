# Technology Baseline

This is the approved implementation baseline; rationale is recorded in [ADR 0003](../adr/0003-platform-technology-baseline.md) and the local runtime topology in [ADR 0011](../adr/0011-local-runtime-and-workspace-topology.md).

| Component | Approved baseline | Execution rule |
|---|---|---|
| Java | 25 LTS | Project-scoped JDK; do not change global OS default |
| Spring Boot | 4.2.x | One deployable backend application |
| Build | Maven Wrapper, 3.9.x line | Commit wrapper and pin distribution |
| Node.js | 24.x | Pin exact compatible release for local/CI |
| Angular | 22.x | Framework and CLI majors aligned |
| TypeScript | 6.0.x | Strict mode |
| RxJS | Supported 7.x | Stay within Angular compatibility range |
| Database | PostgreSQL 19 | Pin image tag; no floating latest |
| Identity | Keycloak | Local OIDC provider |
| Migrations | Flyway | One global versioned migration sequence |
| Containers | Docker / Compose | Local infrastructure only; start Docker on demand |

Backend persistence uses Spring Data JPA/Hibernate for ordinary aggregate persistence and explicit SQL for critical locking/conditional updates. Security uses Spring Security Resource Server. Backend tests use JUnit 5, Mockito where isolation is useful, Testcontainers PostgreSQL 19, and ArchUnit. Frontend uses Angular-supported OIDC and test tooling; exact libraries are pinned in the workspace manifests and lockfile.

## Runtime separation
Backend and frontend execute directly on Ubuntu, not in Docker. Docker Compose provides PostgreSQL and Keycloak only. PostgreSQL hosts the application database and a separate logical Keycloak database. The two databases have separate credentials/ownership and must not share application tables.

## Dependency management
Pin exact versions in manifests, wrapper configuration, image tags, and lockfiles. Prefer framework-managed versions. Do not override managed versions without evidence and documented rationale. Review support status, release notes, advisories, and transitive dependencies before upgrades. Avoid dependencies for functionality already available in the platform.

## Explicit exclusions
Redis, RabbitMQ, Kubernetes, distributed service deployment, and backend/frontend containers are not part of the MVP. Docker Compose is a local dependency topology, not a production orchestration decision.

## Compatibility and version evidence
The approved major/minor technology baseline and local tool availability have been accepted. Exact dependency patch versions must be recorded in the actual Maven/Angular manifests and lockfiles when the workspaces are initialized; do not invent or predeclare versions in documentation. Update this table when executable manifests establish exact pins or an accepted dependency change occurs.
