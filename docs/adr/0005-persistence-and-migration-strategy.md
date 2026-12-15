# ADR 0005: Use Schema-per-Module and One Flyway Migration Sequence

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The modular monolith needs clear persistence ownership while retaining one physical database and cross-module ACID transactions. Independent migration streams complicate startup ordering and reproducibility.

## Decision
Use one PostgreSQL 19 database with one schema per business module and one globally ordered Flyway versioned SQL migration sequence. UUID v4 identifiers are application-generated. Monetary columns use NUMERIC(19,2), currency is explicit, and quantities are integers initially. JPA/Hibernate handles ordinary persistence; explicit SQL handles critical locking and conditional updates.

## Consequences
Modules own their schema objects and migration content. Cross-schema foreign keys may be used, but cross-module writes remain prohibited. Applied migrations are immutable; changes are forward-only. The complete migration chain is tested.

## Revisit when
Independently deployed services/teams make a shared migration stream demonstrably unsuitable, or a concrete data requirement justifies a different persistence model.
