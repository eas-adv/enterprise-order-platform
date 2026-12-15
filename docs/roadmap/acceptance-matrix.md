# Acceptance Matrix

This matrix links approved requirements and architecture decisions to their implementation evidence. Documentation approval is not implementation verification. Do not mark an item Verified based only on file presence or a written design.

## Status definitions
- **Not started:** no implementation evidence.
- **In progress:** implementation/tests underway.
- **Verified:** acceptance criteria pass with automated tests or reproducible manual evidence.
- **Deferred:** explicitly outside MVP or awaiting a later decision.

## Architecture and foundation
| ID / Area | Source of truth | Acceptance criterion | Required evidence | Status |
|---|---|---|---|---|
| ARC-01 Modular monolith | ADR 0001; architecture/overview; module-boundaries | One Maven backend deployable; logical modules use contracts; no cross-module persistence access | Build artifact; ArchUnit tests; dependency review | Not started |
| ARC-02 Persistence topology | ADR 0002, 0005, 0011; persistence-and-transactions | One PostgreSQL server; application DB with eight module schemas; separate Keycloak DB | Compose inspection; connection/config tests; Flyway migration test | In progress — Stage 04 |
| ARC-03 Runtime topology | ADR 0011; local-environment; README | Backend and Angular run on Ubuntu host; Compose runs PostgreSQL and Keycloak only | Clean-start walkthrough; process/container inspection | Not started |
| ARC-04 Toolchain | ADR 0003; technology-baseline | Java 25, Spring Boot 4.2.x, Maven Wrapper 3.9.x, Node 24, Angular 22, TypeScript 6, PostgreSQL 19 pinned in executable files | Manifest/lockfile/wrapper/image inspection; CI build | Not started |
| ARC-05 Configuration | ADR 0007, 0011; security-architecture; local-environment | Local/test profiles; no committed secrets; local .env ignored | Git ignore test; secret scan; clean configuration test | In progress — Stage 04 |
| ARC-06 API | ADR 0008; api-contracts | REST /api, DTO boundaries, RFC 9457, pagination and idempotency contract | API tests and generated OpenAPI | Not started |
| ARC-07 Security | ADR 0007; security-architecture | OIDC PKCE, JWT validation, role + ownership enforcement | Security integration tests; local Keycloak flow | In progress — Stage 04 |
| ARC-08 Testing | ADR 0010; testing-strategy | JUnit 5, Mockito, Testcontainers PostgreSQL 19, ArchUnit, Angular-supported tests | CI reports and reproducible local test commands | Not started |
| FR-CUS-01..06 | requirements; Customers module | Individual/entity profiles, required fields, normalized tax-ID uniqueness, order snapshot | Domain/API and DB uniqueness tests | Not started |
| FR-CAT-01..05 | requirements; Catalog module | Unique ID/SKU, active-only ordering, explicit BRL, immutable snapshot | Catalog/order integration tests | Not started |
| FR-INV-01..06 | requirements; Inventory module | Single warehouse, balance invariants, authorized/audited adjustments | PostgreSQL integration and auth tests | Not started |
| FR-ORD-01..10 | requirements; Orders module | Atomic placement, valid lifecycle, cancellation/completion rules | API/application, rollback/race tests | Not started |
| FR-RES-01..03 | requirements; Inventory module | Reservation transitions; no automatic expiry | Domain/integration tests | Not started |
| FR-FUL-01..04 | requirements; Processing module | Correct methods, actual completion, actor/time/proof, no partial fulfillment | Processing integration tests | Not started |
| FR-SEC-01..04 | ADR 0007; security-architecture | OIDC validation, role enforcement, ownership, audit | Security integration tests | Not started |
| FR-API-01..03 | ADR 0008; api-contracts | REST /api, Problem Details, idempotency semantics | API contract tests | Not started |
| NFR-REL-01..04 | ADR 0006, 0009; persistence-and-transactions | Atomic operations, no oversell/duplicates, notification isolation | Concurrency/failure tests | Not started |
| NFR-SEC-01..05 | security-architecture | Least privilege, sensitive-data exclusion, CORS, secrets | Security tests and pipeline scans | Not started |
| NFR-MNT-01..04 | ADR 0004; module-boundaries | Module ownership and no dependency cycles | ArchUnit suite | Not started |
| NFR-REP-01..04 | ADR 0003, 0011; local-environment | Pinned toolchain, clean setup, PostgreSQL integration | Clean-environment run and CI | Not started |
| NFR-OBS-01..03 | security-architecture; implementation plan | Structured safe logs, health semantics, diagnosable actions | Operational checks | Not started |
| NFR-ACC-01..02 | frontend architecture | Accessible forms and explicit UI states | Component tests/accessibility review | Not started |

## Critical concurrency and failure evidence
| Scenario | Required invariant | Evidence |
|---|---|---|
| Two customers compete for final units | No overselling | Concurrent PostgreSQL test |
| One item insufficient in multi-item order | No partial order/reservation | Transaction rollback test |
| Cancellation races with processing | Exactly one valid transition | Coordinated race test |
| Completion races with another transition | Stock consumed at most once | Conditional-update test |
| Same key submitted concurrently | One order/reservation set | Unique constraint + concurrent test |
| Same key, different payload | HTTP 409; no second effect | API/idempotency test |
| Adjustment below reserved stock | Rejected; quantities unchanged | Domain/DB test |
| Customer requests another customer's order | Access denied | Security integration test |
| Failure during placement | All required effects roll back | Fault-injection integration test |

## Explicitly deferred / excluded
| Topic | MVP treatment | Status |
|---|---|---|
| Payment integration or manual payment registration | Not included | Deferred |
| Freight, discounts, tax engine, fiscal documents | Not included | Deferred |
| Multiple warehouses, partial fulfillment, returns, reservation expiry | Not included | Deferred |
| Redis, RabbitMQ, transactional outbox | Not included absent a durable external publication requirement | Deferred |
| Kubernetes, microservices, production cloud topology | Not included | Deferred |
| Production OIDC provider, retention/anonymization, production secrets/key rotation | Decide before production | Deferred |
