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
| notifications | Reserved extension seam; no MVP runtime delivery behavior | None in MVP; future notification contract requires separate approval |
| audit | Append-only facts and reporting read models | Audit recording/query contracts |

## Package conventions
All business modules use the same four-layer package convention under `com.easadv.enterpriseorderplatform.<module>`:

| Package | Responsibility | Allowed direction |
|---|---|---|
| `api` | REST controllers and inbound HTTP DTOs | May call the module's application layer; never infrastructure |
| `application` | Use cases, orchestration, transactions and application services | May use the module's domain and published contracts of permitted modules |
| `application.contract` | Stable commands, queries, results and ports published for other modules | Must not expose persistence or framework implementation types |
| `domain` | Aggregates, entities, value objects, domain services, domain events and repository ports | Framework-independent; no Spring or JPA dependencies |
| `infrastructure` | Persistence adapters, ORM entities, external-system adapters and framework integration | Implements application/domain ports; must remain private to its owner |

Customers consumes Identity only through the published `identity.application.contract` ports `CustomerIdentityLookup` and `CustomerIdentityLinker`; Identity's registry implementation remains private. For customer self-service onboarding, the authenticated Customers use case obtains the principal from the validated security context and uses the Identity-owned linker contract inside the same PostgreSQL transaction as customer creation. Keycloak registration itself occurs outside the backend and is not implemented by the Identity module through Admin REST provisioning. An unlinked principal is a valid onboarding state; no provisioning Saga or reconciliation scheduler is introduced. The `application.contract` package is created only where a module publishes or consumes a stable application boundary. It is not a place for shared convenience DTOs. Contracts express business intent and use stable application types; they must not expose JPA entities, Spring Data repositories, Hibernate proxies, SQL rows or internal tables.

## Packaging and deployment
All modules are part of one Maven backend application and one deployable artifact. Package names and source layout must preserve module ownership; the initial implementation must not create a Maven subproject or separately deployable service for each business module. The frontend is a separate Angular workspace and is not a backend module.

## Dependency direction
The permitted cross-module application dependencies are:

| Consumer | Permitted providers |
|---|---|
| identity | audit (published recording contract) |
| customers | identity, audit (published recording contract) |
| catalog | identity, audit (published recording contract) |
| inventory | identity, catalog (read-only application contract), audit (published recording contract) |
| orders | customers, catalog, inventory, identity, audit (published recording contract) |
| processing | orders, inventory, identity, audit (published recording contract) |
| notifications | customers, orders (extension seam only; no MVP delivery runtime) |
| audit | none |

This matrix is intentionally explicit. A dependency not listed here requires an architecture decision and an update to this document before implementation. No cycles are allowed. Consumers may depend only on a provider's published application contracts, never on its `api`, `domain`, or `infrastructure` implementation packages.

## Persistence ownership
One PostgreSQL application database contains one schema per module. A module owns its tables and migration content. Cross-schema foreign keys are allowed for stable referential integrity but do not grant write ownership. Keycloak uses a separate logical database on the same PostgreSQL server and is outside the application module/schema ownership model.

## Transaction coordination
Orders coordinates customer/catalog validation, order creation, and Inventory reservation in one Spring-managed transaction. Inventory mutates stock through its own contract and repository. Processing coordinates completion through Orders and Inventory contracts. No direct cross-module table writes.

## Shared code
A shared package is only for genuinely cross-cutting abstractions with no business owner. It must not become a dumping ground for domain objects, DTOs, generic services, or convenience methods.

## Enforcement
ArchUnit verifies domain framework independence, API isolation from infrastructure, and absence of cycles. The initial executable guardrails live in `backend/src/test/java/com/easadv/enterpriseorderplatform/architecture/ModuleBoundaryTest.java`. As published contracts and cross-module implementations are introduced, the allowed-dependency matrix must also be enforced with executable rules and corresponding positive/negative tests. Every new module dependency requires rationale and boundary review.

## Stage 5.0 dependency enforcement
The Audit dependency is intentionally one-way: producer application layers may call only the published Audit recording contract. Audit has no dependency on any producer. No producer may import Audit persistence/domain implementation or write its tables. ArchUnit must allow the declared producer-to-Audit application-contract dependency and reject all other undeclared cross-module dependencies, including reverse Audit dependencies and direct cross-module persistence access. Positive and negative tests are required.


## Stage 5.3 Inventory contract boundary

Inventory publishes application contracts for availability queries, reservation, reservation consumption and release. Orders may call availability/reserve/release; Processing may call consumption. Contracts contain only stable Java values/records (UUID, integer quantities and result types), never Spring, JPA, SQL or infrastructure types. Inventory owns every stock and reservation write. No consumer may access Inventory tables, repositories or infrastructure directly. Inventory may consume only Catalog's narrow read-only `application.contract` types (`CatalogInventoryDirectory`, `CatalogProductIdPage`, `CatalogProductPageRequest`) for product existence and paginated product identifiers; these return UUIDs/page metadata only and never expose Catalog domain or persistence types. Inventory must not depend on Catalog's `application` implementation package, API, domain or infrastructure packages. Orders continues to use the separate `ProductDirectory` eligibility-and-price contract. The synchronous calls participate in the caller's transaction; Audit is invoked only through its published recording contract.

## Stage 5.4 Orders published-contract boundary

Orders consumes only Identity `application.contract.CustomerIdentityLookup`, Customers `application.contract.CustomerOrderDirectory` and `OrderCustomerSnapshot`, Catalog `application.contract.ProductOrderDirectory` and `OrderProductSnapshot`, Inventory `application.contract.OrderInventoryReservation` and `OrderReservationLine`, and Audit's published `AuditRecorder` / `AuditEvent` recording contract. Provider adapters translate internal exceptions to contract-level outcomes. Orders must not import provider root `application`, API, domain or infrastructure packages. Inventory's own Catalog dependency remains restricted to Catalog's read-only application.contract package.


## Stage 5.5 lifecycle contracts

Inventory publishes `OrderInventoryReservationRelease` and the corresponding consumption contract from `inventory.application.contract`. Their adapters delegate to Inventory's own application service; consumers must not import Inventory's application implementation, domain, infrastructure or API packages. Reservation transitions execute synchronously in the caller's transaction and Inventory remains responsible for its own audit facts.

Orders publishes conditional lifecycle commands for Processing from `orders.application.contract`: `OrderProcessingStart`, `OrderProcessingComplete` and `OrderCompletionOwnership`. Adapters delegate to the Orders application service and expose stable not-found/conflict outcomes; the ownership query verifies customer visibility without exposing customer persistence. Orders owns all commercial order status changes. Processing may coordinate the transition and inventory operation but may not update Orders tables or change order state directly. Orders must not depend on Processing.

Inventory publishes reservation consumption and release commands from `inventory.application.contract`; adapters delegate to Inventory's own application service and translate reservation lifecycle conflicts. Processing calls these contracts synchronously inside the caller transaction and never writes Inventory tables.

Processing owns immutable fulfillment completion evidence and orchestration only. It may depend on Orders, Inventory and Audit published contracts. Processing must not depend on Orders or Inventory root application implementation packages, APIs, domain or infrastructure. Audit remains dependency-free. The module dependency matrix is unchanged.


## Stage 5.6.1 — executable dependency-matrix enforcement

The ArchUnit suite now declares a rule for each of the eight modules against the approved consumer/provider matrix above. A module may reference another module only through that provider's published `application.contract` package. Provider API, domain and infrastructure packages remain private; the provider's application implementation package is also private. Audit's existing `AuditRecorder` and `AuditEvent` recording contract is the documented exception and remains in `audit.application`; Audit API, domain and infrastructure are forbidden to producers.

The Customers → Identity integration uses the published lookup and linking ports in `identity.application.contract`; it must not inject or call `identity.application.CustomerIdentityRegistry` directly. The executable matrix covers:
- identity → audit;
- customers → identity, audit;
- catalog → identity, audit;
- inventory → identity, catalog, audit;
- orders → customers, catalog, inventory, identity, audit;
- processing → orders, inventory, identity, audit;
- notifications → customers, orders (extension seam only; no MVP runtime delivery);
- audit → no other module.

For every consumer, undeclared provider dependencies are rejected across the complete provider package. For declared providers, direct dependencies on implementation layers are rejected. Existing framework-independence, API/infrastructure isolation, application/API separation and cycle checks remain active. The source-level enforcement is implemented; final compile/test evidence is intentionally deferred to the single consolidated Stage 5.6 verification after all six increments, under the agreed CI quota policy.


## Notifications MVP runtime isolation

Notifications is an extension seam only in the MVP. Its source package currently contains package descriptors only; it has no runtime service, Spring component, controller, event listener, scheduler, outbox, broker client, email/SMS adapter or delivery worker. The backend Maven dependency set contains no messaging or mail delivery integration.

The executable architecture matrix forbids every core business module (Identity, Customers, Catalog, Inventory, Orders, Processing and Audit) from depending on Notifications. A component-scanning test also asserts that the Notifications package contributes no runtime Spring components. The only dependency direction reserved for a future Notifications implementation is Notifications → Customers/Orders published contracts; it is not activated in this MVP.
