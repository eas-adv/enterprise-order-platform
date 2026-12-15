# Module Boundaries

## Objective
Organize the backend modular monolith around business capabilities. Each module owns domain behavior and persistence. Enforce boundaries through package design, review, and ArchUnit tests.

## Responsibilities and contracts
| Module | Owns | Publishes |
|---|---|---|
| identity | External subject mapping, roles, access policy | Actor and authorization abstractions |
| customers | Customer profile and eligibility | Customer query/eligibility contracts |
| catalog | Product lifecycle, SKU, price, active status | Product eligibility and price queries |
| inventory | Stock, reservation, adjustment | Availability query and reserve/consume/release/adjust commands |
| orders | Commercial order, lines, lifecycle, idempotency | Order commands and customer-scoped queries |
| processing | Fulfillment execution and completion evidence | Fulfillment commands/status |
| notifications | Notification attempts and outcomes | Notification contracts as needed |
| audit | Append-only facts and reporting read models | Audit recording/query contracts |

## Packaging and deployment
All modules are part of one Maven backend application and one deployable artifact. Package names and source layout must preserve module ownership; the initial implementation must not create a Maven subproject or separately deployable service for each business module. The frontend is a separate Angular workspace and is not a backend module.

## Dependency direction
Customers, Catalog, and Inventory may depend on Identity contracts. Orders may depend on Customers, Catalog, Inventory, and Identity. Processing may depend on Orders, Inventory, and Identity. Notifications may consume published Customers and Orders contracts. Audit consumes published audit information. Cycles are prohibited.

## Contract rules
Modules collaborate through commands, queries, and stable DTOs. Contracts express business intent, never persistence mechanics. Do not expose JPA entities, Spring Data repositories, Hibernate proxies, or internal tables. Consumers must not import another module's domain implementation or infrastructure packages.

## Persistence ownership
One PostgreSQL application database contains one schema per module. A module owns its tables and migration content. Cross-schema foreign keys are allowed for stable referential integrity but do not grant write ownership. Keycloak uses a separate logical database and is outside the application module/schema ownership model.

## Transaction coordination
Orders coordinates customer/catalog validation, order creation, and Inventory reservation in one Spring-managed transaction. Inventory mutates stock through its own contract and repository. Processing coordinates completion through Orders and Inventory contracts. No direct cross-module table writes.

## Shared code
A shared package is only for genuinely cross-cutting abstractions with no business owner. It must not become a dumping ground for domain objects, DTOs, generic services, or convenience methods.

## Enforcement
ArchUnit verifies allowed dependency directions, absence of cycles, and prohibition of cross-module infrastructure/persistence dependencies. Every new module dependency requires rationale and boundary review.
