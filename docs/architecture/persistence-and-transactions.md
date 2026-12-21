# Persistence and Transactions

## Database topology
PostgreSQL 19 is the single local database server. It hosts two separate logical databases:
- `enterprise_order_platform`: application data, containing schemas identity, customers, catalog, inventory, orders, processing, notifications, and audit.
- `keycloak`: Keycloak's identity-provider persistence, isolated from application tables.

This is logical database separation on one PostgreSQL server, not one database per application module. No database-per-module. Application modules own their schema objects; cross-schema foreign keys are permitted but cross-module writes/repository access are not.

## Migrations
Use Flyway versioned SQL migrations with one globally ordered sequence across the application database. Keycloak manages its own schema and lifecycle; application Flyway migrations must never modify Keycloak tables. Applied application migrations are immutable in shared environments; corrections are forward-only. Schema creation and ownership are explicit. Integration tests execute the complete application migration chain.

## Persistence technology and types
Use Spring Data JPA/Hibernate for ordinary aggregate persistence. Use explicit SQL for critical inventory locking and conditional updates. Keep ORM entities inside their owning module. UUID v4 identifiers are application-generated. Monetary values use NUMERIC(19,2) and decimal application types; currency is a separate field (initially BRL). Never use binary floating point. Use HALF_UP at the defined rounding boundary. Initial quantities are integers. Store timestamps as UTC instants.

## Atomic order placement
Orders coordinates one transaction containing: customer eligibility validation; product active-status and price retrieval; order and immutable line snapshots; all-or-nothing Inventory reservation through its public contract; idempotency result persistence; and required successful business audit facts. All effects commit or roll back together. Failed placement leaves no partial order, reservation, or success idempotency record.

## Inventory concurrency
Lock inventory rows with SELECT FOR UPDATE in deterministic product-ID order. Validate availability inside the transaction. Conditional updates and database constraints enforce onHand >= 0, reserved >= 0, reserved <= onHand, and available = onHand - reserved. If any item is insufficient, roll back the entire multi-item order/reservation. Deterministic lock ordering reduces deadlocks. Do not perform unsafe blind retries.

## Lifecycle atomicity
Reservation increases reserved only. Consumption decreases onHand and reserved equally. Release decreases reserved only. No automatic expiry in the MVP. Cancellation from CONFIRMED and reservation release are one transaction. Completion from PROCESSING and reservation consumption are one transaction. Conditional state updates include expected current state and verify affected rows; races return conflict without partial stock changes.

## Idempotency
Persist key, customer ID, operation, normalized request hash, order reference, original response status, and response representation needed for replay. Enforce scoped uniqueness in the database. Same key/same request replays the original result; same key/different request returns 409. Concurrent duplicates cannot create duplicate orders/reservations. Key remains associated with order lifetime; no arbitrary short expiry.

## Audit and deferred patterns
Audit facts are append-only. Inventory adjustment captures previous quantity, delta, result, actor, timestamp, reason, optional note. Required success audit facts participate in the business transaction. Notification delivery failures are recorded separately and cannot roll back commercial state. No distributed transaction. Synchronous in-process contracts share the transaction manager. Transactional outbox is deferred until durable external publication is required. Redis and RabbitMQ are not MVP dependencies.

## Verification
Use Testcontainers PostgreSQL 19 for transaction-critical tests: rollback, final-unit contention, multi-item reservation, cancellation/processing race, completion race, duplicate idempotency, same-key/different-payload, and adjustment below reserved stock.

## Stage 5.0 transaction details
The required audit recording contract is invoked synchronously by producer application services within the existing PostgreSQL transaction. The Audit module owns append-only storage and exposes only a narrow application contract; producers must not write audit tables directly. A required audit-write failure rolls back the associated commercial transaction. Audit has no dependency on producer internals.

Order idempotency canonicalization uses version v1: lowercase canonical UUID strings; positive integer quantities; lines sorted by product UUID; duplicate product IDs rejected; fulfillment method and direct-delivery address snapshot included; absent optional values and null normalized equivalently; server-derived prices excluded. Compute SHA-256 over canonical UTF-8 bytes. Persist version, customer/operation scope, key, hash, order reference, original HTTP status and replay representation. Same key/hash replays; same scoped key with a different hash returns 409. Database uniqueness and transaction-safe conflict handling ensure concurrent duplicates create one order only.

DIRECT_DELIVERY address is validated and snapshotted at placement; CUSTOMER_COLLECTION has no address. Opening stock is a one-time, positive, explicit audited OPENING_BALANCE adjustment per product. Inventory and cancellation reason-code applicability is defined in Business Rules. Notifications have no runtime delivery persistence or delivery attempts in this MVP.


## Stage 5.3 Inventory persistence and concurrency decisions

- Inventory uses the existing `inventory` schema and the next global Flyway version (V4). The migration creates `stock_balance`, `stock_adjustment`, `stock_reservation` and `stock_reservation_line`.
- `stock_balance` stores on_hand and reserved as BIGINT with CHECK constraints; available is derived. Missing row means zero; reads do not materialize a row. Opening balance creates the initial row.
- `stock_adjustment` records previous quantity, delta, resulting quantity, reason, actor issuer/subject, timestamp and optional note. A partial unique index enforces one OPENING_BALANCE per product; trigger rejects UPDATE/DELETE.
- A unique reservation header per order plus product lines enforces one reservation batch per order, including after CONSUMED/RELEASED. No Orders FK is added until Stage 5.4.
- OPENING_BALANCE must precede every other adjustment and reservation. Negative adjustments consume available stock only and never alter reserved.
- For multi-product operations, sort product UUIDs ascending, ensure required rows safely, then SELECT FOR UPDATE and validate after locks. Use conditional state transitions and verify affected-row counts. Database constraints remain the final invariant guard.
- Reserve, consume, release and their required Audit facts participate in the caller's existing transaction via synchronous application contracts and REQUIRED propagation. No REQUIRES_NEW, outbox or distributed transaction.
- Concurrency tests must use coordinated PostgreSQL 19 Testcontainers transactions. Do not infer a race from uncoordinated threads or add blind retries.

## Customer identity and account onboarding — ADR 0012

Keycloak creates and persists the authentication identity independently through its public registration flow. An identity that has not yet completed EOP onboarding is a valid state; it is not a failed distributed transaction and requires no cleanup, compensation, provisioning-operation table, or reconciliation scheduler.

After the user authenticates, the backend derives the exact (issuer, subject) principal from the validated token. Customer profile creation, the Identity-owned external-principal mapping, and the required audit fact commit in one PostgreSQL transaction. A unique constraint on (issuer, subject) prevents one identity from being linked to multiple customers. Existing customer tax-identifier uniqueness remains database-enforced. Do not add inverse one-to-one uniqueness for customer_id unless separately approved.

The onboarding command must be idempotent. A repeated request for an already linked principal returns the existing account state. If the transaction did not commit, a retry may create the account; if it committed but the response was lost, the unique mapping resolves the existing account. No transaction spans PostgreSQL and Keycloak.

Customer account status is PENDING_APPROVAL, ACTIVE, REJECTED or SUSPENDED. Status transitions and audit requirements are defined in [ADR 0012](adr/0012-customer-identity-provisioning.md) and Business Rules. Existing order/inventory local transaction guarantees remain unchanged.


## Approved customer identity registration transaction boundary — ADR 0012

Keycloak native Signup creates the authentication identity first. After OIDC authentication, Angular collects the complementary commercial profile and the backend derives `(issuer, subject)` from the validated token. The backend creates the Customers aggregate, Identity-owned external-principal link and required Audit fact in one PostgreSQL transaction, initially `PENDING_APPROVAL`. The transaction must be idempotent and protected by the unique external-principal constraint.

A Keycloak identity without a PostgreSQL customer is a valid `NOT_STARTED` onboarding state. A later Signin resumes commercial-profile completion. Keycloak identity creation is not part of the PostgreSQL transaction: there is no distributed ACID transaction, Saga, compensation, automatic deletion, cleanup scheduler or reconciliation job. If PostgreSQL is unavailable or the user abandons the form, the Keycloak identity remains and the user can retry. If the PostgreSQL commit succeeds but the response is lost, retry resolves the existing `(issuer, subject)` link.

This is a deliberate boundary, not an incomplete distributed workflow. The unresolved CUSTOMER-only registration-role mechanism is a security implementation gate; it does not alter the approved Signup journey. See [ADR 0012](adr/0012-customer-identity-provisioning.md) and the [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md).
