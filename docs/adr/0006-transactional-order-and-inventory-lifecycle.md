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

## Stage 5.0 clarification — Canonical idempotency and business transitions
Idempotency canonicalization is versioned (v1) and uses normalized lowercase canonical UUIDs, positive integer quantities, order lines sorted by product UUID, duplicate product IDs rejected, fulfillment method and direct-delivery address snapshot included, absent optional values equivalent to null, and server-derived catalog prices excluded. SHA-256 is computed over canonical UTF-8 bytes. Persist canonicalization version, customer/operation scope, key, hash, order reference, original HTTP status and replay representation. Same scoped key and hash replays the original response; a different hash returns HTTP 409. Concurrent duplicates must create only one order/reservation set.

DIRECT_DELIVERY requires and snapshots a complete address at placement; CUSTOMER_COLLECTION does not require an address. Cancellation is CONFIRMED-only and releases reservation in the same transaction. Approved cancellation and inventory adjustment reason codes and actor applicability are canonical in Business Rules. Opening balance is a one-time explicit audited positive adjustment per product.
