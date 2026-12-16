# ADR 0004: Enforce Business Module Ownership and Contracts

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
A modular monolith can degrade into a layered monolith if modules share repositories, persistence entities, or direct table writes. Order placement and fulfillment require cross-module coordination without surrendering ownership.

## Decision
Each module owns its domain behavior, persistence model, and schema. Collaboration occurs only through published application commands, queries, and stable DTOs. No module may access another module's repositories, JPA entities, or infrastructure packages. Cycles are prohibited and boundaries are verified with ArchUnit.

## Consequences
Orders may coordinate Customer, Catalog, and Inventory contracts within one transaction but may not write their tables. Processing coordinates fulfillment through Orders and Inventory contracts. Cross-schema foreign keys are permitted for referential integrity and do not grant write ownership.

## Revisit when
A concrete boundary problem or new module responsibility requires a contract change. Include dependency analysis, migration impact, tests, and updated architecture documentation.

## Stage 5.0 clarification — Audit contract direction
Audit owns append-only audit records and publishes a narrow application-level recording contract. Business producer modules (Identity, Customers, Catalog, Inventory, Orders and Processing) may depend on this published contract when a business action requires an audit fact. Producers call it from their application layer in the same transaction as the required business operation. Audit must not depend on producer modules or their internals. Producers must never write Audit tables directly. The dependency matrix and ArchUnit rules must enforce this one-way dependency.
