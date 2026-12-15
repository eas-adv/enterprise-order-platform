# Technology Baseline

This is the implementation baseline; rationale is in [ADR 0003](../adr/0003-platform-technology-baseline.md). Exact patch versions and dependency compatibility must be verified and pinned when manifests are created.

| Component | Approved baseline | Rule |
|---|---|---|
| Java | 25 LTS | Project-scoped JDK; do not require changing global default |
| Spring Boot | 4.2.x | Prefer Spring-managed dependency versions |
| Build | Maven Wrapper, 3.9.x line | Commit wrapper and pin distribution |
| Node.js | 24.x | Pin exact compatible release for local/CI |
| Angular | 22.x | Keep framework and CLI majors aligned |
| TypeScript | 6.0.x | Verify exact Angular 22 compatibility |
| RxJS | Supported 7.x | Stay within Angular compatibility range |
| Database | PostgreSQL 19 | Pin image tag; never use floating latest |
| Migrations | Flyway | One global versioned migration sequence |
| Containers | Docker / Compose | Local dependencies; start Docker on demand |

Backend test stack: JUnit 5, Mockito where isolation is useful, Testcontainers PostgreSQL 19, and ArchUnit. Backend persistence uses Spring Data JPA/Hibernate for ordinary aggregates and explicit SQL for critical locking/conditional updates. Security uses Spring Security Resource Server. Frontend uses an OIDC client compatible with Angular 22 and browser requirements; choose Angular-supported test tooling during workspace initialization.

## Dependency management
Pin exact versions in manifests, wrapper configuration, and lockfiles. Prefer framework-managed versions. Do not override managed versions without evidence and documented rationale. Review support status, release notes, advisories, and transitive dependencies before upgrades. Avoid dependencies for functionality already available in the platform.

## Explicit exclusions
Redis, RabbitMQ, Kubernetes, and distributed service deployment are not part of the MVP. Docker Compose is for local infrastructure, not a production orchestration decision.

## Compatibility gate
Before adding dependencies, verify Spring Boot 4.2 with persistence/security libraries, Flyway with PostgreSQL 19, Testcontainers with the PostgreSQL image, Angular 22 with the selected OIDC client, and ArchUnit with Java 25/Spring. Record exact versions in manifests/lockfiles and update this document if the baseline changes.
