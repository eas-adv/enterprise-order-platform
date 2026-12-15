# ADR 0001: Start with a Modular Monolith

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The platform has multiple business capabilities, but the MVP is delivered by a small team and has no demonstrated need for independent deployment or scaling. Microservices would add network failure modes, deployment automation, distributed observability, data ownership migration, and consistency complexity before those costs are justified.

## Decision
Build the initial platform as one deployable modular monolith with explicit business modules, published application contracts, controlled dependency direction, and module-owned persistence. Modules communicate synchronously in-process in the MVP.

## Consequences
**Positive:** straightforward local deployment; one transaction manager protects order/inventory invariants; lower operational overhead; easier debugging.
**Negative:** boundaries require active enforcement; independent scaling/deployment are unavailable; future extraction requires contract, data, and operational migration.

## Revisit when
Evidence demonstrates independent scaling, deployment cadence, team ownership, fault isolation, or availability needs. Extraction requires a business driver, target boundary, data migration plan, operating model, and ADR.
