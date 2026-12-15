# ADR 0009: Use Synchronous In-Process Module Communication in the MVP

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The MVP is one deployable application and one database. The critical order workflow requires a single ACID transaction spanning Orders and Inventory. A broker adds operations and eventual-consistency complexity without a current independent-service requirement.

## Decision
Modules communicate through synchronous in-process application contracts. Orders coordinates placement and Inventory reservation in one transaction. Processing coordinates completion and reservation consumption similarly. Notifications run after committed outcomes and cannot invalidate them.

Do not introduce RabbitMQ or Redis in the MVP. Defer transactional outbox until durable publication to an external broker/service is required.

## Consequences
The system remains simpler and preserves transactional invariants. Modules must not bypass contracts. Notification failures need independent recording/retry and cannot roll back committed orders.

## Revisit when
External consumers, independently deployed services, durable asynchronous delivery, or measured throughput/availability evidence requires messaging. Evaluate outbox, broker, delivery semantics, idempotency, monitoring, and operations together.
