# Testing Strategy

## Objectives
Tests are executable evidence for business invariants, module boundaries, API behavior, security, and reproducibility. A green suite does not alone establish production readiness; critical untested behavior is not complete.

## Backend layers
- Domain unit tests: state transitions, value constraints, price calculations, quantity invariants.
- Application tests: use-case orchestration, contracts, authorization, failure propagation.
- Persistence integration: JPA mappings, Flyway, constraints, rollback, repositories.
- API tests: serialization, validation, Problem Details, status codes, pagination, auth.
- Architecture tests: ArchUnit for ownership, dependency direction, and cycles.
Use JUnit 5 and Mockito where isolation is useful. Do not mock away database semantics for concurrency-critical tests.

## Real database
Use Testcontainers PostgreSQL 19 for tests depending on PostgreSQL behavior and execute actual Flyway migrations. In-memory databases are not substitutes for row locks, constraints, isolation, or SQL semantics. Keycloak integration tests must use a disposable local/test realm configuration and must not depend on production identity systems.

## Frontend
Use Angular-supported tooling selected during workspace initialization. Cover components, forms, services/API mapping, route behavior, loading/empty/error states, and accessibility interactions. Add end-to-end coverage for the primary customer workflow where practical. Do not introduce a global state library before a demonstrated requirement.

## Critical scenarios
1. Two customers compete for final units; stock is never oversold.
2. One insufficient item in a multi-item order rolls back all effects.
3. Cancellation races with PROCESSING; one valid outcome commits.
4. Completion races with another transition; stock is consumed at most once.
5. Simultaneous duplicate idempotency keys create one order/reservation set.
6. Same key with different normalized payload returns 409.
7. Adjustment cannot reduce on-hand below reserved.
8. Customer cannot access another customer's order.
9. Placement failure rolls back order, lines, reservations, idempotency success result, and required audit facts.
10. Completion and reservation consumption commit or roll back together.

## Quality and CI
Prefer behavior-focused assertions, deterministic tests, explicit barriers/latches for concurrency, and no timing sleeps. CI builds/tests backend and frontend, runs architecture tests, and relevant static/security checks. Link every verified requirement to a passing test or reproducible manual evidence in the acceptance matrix.
