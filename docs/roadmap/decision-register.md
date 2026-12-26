# Decision Register

This is a status index. ADRs are the canonical records of context, decision, consequences, and revisit conditions. Accepted decisions below define the MVP implementation baseline; acceptance evidence is tracked separately in [Acceptance Matrix](acceptance-matrix.md).

## Accepted decisions

| ADR | Decision | Status |
|---|---|---|
| [0001](../adr/0001-modular-monolith-first.md) | One deployable modular monolith | Accepted |
| [0002](../adr/0002-postgresql-as-system-of-record.md) | PostgreSQL 19, one application DB with schema-per-module | Accepted |
| [0003](../adr/0003-platform-technology-baseline.md) | Java 25, Spring Boot 4.2.x, Maven Wrapper distribution 3.10.3, Node 24, Angular 22, TypeScript 6, PostgreSQL 19 | Accepted |
| [0004](../adr/0004-module-boundaries-and-ownership.md) | Module-owned domain/persistence and application contracts | Accepted |
| [0005](../adr/0005-persistence-and-migration-strategy.md) | One global Flyway sequence, schema-per-module | Accepted |
| [0006](../adr/0006-transactional-order-and-inventory-lifecycle.md) | Atomic order/inventory lifecycle and idempotency | Accepted |
| [0007](../adr/0007-oidc-authentication-and-authorization.md) | OIDC, local Keycloak, JWT resource server, roles + ownership | Accepted |
| [0008](../adr/0008-rest-api-and-error-contracts.md) | REST /api, Problem Details, pagination, idempotency | Accepted |
| [0009](../adr/0009-synchronous-module-communication-in-mvp.md) | Synchronous contracts; no broker/cache in MVP | Accepted |
| [0010](../adr/0010-testing-and-architecture-verification.md) | JUnit 5, Mockito, Testcontainers PostgreSQL 19, ArchUnit | Accepted |
| [0011](../adr/0011-local-runtime-and-workspace-topology.md) | Host-native backend/frontend; Compose PostgreSQL + Keycloak; separate Keycloak DB | Accepted |
| [0012](../architecture/adr/0012-customer-identity-provisioning.md) | Self-service Keycloak identity registration, resumable EOP customer onboarding, and administrator approval lifecycle | Accepted — implementation present; live acceptance partially verified in Stage 06 |
| [0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md) | Separate customer and staff identities into two realms in one Keycloak installation; issuer-specific API trust and roles | Accepted — implementation present; live token/negative acceptance partially verified in Stage 06 |

## Accepted architectural direction — implementation not authorized

| ADR | Direction | Status |
|---|---|---|
| [0014](../architecture/adr/0014-global-multi-account-browser-session-bff.md) | Global multi-account browser session using a Spring Boot BFF, server-side account registry/token custody, and one active identity shared across tabs | Accepted as target architectural direction only. **Implementation blocked** pending same-realm refresh policy, targeted Keycloak revocation, cross-tab convergence, security/durability, migration gates, and a separately approved implementation plan. |

ADR 0014 does not yet supersede ADR 0013's current browser OIDC/session implementation. The accepted two-realm identity separation and existing browser flow remain authoritative until all gates pass and a controlled migration is explicitly approved.

## Stage 05 design decisions — closed

All nine Stage 5.0 decision areas were approved and closed on 2026-12-16. Canonical rules are recorded in Business Rules, Domain Model, Module Boundaries, Persistence and Transactions, Security Architecture, and ADRs 0004, 0006, 0007 and 0009. Implementation increments 5.1 Customers, 5.2 Catalog, 5.3 Inventory, 5.4 Orders, 5.5 lifecycle/fulfillment, 5.6 architecture/security consolidation and 5.7 acceptance are complete. Stage 5.7 passed the clean JDK 25.0.5.1 backend verification on 2026-12-17 with 179 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS and exit code 0. PostgreSQL 19 and Keycloak 26.8.3 Testcontainers, Flyway V1–V8, transactional/concurrency, security/ownership/audit and module-isolation tests passed. The user confirmed local main synchronized with GitHub main at 28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a, with a clean working tree and clean diff check. Stage 05 is formally closed. GitHub Actions remained untriggered under the approved quota policy.

| Decision | Approved outcome | Canonical record |
|---|---|---|
| Identity/customer mapping | Issuer+subject; Identity owns mapping; self-service Keycloak registration; authenticated EOP link; resumable unlinked identity; no attribute auto-link; PENDING_APPROVAL lifecycle and ACTIVE-only commercial eligibility | Business Rules; Security Architecture; ADR 0012 |
| Fulfillment address | Collection optional; direct delivery complete address at placement; immutable order snapshot | Business Rules; Domain Model; ADR 0006 |
| Inventory reason codes | OPENING_BALANCE, RECEIPT, FOUND_STOCK, DAMAGE, LOSS, COUNT_CORRECTION with sign applicability | Business Rules; Domain Model |
| Cancellation reason codes | CUSTOMER_REQUEST, DUPLICATE_ORDER, OPERATIONAL_ISSUE, ADMINISTRATIVE_CORRECTION with actor restrictions; CONFIRMED-only | Business Rules; ADR 0006 |
| Idempotency canonicalization | Versioned v1; normalized UUIDs; sorted unique lines; fulfillment/address included; SHA-256 UTF-8; exact replay; 409 on mismatch | Business Rules; Persistence; ADR 0006 |
| Audit direction | Producers call Audit's published contract in same transaction; Audit has no producer dependencies; no direct table writes | Module Boundaries; ADR 0004 |
| Opening stock | One-time positive audited OPENING_BALANCE per product | Business Rules; ADR 0006 |
| Customer lifecycle | PENDING_APPROVAL, ACTIVE, REJECTED, SUSPENDED; ACTIVE-only commercial eligibility; unique CPF/CNPJ across all states; audited admin decisions | Business Rules; Domain Model; ADR 0012 |
| Notifications | No MVP delivery or attempt/outcome persistence; extension seam only | ADR 0009; Stage 05 plan |

## Stage 5.2 Catalog decisions — approved

The user approved the complete Catalog decision package on 2026-12-16. The implementation specification is [Stage 5.2 Catalog](stage-05-2-catalog-design.md).

| Decision | Approved outcome | Canonical record |
|---|---|---|
| Product identity | Server UUID; no physical deletion | Stage 5.2 specification |
| SKU | Required; trim + uppercase Locale.ROOT; 1–64 chars; unique across active/inactive; editable if unique | Stage 5.2 specification |
| Description | Required, trimmed, 1–1,000 chars | Stage 5.2 specification |
| Price/currency | BigDecimal; nonnegative; max 2 fractional digits (reject excess); PostgreSQL NUMERIC(19,2); BRL only; decimal-string API | Stage 5.2 specification |
| Lifecycle | ACTIVE/INACTIVE; create ACTIVE; admin may toggle; only ACTIVE eligible for new orders; activation does not imply stock | Stage 5.2 specification |
| API/security | Authenticated reads; administrator-only writes; paginated allowlisted sorting | Stage 5.2 specification |
| Audit | Create/material update/status change recorded through AuditRecorder in same transaction | Stage 5.2 specification |
| Cross-module contract | Publish eligible/current product snapshot contract; no JPA or infrastructure types | Stage 5.2 specification |

## Deferred decisions and open alignment items

| Topic | Current position | Trigger / next action |
|---|---|---|
| Maven distribution alignment | ADR 0003 and the committed Maven Wrapper distribution both select Maven 3.10.3; wrapper implementation 3.3.4 is a separate component version. The full JDK 25 backend verification passed using the selected distribution (174 tests; BUILD SUCCESS). | **Resolved:** retain Maven distribution 3.10.3 and align ADR 0003. Do not downgrade without new compatibility evidence. CI verification remains deferred under the approved quota policy. |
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
| OpenAPI generation | No generated specification or springdoc dependency exists; ADR 0008 requires generation from implementation. Recommend evaluating `springdoc-openapi-starter-webmvc-api:3.3.0` (officially compatible with Spring Boot 4.2.x) and a protected/local export path; not yet implemented or accepted as runtime configuration | Close the Stage 06 Step 02 artifact/security gap before Angular workspace initialization |
| Global frontend state library | No NgRx initially; use Angular-native state | Demonstrated cross-feature state complexity |

## Governance

A new lasting architectural choice requires an ADR. A change to an accepted decision updates its ADR, affected architecture/requirements docs, acceptance matrix, and tests. Mark replaced ADRs superseded rather than erasing history. A documentation decision is not evidence of implementation completion.


## Stage 5.3 Inventory decisions — approved

The user approved the complete Stage 5.3 package on 2026-12-16. Canonical specification: [Stage 5.3 Inventory](stage-05-3-inventory-design.md).

| Decision | Approved outcome |
|---|---|
| Quantities | PostgreSQL BIGINT / Java long; integer API quantities; safe overflow handling |
| Missing balance | Reads as zero; read does not create a row |
| Opening prerequisite | OPENING_BALANCE must precede all other adjustments and reservations |
| Reservation cardinality | One reservation batch per order for its lifetime, including after terminal state |
| Reservation states | RESERVED→CONSUMED or RESERVED→RELEASED only; terminal transitions cannot repeat |
| Adjustment history | Append-only; PostgreSQL rejects UPDATE/DELETE |
| Read authorization | Any authenticated actor |
| Manual adjustment authorization | INVENTORY_OPERATOR or ADMINISTRATOR |
| Audit atomicity | All successful material stock operations audit in the same transaction; audit failure rolls back |
| Orders reference | No FK to Orders until its table is introduced in Stage 5.4 |
| Concurrency | Safe insert-if-absent, SELECT FOR UPDATE, ascending UUID lock order, conditional transitions and DB constraints |

Persistence uses a unique reservation header per order and product-specific reservation lines, so a terminal reservation cannot be bypassed by creating a second batch.

## Stage 5.4 Orders decisions — approved

The user approved the consolidated Stage 5.4 package on 2026-12-16. Canonical specification: [Stage 5.4 Orders](stage-05-4-orders-design.md).

| Decision | Approved outcome |
|---|---|
| Order ownership | Orders owns order aggregate, immutable lines, customer/address snapshots, idempotency and query policy |
| Identity resolution | JWT issuer + subject resolves customer UUID through Identity contract; customer ID is never client supplied |
| Eligibility | ACTIVE customer and ACTIVE Catalog products only; server supplies price |
| Fulfillment | CUSTOMER_COLLECTION has no address; DIRECT_DELIVERY requires complete immutable address snapshot |
| Placement | New order CONFIRMED; no PENDING/REJECTED persistence |
| Idempotency | Required Idempotency-Key; customer+CREATE_ORDER scope; canonical v1, SHA-256; exact status/body replay; 409 on payload mismatch; no expiry |
| Atomicity | Order, lines, Inventory reservation, replay response and success audit in one PostgreSQL transaction |
| API | POST /api/orders; GET /api/orders; GET /api/orders/{orderId}; customer ownership enforced; operational read roles FULFILLMENT_OPERATOR/ADMINISTRATOR |
| Persistence | Global Flyway V5; orders schema; no cross-module customer/product foreign keys |
| Sequencing | Placement and queries in Stage 5.4; cancellation, processing and completion in Stage 5.5 |


## Stage 06 planning baseline — approved for execution

The 13-step plan is maintained in [Stage 06 — Angular Frontend](stage-06-frontend.md). The following planning constraints apply; they do not claim implementation completion. ADR 0012 supersedes the previous administrator-driven identity-provisioning design.

| Topic | Planning decision | Canonical record |
|---|---|---|
| Frontend architecture | Angular 22 standalone components, feature-oriented structure, Angular-native state initially; no NgRx without a demonstrated need | ADR 0003; Stage 06 plan |
| Browser identity | OIDC Authorization Code + PKCE S256; Keycloak local; provider-neutral boundary; tokens and authenticated user data memory-only; narrowly allowlisted temporary OIDC transaction state and public discovery metadata (`authWellKnownEndPoints`) in namespaced sessionStorage; tokens and authenticated user data remain memory-only | ADR 0007; Security Architecture |
| OIDC library | `angular-auth-oidc-client` 22.0.3; accepted tab-scoped `sessionStorage` behavior; no `localStorage`, refresh tokens or silent renewal | Stage 06 Step 05; frontend README |
| Frontend test runner | Vitest 5.1.2 with jsdom 31.3.0 through Angular's supported unit-test builder | Stage 06 step 03; frontend/package.json and package-lock.json |
| API integration | Typed shared client; bearer integration; RFC 9457; pagination; Idempotency-Key | ADR 0008; API Contracts |
| Customer onboarding/admin scope | Public Keycloak signup/signin, resumable profile completion, and paginated administrator approval queue; target APIs remain pending | ADR 0012; Stage 06 plan |
| Inventory history | Current balances and adjustments only; no adjustment-history endpoint exists in the inspected controller | Stage 06 plan |
| Fulfillment proof | Optional opaque proof reference only; no file upload | API Contracts; Stage 06 plan |
| UI framework | No component framework selected; avoid adding one until a concrete need and compatibility review | Stage 06 governance |
| CI | No GitHub Actions dispatch under the approved quota policy | Delivery governance |


## Stage 06 — temporary frontend construction budgets

Approved on 2026-12-18. During frontend construction, Angular component-style budgets are temporarily set to 32 kB warning and 64 kB error per component. Initial bundle budgets remain 500 kB warning and 1 MB error. These limits provide implementation headroom and are not final performance targets. Review and recalibrate all budgets during final frontend quality and production-readiness consolidation.
