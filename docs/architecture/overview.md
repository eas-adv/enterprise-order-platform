# Architecture Overview

## Purpose and scope
The Enterprise Order Platform is a portfolio-grade order-management MVP demonstrating senior full-stack engineering: explicit domain rules, transactional correctness, modular design, security, automated tests, reproducible local development, and CI. It is not represented as production-ready until operational, legal, privacy, security, and deployment requirements have been validated.

## Architectural style
The initial system is a **modular monolith**: one deployable backend, one PostgreSQL database, and explicit business-module boundaries. Modules collaborate through synchronous in-process application contracts. Each module owns its domain behavior and persistence; other modules must not access its repositories, entities, or tables directly. Microservices, database-per-service, distributed transactions, Redis, RabbitMQ, and Kubernetes are not MVP goals.

## Modules and ownership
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
PostgreSQL 19 is the single transactional source of truth, with schemas identity, customers, catalog, inventory, orders, processing, notifications, and audit. See [Persistence and Transactions](persistence-and-transactions.md).

## API and security
REST resources live under /api, use explicit DTOs, and return RFC 9457 Problem Details. OpenAPI is generated from implementation. Angular uses OIDC Authorization Code Flow with PKCE; the API validates bearer JWTs as a Spring Security Resource Server. Keycloak is the local identity provider. Authorization combines roles and resource ownership.

## Frontend
Angular 22 with strict TypeScript. Feature areas align with business capabilities. Route guards improve navigation but never replace backend authorization. Forms provide accessible validation and explicit loading, empty, success, and error states.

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
No payment integration/manual payment registration, freight, discounts, tax engine, fiscal-document issuance, external CPF/CNPJ registry integration, partial fulfillment, post-completion returns/restoration, automatic reservation expiry, multiple warehouses, Redis, RabbitMQ, Kubernetes, or production cloud deployment.

## Governance
ADRs hold lasting technical rationale; requirements and business rules are canonical in requirements/; roadmap files track delivery and evidence. Any implementation change that alters an accepted rule or decision must update affected docs and tests in the same change.
