# Acceptance Matrix

Update status and evidence as work is delivered. Do not mark complete based on documentation or file presence alone.

## Status definitions
- **Not started:** no implementation evidence.
- **In progress:** implementation/tests underway.
- **Verified:** acceptance criteria pass with automated tests or reproducible manual evidence.
- **Deferred:** explicitly outside MVP or awaiting a later decision.

| ID / Area | Acceptance criterion | Required evidence | Status |
|---|---|---|---|
| FR-CUS-01..06 | Individual/entity profiles, required fields, normalized tax-ID uniqueness, order snapshot | Domain/API and DB uniqueness tests | Not started |
| FR-CAT-01..05 | Unique ID/SKU, active-only ordering, explicit BRL, immutable snapshot | Catalog/order integration tests | Not started |
| FR-INV-01..06 | Single warehouse, balance invariants, authorized/audited adjustments | PostgreSQL integration and auth tests | Not started |
| FR-ORD-01..10 | Atomic placement, valid lifecycle, cancellation/completion rules | API/application, rollback/race tests | Not started |
| FR-RES-01..03 | Reservation transitions; no automatic expiry | Domain/integration tests | Not started |
| FR-FUL-01..04 | Correct methods, actual completion, actor/time/proof, no partial fulfillment | Processing integration tests | Not started |
| FR-SEC-01..04 | OIDC validation, role enforcement, ownership, audit | Security integration tests | Not started |
| FR-API-01..03 | REST /api, Problem Details, idempotency semantics | API contract tests | Not started |
| NFR-REL-01..04 | Atomic operations, no oversell/duplicates, notification isolation | Concurrency/failure tests | Not started |
| NFR-SEC-01..05 | Least privilege, sensitive-data exclusion, CORS, secrets | Security tests and pipeline scans | Not started |
| NFR-MNT-01..04 | Module ownership and no dependency cycles | ArchUnit suite | Not started |
| NFR-REP-01..04 | Pinned toolchain, clean setup, PostgreSQL integration | Clean-environment run and CI | Not started |
| NFR-OBS-01..03 | Structured safe logs, health semantics, diagnosable actions | Operational checks | Not started |
| NFR-ACC-01..02 | Accessible forms and explicit UI states | Component tests/accessibility review | Not started |
| MVP exclusions | No payment, freight, discounts, tax engine, fiscal docs, multiple warehouses, partial fulfillment, returns, expiry, broker, cache, Kubernetes | Scope review | Deferred |

## Critical concurrency and failure evidence
| Scenario | Required invariant | Evidence |
|---|---|---|
| Two customers compete for final units | No overselling | Concurrent PostgreSQL test |
| One item insufficient in multi-item order | No partial order/reservation | Transaction rollback test |
| Cancellation races with processing | Exactly one valid transition | Coordinated race test |
| Completion races with another transition | Stock consumed at most once | Conditional-update test |
| Same key submitted concurrently | One order/reservation set | Unique constraint + concurrent test |
| Same key, different payload | HTTP 409; no second effect | API/idempotency test |
| Adjustment below reserved stock | Rejected; quantities unchanged | Domain/DB test |
| Customer requests another customer's order | Access denied | Security integration test |
| Failure during placement | All required effects roll back | Fault-injection integration test |
