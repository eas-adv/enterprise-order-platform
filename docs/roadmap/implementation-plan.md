# Implementation Plan

## Objective
Deliver a credible working order-management MVP demonstrating sound business behavior, modular architecture, tested transactions, security fundamentals, reproducible execution, CI and clear documentation. The eight construction stages below are the execution roadmap and source of stage status.

## Delivery rules
- Work in small vertical slices that produce demonstrable behavior.
- Keep the default branch buildable.
- Add tests alongside each capability.
- Prioritize correctness of the order/inventory lifecycle over speculative infrastructure.
- Record lasting architectural decisions as ADRs.
- Do not introduce Redis, RabbitMQ, Kubernetes or distributed services into the MVP.
- Keep repository code and documentation in English.
- Mark stages complete only with behavior and evidence, not file presence.
- Develop and run backend/frontend locally on Ubuntu; use Compose for PostgreSQL and Keycloak only.
- Follow the mandatory GitHub-first workflow documented in `CONTRIBUTING.md` and `docs/development/local-environment.md`: implement and document on GitHub `main`; use the local checkout only for fast-forward synchronization and validation; never maintain competing local/GitHub edits.
- No stage advances to implementation or closure merely because a plan or files exist; require the defined approval, validation and evidence.

## Eight-stage construction roadmap

| Stage | Focus | Expected evidence | Status |
|---|---|---|---|
| 1. Audit and documentation consolidation | Repository audit, source-of-truth review, architecture and plan alignment | Coherent official documentation and recorded decisions | Completed |
| 2. Development infrastructure | PostgreSQL 19, separate Keycloak database, Keycloak, Compose and local configuration | Reproducible Compose startup, health and database/role checks on Ubuntu | Completed |
| 3. Backend architecture and module structure | Modular monolith, package boundaries, contracts, ArchUnit, API conventions | Buildable backend and executable architecture guardrails | Completed |
| 4. Persistence and security | Datasource, global Flyway sequence, eight schemas, Keycloak realm/client, JWT resource server and role foundation | Testcontainers migration tests, security tests and local runtime evidence | Completed within recorded scope; live Keycloak-issued-token/API round trip passed the isolated Stage 5.6.5 Testcontainers test and the consolidated Stage 5.6 verification (174 tests, 0 failures/errors/skips; BUILD SUCCESS) |
| 5. MVP domain and business capabilities | Customers, catalog, inventory, orders, lifecycle, fulfillment, audit and business authorization | Complete backend commercial workflow, transactional/concurrency tests and acceptance evidence | **Completed.** Stage 5.7 technical acceptance passed with 179 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS and exit code 0; PostgreSQL 19/Keycloak 26.8.3 Testcontainers, Flyway V1–V8, transaction/concurrency, security/ownership/audit and module-isolation evidence passed. Formal closure was recorded after clean local synchronization at `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`; the user's subsequent synchronization confirmed clean `main == origin/main` at `39d5a43bfddd494e6a03100fe1b7405c04899eae` (2026-12-25). GitHub Actions remained untriggered under the approved quota policy. |
| 6. Angular frontend | Angular 22, browser OIDC, customer/staff workflows and API integration | Functional frontend and frontend test evidence | **In progress.** Current source at `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64` includes customer signup/onboarding/profile/catalog/orders, inventory operations, customer administration, administrator catalog maintenance and processing/fulfillment UI. User-run local validation: backend `clean verify` 214 tests passed; `ModuleBoundaryTest` 14/14; frontend 165 tests/24 files, production build and npm audit (0 vulnerabilities) passed; clean synchronized `main`. Live browser evidence exists for customer/staff signin, customer signup/onboarding and administrator approve/suspend/reactivate. Remaining acceptance: email/duplicate signup and token/storage/cross-realm security evidence; customer profile/catalog/order and onboarding-resume workflows; catalog/inventory role workflows; admin rejection/queue edge cases; live fulfillment; integrated regression/accessibility/responsive checks; formal handoff. See [Stage 06](stage-06-frontend.md), [acceptance matrix](acceptance-matrix.md) and [browser evidence](browser-acceptance-2026-12-25.md). |
| 7. Tests, integration and quality | End-to-end integration, test completeness, security and quality review | Reproducible integrated test evidence and quality acceptance | Not started |
| 8. Automation and production-readiness preparation | GitHub Actions, scanning, operational documentation, deployment/monitoring preparation | Automated validation pipeline and documented operational baseline | Not started |

The former nine-phase implementation outline is superseded as a stage-status roadmap by this eight-stage construction roadmap. Its useful vertical-slice guidance is retained below and in the detailed Stage 05 plan.

## Vertical-slice execution principles
1. Complete the approved local infrastructure and backend foundations before business implementation.
2. Close domain decisions and module contracts before implementing dependent business behavior.
3. Implement Customers and Catalog before order placement.
4. Implement Inventory balance, adjustments and reservation before integrating order placement.
5. Implement order placement and reservation in one transaction.
6. Implement cancellation/release and fulfillment completion/consumption with atomic state transitions.
7. Integrate audit and security/ownership checks into the relevant business operations.
8. Build Angular workflows only against stable backend contracts in Stage 06.
9. Add external notifications only after committed outcomes are reliable and an actual provider requirement is approved.
10. Harden CI, security scanning, observability, deployment and documentation in the later stages.

## Stage 05 detailed plan
The authoritative Stage 05 scope, work packages 5.0–5.7, design decisions, exclusions and acceptance scenarios are maintained in [Stage 05 — Domain and MVP](stage-05-domain-mvp.md). Stage 05 technical and documentary closure is recorded in the execution log.

## Stage 06 detailed plan
The authoritative Stage 06 scope, 13-step execution matrix, frontend/API contract audit, role workflows, acceptance criteria, risks, exclusions and closure conditions are maintained in [Stage 06 — Angular Frontend](stage-06-frontend.md).

## Definition of done
For each capability: source requirement and acceptance criterion identified; module owner and contract defined; domain invariants tested; API success/error behavior validated; persistence/rollback covered where relevant; authorization/privacy considered; logs exclude sensitive data; documentation matches implementation; and required build/tests pass. For concurrency-critical behavior, use PostgreSQL 19 Testcontainers rather than relying only on mocks.

## Risks and controls
| Risk | Control |
|---|---|
| Overengineering | Require a concrete driver and accepted ADR |
| Excessive breadth | Prioritize one complete order workflow |
| Concurrency defects | PostgreSQL Testcontainers and deterministic race tests |
| Unverified dependencies | Pin exact versions in manifests and verify in CI |
| Cross-module coupling | Published application contracts and executable ArchUnit dependency rules |
| Unclear commercial semantics | Close Stage 5.0 decisions before affected implementation |
| Cloud setup consuming time | Finish local MVP and CI first |
| Portfolio polish displacing correctness | Acceptance criteria and tests take priority |

Update stage status only when evidence exists. Record blockers and scope changes in the decision register and acceptance matrix. Production OIDC, personal-data retention/anonymization, external notification delivery, outbox and cloud topology remain deferred unless separately approved.


## Accepted identity architecture increment — 2026-12-22

ADR 0013 approves two application realms within the existing Keycloak 26.8.3 installation: a customer-only public-registration realm and the retained staff-only realm. This is a cross-cutting Stage 06 identity/security increment. It does not create a second Keycloak service or change the official image, Java baseline, PostgreSQL topology, or MVP deployment model. Implementation remains pending until the realm exports, Angular OIDC configuration, Spring Security multi-issuer trust, and cross-realm tests are published and locally validated. See the [Phase 1 impact audit](../architecture/keycloak-multi-realm-impact-audit.md) and [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md).


## Stage 06 status reconciliation — 2026-12-25

The current implementation status is defined by the Stage 06 plan and acceptance matrix at GitHub `main` commit `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`. Earlier roadmap entries that say Steps 08–11 source implementation is pending are historical. Customer workflows, customer administration, catalog administration, inventory operations and processing/fulfillment UI are present in source and covered by current automated validation; live browser acceptance remains incomplete as itemized in the matrix. Stage 06 remains In progress; this does not close Stage 6 or start Stage 7/8.
