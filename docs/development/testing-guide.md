# Testing Guide

## Backend
Use Maven Wrapper for backend build/test commands. Run focused unit tests during development and the complete suite before a PR. PostgreSQL-dependent integration tests use Testcontainers PostgreSQL 19 and the real Flyway migration chain.

Required categories: domain unit, application/use-case, persistence/migration integration, REST/API, authentication/authorization, ArchUnit boundary, concurrency, and rollback tests. JUnit 5 is the test framework; Mockito is used where isolation is appropriate.

## Frontend
Use scripts defined in the Angular workspace and deterministic dependency installation from lockfile. Cover components, services, forms, route behavior, API mapping, and loading/empty/error states. Add end-to-end coverage for the primary customer journey where practical.

### Angular asynchronous rendering contract

Every page that renders API or other asynchronous data must use an explicit Angular rendering-notification mechanism. Do not assume that mutating ordinary component fields inside an RxJS `subscribe` callback automatically refreshes the view.

Use one of these supported patterns consistently:
- Prefer Angular signals for view state. Updating a signal read by the template notifies Angular.
- When a component intentionally keeps imperative class fields, inject `ChangeDetectorRef` and call `markForCheck()` after each asynchronous success/error callback that changes rendered state.
- For template-owned observable state, use `AsyncPipe` or `toSignal` rather than unmanaged subscriptions where practical.

Apply the rule to every asynchronous branch, including nested requests, empty results, errors, detail/evidence loads, pagination, filters, and mutation outcomes. Keep loading, success, empty, and error states mutually coherent. Do not use arbitrary timers or sleeps to force rendering.

For every new or materially updated asynchronous page, component tests must include delayed emissions (for example, RxJS `Subject`) and assert the rendered DOM after the response arrives without calling `fixture.detectChanges()` after that emission. This verifies that the component itself notified Angular. Cover the principal asynchronous read and mutation paths, including nested requests where present.

## Critical scenarios
Final-unit contention; all-or-nothing multi-item reservation; cancellation/processing races; completion races; concurrent idempotency duplicates; same-key/different-payload conflict; adjustment below reserved; cross-customer access denial; full rollback on placement failure.

## Test design
Assert behavior and invariants. Avoid sleeps and nondeterministic timing. Coordinate concurrency with barriers/latches. Do not mock database locking/constraints in tests intended to prove those semantics. Use synthetic customer data.

## Reporting
Record commands, results, and skipped tests in PR. Update acceptance matrix only when automated or reproducible manual evidence satisfies the criterion.
