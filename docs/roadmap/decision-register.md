# Decision Register

This is a status index. ADRs are the canonical records of context, decision, consequences, and revisit conditions.

## Accepted decisions
| ADR | Decision | Status |
|---|---|---|
| [0001](../adr/0001-modular-monolith-first.md) | Modular monolith for MVP | Accepted |
| [0002](../adr/0002-postgresql-as-system-of-record.md) | PostgreSQL 19, one DB/schema per module | Accepted |
| [0003](../adr/0003-platform-technology-baseline.md) | Java 25, Spring Boot 4.2, Maven Wrapper, Node 24, Angular 22, TypeScript 6, PostgreSQL 19 | Accepted; compatibility gate remains |
| [0004](../adr/0004-module-boundaries-and-ownership.md) | Module-owned domain/persistence and contracts | Accepted |
| [0005](../adr/0005-persistence-and-migration-strategy.md) | One global Flyway sequence, schema-per-module | Accepted |
| [0006](../adr/0006-transactional-order-and-inventory-lifecycle.md) | Atomic order/inventory lifecycle and idempotency | Accepted |
| [0007](../adr/0007-oidc-authentication-and-authorization.md) | OIDC, Keycloak locally, JWT resource server, roles + ownership | Accepted |
| [0008](../adr/0008-rest-api-and-error-contracts.md) | REST /api, Problem Details, pagination, idempotency | Accepted |
| [0009](../adr/0009-synchronous-module-communication-in-mvp.md) | Synchronous contracts; no broker/cache in MVP | Accepted |
| [0010](../adr/0010-testing-and-architecture-verification.md) | JUnit 5, Mockito, Testcontainers PostgreSQL 19, ArchUnit | Accepted |

## Deferred decisions
| Topic | Current position | Trigger / next action |
|---|---|---|
| Production OIDC provider | Keycloak local only; provider replaceable | Decide before production |
| Personal-data retention/anonymization | Unspecified | Privacy/legal review before production |
| External notification provider | Not selected | When external delivery is required |
| Transactional outbox | Deferred | Durable external event publication required |
| RabbitMQ / Redis | Excluded from MVP | Measurable async/cache use case |
| Multiple warehouses | Excluded | Business requirement and inventory redesign |
| Partial fulfillment/returns | Excluded | Approved commercial lifecycle |
| AWS deployment topology | Deferred | After local MVP and CI stabilize |
| Production secrets/key rotation | Deferred | Before production operations |
| Exact dependency patch versions | Pin when manifests are created | Compatibility and security verification |

## Governance
A new lasting architectural choice requires an ADR. A change to an accepted decision updates its ADR, affected architecture/requirements docs, acceptance matrix, and tests. Mark replaced ADRs superseded rather than erasing history.
