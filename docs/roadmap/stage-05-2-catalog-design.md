# Stage 5.2 — Catalog Domain and Implementation Specification

- **Status:** Implementation published to main and locally verified — 66-test JDK 25 clean Maven build passed with PostgreSQL 19 Testcontainers on 2026-12-16.
- **Approval:** User approved the complete Catalog decision package on 2026-12-16.
- **Owner:** Catalog module.
- **Baseline:** Stage 5.0 approved commercial rules and Stage 5.1 Customers vertical slice.

## 1. Purpose and boundaries

Catalog owns product identity, SKU, description, current commercial price, currency and ACTIVE/INACTIVE lifecycle. It does not own stock, reservations, customer data, order lines or fulfillment. Inventory remains the sole owner of stock. Orders will consume only Catalog's published application contracts and persist its own immutable line snapshots.

## 2. Approved product rules

### Identity and SKU
- Product ID is a server-generated UUID.
- SKU is required, trimmed and uppercased using Locale.ROOT.
- SKU length is 1–64 characters.
- SKU is unique across all products, including inactive products; uniqueness is enforced by PostgreSQL.
- SKU changes are permitted if the normalized value remains unique.
- Products are never physically deleted in the MVP.

### Description
- Required, trimmed, non-blank and at most 1,000 characters.

### Price and currency
- Java representation: BigDecimal.
- Database representation: NUMERIC(19,2).
- Price is the final commercial price including applicable taxes (freight and discounts remain excluded), is non-negative and has no more than two fractional digits; excess precision is rejected, never silently rounded.
- Currency is explicitly stored and fixed to BRL for the MVP.
- API money is serialized as a decimal string with a separate currency code; never as a floating-point JSON number.
- Updating the current product price does not alter historical order snapshots.

### Lifecycle
- States: ACTIVE and INACTIVE.
- New products are created ACTIVE.
- Administrators may deactivate and reactivate products.
- Only ACTIVE products are eligible for new orders.
- Activation does not create stock or guarantee inventory availability.

## 3. Application contract

Catalog publishes an application-level product eligibility/current-price query returning product ID, normalized SKU, description, current BigDecimal price and currency. The contract must not expose JPA entities, Spring Data repositories, Hibernate proxies or infrastructure types. It is designed for Orders to consume in a later vertical slice.

## 4. REST API

All routes are under /api and require authentication.

| Method | Route | Authorization | Behavior |
|---|---|---|---|
| POST | /api/products | ADMINISTRATOR | Create ACTIVE product |
| GET | /api/products | Authenticated | Paginated list; ACTIVE by default; administrators may request inactive/all |
| GET | /api/products/{id} | Authenticated | Read product subject to visibility policy |
| PUT | /api/products/{id} | ADMINISTRATOR | Replace editable product fields (SKU, description, price) |
| PATCH | /api/products/{id}/status | ADMINISTRATOR | Change ACTIVE/INACTIVE |

Pagination follows API conventions: page defaults to 0, size defaults to 20 and is capped at 100. Sorting is allowlisted. The API accepts price as a decimal string and rejects malformed, negative or over-precision values. The customer-facing catalog read is authenticated; anonymous catalog access is not introduced.

## 5. Audit and transactions

Product creation, material product updates and actual status changes emit append-only Audit facts through AuditRecorder in the same transaction. Catalog never writes Audit tables directly. Audit failure must roll back the Catalog write. Audit details must not include secrets or unrelated personal data.

## 6. Persistence

The global Flyway sequence continues with V3. The migration creates catalog.product in the existing catalog schema, with UUID primary key, normalized unique SKU, description, NUMERIC(19,2) price, BRL currency, ACTIVE/INACTIVE status and UTC creation/update timestamps. Database constraints enforce nonblank SKU/description, SKU length, nonnegative price, scale 2 and supported currency/status.

The application layer owns a ProductStore port; the infrastructure layer supplies the JPA adapter. The Catalog domain remains independent of Spring and JPA.

## 7. Acceptance and test evidence

- Domain tests: SKU normalization/validation, description constraints, price sign/scale, BRL-only currency, lifecycle and update behavior.
- Persistence tests: V3 migration, PostgreSQL constraints, normalized SKU uniqueness including inactive products, NUMERIC precision and JPA mapping.
- Application tests: create/update/status audit facts, eligibility rejection for inactive products, audit rollback behavior.
- API tests: DTO validation, decimal-string serialization, role restrictions, list filtering/pagination/sort allowlist, RFC 9457 errors and not-found behavior.
- Architecture tests: no domain framework dependencies, no API-to-infrastructure access, no undeclared Catalog cross-module dependencies (full matrix enforcement remains Stage 5.6).
- Local verification: JDK 25 ./mvnw -B clean verify against PostgreSQL 19 Testcontainers, followed by synchronization confirmation from the user.

## 8. Explicit exclusions

Categories, brands, images, barcodes, variants, multiple currencies, promotions, discounts, freight, tax/fiscal rules, stock, multiple warehouses, public anonymous browsing and separate price-history records are outside this slice.


## 9. Local implementation verification record

**Date:** 2026-12-16. **Repository revision:** `e6a6365a3934927ccb642d79b9ed878503bff73d` (local `HEAD` matched `origin/main` before the build).

The user ran `./mvnw -B clean verify` from `backend/` with OpenJDK/Javac 25.0.5.1 and Docker Engine 29.10.2. Testcontainers successfully started `postgres:19.0-alpine3.25`. Surefire reported **66 tests, 0 failures, 0 errors, 0 skipped**; Maven returned **BUILD SUCCESS** and packaged the executable Spring Boot JAR.

Catalog-specific coverage: Product domain (7 tests) and Product application/PostgreSQL/MockMvc integration (13 tests). The integration suite passed product creation and updates, normalized SKU uniqueness, status/eligibility rules, pagination/sort behavior, role restrictions, API validation and audit behavior including rollback on simulated audit failure. The complete suite also reran Customers, persistence/Flyway, JWT/security and architecture tests.

Non-fatal warnings were observed: Flyway has verified PostgreSQL only through major version 18 while the test image is PostgreSQL 19; Mockito/Byte Buddy dynamically attached an agent; Maven Wrapper 3.10.3 remains inconsistent with ADR 0003's Maven 3.9.x line. These warnings did not fail compilation or tests and remain open compatibility/tooling items.

**Evidence boundary:** this is local automated verification against PostgreSQL 19 Testcontainers. It does not establish a live Keycloak-issued-token-to-backend API round trip. The full cross-module ArchUnit dependency matrix and Orders consumption of immutable product snapshots remain assigned to later Stage 5 work.
