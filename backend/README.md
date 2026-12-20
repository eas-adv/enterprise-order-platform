# Backend

Spring Boot modular monolith: one Maven project and one deployable application organized by business capability.

## Current implementation status

The backend MVP was completed in Stage 05 and formally accepted on 2026-12-17.

- Java 25 and Spring Boot 4.2.x application.
- Maven Wrapper implementation 3.3.4 selecting Maven distribution 3.10.3.
- Eight business modules with documented application contracts and executable architecture boundaries.
- PostgreSQL persistence with Flyway migrations V1–V8.
- Customers, Catalog, Inventory, Orders, Processing/Fulfillment and audit capabilities.
- Keycloak OIDC identity foundation and Spring Security JWT resource server.
- Transactional, authorization, ownership, concurrency, audit and integration tests.

The consolidated local verification used JDK 25.0.5.1 and PostgreSQL 19 / Keycloak 26.8.3 Testcontainers. Result: BUILD SUCCESS; 179 tests, 0 failures, 0 errors, 0 skipped; process exit code 0. Persisted execution evidence and scope limitations are recorded in docs/roadmap/execution-log.md.

This is MVP/backend acceptance evidence, not a claim of production readiness, production identity-provider configuration, external penetration testing, or completion of deferred capabilities.

## Build

Run the Maven Wrapper from this directory with a project-scoped JDK 25. Java 21 remains the machine-wide default and must not be changed for this project.

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
./mvnw -B clean verify
```

Docker is normally kept stopped to conserve resources. Start Docker on demand before Testcontainers-backed validation and verify Docker Engine availability. Persist validation logs and exit codes under ~/.local/state/enterprise-order-platform/validation/.

Do not rerun the consolidated backend verification without a concrete reason; use the recorded Stage 5.7 evidence unless source changes or a new acceptance requirement justify another run.

See the architecture and roadmap documents at the repository root for module ownership, persistence, security, and acceptance requirements.

## Customer identity and account onboarding architecture

The approved target is documented in [ADR 0012 — Self-Service Identity Registration and Customer Account Approval](../docs/architecture/adr/0012-customer-identity-provisioning.md). Customers create authentication identities through Keycloak's public OIDC registration flow. Keycloak owns credentials, email verification and authentication; the EOP owns commercial customer accounts and approval state.

After OIDC authentication, the backend derives the validated issuer+subject principal and creates the customer profile, Identity-owned external-principal mapping and audit fact in one PostgreSQL transaction. New accounts start as PENDING_APPROVAL. Only a linked ACTIVE customer may use commercial capabilities. An unlinked Keycloak identity is a valid resumable onboarding state.

The backend does not create customer identities through Keycloak Admin REST, does not hold Users.manage for this flow, and does not use a Saga, compensation, cleanup or reconciliation scheduler. The exact restricted Keycloak 26.8.3 registration-flow mechanism for assigning only CUSTOMER is an implementation gate. The current manual-subject provisioning API remains transitional until replaced and validated.
