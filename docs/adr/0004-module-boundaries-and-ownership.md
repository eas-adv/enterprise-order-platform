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
