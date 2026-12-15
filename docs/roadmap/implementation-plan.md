# Implementation Plan

## Objective
Deliver a credible working order-management MVP demonstrating senior engineering judgment through correct business behavior, modular architecture, tested transactions, security fundamentals, reproducible execution, CI, and clear documentation. The 30-day / approximately 150-hour envelope is a planning constraint, not a guarantee of production-grade completeness.

## Delivery rules
- Work in small vertical slices that produce demonstrable behavior.
- Keep the default branch buildable.
- Add tests alongside each capability.
- Prioritize correctness of order/inventory lifecycle over speculative infrastructure.
- Record lasting decisions as ADRs.
- Do not introduce Redis, RabbitMQ, Kubernetes, or distributed services into MVP.
- Keep repository code and documentation in English.
- Mark phases complete only with behavior and evidence, not file presence.
- Develop and run backend/frontend locally on Ubuntu; use Compose for PostgreSQL and Keycloak only.

## Phases
| Phase | Focus | Expected evidence |
|---|---|---|
| 1. Foundation | Maven backend and Angular workspaces, project-scoped runtime, PostgreSQL/Keycloak Compose | Reproducible build, health checks, CI baseline |
| 2. Domain/persistence | Domain model, application schemas, Flyway, aggregates, module contracts | Migration tests, domain tests, ArchUnit |
| 3. Customer/catalog | Customer lifecycle, product lifecycle/pricing | API slices, validation, integration tests |
| 4. Inventory | Availability, adjustments, reservation, concurrency | PostgreSQL locking and invariant tests |
| 5. Orders | Idempotent all-or-nothing placement, lifecycle, cancellation | Atomicity, rollback, duplicate-key and race tests |
| 6. Processing | Fulfillment methods and atomic completion/consumption | Role and transition tests |
| 7. Frontend | Authentication, browsing, customer/order workflows, staff views | Angular tests and primary end-to-end flow |
| 8. Quality/delivery | CI, security scanning, observability, refactoring, docs | Green pipeline, clean-start validation, acceptance matrix |
| 9. Portfolio | Demo, trade-offs, limitations, interview explanation | Repeatable demo and defensible decisions |

## Vertical-slice order
1. Initialize Maven backend and Angular workspace manifests with project-scoped runtimes.
2. Establish PostgreSQL 19 and Keycloak local dependencies through Compose; keep their logical databases separate.
3. Implement Customer and Catalog contracts/persistence.
4. Implement Inventory balance and adjustments.
5. Implement order placement and reservation in one transaction.
6. Implement lifecycle, cancellation/release, completion/consumption.
7. Add frontend workflows against stable APIs.
8. Add notifications only after committed outcomes are reliable.
9. Harden CI, security, observability, and documentation.

## Definition of done
Requirement and acceptance criteria identified; domain invariants tested; API success/error behavior validated; persistence/rollback covered where relevant; authorization/privacy considered; logs do not leak sensitive data; documentation matches implementation; CI passes.

## Risks and controls
| Risk | Control |
|---|---|
| Overengineering | Require concrete driver and ADR |
| Excessive breadth | Prioritize one complete order workflow |
| Concurrency defects | PostgreSQL Testcontainers and deterministic race tests |
| Unverified dependencies | Pin supported exact versions in manifests and verify in CI |
| Cloud setup consuming time | Finish local MVP and CI first |
| Portfolio polish displacing correctness | Acceptance criteria and tests take priority |

Update phase status only when evidence exists. Record blockers and scope changes in the decision register and acceptance matrix. Production OIDC, data retention, external notifications, outbox, and AWS topology remain deferred.
