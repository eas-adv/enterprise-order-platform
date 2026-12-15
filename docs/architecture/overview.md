# Architecture Overview

## 1. Context and scope

The Enterprise Order Platform supports the core lifecycle from customer and product management through inventory reservation and order fulfillment. The first release is a portfolio-grade, executable MVP with production-minded engineering practices. It is not intended to claim production readiness without operational validation.

## 2. Architectural approach

Start with a **modular monolith**. This keeps deployment, transactions, debugging, and local development manageable while preserving module boundaries that can be tested and evolved independently.

A microservice extraction is an evidence-based option, not a target by default. Candidate extraction requires a documented driver such as independent scaling, deployment cadence, team ownership, isolation, or a distinct availability requirement.

## 3. Logical modules

| Module | Primary responsibility | Owns |
|---|---|---|
| Identity & Access | Authentication, roles, permissions | Identity and access policies |
| Customers | Customer profiles and lifecycle | Customer records |
| Catalog | Product definitions and pricing metadata | Product catalog |
| Inventory | Stock levels and reservations | Inventory quantities and reservations |
| Orders | Order creation, lifecycle, and status | Orders and order lines |
| Processing | Coordination of fulfillment workflow | Process state and workflow policies |
| Notifications | Delivery of customer-facing notifications | Notification records and delivery attempts |
| Audit & Reporting | Traceability and operational views | Audit records and read models |

Module ownership is logical first. Physical database separation is not required for the initial modular monolith, but cross-module access must occur through published interfaces.

## 4. Key business workflow

1. A customer submits an order containing one or more products.
2. The application validates customer eligibility, product availability, and order constraints.
3. Inventory is reserved atomically with the order decision, or through an explicitly modeled reservation workflow.
4. The order moves through a defined lifecycle.
5. Processing publishes domain/integration events after successful state changes.
6. Notifications react to relevant events without owning order state.
7. Audit information records material state transitions.

The implementation must define idempotency, concurrency behavior, failure recovery, and reservation expiry before claiming reliable order processing.

## 5. Data and transaction boundaries

- PostgreSQL is the initial transactional source of truth.
- Use explicit transaction boundaries around invariants that must hold atomically.
- Avoid distributed transactions in the initial design.
- If reliable event publication is required, evaluate the transactional outbox pattern.
- Redis is optional and must not become the source of truth for inventory or orders.
- Database migrations are versioned and reviewed.

## 6. API principles

- Resource-oriented HTTP APIs with explicit request and response DTOs.
- Bean validation at API boundaries and domain validation for business invariants.
- Consistent error representation and appropriate HTTP status codes.
- Pagination and sorting for collection endpoints.
- Versioning only when a real compatibility need arises.
- OpenAPI documentation generated from the implementation and checked for accuracy.

## 7. Security principles

- Authentication and authorization are separate concerns.
- Enforce least privilege and deny-by-default access.
- Validate all untrusted input.
- Store passwords only using a suitable adaptive password hashing algorithm if local credentials are implemented.
- Keep secrets out of source control and logs.
- Apply CORS, CSRF, and token-storage decisions according to the selected browser authentication model.
- Include dependency and container security checks in the delivery pipeline as the project matures.

## 8. Frontend principles

- Angular with strict TypeScript settings.
- Feature-oriented organization aligned to business capabilities.
- Shared UI primitives without creating a generic framework prematurely.
- Reactive state and asynchronous flows used intentionally (Signals and RxJS where each fits).
- Route guards improve navigation but never replace backend authorization.
- Accessible forms, meaningful loading/error/empty states, and responsive layouts.

## 9. Observability and resilience

- Structured logs with correlation identifiers.
- Metrics for request latency, error rates, and key business operations.
- Distributed tracing through OpenTelemetry when asynchronous or remote boundaries are introduced.
- Explicit timeouts and bounded retries for remote calls.
- Retries only for operations that are safe to retry; use idempotency where necessary.
- Health and readiness endpoints with clear semantics.

## 10. Quality attributes

| Attribute | Initial approach | Evidence |
|---|---|---|
| Maintainability | Modular boundaries and code conventions | Architecture tests, reviewable packages |
| Correctness | Domain invariants and transaction design | Unit and integration tests |
| Security | Least privilege and secure defaults | Security tests and pipeline checks |
| Reliability | Idempotency and controlled failure handling | Integration and failure-path tests |
| Performance | Measure before optimizing | Repeatable baseline/load tests |
| Operability | Logs, metrics, traces, health checks | Observable local deployment |
| Reproducibility | Pinned dependencies and containers | Documented clean-start procedure |

## 11. Deployment evolution

1. Local development with Docker Compose.
2. CI build and automated test pipeline.
3. Container image build and vulnerability scanning.
4. AWS deployment design documented before provisioning.
5. Infrastructure as Code introduced with least-privilege IAM and cost controls.

## 12. Open questions

- Which authentication model best fits the MVP: OAuth2/OIDC provider integration or a local development identity provider?
- Should asynchronous order processing use RabbitMQ, or is a simpler synchronous workflow sufficient for the first vertical slice?
- Which order and inventory invariants require a single database transaction?
- What retention and privacy requirements apply to customer and audit data?

Each resolved architectural question with lasting impact should have an ADR in `docs/adr/`.
