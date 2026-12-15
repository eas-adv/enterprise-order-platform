# ADR 0002: Use PostgreSQL as the Initial System of Record

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

Customers, products, inventory reservations, and orders require durable relational data, transactional consistency, constraints, and query capabilities. The initial platform does not have evidence requiring a specialized database.

## Decision

Use PostgreSQL as the primary transactional database for the initial release. Model ownership and transaction boundaries at the module level and manage schema evolution through versioned migrations.

## Consequences

### Positive
- Strong transactional and relational capabilities.
- Mature tooling and container support.
- Suitable for enforcing many integrity constraints close to the data.

### Negative
- Requires intentional schema ownership and migration discipline.
- A shared physical database can make module boundaries easier to violate.

## Revisit when

Measured workload characteristics or a clear domain requirement justify another persistence technology. Redis, if introduced, is a cache or coordination aid and does not replace the transactional source of truth.
