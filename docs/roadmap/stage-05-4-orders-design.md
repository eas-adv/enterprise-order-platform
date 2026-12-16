# Stage 5.4 — Orders Domain and Implementation Specification

- **Status:** Complete — implementation published, CI-verified and locally verified on 2026-12-16; local `main` synchronized and working tree clean.
- **Approval:** User approved the consolidated Stage 5.4 package on 2026-12-16.
- **Repository/branch:** `eas-adv/enterprise-order-platform`, `main`.
- **Predecessors:** Customers, Catalog and Inventory implemented and locally verified.
- **Scope:** Order placement and authorized order queries. Cancellation, processing and completion remain Stage 5.5.

## 1. Ownership and transaction

Orders owns the commercial order aggregate, immutable order-line snapshots, customer and delivery-address snapshots, placement idempotency record and query policy. It coordinates Identity, Customers, Catalog, Inventory and Audit through published application contracts only. It never writes another module's tables or imports provider API/domain/infrastructure packages.

One Spring-managed PostgreSQL transaction contains customer and product eligibility checks, snapshot creation, order and line persistence, Inventory reservation, idempotency response persistence and the required success audit fact. Any failure rolls back all effects.

## 2. Approved business rules

- The trusted principal is the validated JWT issuer + subject. Resolve the internal customer UUID through Identity's published lookup contract; never accept customerId from the request.
- Customers must confirm the customer is ACTIVE and return commercial-name and normalized tax-identifier snapshots. Missing mapping, unknown or INACTIVE customer is denied.
- Only active products may be ordered. Catalog supplies current SKU, description, BigDecimal unit price and currency. Prices are server-derived.
- One or more lines; UUID and positive integer quantity required. Duplicate product UUIDs are HTTP 400, never merged.
- Persist product UUID, SKU, description, unit-price and currency snapshots. Line total is unit price times quantity; order total is the sum. Use exact BigDecimal arithmetic and NUMERIC(19,2), never floating point. Initial currency BRL.
- Snapshot customer commercial name and tax identifier. Do not expose tax identifier in logs or audit details.
- CUSTOMER_COLLECTION requires no address. DIRECT_DELIVERY requires CEP, street, number, district, city, UF and country; complement and recipient are optional. Snapshot the address immutably.
- New orders are CONFIRMED. Stage 5.4 is placement and reads only. State transitions, cancellation reasons and completion evidence remain Stage 5.5.

## 3. Idempotency v1

- Require `Idempotency-Key`, 1–128 printable ASCII characters after HTTP whitespace trimming. Scope by internal customer UUID and operation `CREATE_ORDER`.
- Canonicalization version 1: canonical lowercase UUIDs, positive integer quantities, lines sorted by product UUID, duplicate product IDs rejected, fulfillment method and full direct-delivery address included.
- Absent optional address values and explicit null are equivalent. Collection address is canonicalized as absent. Server-derived customer/product snapshots, prices and totals are excluded.
- Serialize deterministic UTF-8 JSON with fixed field order and names; calculate SHA-256 and persist version and hash.
- Same scope/key/hash replays the original HTTP status and exact response JSON representation. Same scope/key with a different hash returns HTTP 409.
- Persist the idempotency record and order in the same transaction. Database uniqueness is customer + operation + key. Concurrent duplicates must produce one order and one reservation only.
- No time-based expiry. Do not catch a uniqueness exception and continue in a rollback-only transaction; use a transaction-safe claim/insert strategy and load the committed winner.

## 4. REST API

| Method | Route | Access | Behavior |
|---|---|---|---|
| POST | `/api/orders` | CUSTOMER | Create and confirm; requires Idempotency-Key; HTTP 201 or original replay |
| GET | `/api/orders` | CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR | Paginated authorized list; CUSTOMER always scoped to self |
| GET | `/api/orders/{orderId}` | CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR | Read order and immutable lines; ownership enforced |

Customer IDs supplied by a customer must never widen scope. Pagination defaults to page 0/size 20, maximum 100; sorting is allowlisted. Money is serialized as decimal strings with separate currency. Use RFC 9457 Problem Details: 400 invalid request/header/duplicate lines; 401 unauthenticated; 403 role denied; 404 missing or not-visible order; 409 idempotency mismatch or stock/domain conflict. CORS must explicitly allow `Idempotency-Key`.

## 5. Published contracts and boundaries

Orders consumes only published contracts: Identity customer lookup by issuer+subject; Customers order-eligible customer snapshot; Catalog active product/current-price snapshot; Inventory atomic reservation command with contract-owned line type; AuditRecorder/AuditEvent. Contracts contain stable Java values only and no Spring, JPA, SQL, repository, HTTP DTO or infrastructure types.

The current provider-facing interfaces in root application packages will be supplemented with explicit `application.contract` interfaces. Provider application services implement those contracts; Orders imports only the contract packages. Internal interfaces may remain private to their owning modules.

## 6. Persistence — global Flyway V5

Create schema-owned tables:
- `orders.order_header`: UUID, customer UUID, customer commercial-name/tax-ID snapshots, CONFIRMED status, fulfillment method, nullable address snapshot, BRL currency, total NUMERIC(19,2), creation timestamp.
- `orders.order_line`: order FK, line number, product UUID, SKU/description snapshots, positive BIGINT quantity, unit price and line total NUMERIC(19,2), currency. Unique order+line and product per order.
- `orders.idempotency_record`: UUID, customer UUID, operation, key, canonicalization version, SHA-256 hash, order UUID, original HTTP status, exact response representation and creation timestamp. Unique customer+operation+key.
- Index customer+created time, status+created time and order-line/product lookup. Enforce allowed status/method, positive quantity, nonnegative money, BRL, delivery-address completeness and no collection address with database constraints.
- No cross-module customer/product foreign keys. Inventory stores the order UUID reference; both modules participate in one transaction.

## 7. Audit and transaction behavior

Placement service owns the outer `@Transactional` boundary. Provider contracts participate with REQUIRED propagation. Persist order and lines, reserve stock, construct and persist exact replay response, record one `ORDER_CREATED` AuditEvent, then commit. Audit details contain order UUID, customer UUID, line count, total and currency only; never CPF/CNPJ, full address, token or secrets. Audit failure rolls back order, lines, reservation and idempotency record. No notification, broker or outbox.

## 8. Acceptance tests

- Domain validation, duplicate lines, address rules, exact monetary arithmetic and total consistency.
- Canonicalization determinism for line ordering, UUID normalization and absent/null equivalence; hash changes for client input changes but not server-derived prices.
- PostgreSQL 19 Testcontainers V5 migration and constraints.
- Successful collection and delivery snapshots; inactive/unmapped customer and inactive/missing product rejection.
- Insufficient stock, missing opening balance and audit failure leave no order, lines, reservation, idempotency record or success audit.
- Same key/same payload exact replay; same key/different payload HTTP 409; coordinated concurrent same-key requests create one order/reservation.
- Independent customer key scopes; final-stock contention cannot oversell.
- Customer cannot list/get another customer's order; operator access, pagination, sorting, malformed requests and Problem Details.
- ArchUnit allows declared contract imports and rejects provider API/domain/infrastructure imports.

## 9. Exclusions and completion

No cancellation, processing transition, completion, fulfillment proof, payment, notification delivery, partial fulfillment, returns or reservation expiry in Stage 5.4. Full live Keycloak-issued-token/API proof and complete module dependency matrix enforcement remain Stage 5.6.

Stage 5.4 completion criteria are satisfied: implementation is published; JDK 25 `./mvnw -B clean verify` with PostgreSQL 19 Testcontainers passed locally; evidence is recorded below; and local `main` was synchronized to the documented commit with a clean working tree.

## 10. Implementation and CI evidence

- Implementation commit: `2baed86c4e2329a08187d7a2f0a9c6c920ca17f9`.
- Global Flyway V5 creates Orders header, line and idempotency tables with relational and business constraints.
- Orders API, application orchestration, application-owned store port, JDBC infrastructure adapter, published provider contracts and CORS Idempotency-Key allowance are implemented.
- Orders unit tests: 4/4; OrderLineSnapshot domain tests: 4/4.
- PostgreSQL 19 Orders application/transaction tests: 6/6, including idempotent replay, payload conflict, inventory failure rollback, audit failure rollback, customer ownership and simultaneous same-key requests.
- PostgreSQL 19 real Orders→Inventory contract tests: 3/3, including actual stock reservation, insufficient-stock rollback, and rollback of a real Inventory reservation when Orders audit fails.
- Full backend CI on JDK 25.0.5.1: `./mvnw -B clean verify`, 121 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS. [CI run](https://github.com/eas-adv/enterprise-order-platform/actions/runs/49826112729).
- Local verification (2026-12-16): user synchronized `main` to `d3e5c3645d8db586c92da0e69358067c2a2780e8`, confirmed local/remote HEAD equality and a clean working tree, then ran JDK 25 `./mvnw -B clean verify` with PostgreSQL 19 Testcontainers: **121 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** (1 minute 8 seconds). Orders PostgreSQL tests 6/6; real Orders→Inventory contract tests 3/3; all other backend and ArchUnit tests passed. The packaged Spring Boot JAR was produced successfully.
