# Architecture Overview

## Purpose and scope
The Enterprise Order Platform is a portfolio-grade order-management MVP demonstrating business correctness, transactional integrity, modular design, security fundamentals, automated tests, reproducible local development, and CI. It is not production-ready until operational, legal, privacy, security, and deployment requirements have been validated.

## System topology
- **Backend:** one Maven project and one deployable Spring Boot application, structured as a modular monolith.
- **Frontend:** one Angular application, organized by business feature.
- **Database:** one PostgreSQL 19 server and one application database, with one schema per logical module.
- **Identity:** one local Keycloak 26.8.3 installation with separate customer and staff application realms. Keycloak's own data uses a separate logical database on the same PostgreSQL server; it is not stored in the application database. The `master` realm is reserved for infrastructure administration.
- **Local execution:** backend and frontend run directly on Ubuntu. Docker Compose runs PostgreSQL and Keycloak only.
- **Remote delivery:** GitHub is the source-control, review, backup, and CI platform; application development and execution remain local.

No backend/frontend containers, Redis, RabbitMQ, Kubernetes, microservices, or production cloud topology are part of this MVP.

## Backend modules and ownership
| Module | Responsibility | Owns |
|---|---|---|
| Identity & Access | OIDC identity mapping and authorization | Internal identity links and access policies |
| Customers | Customer profile lifecycle | Customer records |
| Catalog | Product lifecycle and pricing | Product catalog |
| Inventory | Stock, reservations, adjustments | Inventory quantities and reservations |
| Orders | Commercial order creation and lifecycle | Orders, lines, idempotency records |
| Processing | Fulfillment execution | Fulfillment records |
| Notifications | Notification attempts and outcomes | Notification records |
| Audit & Reporting | Traceability and operational views | Append-only audit records and read models |

These are logical modules in one deployable backend, not independently deployable services. Each module owns its domain behavior and persistence. Other modules use published application contracts and may not access its repositories, entities, or infrastructure packages.

Orders owns commercial order state. Processing owns fulfillment execution details and does not redefine order status. Inventory alone mutates stock and reservations.

## Core workflow
1. An authenticated customer submits an order with one or more products and an idempotency key.
2. Orders validates customer eligibility and obtains product eligibility/prices through published contracts.
3. Order creation, immutable line snapshots, all-or-nothing inventory reservation, idempotency result, and required success audit facts commit in one PostgreSQL transaction.
4. The order progresses CONFIRMED → PROCESSING → COMPLETED, or CONFIRMED → CANCELLED.
5. Cancellation releases reservation atomically; completion consumes reservation atomically and records actual fulfillment.
6. Notifications cannot invalidate committed commercial operations.
A failed placement creates no persisted PENDING or REJECTED order.

## Data and transactions
PostgreSQL 19 is the single transactional source of truth for the application. One application database contains schemas identity, customers, catalog, inventory, orders, processing, notifications, and audit. Keycloak uses a separate logical database on the same server. See [Persistence and Transactions](persistence-and-transactions.md).

## API and security
REST resources live under /api, use explicit DTOs, and return RFC 9457 Problem Details. OpenAPI is generated from implementation. Angular uses OIDC Authorization Code Flow with PKCE; the API validates bearer JWTs as a Spring Security Resource Server. Authorization combines roles and resource ownership.

## Frontend
Angular 22 with strict TypeScript. Organize the application by business feature and keep API access, presentation, and feature state explicit. Use Angular-native state mechanisms initially; do not add NgRx or another global state library without a demonstrated need. Route guards improve navigation but never replace backend authorization. Forms provide accessible validation and explicit loading, empty, success, and error states.

## Configuration and secrets
Use environment-specific Spring configuration (local, test, and future production profile). Keep credentials and secrets outside source control; .env.example contains placeholders only and the actual local .env is ignored by Git. Never log access tokens, secrets, CPF/CNPJ, or other unnecessary personal data.

## Quality attributes
| Attribute | Approach | Evidence |
|---|---|---|
| Correctness | Domain invariants and atomic transactions | Unit, integration, concurrency tests |
| Modifiability | Explicit module contracts | ArchUnit and review |
| Security | OIDC, least privilege, ownership | Security tests |
| Reliability | Idempotency and controlled failures | Rollback/duplicate tests |
| Reproducibility | Pinned toolchain and Compose | Clean-start validation |
| Operability | Structured logs and health endpoints | Local operational checks |

## MVP exclusions
No payment integration/manual payment registration, freight, discounts, tax engine, fiscal-document issuance, external CPF/CNPJ registry integration, partial fulfillment, post-completion returns/restoration, automatic reservation expiry, multiple warehouses, Redis, RabbitMQ, Kubernetes, backend/frontend containers, or production cloud deployment.

## Governance
ADRs hold lasting technical rationale; requirements and business rules are canonical in requirements/; roadmap files track delivery and evidence. Any implementation change that alters an accepted rule or decision must update affected docs and tests in the same change.


## Identity realm boundaries

The customer realm (`enterprise-order-platform-customers`) is dedicated to customer identities, enables public self-registration, and assigns only the CUSTOMER application role. The existing `enterprise-order-platform` realm is retained for staff identities, disables public registration, and contains only administrative and operational application roles. The Keycloak `master` realm is infrastructure-only. Both application realms initially share one Keycloak installation and its logical database; this is logical identity isolation, not independent infrastructure fault isolation. See [ADR 0013](adr/0013-keycloak-customer-and-staff-realm-separation.md) and the [multi-realm impact audit](keycloak-multi-realm-impact-audit.md).
