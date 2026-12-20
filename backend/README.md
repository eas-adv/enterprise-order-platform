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

## Customer identity provisioning architecture

The approved target design is documented in [ADR 0012 — Customer Identity Provisioning and Reconciliation](../docs/architecture/adr/0012-customer-identity-provisioning.md). The backend will coordinate customer identity creation through the Keycloak Admin REST API using a durable, internally orchestrated Saga. PostgreSQL stores the operation state and remains the commercial customer system of record. The backend assigns the fixed `CUSTOMER` role and persists the customer plus external identity mapping atomically.

The design includes idempotency, retry, compensation and bidirectional reconciliation, restricted to customer identity provisioning. Keycloak administrative credentials remain backend-only. Do not use XA/JTA/2PC for the Keycloak REST call, access the Keycloak internal database, enable Direct Access Grants, or introduce a broker/microservice for this workflow. This is an accepted design; implementation and operational configuration remain pending.
