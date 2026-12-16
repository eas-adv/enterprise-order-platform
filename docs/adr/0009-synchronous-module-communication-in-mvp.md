# ADR 0009: Use Synchronous In-Process Module Communication in the MVP

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The MVP is one deployable application and one database. The critical order workflow requires a single ACID transaction spanning Orders and Inventory. A broker adds operations and eventual-consistency complexity without a current independent-service requirement.

## Decision
Modules communicate through synchronous in-process application contracts. Orders coordinates placement and Inventory reservation in one transaction. Processing coordinates completion and reservation consumption similarly. Notifications has no runtime delivery behavior in the MVP and is not invoked by commercial use cases.

Do not introduce RabbitMQ or Redis in the MVP. Defer transactional outbox until durable publication to an external broker/service is required.

## Consequences
The system remains simpler and preserves transactional invariants. Modules must not bypass contracts. Since notification delivery is excluded from the MVP, no notification attempt/outcome persistence or retry mechanism is implemented. If delivery is later approved, it must be isolated from committed commercial state and have separately defined durability/retry semantics.

## Revisit when
External consumers, independently deployed services, durable asynchronous delivery, or measured throughput/availability evidence requires messaging. Evaluate outbox, broker, delivery semantics, idempotency, monitoring, and operations together.

## Stage 5.0 clarification — Notifications are deferred
The Notifications module remains an extension seam only. MVP includes no external email/SMS provider, broker, transactional outbox, notification attempt, or delivery-outcome persistence. Order placement and fulfillment completion do not invoke or depend on notification delivery. Any later notification behavior requires a separately approved scope and architecture decision.
