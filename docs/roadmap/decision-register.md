# Decision Register

This is a status index. ADRs are the canonical records of context, decision, consequences, and revisit conditions. Accepted decisions below define the MVP implementation baseline; acceptance evidence is tracked separately in [Acceptance Matrix](acceptance-matrix.md).

## Accepted decisions

| ADR | Decision | Status |
|---|---|---|
| [0001](../adr/0001-modular-monolith-first.md) | One deployable modular monolith | Accepted |
| [0002](../adr/0002-postgresql-as-system-of-record.md) | PostgreSQL 19, one application DB with schema-per-module | Accepted |
| [0003](../adr/0003-platform-technology-baseline.md) | Java 25, Spring Boot 4.2.x, Maven Wrapper 3.9.x, Node 24, Angular 22, TypeScript 6, PostgreSQL 19 | Accepted; Maven distribution discrepancy recorded below |
| [0004](../adr/0004-module-boundaries-and-ownership.md) | Module-owned domain/persistence and application contracts | Accepted |
| [0005](../adr/0005-persistence-and-migration-strategy.md) | One global Flyway sequence, schema-per-module | Accepted |
| [0006](../adr/0006-transactional-order-and-inventory-lifecycle.md) | Atomic order/inventory lifecycle and idempotency | Accepted |
| [0007](../adr/0007-oidc-authentication-and-authorization.md) | OIDC, local Keycloak, JWT resource server, roles + ownership | Accepted |
| [0008](../adr/0008-rest-api-and-error-contracts.md) | REST /api, Problem Details, pagination, idempotency | Accepted |
| [0009](../adr/0009-synchronous-module-communication-in-mvp.md) | Synchronous contracts; no broker/cache in MVP | Accepted |
| [0010](../adr/0010-testing-and-architecture-verification.md) | JUnit 5, Mockito, Testcontainers PostgreSQL 19, ArchUnit | Accepted |
| [0011](../adr/0011-local-runtime-and-workspace-topology.md) | Host-native backend/frontend; Compose PostgreSQL + Keycloak; separate Keycloak DB | Accepted |

## Deferred decisions and open alignment items

| Topic | Current position | Trigger / next action |
|---|---|---|
| Maven distribution alignment | ADR 0003 documents Maven 3.9.x; committed wrapper properties select Maven distribution 3.10.3. Wrapper implementation is 3.3.4, a separate version. | Resolve explicitly before changing the wrapper or ADR: retain 3.10.3 and amend the baseline with compatibility evidence, or pin a 3.9.x distribution. |
| Production OIDC provider | Keycloak local only; provider replaceable | Decide before production |
| Personal-data retention/anonymization | Unspecified | Privacy/legal review before production |
| External notification provider | Not selected | When external delivery is required |
| Transactional outbox | Deferred | Durable external event publication required |
| RabbitMQ / Redis | Excluded from MVP | Measurable async/cache use case and accepted ADR |
| Multiple warehouses | Excluded | Business requirement and inventory redesign |
| Partial fulfillment/returns | Excluded | Approved commercial lifecycle |
| AWS deployment topology | Deferred | After local MVP and CI stabilize |
| Production secrets/key rotation | Deferred | Before production operations |
| Exact dependency patch versions | Pin in Maven/npm/Compose/wrapper files | Workspace initialization and CI verification |
| Global frontend state library | No NgRx initially; use Angular-native state | Demonstrated cross-feature state complexity |

## Governance

A new lasting architectural choice requires an ADR. A change to an accepted decision updates its ADR, affected architecture/requirements docs, acceptance matrix, and tests. Mark replaced ADRs superseded rather than erasing history. A documentation decision is not evidence of implementation completion.
