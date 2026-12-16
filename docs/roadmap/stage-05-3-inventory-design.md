# Stage 5.3 — Inventory Design and Implementation Specification

- **Status:** Implemented and locally verified on 2026-12-16; JDK 25.0.5.1 `./mvnw -B clean verify` passed all 101 tests (0 failures, errors or skips), including 24 Inventory integration tests using PostgreSQL 19 Testcontainers. Verified commit: `55774eb73d264694677df6844555dbbbfdf8c2f1`.
- **Authorization:** User approved the complete consolidated Stage 5.3 package on 2026-12-16.
- **Repository/branch:** `eas-adv/enterprise-order-platform`, `main`.
- **Predecessors:** Stage 5.1 Customers and Stage 5.2 Catalog implemented and locally verified.
- **Scope:** one logical warehouse; stock balance, audited adjustment, reservation lifecycle, PostgreSQL concurrency, authenticated read API and operator adjustment API.

## 1. Goals and exclusions

Inventory is the sole owner of physical and reserved stock. It must guarantee no overselling, no negative physical/ reserved balance, all-or-nothing multi-product reservation, and same-transaction audit for every successful material stock operation.

Explicitly excluded: multiple warehouses, bins/locations, lots/batches, expiry dates, transfers, partial fulfillment, returns/restoration, automatic reservation expiry, payment, broker, cache, outbox and external notification delivery.

## 2. Approved decisions

| ID | Decision | Approved rule |
|---|---|---|
| D1 | Quantity representation | PostgreSQL BIGINT and Java long; API quantities are integers. |
| D2 | Product without opening balance | Absence of a balance row means zero physical/reserved/available stock. Read queries return zero values without creating a row. |
| D3 | Opening prerequisite | OPENING_BALANCE must be registered before any other adjustment or reservation for a product. |
| D4 | Duplicate order reservation | An order can receive one reservation batch only. A second attempt is rejected even if the first batch is fully CONSUMED or RELEASED. |
| D5 | Terminal transitions | Only RESERVED→CONSUMED or RESERVED→RELEASED. Repeated or cross-terminal transitions conflict and have no effect. |
| D6 | Adjustment history | Append-only; PostgreSQL prevents UPDATE/DELETE. |
| D7 | Read access | Any authenticated actor may query inventory balances. |
| D8 | Audit | Every successful material adjustment, reservation, consumption and release records an Audit fact in the same transaction. Audit failure rolls back the operation. |
| D9 | Orders FK | Reservation stores order UUID without an Orders FK in this stage. Add FK only after Orders table exists in Stage 5.4. |
| D10 | Concurrency | Ensure row existence with INSERT…ON CONFLICT, lock rows with SELECT FOR UPDATE, lock products in ascending UUID order, and retain database constraints/conditional transitions. |

The one-time OPENING_BALANCE rule and exact adjustment reason/sign restrictions remain the Stage 5.0 approved business rules.

## 3. Domain model and invariants

For each product in the single logical warehouse:
- `onHand`: physical quantity.
- `reserved`: quantity committed to active orders.
- `available = onHand - reserved`: derived; never persisted independently.

Invariants:
- `onHand >= 0`
- `reserved >= 0`
- `reserved <= onHand`
- `available >= 0`

All quantities and deltas use signed Java `long` / PostgreSQL `BIGINT`. Positive request quantities must be greater than zero. Arithmetic overflow must fail safely; use exact arithmetic (e.g. `Math.addExact`) and translate overflow to a stable business validation/conflict response. Database CHECK constraints are the final guard.

A missing balance row represents zero. A read does not create a row. The opening-balance operation creates the row atomically. D3 means no RECEIPT, FOUND_STOCK, DAMAGE, LOSS, COUNT_CORRECTION or reservation is accepted before opening. A product's existence is validated by FK to `catalog.product` and the narrow read-only `catalog.application.contract.CatalogInventoryDirectory` contract; Inventory does not own product lifecycle or commercial data. The contract exposes only existence and paginated UUIDs/page metadata, never Catalog domain or persistence types.

## 4. Persistence design and global migrations

Use the next global Flyway version after V3 (V4) and create all objects under schema `inventory`.

### 4.1 `inventory.stock_balance`
- `product_id UUID PRIMARY KEY REFERENCES catalog.product(id)`
- `on_hand BIGINT NOT NULL`
- `reserved BIGINT NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- `updated_at TIMESTAMPTZ NOT NULL`
- CHECK constraints for nonnegative values and reserved <= on_hand.

No stored available column. No zero row is required until opening stock is posted.

### 4.2 `inventory.stock_adjustment`
- UUID primary key; product FK; previous quantity, signed delta, resulting quantity as BIGINT; reason code; optional note; actor issuer and subject; occurred timestamp.
- CHECK delta nonzero; resulting quantity nonnegative; reason constrained to the six approved codes; sign constraints enforce positive-only/negative-only codes.
- Append-only trigger rejects UPDATE and DELETE.
- Partial unique index on product for `reason_code = 'OPENING_BALANCE'` guarantees one opening record per product.
- Opening record requires previous quantity zero and positive delta; ordinary adjustments require a prior balance/opening record.

### 4.3 Reservation batch and lines

Use a header plus lines to enforce D4 at the order level:
- `inventory.stock_reservation`: UUID PK, `order_id UUID NOT NULL UNIQUE`, status (RESERVED, CONSUMED, RELEASED), created/updated timestamps. The unique order_id remains after terminal transition, preventing a second batch.
- `inventory.stock_reservation_line`: reservation UUID FK, product UUID FK, positive BIGINT quantity, composite primary/unique key (reservation_id, product_id).
- All lines in a batch share the header state. State transition updates header and all balance rows atomically.
- No FK to `orders` until Stage 5.4; order UUID is a reference only in this migration.

### 4.4 Referential and ownership rules
Cross-schema FKs to Catalog products are allowed for stable referential integrity. Inventory owns all its tables and all writes. Other modules must not write these tables or import Inventory infrastructure/JPA types. All migrations are forward-only.

## 5. Adjustment semantics

Reason codes and sign rules:
- OPENING_BALANCE: positive only; exactly once per product; previous quantity zero.
- RECEIPT: positive only.
- FOUND_STOCK: positive only.
- DAMAGE: negative only.
- LOSS: negative only.
- COUNT_CORRECTION: positive or negative, but never zero.

All manual adjustments require INVENTORY_OPERATOR or ADMINISTRATOR. Record previous on-hand, delta, resulting on-hand, reason, actor issuer/subject, timestamp and optional note. Adjustments change on-hand only; they never change reserved. Negative adjustments may consume only available units and must leave on_hand >= reserved. D3 requires an opening balance before any non-opening adjustment.

Opening endpoint: `POST /api/inventory/products/{productId}/opening-balance`, body contains positive integer quantity and optional note.
Adjustment endpoint: `POST /api/inventory/products/{productId}/adjustments`, body contains nonzero signed delta, reasonCode and optional note. OPENING_BALANCE is rejected on the generic adjustment endpoint.

## 6. Reservation contracts and lifecycle

Publish stable application contracts using Java records/primitives/UUID only. No Spring, JPA, SQL or infrastructure types escape.

- `InventoryAvailability`: query one/many product balances; missing balance returns zeros.
- `InventoryReservation`: reserve one batch for an order using product/quantity lines.
- `InventoryReservationConsumption`: consume the order's active reservation.
- `InventoryReservationRelease`: release the order's active reservation.

Reservation:
1. Validate order ID and nonempty unique product lines with positive quantities.
2. Reject if the order already has a reservation batch (including terminal batches).
3. Ensure each balance row exists safely where appropriate, then lock all involved rows in ascending product UUID order.
4. Require an opening adjustment for every product (D3).
5. Check every available balance before mutating any.
6. Increase reserved by each requested quantity and persist one batch plus all lines.
7. Record required audit fact(s) in the same transaction.
8. Any insufficiency or audit/persistence error rolls back every balance, reservation and audit write.

Consumption:
- Only an existing RESERVED batch can be consumed.
- Lock all balance rows in deterministic order.
- Decrease on_hand and reserved by each line quantity; set batch CONSUMED.
- Repeated consumption or a released/missing batch conflicts without side effects.

Release:
- Only an existing RESERVED batch can be released.
- Lock all balance rows in deterministic order.
- Decrease reserved only; set batch RELEASED.
- Repeated release or a consumed/missing batch conflicts without side effects.

No automatic expiry. Orders calls reserve/release; Processing calls consume. These synchronous calls participate in the caller's existing transaction through REQUIRED propagation and the same PostgreSQL transaction manager.

## 7. Transactions and concurrency

Use one transaction for each public operation. For multi-product operations:
- Sort product UUIDs ascending before acquiring locks.
- Use a safe insert-if-absent pattern only where a balance row must be materialized, then SELECT FOR UPDATE; do not assume SELECT FOR UPDATE locks a missing row.
- Re-read and validate state only after locks are held.
- Use conditional state updates and verify affected row counts.
- Keep DB CHECK constraints as a final invariant guard.
- Do not implement blind automatic retry for deadlocks/serialization failures in this stage.

Critical race cases must be coordinated in integration tests, not inferred from thread timing. All-or-nothing semantics apply to balance rows, reservation records and required Audit facts.

## 8. Audit contract

Use existing `AuditRecorder.record(AuditEvent)` from the Inventory application layer inside the same transaction. Suggested action names:
- STOCK_OPENING_BALANCE_CREATED
- STOCK_ADJUSTED
- STOCK_RESERVED
- STOCK_RESERVATION_CONSUMED
- STOCK_RESERVATION_RELEASED

For a reservation batch, record one batch-level audit fact containing the order reference and safe product/quantity summary; do not expose sensitive data. Manual adjustment actor issuer/subject comes from validated security context, never request input. For internal order/processing calls, actor attribution must be derived from the authenticated request context carried by the established application security abstraction, not a client-supplied actor field. Audit remains append-only and has no dependency on Inventory.

## 9. REST API and authorization

- GET `/api/inventory/products/{productId}`: any authenticated actor; first checks existence through `CatalogInventoryDirectory`, then returns productId, onHand, reserved, available. Missing balance returns zeros if Catalog product exists; unknown product returns 404.
- GET `/api/inventory/products`: authenticated, paginated (default 20, max 100), explicit Catalog sort allowlist; obtains only product UUIDs/page metadata through `CatalogInventoryDirectory` and composes balances in one bulk Inventory query. Products without opening balances are returned with zero balances. Do not expose arbitrary database sort properties.
- POST opening-balance and adjustments routes above: INVENTORY_OPERATOR or ADMINISTRATOR.
- Internal reservation/consumption/release are application contracts, not public REST endpoints in this stage.
- Use request/response DTOs and RFC 9457 Problem Details: 400 invalid quantities/reason/sign; 401 unauthenticated; 403 role denied; 404 unknown product; 409 insufficient stock, missing opening balance, duplicate opening/batch, or invalid reservation transition.
- No request accepts product owner, actor identity, current balance, or reserved quantity from the client.

## 10. Test and acceptance matrix

Domain/unit:
- Quantity and reason-code validation; sign compatibility; zero delta rejection; exact arithmetic overflow; state transition legality.
- Missing balance reads as zero; opening once; D3 prerequisite; negative adjustment cannot cross reserved.
- No direct mutation of reserved by manual adjustment.

PostgreSQL 19 Testcontainers:
- Migration V4 on clean full Flyway chain; constraints, FKs, partial unique opening index and append-only trigger.
- Opening balance and duplicate concurrent opening attempts.
- Each approved reason/sign combination; invalid sign and zero.
- Adjustment below reserved rolls back.
- Multi-product reservation success and insufficient-one-item rollback.
- D4 duplicate batch rejected after RESERVED, CONSUMED and RELEASED.
- Consume/release correct arithmetic and repeated/cross-terminal calls rejected.
- Audit failure rolls back opening, adjustment, reservation, consumption and release.
- Two concurrent reservations competing for final units; exactly one wins.
- Concurrent multi-product reservations supplied in reverse order; deterministic locking and consistent result.
- Adjustment racing reservation; invariants preserved.
- Consume racing release; exactly one terminal transition.
- HTTP authorization, DTO validation, pagination/sort allowlist and Problem Details.
- Architecture boundary tests: Inventory may depend on Identity/Audit contracts and the three explicitly published Catalog `application.contract` types only; Orders/Processing consume Inventory contracts only; no cross-module persistence access.

Stage 5.3 is complete only after all approved implementation and tests are published, user runs JDK 25 `./mvnw -B clean verify` successfully with PostgreSQL 19 Testcontainers, test evidence is recorded, and local main/origin/main are synchronized and clean.

## 11. Implementation and verification evidence

Published initial implementation slice:
- Flyway V4 creates stock_balance, append-only stock_adjustment, unique-per-order reservation headers and product reservation lines, with constraints and indexes.
- Domain primitives enforce balance invariants, exact arithmetic, reason/sign rules and terminal reservation transitions.
- Application contracts expose availability, reserve, consume and release. InventoryApplicationService implements opening, adjustment, atomic multi-line reservation, consumption and release under REQUIRED transactions; Audit facts are recorded synchronously.
- JDBC adapter uses safe insert-if-absent, deterministic UUID row locking, SELECT FOR UPDATE, conditional reservation-state updates and a transaction-scoped advisory lock per order.
- REST endpoints expose individual balance lookup, paginated product balances, opening balance and manual adjustment with role restrictions and Problem Details. Read queries use Catalog's narrow read-only application contract and a bulk Inventory balance lookup.
- Unit tests and PostgreSQL integration tests cover domain invariants, opening prerequisite, adjustments, reservation lifecycle, duplicate order batch, multi-product rollback, audit-failure rollback and competing reservations. New query-service tests cover unknown-versus-zero stock, UUID-only Catalog page composition, bulk balance mapping and page/sort validation; MockMvc integration tests cover paginated reads and 404 for unknown Catalog products.
- The expanded first run executed 101 tests: 99 passed and two HTTP error-contract assertions failed because the global CustomerExceptionHandler took precedence over the Inventory-specific advice. The customer advice was then scoped to `CustomerController` in commit `55774eb`, removing the cross-module exception-handler collision.
- Final local verification completed on JDK 25.0.5.1 with `./mvnw -B clean verify`: **101 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; 58.314 seconds**. Inventory integration: 24/24 passed. This included coordinated concurrent opening, adjustment/reservation and consume/release races; reverse-order multi-product locking; audit-failure rollback for opening, adjustment, reservation, consumption and release; append-only mutation rejection; DB constraints; invalid request/enum handling; pagination/sort and Problem Details. ArchUnit module boundary tests: 4/4 passed.
- The local command verified the working tree was clean and HEAD matched `55774eb73d264694677df6844555dbbbfdf8c2f1` before running Maven. Stage 5.3 implementation and local verification criteria are therefore satisfied. The broader full dependency matrix and live Keycloak-issued-token/API round trip remain later-stage items, not blockers for this Inventory stage.
