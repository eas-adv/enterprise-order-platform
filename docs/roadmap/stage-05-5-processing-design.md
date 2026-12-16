# Stage 5.5 — Order lifecycle and fulfillment processing

## Status
**CLOSED — implementation, consolidated local verification and documentation synchronization completed (2026-12-16).** All increments 5.5.1–5.5.4 are published on `main`. The user's JDK 25 `./mvnw -B clean verify` passed: 155 tests, 0 failures, 0 errors and 0 skipped; the executable Spring Boot JAR was packaged. The user confirmed local `main` and `origin/main` both at `c4bc1c884e5d7dd5f9bafc74af61d75ddfaeb06e`, with a clean working tree. GitHub Actions remains manual-dispatch-only; the Stage 5.5 CI run was intentionally not consumed, in accordance with the quota policy.

## Objective and ownership
Implement the operational lifecycle of confirmed orders while preserving the modular monolith and transaction boundaries:
- **Orders** owns commercial order state, cancellation policy and conditional lifecycle transitions.
- **Processing** owns execution coordination and immutable fulfillment-completion evidence.
- **Inventory** owns reservation and stock mutations.
- **Audit** owns append-only audit facts.

No module writes another module's tables or imports another module's API, domain or infrastructure implementation. Cross-module interaction uses published `application.contract` interfaces and synchronous calls in the caller's Spring transaction.

## State machine
Only these transitions are valid:
- `CONFIRMED -> PROCESSING`
- `CONFIRMED -> CANCELLED`
- `PROCESSING -> COMPLETED`

`COMPLETED` and `CANCELLED` are terminal. No partial fulfillment, intermediate picking/packing/shipping states, reopening, returns or post-completion stock restoration.

## Cancellation policy
The Stage 5.0 decision remains authoritative:
| Reason | CUSTOMER (owner only) | FULFILLMENT_OPERATOR | ADMINISTRATOR |
|---|---:|---:|---:|
| CUSTOMER_REQUEST | Yes | Yes | Yes |
| DUPLICATE_ORDER | No | Yes | Yes |
| OPERATIONAL_ISSUE | No | Yes | Yes |
| ADMINISTRATIVE_CORRECTION | No | No | Yes |

Only `CONFIRMED` orders may be cancelled. The reason is mandatory; optional note is trimmed and limited to 500 characters. Actor identity comes from the validated JWT, never from the request. Cancellation and full Inventory reservation release, including audit, must commit or roll back together. Repeated or competing transitions return HTTP 409 without duplicate side effects.

Proposed endpoint: `POST /api/orders/{orderId}/cancellation`.
Request: `{ "reason": "CUSTOMER_REQUEST", "note": "optional" }`.
Customer ownership is derived from issuer+subject mapping; operators/admins act under their roles.

## Processing start
Only `FULFILLMENT_OPERATOR` and `ADMINISTRATOR` may start processing. Proposed endpoint: `POST /api/processing/orders/{orderId}/start`. It conditionally transitions `CONFIRMED -> PROCESSING`, records UTC timestamp and actor issuer+subject, and writes `ORDER_PROCESSING_STARTED` audit. Inventory reservation remains `RESERVED`.

## Fulfillment completion
Only `FULFILLMENT_OPERATOR` and `ADMINISTRATOR` may record actual completion. Endpoint: `POST /api/processing/orders/{orderId}/completion`, with optional opaque `proofReference` (maximum 512 characters; no file upload).
- `CUSTOMER_COLLECTION`: customer has actually collected the order.
- `DIRECT_DELIVERY`: order has actually been delivered to the recipient.
The immutable fulfillment method and delivery snapshot are read from Orders; the operator cannot change them. `GET /api/processing/orders/{orderId}/completion` exposes completion evidence to the owning customer or operational roles; the customer ownership check is delegated to Orders. Server records actor and UTC completion time. Completion conditionally transitions `PROCESSING -> COMPLETED`, consumes the full Inventory reservation and inserts one immutable completion record in the same transaction. Inventory or audit failure rolls back every effect. A unique order reference prevents duplicate completion.

Proposed read endpoint: `GET /api/processing/orders/{orderId}/completion`, available to the owning customer and authorized operations roles.

## Persistence
Next global Flyway migration: V6 adds processing-start actor/time, cancellation actor/time/reason/note and `updated_at` to `orders.order_header`, with checks enforcing state/metadata consistency. Migration V7 creates `processing.fulfillment_completion`, with its own UUID primary key, unique order UUID FK (one record per order), fulfillment method, completed_at, actor issuer+subject, optional proof reference and created_at; a database trigger rejects UPDATE and DELETE.
- Audit remains append-only in its existing schema.

## Published contracts
- Inventory publishes reservation release and consumption commands in `inventory.application.contract`; adapters delegate to Inventory's existing application service and translate internal failures to stable contract exceptions.
- Orders publishes lifecycle transition/query contracts in `orders.application.contract`; callers cannot bypass conditional state transitions.
- Processing consumes only Orders and Inventory contracts and Audit's recording contract.
- Dependency matrix remains: Orders -> Inventory/Audit; Processing -> Orders/Inventory/Audit; Audit -> none.

## API errors
Use RFC 9457 Problem Details: 400 malformed/invalid request; 401 unauthenticated; 403 role/identity not permitted; 404 missing or invisible order; 409 invalid/competing lifecycle transition or unavailable reservation. Never expose SQL details, stack traces, tokens or unnecessary personal data.

## Implementation increments
### 5.5.1 — Cancellation
Publish Inventory release contract; add V6 cancellation metadata; implement customer/role authorization, conditional cancellation, transactional reservation release and audit; API and PostgreSQL integration tests for ownership, reason/role matrix, invalid state, release, audit rollback and concurrency.

### 5.5.2 — Processing start
Publish Orders conditional start contract; use the processing-start actor/time columns introduced by V6; implement operator/admin endpoint and `ORDER_PROCESSING_STARTED` audit in one transaction; tests for state, authorization, audit rollback, reservation preservation and competing transitions.

Implementation published directly to `main` (consolidated verification pending):
- Orders publishes `orders.application.contract.OrderProcessingStart`; its adapter delegates to the Orders application service and maps invalid current state to the stable contract exception.
- Orders performs a conditional `CONFIRMED -> PROCESSING` SQL update, setting `processing_started_at`, issuer, subject and `updated_at` from one UTC instant. Only one competing transition can update the row.
- Processing owns orchestration through `ProcessingApplicationService`; it calls the Orders contract and records `ORDER_PROCESSING_STARTED` via `AuditRecorder` in the same Spring transaction. Inventory is not called or mutated; the reservation remains `RESERVED`.
- `POST /api/processing/orders/{orderId}/start` accepts no body and permits only `FULFILLMENT_OPERATOR` and `ADMINISTRATOR`. Actor identity comes from the validated JWT. Invalid state/missing order maps to HTTP 409 Problem Details.
- PostgreSQL 19 integration tests cover metadata, reservation preservation, audit rollback and competing starts; HTTP security tests cover anonymous, customer, fulfillment-operator and administrator access. Consolidated CI/local verification is deferred until all Stage 5.5 increments are implemented.

### 5.5.3 — Completion and consumption
Publish Inventory consumption and Orders completion contracts; add Processing module, V7 completion table, endpoint and immutable evidence; tests for fulfillment method, stock consumption, duplicate/competing completion, immutability and rollback.

Implementation published directly to `main` (verification deferred to consolidated Stage 5.5 validation):
- Orders publishes `OrderProcessingComplete`; its adapter conditionally changes only `PROCESSING -> COMPLETED` and returns the fulfillment method as a stable value. Missing orders and invalid lifecycle states have separate contract outcomes.
- Inventory publishes `OrderInventoryReservationConsume`; its adapter delegates to Inventory's own consumption service and maps only reservation lifecycle conflicts.
- `POST /api/processing/orders/{orderId}/completion` permits only `FULFILLMENT_OPERATOR` and `ADMINISTRATOR`. The optional `proofReference` is opaque, trimmed and limited to 512 characters; no file upload or client-supplied fulfillment method is accepted.
- Processing coordinates the Orders transition, Inventory reservation consumption, immutable completion insert and `ORDER_COMPLETED` audit in one transaction. Evidence records the fulfillment method sourced from Orders, UTC completion time, actor issuer+subject and optional proof reference. Inventory or audit failure rolls back order status, stock quantities, reservation state and completion row.
- Migration V7 creates a completion UUID, one completion row per order and a database trigger preventing UPDATE/DELETE. The owner/operations GET endpoint uses Orders' ownership contract and does not expose internal actor issuer/subject. PostgreSQL integration tests cover successful consumption, audit rollback, competing completions, ownership and immutability; HTTP tests cover anonymous/customer/operator/admin access.
- CI and local build/test verification are intentionally deferred until all Stage 5.5 increments are implemented.

### 5.5.4 — Cross-module acceptance
Run complete PostgreSQL 19 Testcontainers suite, security, transaction, concurrency, migration and ArchUnit checks; update acceptance matrix and evidence. Close Stage 5.5 only after consolidated local verification succeeds, evidence is documented, and the documentation is synchronized to a clean local `main`. GitHub Actions is intentionally manual-only and its single consolidated run remains deferred under the project's quota policy.

Cross-module acceptance coverage now published (verification pending):
- State machine rejection: cancelled orders cannot restart; confirmed orders cannot skip directly to completion.
- Cancellation versus processing-start race: exactly one conditional transition wins; reservation is released only for cancellation and remains reserved for processing.
- Completion versus competing completion race: one completion row and one inventory consumption only.
- Successful collection and direct-delivery completion, with fulfillment method sourced from the immutable Orders snapshot.
- Atomic rollback for Processing completion audit failure and Inventory consumption audit failure.
- Completion proof reference validation (maximum 512), immutable completion-record UPDATE/DELETE rejection, and owner-only completion evidence reads.
- HTTP authorization for unauthenticated, customer, fulfillment operator and administrator actors across start, completion and evidence-read endpoints.
- ArchUnit rules restrict Processing to published Orders and Inventory contracts; Flyway integration expects all seven global migrations and the V7 completion table.
- GitHub Actions workflow is manual-dispatch-only during implementation. No per-commit CI will run; one consolidated CI execution remains deferred until the complete Stage 5.5 implementation is ready.

## Explicit exclusions
Payments; partial fulfillment; returns; inventory restoration after completion; order reopening; geolocation/tracking; delivery-provider integration; courier applications; proof file uploads; notifications; extra intermediate states; multiple warehouses; automatic reservation expiry; Redis, broker or outbox.


## Increment 5.5.1 — cancellation implementation (verified and closed)

Published directly to `main`:
- Inventory's `application.contract.OrderInventoryReservationRelease` and adapter delegate to the existing Inventory application service; reservation transition conflicts are translated through a stable contract exception. Audit failures are not translated to business conflicts.
- Flyway V6 adds processing-start and cancellation metadata plus `updated_at`, with database checks for actor metadata, valid cancellation reason codes and state consistency.
- Orders persistence performs a conditional `CONFIRMED -> CANCELLED` update and records cancellation actor, UTC timestamp, reason, note and updated_at.
- `POST /api/orders/{orderId}/cancellation` implements the approved role/reason matrix, customer ownership, 500-character note limit, Inventory release and `ORDER_CANCELLED` audit in one transaction; success returns 204 and conflicts use RFC 9457.
- Unit tests cover customer-owner cancellation, cross-customer denial and state conflict. PostgreSQL 19 integration tests exercise real Inventory reservation release and rollback of order plus stock when order audit fails.
- Flyway integration assertions now expect seven migrations, through V7.

Increment 5.5.1 verification evidence (2026-12-16):
- Implementation commit: `90733dff5d0f1e261f6acb54442c431cdb11b772`.
- GitHub Actions run [49876659706](https://github.com/eas-adv/enterprise-order-platform/actions/runs/49876659706), JDK 25.0.5.1 `./mvnw -B clean verify`: **126 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. `OrdersInventoryContractIntegrationTest` passed 5/5, including real PostgreSQL reservation release and rollback after cancellation audit failure; `OrderPlacementServiceTest` passed 7/7; Flyway migration tests and all six ArchUnit rules passed. Repository validation also passed.
- Local verification (2026-12-16): user executed JDK 25.0.5.1 `./mvnw -B clean verify` with Docker Engine 29.10.2 active and PostgreSQL 19 Testcontainers: **126 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**, total time 1 min 14 s. Inventory integration 24/24, Customers integration 10/10, Catalog integration 13/13, Orders→Inventory contract integration 5/5, Orders PostgreSQL integration 6/6, Security HTTP integration 8/8, persistence/Flyway integration and six ArchUnit rules passed. Executable JAR was packaged successfully.
- The initial local attempt failed only because Docker daemon was stopped; after starting `docker.service`, the complete suite passed. No code change was required for this environmental issue.

Increment 5.5.1 passed CI and local build/test verification and was formally closed after final documentation synchronization to local `main` at `cfcc5c725f3edad884d7d625a257a4589217f2c4`, with a clean working tree.


## Consolidated Stage 5.5 verification — 2026-12-16

- **Implementation baseline:** all four increments 5.5.1–5.5.4 are published on `main`; final implementation/test fixes include seven-migration expectation, PostgreSQL test reset ordering for `processing.fulfillment_completion`, and identity-first completion ownership resolution.
- **Local validation:** user synchronized the fixes and executed `./mvnw -B clean verify` with Java 25.0.5.1. Maven returned **BUILD SUCCESS**; Surefire reported **155 tests, 0 failures, 0 errors, 0 skipped**. The executable Spring Boot JAR was packaged successfully.
- **Relevant suites:** Customers 10/10; Catalog 13/13; Orders unit 7/7; Orders→Inventory contract integration 19/19; Orders PostgreSQL integration 6/6; Spring persistence 1/1; Flyway PostgreSQL 1/1; JWT decoder 5/5; HTTP security 21/21; Inventory integration 24/24; module boundaries 8/8. All other listed test classes also passed.
- **Corrected acceptance findings:** Flyway test now expects all seven migrations through V7; Orders PostgreSQL test cleanup truncates the dependent completion evidence table before order headers; customer identity mapping is resolved before looking up completion evidence, producing 403 for an unmapped CUSTOMER while preserving 404 ownership hiding for a mapped non-owner.
- **Warnings:** Flyway reports PostgreSQL 19 is newer than its latest verified major version 18. This warning was non-fatal; no test or build failure remained.
- **CI policy:** no GitHub Actions run was started for Stage 5.5. Workflow remains manual-dispatch-only; the one consolidated CI run remains deferred to protect the Free quota.
- **Closure gate:** implementation and local automated verification are complete. Formal Stage 5.5 closure still requires the user to synchronize the final documentation commits and confirm local `main` matches `origin/main` with a clean working tree.
