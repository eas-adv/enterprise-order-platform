# ADR 0002: PostgreSQL as the Transactional System of Record

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Customers, products, inventory, reservations, and orders require durable relational data, constraints, transactional consistency, and concurrent updates. The MVP has no evidence requiring multiple database technologies or separate databases per module.

## Decision
Use one PostgreSQL 19 database as the transactional system of record. Create one logical schema per module: identity, customers, catalog, inventory, orders, processing, notifications, and audit. Do not use database-per-module.

## Consequences
**Positive:** ACID transactions across order placement and inventory reservation; relational constraints and mature concurrency primitives; one reproducible local database dependency.
**Negative:** shared storage can weaken boundaries if modules bypass contracts; schema/migration ownership requires discipline; major upgrades must be deliberate and tested.

## Revisit when
Measured workload, regulatory isolation, team ownership, or a concrete availability/scaling requirement justifies a different topology. A cache or coordination store must never replace the transactional source of truth.
