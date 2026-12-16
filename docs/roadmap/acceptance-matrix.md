# Acceptance Matrix

This matrix links approved requirements and architecture decisions to their implementation evidence. Documentation approval is not implementation verification. Do not mark an item Verified based only on file presence or a written design.

## Status definitions
- **Not started:** no implementation evidence.
- **In progress:** implementation/tests underway.
- **Verified:** acceptance criteria pass with automated tests or reproducible manual evidence.
- **Partially verified:** core implementation/tests exist, but a specified end-to-end or synchronization proof remains outstanding.
- **Deferred:** explicitly outside MVP or awaiting a later decision.

## Architecture and foundation
| ID / Area | Source of truth | Acceptance criterion | Required evidence | Status |
|---|---|---|---|---|
| ARC-01 Modular monolith | ADR 0001; architecture/overview; module-boundaries | One Maven backend deployable; logical modules use contracts; no cross-module persistence access | Build artifact; ArchUnit tests; dependency review | In progress — Stage 5.3 boundary guardrails pass; complete dependency matrix enforcement remains scheduled for Stage 5.6. |
| ARC-02 Persistence topology | ADR 0002, 0005, 0011; persistence-and-transactions | One PostgreSQL server; application DB with eight module schemas; separate Keycloak DB | Compose inspection; connection/config tests; Flyway migration test | Verified locally — Stage 04 |
| ARC-03 Runtime topology | ADR 0011; local-environment; README | Backend and Angular run on Ubuntu host; Compose runs PostgreSQL and Keycloak only | Clean-start walkthrough; process/container inspection | In progress |
| ARC-04 Toolchain | ADR 0003; technology-baseline | Java 25, Spring Boot 4.2.x, Maven Wrapper 3.9.x, Node 24, Angular 22, TypeScript 6, PostgreSQL 19 pinned in executable files | Manifest/lockfile/wrapper/image inspection; CI build | In progress — Maven Wrapper 3.10.3 versus ADR 0003 Maven 3.9.x remains unresolved |
| ARC-05 Configuration | ADR 0007, 0011; security-architecture; local-environment | Local/test profiles; no committed secrets; local .env ignored | Git ignore test; secret scan; clean configuration test | Verified locally — profiles and environment-driven settings inspected; .env ignored; realm export contains no users/client secret |
| ARC-06 API | ADR 0008; api-contracts | REST /api, DTO boundaries, RFC 9457, pagination and idempotency contract | API tests and generated OpenAPI | Not started |
| ARC-07 Security | ADR 0007; security-architecture | OIDC PKCE, JWT validation, role + ownership enforcement | Security integration tests; local Keycloak flow | Partially verified — Keycloak realm/client and JWT validation are configured and tested; live Keycloak-issued token/API round trip and resource ownership remain outstanding (ownership belongs with business resources) |
| ARC-08 Testing | ADR 0010; testing-strategy | JUnit 5, Mockito, Testcontainers PostgreSQL 19, ArchUnit, Angular-supported tests | CI reports and reproducible local test commands | In progress — backend Stage 04 clean verify passed; full project test strategy remains open |
| ST-04-P01 | Stage 04 plan; ADR 0002/0005/0011 | Environment-driven datasource; one global Flyway sequence; eight owned schemas; Hibernate validate; OSIV off; UTC | Testcontainers PostgreSQL 19; Spring context test; local DB inspection | Verified locally — clean migration and ownership tests passed |
| ST-04-S01 | Stage 04 plan; ADR 0007 | Keycloak realm, public PKCE client, approved roles and API audience mapper | Realm import; OIDC discovery/JWKS; runtime realm inspection | Verified locally — realm/client/roles and discovery/JWKS inspected |
| ST-04-S02 | Stage 04 plan; ADR 0007 | Stateless API; JWT issuer/signature/expiry/audience validation; role conversion and method authorization | RSA/JWKS decoder tests; HTTP security tests; runtime smoke checks | Partially verified — decoder and HTTP/role tests pass separately; no live Keycloak-issued token round trip or integrated realm-claim-to-HTTP authorization test |
| ST-04-S03 | Stage 04 plan | Explicit CORS allowlist; health anonymous; API protected | Automated HTTP tests and live curl preflights | Verified locally — allowed origin HTTP 200; disallowed origin HTTP 403; unauthenticated API HTTP 401; health HTTP 200 |
| ST-04-B01 | Stage 04 plan | JDK 25 clean Maven verification and runtime smoke checks | ./mvnw -B clean verify; Compose/backend/database/OIDC checks | Verified — 23 tests, 0 failures/errors/skips; BUILD SUCCESS; runtime checks recorded in Stage 04 report; implementation commit `69ca64b` published to main and local checkout confirmed clean/synchronized |
| ST-05-00 | Stage 05 plan; business rules; ADR 0004/0006/0007/0009 | All nine design areas approved and recorded: audit direction, identity/customer provisioning, address snapshot, reason codes, idempotency v1, opening stock, customer lifecycle and notification deferral | Approved decision record; updated requirements, architecture and ADRs read back from GitHub | Verified — design closure only (2026-12-16); no implementation claimed |
| ST-05-01 | FR-CUS-01..06; business rules; Customers module | Individual/entity lifecycle, required fields, local CPF/CNPJ validation, normalized uniqueness across active/inactive records, eligibility and order snapshots | JDK 25 `./mvnw -B clean verify`; PostgreSQL 19 Testcontainers; domain, MockMvc, identity-link, audit, lifecycle and uniqueness tests | Verified locally — 46 tests, 0 failures/errors/skips; BUILD SUCCESS (2026-12-16). Live Keycloak token-to-customer API round trip remains outstanding; full ArchUnit dependency matrix remains Stage 5.6 |
| ST-05-02 | FR-CAT-01..05; Catalog module; [Stage 5.2 specification](stage-05-2-catalog-design.md) | Unique normalized SKU, validated description, ACTIVE/INACTIVE lifecycle, active-only eligibility, explicit BRL price and immutable order snapshot contract | Domain, API, PostgreSQL 19 persistence, audit transaction and contract tests; JDK 25 clean verify | Verified locally (2026-12-16) — 66 total backend tests, 0 failures/errors/skips; Catalog domain 7 and PostgreSQL/MockMvc integration 13 passed; BUILD SUCCESS on JDK 25.0.5.1 with PostgreSQL 19 Testcontainers |
| ST-05-03 | FR-INV-01..06; FR-RES-01..03; [Stage 5.3 specification](stage-05-3-inventory-design.md) | Stock invariants, one-time opening, audited adjustments, one reservation batch/order, atomic reserve/consume/release, no oversell, authenticated paginated balance listing and unknown-product 404 | Domain/API tests; PostgreSQL 19 Testcontainers constraints, locking, rollback and coordinated concurrency tests; Catalog contract boundary tests | **Verified locally (2026-12-16)** — JDK 25.0.5.1 `./mvnw -B clean verify`: 101 tests, 0 failures/errors/skips; Inventory integration 24/24; PostgreSQL 19 Testcontainers, concurrency, rollback, append-only, constraints, API Problem Details/pagination and ArchUnit guardrails passed. Validated on commit `55774eb73d264694677df6844555dbbbfdf8c2f1`. |
| ST-05-04 | FR-ORD-01..10; FR-API-02..03; [Stage 5.4 specification](stage-05-4-orders-design.md) | Atomic placement, immutable customer/product/address snapshots, scoped idempotency, authorized order reads | Domain/API, PostgreSQL 19 transaction, real Inventory contract, rollback, audit, duplicate-key and coordinated race tests | **Verified locally (2026-12-16).** CI and local JDK 25.0.5.1 `./mvnw -B clean verify`: 121 tests, 0 failures/errors/skips; Orders PostgreSQL transaction tests 6/6; real Orders→Inventory contract tests 3/3; domain/unit and module-boundary tests passed. Local `main` synchronized to `d3e5c3645d8db586c92da0e69358067c2a2780e8`; working tree clean. Implementation commit `2baed86c4e2329a08187d7a2f0a9c6c920ca17f9`.
| ST-05-05 | FR-FUL-01..04; cancellation business rules; [Stage 5.5 specification](stage-05-5-processing-design.md) | Three permitted order transitions, role/ownership-controlled cancellation, actual fulfillment completion, actor/time/proof and atomic reservation release/consumption | PostgreSQL 19 transaction, authorization, audit rollback, invalid transition, concurrency and module-boundary tests | **Implementation and consolidated local verification passed (2026-12-16); final documentation synchronization pending.** User-run JDK 25.0.5.1 `./mvnw -B clean verify`: **155 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**; PostgreSQL 19 Testcontainers, transaction, rollback, concurrency, security and module-boundary suites passed; executable JAR packaged. No Stage 5.5 CI run was started; GitHub Actions remains manual-dispatch-only and one consolidated run is deferred under the quota policy. Final implementation/test-fix commits include `88ca99fbb6a9be02e7962bf6e4df134e2ff3d459`, `9c5296331789298993629def4bf919ea2fbbae80`, `1e667699b9ccd86d13edd90a9561d552afe1d97c` and `e1c844f93e70f6a0da43760434a05e259685ec4d`.

**Increments 5.5.2 and 5.5.3 implemented and published; consolidated verification pending.** Processing start/completion use conditional Orders contracts; completion consumes Inventory reservation and persists immutable fulfillment evidence (method sourced from Orders, actor/time/proof). Owner/operations-scoped completion read uses the Orders ownership contract. PostgreSQL tests cover collection and delivery, success, audit rollback (Processing and Inventory), proof-reference limit, immutability, invalid transitions, cancellation/start race and competing completions; HTTP tests cover start/completion/read authorization and input validation. Cross-module acceptance coverage for cancellation/start races, invalid transitions, completion races, collection/delivery, audit rollback, ownership, immutability, API validation, migrations and ArchUnit is now implemented and documented as increment 5.5.4; execution is pending. GitHub Actions is manual-only to conserve the Free quota. Remaining: consolidated local `clean verify`, one final CI run and synchronized clean local `main`. |
| ST-05-06 | FR-SEC-02..04; Audit module; ADR 0004/0007 | Resource ownership, role authorization, append-only audit in required transactions, dependency matrix enforcement | Security/audit integration tests and ArchUnit positive/negative tests | Not started |
| ST-05-07 | Stage 05 plan; all Stage 05 requirements | Full backend acceptance and evidence-based documentation closure | JDK 25 clean verify, complete Flyway/Testcontainers suite, concurrency evidence, clean synchronized main | Not started |
| FR-CUS-01..06 | requirements; Customers module | Individual/entity profiles, required fields, local CPF/CNPJ check digits, normalized tax-ID uniqueness, lifecycle and order-eligibility contract | Domain/API and PostgreSQL uniqueness, identity mapping and audit tests; JDK 25 clean verify | Verified locally — all 46 backend tests passed; Customers domain, API, persistence, identity mapping and audit integration tests passed (2026-12-16) |
| FR-CAT-01..05 | requirements; Catalog module | Unique ID/SKU, active-only ordering, explicit BRL, immutable snapshot | Catalog/order integration tests | Verified locally — Product domain and Catalog PostgreSQL/MockMvc integration tests passed within the 66-test JDK 25 clean verify (2026-12-16); Orders snapshot consumption remains to be verified in Stage 5.4 |
| FR-INV-01..06 | requirements; Inventory module; Stage 5.3 specification | Single warehouse, opening prerequisite, balance invariants, authorized/audited adjustments, paginated product balance reads and unknown-product 404 | PostgreSQL integration, constraints, API authorization, pagination/sort, unknown-product and audit rollback tests | **Verified locally** — all 101 backend tests passed on JDK 25.0.5.1; Inventory's 24 integration tests verify constraints, append-only history, reason/sign validation, malformed enum handling, pagination/sort, Problem Details and audit rollback. |
| FR-ORD-01..10 | requirements; Orders module; [Stage 5.4 specification](stage-05-4-orders-design.md) | Atomic placement, immutable snapshots, customer ownership and authorized reads; lifecycle transitions remain Stage 5.5 | API/application, rollback/race, idempotency and ownership tests | **Verified locally (2026-12-16)** — all 121 backend tests passed on JDK 25.0.5.1 with PostgreSQL 19 Testcontainers; Orders transaction 6/6 and real Inventory contract 3/3 passed. Lifecycle transitions remain Stage 5.5. |
| FR-RES-01..03 | requirements; Inventory module; Stage 5.3 specification | One reservation batch/order; RESERVED→CONSUMED/RELEASED; atomic multi-item operations; no automatic expiry | Domain/integration, duplicate batch, terminal transition and coordinated concurrency tests | **Verified locally** — reservation lifecycle, final-unit contention, adjustment/reservation race, consume/release race, reverse-order multi-product locking and audit rollback tests passed within the 101-test JDK 25 verification. |
| FR-FUL-01..04 | requirements; Processing module | Correct methods, actual completion, actor/time/proof, no partial fulfillment | Processing integration tests | Not started |
| FR-SEC-01..04 | ADR 0007; security-architecture | OIDC validation, role enforcement, ownership, audit | Security integration tests | Not started — full business ownership and audit enforcement remain for later domain stages |
| FR-API-01..03 | ADR 0008; api-contracts; Stage 5.4 specification | REST /api, Problem Details, idempotency semantics and CORS header allowance | API contract and CORS preflight tests | Stage 5.4 implementation in progress |
| NFR-REL-01..04 | ADR 0006, 0009; persistence-and-transactions | Atomic operations, no oversell/duplicates, notification isolation | Concurrency/failure tests | Not started |
| NFR-SEC-01..05 | security-architecture | Least privilege, sensitive-data exclusion, CORS, secrets | Security tests and pipeline scans | In progress — Stage 04 local controls verified; broader application and pipeline controls remain |
| NFR-MNT-01..04 | ADR 0004; module-boundaries | Module ownership and no dependency cycles | ArchUnit suite | In progress — initial ArchUnit guardrails pass; full dependency matrix enforcement remains |
| NFR-REP-01..04 | ADR 0003, 0011; local-environment | Pinned toolchain, clean setup, PostgreSQL integration | Clean-environment run and CI | In progress — backend JDK 25 verification passed; Maven wrapper discrepancy and full clean-environment/CI validation remain |
| NFR-OBS-01..03 | security-architecture; implementation plan | Structured safe logs, health semantics, diagnosable actions | Operational checks | In progress — health endpoint verified; broader observability remains |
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

### Stage 5.0 design-closure evidence
| Decision area | Acceptance criterion | Documentation evidence | Status |
|---|---|---|---|
| Identity/customer mapping | Issuer+subject mapping, administrator-only audited provisioning, fail-closed behavior, no auto-link/self-registration, inactive-order denial | Business Rules; Security Architecture; ADR 0007 | Verified — design only |
| Fulfillment address | Direct-delivery address required and snapshotted at placement; collection optional | Business Rules; Domain Model; ADR 0006 | Verified — design only |
| Inventory/cancellation reasons | Exact stable codes and actor/sign applicability recorded | Business Rules; Domain Model | Verified — design only |
| Idempotency | Versioned canonicalization, SHA-256, replay and conflict semantics recorded | Business Rules; Persistence; ADR 0006 | Verified — design only |
| Audit dependency | Producer-to-Audit contract only; no reverse dependency or direct writes | Module Boundaries; ADR 0004 | Verified — design only; ArchUnit implementation remains pending |
| Opening stock | One-time positive audited opening adjustment defined | Business Rules; Domain Model | Verified — design only |
| Customer lifecycle | ACTIVE/INACTIVE, eligibility, uniqueness and administrative status changes defined | Business Rules; Domain Model; Security Architecture | Verified — design only |
| Notifications | Runtime delivery and attempt/outcome persistence excluded | ADR 0009; Stage 05 plan | Verified — design only |


### Stage 5.3 design-approval evidence

| Decision area | Acceptance criterion | Documentation evidence | Status |
|---|---|---|---|
| Balance model | BIGINT quantities; derived available; zero for missing balance; DB invariants | Stage 5.3 specification; Business Rules; Domain Model | Approved — design only |
| Opening and adjustments | One-time opening prerequisite; exact reason/sign rules; actor; append-only history | Stage 5.3 specification; Business Rules; Persistence | Approved — design only |
| Reservation lifecycle | One batch per order for lifetime; terminal transitions; all-or-nothing | Stage 5.3 specification; Domain Model | Approved — design only |
| Contracts and transactions | Orders reserve/release; Processing consumes; same transaction as caller and Audit | Stage 5.3 specification; Module Boundaries; Persistence | Approved — design only |
| Concurrency | Deterministic UUID lock ordering; SELECT FOR UPDATE; conditional updates and constraints | Stage 5.3 specification; Persistence | Approved — design only |
| API/security | Authenticated reads; operator/admin adjustments; RFC 9457 errors | Stage 5.3 specification; API contracts | Approved — design only |
| Exclusions | One warehouse; no lots, expiry, returns, partial fulfillment or automatic expiry | Stage 5.3 specification; Business Rules | Approved — design only |