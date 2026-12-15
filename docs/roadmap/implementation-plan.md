# Implementation Plan

## Delivery objective

Deliver a credible, working order-management MVP that demonstrates senior engineering judgment through coherent architecture, tested business behavior, reproducible execution, CI, security fundamentals, observability, and clear technical documentation.

The 30-day / 150-hour target is a planning envelope, not a guarantee of production-grade completeness. Scope will be adjusted based on evidence from implementation and testing.

## Delivery rules

- Work in vertical slices that produce demonstrable behavior.
- Keep the default branch buildable.
- Write tests alongside each business capability.
- Prefer a small, correct implementation over speculative infrastructure.
- Record meaningful trade-offs as ADRs.
- Do not introduce distributed systems components without a concrete use case.
- Keep all repository-facing documentation and code in English.

## Phases

| Days | Focus | Expected evidence |
|---|---|---|
| 1–3 | Architecture, repository conventions, backend foundation | Architecture docs, ADRs, build skeleton, CI baseline |
| 4–7 | Domain model, persistence, APIs, security, tests | Customer/product/order API slices, migrations, integration tests |
| 8–13 | Angular application | Core screens, routing, forms, API integration, frontend tests |
| 14–17 | Events and messaging evaluation | Documented decision, event contracts, outbox or broker-backed workflow if justified |
| 18–20 | Reliability and performance | Idempotency, concurrency tests, failure handling, baseline measurements |
| 21–23 | Containers, AWS design, CI/CD | Reproducible Compose environment, image pipeline, deployment documentation |
| 24–25 | Observability and security hardening | Structured logs, metrics, traces where applicable, security checks |
| 26–28 | Refactoring and documentation | Quality review, API docs, runbooks, architecture consistency |
| 29–30 | Portfolio and interview readiness | Demo script, trade-off explanations, known limitations, final acceptance review |

## Initial vertical-slice order

1. Product catalog read/write behavior.
2. Customer registration and retrieval.
3. Order placement with validation and persistence.
4. Inventory availability and reservation rules.
5. Order lifecycle transitions.
6. Frontend workflow for browsing products and placing/viewing orders.
7. Notifications and asynchronous processing only after core invariants are reliable.

## Definition of done

A capability is complete when:
- Acceptance criteria are explicit and satisfied.
- Domain rules are tested.
- API behavior is validated, including error paths.
- Persistence behavior is covered by integration tests where relevant.
- Security and authorization are considered.
- Logs provide useful operational context without leaking sensitive data.
- Documentation reflects the actual implementation.
- CI passes.

## Portfolio acceptance criteria

- A new contributor can follow the documented setup from a clean environment.
- The primary business workflow works end to end.
- Backend and frontend have automated tests.
- CI runs build and test checks on pull requests and pushes.
- Architecture boundaries and key trade-offs are explainable.
- No credentials or sensitive data are committed.
- Known limitations and future work are stated honestly.
- A short demo can be completed reliably.

## Risks and scope controls

| Risk | Mitigation |
|---|---|
| Overengineering infrastructure | Require a measurable driver and ADR |
| Excessive breadth | Prioritize one complete order workflow |
| Unverified dependency versions | Pin compatible versions after checking official release compatibility |
| Weak integration confidence | Use Testcontainers for critical persistence paths |
| Time consumed by cloud setup | Complete local MVP and CI before cloud deployment |
| Portfolio polish displacing correctness | Acceptance criteria and tests take priority |

## Progress tracking

Update this document as implementation decisions and actual delivery change. Do not mark a phase complete based only on files existing; require working behavior and evidence.
