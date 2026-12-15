# ADR 0011: Run Application Workspaces on the Host and Infrastructure in Compose

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The project is developed on Ubuntu and needs a simple, reproducible local workflow. Containerizing every process would add image/build orchestration without a current need. PostgreSQL and an OIDC provider are infrastructure dependencies; Java/Spring Boot and Angular are the applications being actively developed and debugged.

## Decision
Use one backend Maven project containing all logical business modules and producing one deployable Spring Boot application. Use one separate Angular workspace organized by business feature. Run both applications directly on the Ubuntu host.

Use Docker Compose for PostgreSQL 19 and Keycloak only. PostgreSQL hosts two separate logical databases: `enterprise_order_platform` for application schemas and `keycloak` for Keycloak persistence. Application Flyway migrations target only the application database. Keep Compose configuration at repository root in `compose.yaml`, with supporting Docker configuration under `infrastructure/docker/`. Provide a placeholder-only `.env.example`; ignore the populated local `.env`.

Use Spring configuration profiles for local and test execution, with production reserved for future deployment. Secrets are injected through environment configuration and never committed. Start Docker on demand; do not require Docker auto-start at system boot.

## Consequences
**Positive:** fast host-native edit/debug cycles; one application transaction manager; infrastructure lifecycle remains reproducible; Keycloak data is isolated from business data.

**Negative:** contributors need compatible host runtimes; local environment documentation must track real Compose/manifests; one PostgreSQL server remains a shared operational dependency.

## Revisit when
A concrete CI, deployment, isolation, or developer-experience requirement justifies containerizing an application or changing database topology. Record the driver, security implications, local workflow, and migration impact in a new or superseding ADR.
