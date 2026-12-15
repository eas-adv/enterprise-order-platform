# Testing Guide

## Backend
Use Maven Wrapper for backend build/test commands. Run focused unit tests during development and the complete suite before a PR. PostgreSQL-dependent integration tests use Testcontainers PostgreSQL 19 and the real Flyway migration chain.

Required categories: domain unit, application/use-case, persistence/migration integration, REST/API, authentication/authorization, ArchUnit boundary, concurrency, and rollback tests. JUnit 5 is the test framework; Mockito is used where isolation is appropriate.

## Frontend
Use scripts defined in the Angular workspace and deterministic dependency installation from lockfile. Cover components, services, forms, route behavior, API mapping, and loading/empty/error states. Add end-to-end coverage for the primary customer journey where practical.

## Critical scenarios
Final-unit contention; all-or-nothing multi-item reservation; cancellation/processing races; completion races; concurrent idempotency duplicates; same-key/different-payload conflict; adjustment below reserved; cross-customer access denial; full rollback on placement failure.

## Test design
Assert behavior and invariants. Avoid sleeps and nondeterministic timing. Coordinate concurrency with barriers/latches. Do not mock database locking/constraints in tests intended to prove those semantics. Use synthetic customer data.

## Reporting
Record commands, results, and skipped tests in PR. Update acceptance matrix only when automated or reproducible manual evidence satisfies the criterion.
