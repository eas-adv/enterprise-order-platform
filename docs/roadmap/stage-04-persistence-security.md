# Stage 04 — Persistence and Security

- **Date opened:** 2026-12-15
- **Implementation validation date:** 2026-12-15
- **Status:** Completed — implementation committed and published to main; local checkout synchronized and verified clean.
- **Repository:** eas-adv/enterprise-order-platform
- **Branch:** main
- **Starting commit:** d478c292fd99457e503b38708126f85d630dbbb8

## Approved sources of truth

- ADR 0002: PostgreSQL 19 as the transactional system of record.
- ADR 0005: schema-per-module and one globally ordered Flyway SQL migration sequence.
- ADR 0007: OIDC Authorization Code + PKCE, local Keycloak, backend JWT resource server, role and ownership authorization.
- ADR 0010: JUnit 5 and Testcontainers PostgreSQL 19 for persistence verification.
- ADR 0011: host-native backend and frontend; Compose only for PostgreSQL and Keycloak.
- docs/architecture/persistence-and-transactions.md and docs/architecture/security-architecture.md.

No accepted ADR is being changed by this stage.

## Baseline findings

- Maven already declared Spring Data JPA, Spring Security OAuth2 Resource Server, Flyway, PostgreSQL JDBC, Testcontainers PostgreSQL and JUnit integration dependencies.
- No Flyway migration existed.
- The default application profile was local, but local/test YAML files contained logging only; datasource, Flyway, JPA and OIDC settings were absent.
- PostgreSQL local infrastructure provided separate application and Keycloak databases and distinct roles.
- Keycloak ran locally, but no realm/client import configuration existed.
- Inventory contained placeholder persistence types, but no usable JPA entities/repositories or implemented domain behavior.
- The accepted architecture requires eight application schemas: identity, customers, catalog, inventory, orders, processing, notifications and audit.

## Implemented changes

### Persistence

- Added environment-driven datasource configuration in application-local.yml and application-test.yml; credentials are supplied through environment variables and are not committed.
- Enabled Flyway at classpath:db/migration as the single global migration sequence.
- Added V1__create_module_schemas.sql, creating exactly the eight module-owned schemas in the application database. Keycloak's database remains outside application Flyway.
- Configured Hibernate ddl-auto=validate, disabled Open Session in View and set JDBC timezone to UTC.
- Added Testcontainers PostgreSQL 19 coverage for clean migration, schema inventory and schema ownership.
- The Spring context persistence test verifies the Flyway migration is applied and the eight schemas exist.

### Security

- Added the local Keycloak realm export at infrastructure/docker/keycloak/realm-export/enterprise-order-platform-realm.json and enabled startup import using --import-realm in Compose.
- The realm defines CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR and ADMINISTRATOR.
- Configured the public enterprise-order-platform-web client for Authorization Code flow, PKCE S256, local redirect/origin values and disabled Direct Access Grants.
- Configured the enterprise-order-platform-api audience mapper for access tokens.
- Added stateless Spring Security resource-server configuration with issuer, timestamp/signature and API audience validation.
- Added a converter that maps only the four approved realm roles to Spring authorities; unknown roles are ignored.
- Enabled method security, exposed only /actuator/health anonymously, protected /api/**, and denied other unmatched routes.
- Added an explicit CORS allowlist for the configured Angular origin, without credentialed cross-origin requests.
- No password grant, demo users, committed client secret or credential values were introduced.

## Files changed or added

- backend/pom.xml: Spring MVC test and Spring Security test dependencies (test scope).
- backend/src/main/resources/application-local.yml
- backend/src/main/resources/application-test.yml
- backend/src/main/resources/db/migration/V1__create_module_schemas.sql
- backend/src/main/java/com/easadv/enterpriseorderplatform/security/ApiAudienceValidator.java
- backend/src/main/java/com/easadv/enterpriseorderplatform/security/KeycloakRealmRoleConverter.java
- backend/src/main/java/com/easadv/enterpriseorderplatform/security/SecurityConfiguration.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/persistence/FlywayPostgreSQLIntegrationTest.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/persistence/SpringBootPersistenceIntegrationTest.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/security/ApiAudienceValidatorTest.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/security/JwtDecoderIntegrationTest.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/security/KeycloakRealmRoleConverterTest.java
- backend/src/test/java/com/easadv/enterpriseorderplatform/security/SecurityHttpIntegrationTest.java
- compose.yaml
- infrastructure/docker/keycloak/realm-export/enterprise-order-platform-realm.json

## Automated validation

Executed locally from backend/ with OpenJDK 25.0.5.1 and Maven Wrapper distribution 3.10.3 using ./mvnw -B clean verify.

**Result: BUILD SUCCESS.** Surefire reported 23 tests, 0 failures, 0 errors and 0 skipped:

| Test suite | Tests |
|---|---:|
| ModuleBoundaryTest | 3 |
| FlywayPostgreSQLIntegrationTest | 1 |
| SpringBootPersistenceIntegrationTest | 1 |
| ApiAudienceValidatorTest | 3 |
| JwtDecoderIntegrationTest | 5 |
| KeycloakRealmRoleConverterTest | 3 |
| SecurityHttpIntegrationTest | 7 |
| **Total** | **23** |

The JWT decoder tests use an RSA key pair and a local JWKS HTTP endpoint. They prove acceptance of a valid signed token and rejection of an unknown signing key, wrong issuer, expired token and wrong audience. HTTP security tests prove health access, API authentication behavior, stateless handling, method-level role authorization and CORS policy. The test HTTP requests use Spring Security mock JWT support; they do not use a token issued by the running Keycloak realm.

## Local runtime validation

- Docker Engine was started on demand; it was not enabled at boot.
- docker compose up -d --wait --wait-timeout 300 completed and PostgreSQL 19 / Keycloak 26.8.3 reported healthy.
- The application database contained all eight module schemas, each owned by eop_app.
- Keycloak OIDC discovery returned the configured realm issuer and expected authorization/token/JWKS endpoints; the JWKS endpoint returned RSA keys.
- The imported realm was inspected through Keycloak administration tooling. The four approved realm roles and the public web client settings, PKCE S256 and API audience mapper were confirmed.
- The realm export contains one public client, no exported users and no client secret.
- The backend started with the local profile, connected to PostgreSQL, initialized Hibernate and validated the Flyway migration.
- Runtime smoke checks: /actuator/health returned HTTP 200; an unauthenticated request to /api/ returned HTTP 401.
- Live CORS preflight from http://localhost:4200 returned HTTP 200 with the exact allowed-origin header. A preflight from http://localhost:4300 returned HTTP 403 without an allow-origin header.
- docker compose config --quiet passed.
- git diff --check passed; .env was confirmed ignored by Git.

## Acceptance assessment and limitations

| Criterion | Assessment | Evidence / limitation |
|---|---|---|
| Environment-driven local datasource | Verified | Backend connected to local application DB using environment configuration. |
| One global Flyway sequence, application DB only | Verified | V1 migration applied; Keycloak uses its own database. |
| Eight schemas and application-role ownership | Verified | Testcontainers ownership assertion and live DB query. |
| Hibernate validate, OSIV disabled, UTC | Verified | Spring integration assertions and profile inspection. |
| Clean PostgreSQL 19 migration | Verified | Testcontainers migration and Spring context tests passed. |
| Local Keycloak realm and OIDC discovery/JWKS | Verified | Runtime discovery/JWKS and imported realm inspection. |
| API audience included in an issued token and enforced | Partially verified | Realm mapper and backend validator are configured; validator is tested. A real access token issued by this realm was not obtained and sent to the live API. |
| JWT signature, issuer, expiry and audience rejection | Verified in decoder tests | Real RSA signing and local JWKS endpoint; live Keycloak-issued token path remains untested. |
| Realm role mapping and role-protected route | Verified separately | Converter unit tests and method-security HTTP tests pass. An end-to-end test from a Keycloak-shaped realm_access.roles claim through the live decoder to HTTP authorization is not yet present. |
| Explicit local CORS allowlist | Verified | Automated tests and live authorized/unauthorized preflight requests. |
| JDK 25 clean Maven verification | Verified | 23 tests passed; BUILD SUCCESS. |
| Runtime smoke checks | Verified | Containers, database, OIDC endpoints, health, protected API and CORS checked. |
| Documentation and clean local synchronization | Verified | Implementation commit `69ca64b` is published; local HEAD and origin/main both point to `69ca64b`, and `git status -sb` reports a clean synchronized main branch. |

### Known warnings and follow-up items

- Flyway emitted a compatibility warning because PostgreSQL 19 is newer than the latest PostgreSQL version verified by that Flyway release (18). The migration and tests nevertheless passed. Reassess compatibility as Flyway support evolves; do not suppress the warning without evidence.
- Mockito/JDK emitted a dynamic-agent self-attachment warning during tests. It did not fail the build.
- Maven Wrapper distribution is 3.10.3 while ADR 0003 specifies the Maven 3.9.x line. This pre-existing discrepancy was not changed in Stage 04.
- A live Keycloak-issued access-token request to the backend remains an explicit evidence gap. Do not enable password grant or add static demo credentials merely to manufacture this evidence.
- The existing realm import option does not automatically reconcile a realm that already exists in the persistent Keycloak database. Realm changes after first import require a deliberate administration/update procedure.
- Customer/resource ownership authorization is not implemented because business resources are outside this stage.
- Angular browser login is validated in Stage 06, not here.
- Production IdP, HTTPS/TLS deployment, secret rotation, backup/HA, retention and compliance remain outside scope.

## Scope boundary

This stage establishes persistence and security foundations only. It does not add commercial tables, aggregates, repositories, inventory/order behavior, frontend login or resource ownership rules. No ADR was changed.

## Git and publication state

- Implementation commit: `69ca64b` — `feat(stage-04): implement persistence and security foundations`.
- The commit contains 15 files, with 956 insertions and one deletion; staged diff validation passed.
- `git push origin main` completed successfully; GitHub accepted the update from `069d69a` to `69ca64b`.
- Post-push local verification reported `69ca64b (HEAD -> main, origin/main, origin/HEAD)` and `## main...origin/main`, confirming a clean synchronized checkout.
- The local `.env` remained excluded from the commit; only the explicitly staged Stage 04 implementation paths were included.
- Stage 04 is closed within its approved scope. The live Keycloak-issued-token round trip remains a documented evidence limitation, not a claim of full end-to-end verification.
