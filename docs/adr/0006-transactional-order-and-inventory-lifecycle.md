# ADR 0006: Make Order and Inventory Lifecycle Transitions Atomic

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
An order without its inventory reservation, a cancellation without reservation release, or a completed order whose reservation remains unconsumed violates commercial invariants. Concurrent requests may compete for stock or transition the same order.

## Decision
Order placement, lines, all-or-nothing reservation, idempotency result, and required success audit facts commit in one PostgreSQL transaction. Lock inventory rows with SELECT FOR UPDATE in deterministic product-ID order and validate availability inside the transaction. Use conditional updates for stock and expected-state transitions.

Cancellation is allowed only from CONFIRMED and releases reservation atomically. Completion transitions PROCESSING to COMPLETED and consumes reservation atomically. Reservation states are RESERVED, CONSUMED, RELEASED; no automatic expiry. Failed placement leaves no persisted rejected/pending order.

## Consequences
Synchronous in-process contracts share one transaction manager. PostgreSQL integration/concurrency tests are mandatory. Handle transient failures without unsafe retries. No broker or distributed transaction is introduced.

## Revisit when
The business requires asynchronous fulfillment, reservation expiry, partial fulfillment, multiple warehouses, or independent service deployment. Revisit state models and consistency explicitly.
