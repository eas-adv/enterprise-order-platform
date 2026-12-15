# ADR 0010: Verify Business Invariants and Module Boundaries with Automated Tests

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Happy-path tests do not establish correctness for inventory contention, rollback, duplicate requests, authorization, or modular boundaries. Database behavior must be tested against the production engine.

## Decision
Use JUnit 5, Mockito where isolation is appropriate, Testcontainers PostgreSQL 19 for persistence/concurrency tests, and ArchUnit for module-boundary verification. Use Angular-supported tools for component, service, form, routing, and API behavior. CI builds/tests both applications and runs architecture/security checks as workspaces mature.

## Consequences
Critical behavior requires deterministic PostgreSQL integration tests. Concurrency tests coordinate execution explicitly rather than relying on sleeps. Acceptance criteria link to tests or reproducible manual evidence.

## Revisit when
The stack's supported test ecosystem changes or a new deployment boundary requires contract, component, or distributed-system testing.
