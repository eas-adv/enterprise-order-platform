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
