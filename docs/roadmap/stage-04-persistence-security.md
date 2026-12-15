# Stage 04 — Persistence and Security

- **Date opened:** 2026-12-15
- **Status:** In progress — scope baselined; implementation and runtime validation not yet performed
- **Repository:** `eas-adv/enterprise-order-platform`
- **Branch:** `main`
- **Starting commit:** `d478c292fd99457e503b38708126f85d630dbbb8`

## Approved sources of truth

- ADR 0002: PostgreSQL 19 as the transactional system of record.
- ADR 0005: schema-per-module and one globally ordered Flyway SQL migration sequence.
- ADR 0007: OIDC Authorization Code + PKCE, local Keycloak, backend JWT resource server, role and ownership authorization.
- ADR 0010: JUnit 5 and Testcontainers PostgreSQL 19 for persistence verification.
- ADR 0011: host-native backend and frontend; Compose only for PostgreSQL and Keycloak.
- `docs/architecture/persistence-and-transactions.md` and `docs/architecture/security-architecture.md`.

No accepted ADR is being changed by this stage.

## Baseline findings

- The Maven build already declares Spring Data JPA, Spring Security OAuth2 Resource Server, Flyway, PostgreSQL JDBC, Testcontainers PostgreSQL and JUnit integration dependencies.
- No Flyway migration currently exists; the resource README still describes migrations as future work.
- The default application profile is `local`, but local/test YAML files currently contain logging only; no datasource, Flyway, JPA or OIDC settings are configured.
- PostgreSQL local infrastructure is already provisioned with separate application and Keycloak databases and distinct roles.
- Keycloak runs locally, but no realm/client import configuration is present.
- Inventory contains placeholder persistence types, but no usable JPA entities/repositories or implemented domain behavior. These placeholders are not to be mistaken for completed persistence.
- The accepted architecture requires eight application schemas: identity, customers, catalog, inventory, orders, processing, notifications and audit.

## Construction scope

### Persistence foundation

1. Configure environment-driven datasource settings for local and test profiles; do not commit credentials.
2. Configure Flyway as the only schema-management mechanism, with one global versioned SQL sequence.
3. Add the first migration to create the eight module-owned schemas in the application database. Keep Keycloak's database outside application Flyway.
4. Configure Hibernate schema validation rather than automatic DDL generation; disable Open Session in View and use UTC for JDBC timestamp handling.
5. Add Testcontainers PostgreSQL 19 integration coverage proving the migration chain runs from an empty application database, creates all eight schemas, and records Flyway history.

This stage creates schema boundaries, not commercial tables or aggregates. Module tables, entity mappings, repositories, inventory invariants, locking and transactional workflows belong to the domain/business implementation stage and must be introduced with their owning modules and tests.

### Security foundation

1. Add a local Keycloak realm import with the approved realm roles: CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR and ADMINISTRATOR.
2. Configure a public Angular OIDC client for Authorization Code + PKCE (S256), with local redirect/CORS origins and direct-access grants disabled. Configure an API audience in access tokens.
3. Configure Spring Security as a stateless bearer-token resource server. Validate issuer, signature, expiry and API audience; do not implement password authentication.
4. Map Keycloak realm roles to Spring authorities and enable method-level authorization.
5. Configure explicit local CORS origins; do not use wildcard origins with credentials. Permit only the health endpoint anonymously; protect API routes by default.
6. Add focused tests for unauthenticated rejection, authenticated access, role mapping/authorization, audience validation and CORS policy where the test infrastructure supports them.

The Angular browser login flow is validated with the frontend in Stage 06. Resource ownership checks require customer/order resources and are validated with their business endpoints; this stage must not claim ownership authorization is complete merely because role mapping works.

## Explicit exclusions

- No commercial domain tables, aggregates, repositories or inventory/order behavior.
- No Keycloak password grant, custom password storage, static demo-user passwords or committed secrets.
- No production identity provider, TLS/HTTPS deployment, production CORS origins, secret rotation, data retention/anonymization or legal-compliance claim.
- No Redis, RabbitMQ, outbox, microservices or additional runtime containers.
- No production database backup/HA design.

## Acceptance criteria

- [ ] Local application datasource connects using only environment-provided credentials.
- [ ] Flyway runs a single global versioned migration sequence against the application database only.
- [ ] The eight module schemas are created and owned by the application DB role.
- [ ] Hibernate validates mappings and does not create/update schemas automatically.
- [ ] Testcontainers PostgreSQL 19 proves clean-database migration and schema inventory.
- [ ] Keycloak imports the local realm and exposes OIDC discovery/JWKS for the configured issuer.
- [ ] API audience is present in issued access tokens and is enforced by the backend.
- [ ] Backend rejects missing/invalid/expired/wrong-issuer/wrong-audience bearer tokens.
- [ ] Keycloak realm roles map to the intended Spring authorities; role-protected routes deny insufficient roles.
- [ ] CORS uses an explicit local origin allowlist.
- [ ] Automated tests and a clean Maven verification pass on JDK 25.
- [ ] Local runtime smoke checks pass; local Git checkout is synchronized and clean.
- [ ] Documentation and acceptance matrix reflect only verified behavior.

## Validation record

Implementation commits, test reports, runtime checks, known limitations and final synchronization evidence will be added here before this stage is marked complete.
