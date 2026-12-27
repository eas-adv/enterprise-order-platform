# Frontend API Integration Contract Inventory

- **Review date:** 2026-12-27.
- **Source revision:** GitHub `main`; current validation baseline `60b470b493fd87abd04fece63091d6309703f0df`. The documentation reconciliation commits that follow this baseline do not change application source.
- **Purpose:** source-backed inventory of implemented endpoints plus approved target contracts for the Angular client. This document complements, and does not replace, generated OpenAPI.
- **Status:** Customers, Catalog, Inventory, Orders and Processing endpoints are inventoried from implementation. ADR 0012 administrator queue/detail/decision/history and authenticated customer onboarding endpoints are implemented. At the stated baseline, backend `./mvnw -B clean verify` passed 260 tests with no failures/errors/skips and generated a valid OpenAPI 3.1 document with 21 paths. Frontend `npm ci`, `npx ng test --watch=false` and `npx ng build --configuration production` passed; 167 tests across 24 files passed. This inventory and the generated specification do not establish complete live browser acceptance; see the Stage 06 acceptance matrix for remaining role-specific workflows.

## 1. Global transport and security contract

| Concern | Observed contract |
|---|---|
| Local API origin | `http://localhost:8080` by default (server port is environment-configurable). |
| Resource prefix | All business routes are under `/api`; no version prefix. |
| Authentication | Bearer JWT. The API accepts only the two explicitly configured customer/staff issuers; each issuer has independent signature/JWKS, time-claim, audience and role-population validation. |
| Stateless behavior | Spring Security session policy is stateless; CSRF is disabled for the bearer-token API. |
| Authentication gate | `/actuator/health` is public; `/api/**` requires authentication; all other paths are denied unless explicitly configured. |
| Role enforcement | Method-level authorization plus application-level ownership/reason checks. Client route guards are UX only. |
| CORS origin | One explicit configured origin, default `http://localhost:4200`, controlled by `CORS_ALLOWED_ORIGIN` (or test equivalent). |
| CORS methods | GET, POST, PUT, PATCH, DELETE, OPTIONS. |
| CORS request headers | Authorization, Content-Type, Accept, Idempotency-Key. |
| CORS credentials | Disabled. Do not configure credentialed cross-origin cookies for this bearer-token API. |
| CORS evidence | Existing HTTP integration tests assert allowed Angular origin, allowed Idempotency-Key preflight, and rejection of an unconfigured origin. |
| JSON/time/value conventions | UUID strings; enum names as strings; timestamps as ISO-8601 UTC instants; money as decimal strings plus currency; quantities as integers. |

The configured Angular origin must match the browser origin exactly. Do not use wildcard origins. The frontend should use the configured API base URL and attach the access token using the selected OIDC integration.

## 2. Endpoint inventory

### 2.1 Customers

| Method and path | Request | Success response | Authorization and behavior |
|---|---|---|---|
| `GET /api/customers/me` | None | `CustomerResponse` | CUSTOMER only; issuer+subject resolves the caller's own profile. |
| `PUT /api/customers/me` | `CustomerProfileRequest` | `CustomerResponse` | CUSTOMER only; updates own profile. |
| `POST /api/customers` | — | — | Removed transitional manual-subject provisioning route; not part of the approved target. |
| `PATCH /api/customers/{customerId}/status` | — | — | Removed transitional ACTIVE/INACTIVE lifecycle route; use the explicit administrator lifecycle commands below. |

### 2.1.1 Administrator customer review and lifecycle

All endpoints below are restricted at controller level to `ROLE_ADMINISTRATOR`. The authenticated actor and decision timestamp are derived by the backend; no request accepts an actor identity or Keycloak subject.

| Method and path | Request/query | Success response | Authorization and behavior |
|---|---|---|---|
| `GET /api/admin/customers` | Optional `status`, `page=0`, `size=20`, `sortBy=createdAt`, `direction=ASC` | `CustomerQueuePageResponse` | ADMINISTRATOR only. Status accepts PENDING_APPROVAL, ACTIVE, REJECTED, SUSPENDED or ALL; default PENDING_APPROVAL. Page is zero-based; size 1–100. Sort allowlist: createdAt, commercialName, status. |
| `GET /api/admin/customers/{customerId}` | UUID path | `CustomerResponse` | ADMINISTRATOR only. Returns the selected review detail, including CPF/CNPJ; do not log or persist sensitive fields. |
| `POST /api/admin/customers/{customerId}/approval` | `{ "reason": "..." }` | `CustomerResponse` | ADMINISTRATOR only; PENDING_APPROVAL → ACTIVE. |
| `POST /api/admin/customers/{customerId}/rejection` | `{ "reason": "..." }` | `CustomerResponse` | ADMINISTRATOR only; PENDING_APPROVAL → REJECTED; terminal in the MVP. |
| `POST /api/admin/customers/{customerId}/suspension` | `{ "reason": "..." }` | `CustomerResponse` | ADMINISTRATOR only; ACTIVE → SUSPENDED. |
| `POST /api/admin/customers/{customerId}/reactivation` | `{ "reason": "..." }` | `CustomerResponse` | ADMINISTRATOR only; SUSPENDED → ACTIVE. |
| `GET /api/admin/customers/{customerId}/decisions` | `page=0`, `size=20` | `CustomerDecisionHistoryPageResponse` | ADMINISTRATOR only; chronological lifecycle decision history. |

**CustomerQueuePageResponse** contains `content`, `page`, `size`, `totalElements`, and `totalPages`. Each `CustomerQueueItemResponse` contains `id`, `type`, `commercialName`, `email`, `status`, and `createdAt`. CPF/CNPJ is deliberately omitted from queue items.

**CustomerDecisionRequest** contains a required nonblank `reason`, maximum 500 characters. The backend trims and validates the reason. A successful command returns the updated `CustomerResponse`; invalid lifecycle transitions return 409 and unknown customer IDs return 404.

**CustomerDecisionHistoryPageResponse** uses the same page envelope. Each item contains `action` (CUSTOMER_APPROVED, CUSTOMER_REJECTED, CUSTOMER_SUSPENDED or CUSTOMER_REACTIVATED), `actorSubject`, `occurredAt` (UTC instant) and `reason`. Do not infer or fabricate a human display name from the opaque subject.

The backend records decision metadata in the append-only Audit module in the same transaction as the customer transition. The UI must display only the returned decision events and must not create or edit audit records.

The previous `POST /api/customers` manual-subject provisioning and `PATCH /api/customers/{customerId}/status` ACTIVE/INACTIVE endpoints have been removed. Do not reintroduce them for the approved administrator lifecycle.

**CustomerProfileRequest**
- `type`: required enum `INDIVIDUAL` or `LEGAL_ENTITY` (the backend enum is `CustomerType`).
- `fullName`, `legalName`, `tradeName`: optional strings, maximum 200 characters each; domain rules determine which are required for the selected customer type.
- `taxIdentifier`: required string, maximum 30 characters. Treat as sensitive personal/business data.
- `email`: required valid email, maximum 254 characters.
- `phone`: required string, maximum 30 characters.
- Historical only: the removed `ProvisionCustomerRequest` once added an administrator-supplied `identitySubject`; it is not an active request DTO or part of the approved target.

**CustomerResponse** contains `id`, `type`, `commercialName`, `fullName`, `legalName`, `tradeName`, `taxIdentifier`, `email`, `phone`, `status`, `createdAt`, and `updatedAt`. The tax identifier is returned by this API; do not place it in logs, telemetry, browser persistence, or error diagnostics.

Customer self-service onboarding endpoints and administrator queue/detail/decision/history endpoints are implemented and included in the validated backend source at the current Stage 06 baseline; see section 2.1.1. The legacy `POST /api/customers` and `PATCH /api/customers/{customerId}/status` HTTP routes have been removed and must not be reintroduced.

### 2.2 Catalog

| Method and path | Request/query | Success response | Authorization and behavior |
|---|---|---|---|
| `GET /api/products` | `page=0`, `size=20`, `sortBy=sku`, `direction=ASC`, optional `status` | `ProductPageResponse` | Any authenticated principal. Default filter is ACTIVE. INACTIVE or ALL requires ADMINISTRATOR. |
| `GET /api/products/{productId}` | UUID path | `ProductResponse` | Any authenticated principal for ACTIVE product; inactive product is hidden as 404 from non-admin. |
| `POST /api/products` | `ProductRequest` | 201, `ProductResponse` | ADMINISTRATOR only; audited. |
| `PUT /api/products/{productId}` | `ProductRequest` | `ProductResponse` | ADMINISTRATOR only; audited when commercial fields change. |
| `PATCH /api/products/{productId}/status` | `{ "status": "ACTIVE" | "INACTIVE" }` | `ProductResponse` | ADMINISTRATOR only; audited. |

**ProductRequest**
- `sku`: required, nonblank, maximum 64 characters.
- `description`: required, nonblank, maximum 1,000 characters.
- `price`: required decimal string, nonnegative, up to 17 integer digits and up to 2 fractional digits; no exponent notation. Response is normalized to two decimal places.
- Currency is not accepted from the client; the current backend uses BRL.

**ProductResponse** contains `id`, `sku`, `description`, `price` (decimal string), `currency`, `status`, `createdAt`, and `updatedAt`.

**ProductPageResponse** contains `content`, `page`, `size`, `totalElements`, and `totalPages`. Allowed `sortBy` values are `id`, `sku`, `description`, `price`, `status`, `createdAt`, and `updatedAt`; direction is ASC or DESC. Page is zero-based; size must be 1–100.

### 2.3 Inventory

| Method and path | Request/query | Success response | Authorization and behavior |
|---|---|---|---|
| `GET /api/inventory/products` | `page=0`, `size=20`, `sortBy=sku`, `direction=ASC` | `InventoryProductPage` | Any authenticated principal. Returns stock snapshots for all catalog products, including inactive products. |
| `GET /api/inventory/products/{productId}` | UUID path | `StockBalanceSnapshot` | Any authenticated principal. Missing balance is represented as zero; read does not create a balance row. |
| `POST /api/inventory/products/{productId}/opening-balance` | `{ "quantity": positiveInteger, "note": optionalString }` | 201, `StockBalanceSnapshot` | INVENTORY_OPERATOR or ADMINISTRATOR. One-time opening balance; note maximum 500 characters (enforced by the inventory application service). |
| `POST /api/inventory/products/{productId}/adjustments` | `{ "delta": integer, "reasonCode": enum, "note": optionalString }` | 200, `StockBalanceSnapshot` | INVENTORY_OPERATOR or ADMINISTRATOR. Requires opening balance first; nonzero delta and reason/sign rules are enforced by the domain. |

**StockBalanceSnapshot** contains only `productId`, `onHand`, `reserved`, and `available` (integer quantities). The paged response contains `content`, `page`, `size`, `totalElements`, and `totalPages`.

Inventory sorting uses the Catalog product sort allowlist above. Inventory's paging contract is delegated to Catalog. The response deliberately does not include product name, SKU, description, or price. If the UI needs labels, combine the inventory page with catalog data by product ID; do not assume an enriched inventory response or issue an unbounded per-product request loop.

The reason enum contains `OPENING_BALANCE`, `RECEIPT`, `FOUND_STOCK`, `DAMAGE`, `LOSS`, and `COUNT_CORRECTION`. For the adjustments endpoint, only RECEIPT, FOUND_STOCK, DAMAGE, LOSS, and COUNT_CORRECTION are valid: the command explicitly rejects OPENING_BALANCE and requires the dedicated opening-balance endpoint. Positive deltas are required for RECEIPT/FOUND_STOCK; negative deltas for DAMAGE/LOSS; COUNT_CORRECTION accepts either sign. Zero is invalid. Opening balance is a separate one-time operation and must precede all other stock movements.

There is no inventory adjustment-history endpoint. The UI may show current balance and the result of the just-submitted operation, but not a historical movement ledger.

### 2.4 Orders

| Method and path | Request/query | Success response | Authorization and behavior |
|---|---|---|---|
| `POST /api/orders` | `PlaceOrderRequest` plus required `Idempotency-Key` header | 201, JSON `OrderCreatedView` | CUSTOMER only; customer identity is derived from JWT issuer+subject. |
| `GET /api/orders` | `page=0`, `size=20`, `sort=createdAt`, `direction=desc` | `OrderPageResponse` | CUSTOMER (own orders only), FULFILLMENT_OPERATOR, ADMINISTRATOR. INVENTORY_OPERATOR is denied. |
| `GET /api/orders/{orderId}` | UUID path | `OrderResponse` | CUSTOMER (own order only), FULFILLMENT_OPERATOR, ADMINISTRATOR. A different customer's order is hidden as 404. |
| `POST /api/orders/{orderId}/cancellation` | `{ "reason": enum, "note": optionalString }` | 204, no body | CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR; role-specific reason restrictions and ownership apply. |

**PlaceOrderRequest**
- `fulfillmentMethod`: required `CUSTOMER_COLLECTION` or `DIRECT_DELIVERY`.
- `lines`: required nonempty array; each line has UUID `productId` and positive integer `quantity`. Duplicate product IDs are rejected.
- `deliveryAddress`: required for DIRECT_DELIVERY: `postalCode`, `street`, `number`, `district`, `city`, `state`, and `country` must be nonblank. State and country are normalized uppercase two-character codes. `complement` and `recipient` are optional. For CUSTOMER_COLLECTION the backend stores no address.
- The server derives product prices and currency; the client must not submit authoritative prices.

**Order creation response** contains `id`, `customerId`, `customerCommercialName`, `status`, `fulfillmentMethod`, `deliveryAddress`, `total`, `currency`, `createdAt`, and `lines`. Each line contains `productId`, `sku`, `description`, `quantity`, `unitPrice`, `lineTotal`, and `currency`.

**Order list summary** contains `id`, `status`, `fulfillmentMethod`, `total`, `currency`, and `createdAt`. **Order detail** additionally contains `customerId`, `customerCommercialName`, optional `deliveryAddress`, and line snapshots.

Order list sorting is restricted to `createdAt`, `total`, or `status`; direction is `asc` or `desc`. Page is zero-based; size is 1–100. A CUSTOMER's query scope is derived server-side; do not send a customer ID to select or widen the result set.

**Idempotency-Key**
- Required for every new logical order submission.
- Trimmed by the backend; 1–128 printable ASCII characters.
- Same customer + operation + key + same normalized request replays the original 201 response representation.
- Reusing the key with a different normalized request returns 409.
- Reuse the same key only when retrying the identical submission after an uncertain outcome. Generate a new key for a new or changed order. Do not generate a new key on every HTTP retry.
- Backend canonicalization normalizes UUIDs, sorts unique product lines, includes fulfillment/address and excludes server-derived prices.

Cancellation reason values: `CUSTOMER_REQUEST`, `DUPLICATE_ORDER`, `OPERATIONAL_ISSUE`, `ADMINISTRATIVE_CORRECTION`. CUSTOMER may use only CUSTOMER_REQUEST and only for own CONFIRMED orders. FULFILLMENT_OPERATOR may use CUSTOMER_REQUEST, DUPLICATE_ORDER, or OPERATIONAL_ISSUE. ADMINISTRATOR may use all four. Optional note is trimmed and maximum 500 characters. A lifecycle conflict returns 409; unauthorized reason returns 403; a customer attempting another customer's order receives 404.

### 2.5 Processing and fulfillment

| Method and path | Request | Success response | Authorization and behavior |
|---|---|---|---|
| `POST /api/processing/orders/{orderId}/start` | No body | 204, no body | FULFILLMENT_OPERATOR or ADMINISTRATOR. CONFIRMED → PROCESSING. |
| `POST /api/processing/orders/{orderId}/completion` | Optional body `{ "proofReference": optionalString }` | 204, no body | FULFILLMENT_OPERATOR or ADMINISTRATOR. Maximum proof reference length 512. PROCESSING → COMPLETED; full reservation consumption and evidence persistence are atomic. |
| `GET /api/processing/orders/{orderId}/completion` | None | 200, `FulfillmentCompletionResponse` | CUSTOMER (own order only), FULFILLMENT_OPERATOR, ADMINISTRATOR. Other-customer evidence is hidden as 404. |

Completion response contains `fulfillmentMethod`, `completedAt` (UTC instant), and optional opaque `proofReference`. There is no file upload, file URL, or proof storage endpoint. A completion is actual collection/delivery, not partial fulfillment.

## 3. Common error contract and observed inconsistency

The API uses Spring ProblemDetail/RFC 9457 responses in controller advice. The common fields are `type`, `title`, `status`, and `detail`; controller handlers also add a stable `code` extension.

| HTTP status | Meaning for the client | Representative observed codes |
|---|---|---|
| 400 | Invalid shape, enum, pagination, validation or malformed request | `invalid-customer-request`, `invalid-product-request`, `invalid-inventory-request`, `invalid-order-request`, `invalid-processing-request` |
| 401 | Missing/invalid bearer token | Security filter chain; not normalized by the controller advice |
| 403 | Authenticated role/identity lacks permission | Security filter chain or controller/application authorization |
| 404 | Resource absent or intentionally hidden by ownership policy | `customer-not-found`, `product-not-found`, `inventory-product-not-found`, `order-not-found`, `fulfillment-completion-not-found` |
| 409 | Business/lifecycle/stock/idempotency conflict | `customer-conflict`, `product-conflict`, `insufficient-stock`, `inventory-conflict`, `idempotency-conflict`, `order-lifecycle-conflict`, `processing-start-conflict`, `processing-completion-conflict` |

**Observed inconsistency to preserve and later normalize:** Customer, Catalog and Inventory handlers explicitly set a problem `type` URI. Orders and Processing handlers set status/title/detail/code but do not set `type`, leaving the framework's default `about:blank`. The authentication filter-chain's 401/403 representation is not defined by these controller advices. The frontend error mapper must therefore use HTTP status and the optional `code` extension, tolerate missing `type`/detail, and never assume every 401/403 has the same ProblemDetail body. A backend contract-hardening change should normalize this before the broader Stage 07 contract-quality review.

Do not display raw internal details blindly. Never log tokens, CPF/CNPJ, credentials, or complete sensitive customer payloads.

## 4. Frontend integration consequences

1. Use typed request/response models based on this inventory and verify them against the generated OpenAPI document at `backend/target/openapi-generated.json`.
2. Keep API DTOs separate from UI view models; in particular, enrich inventory rows from Catalog data only where needed.
3. Preserve decimal money strings and currency. Do not use binary floating-point as the authoritative representation for monetary values.
4. Treat all timestamps as UTC instants and localize only for display.
5. Centralize bearer attachment, Problem Details parsing, pagination, safe error presentation, and idempotency behavior in the shared API layer.
6. Do not treat role-based route visibility as authorization; the API is authoritative.
7. Do not implement customer directory, inventory history, proof upload, payment, freight, returns, partial fulfillment, or notification features without a separately approved API capability.

## 5. OpenAPI generation implementation and acceptance

The OpenAPI document is generated from the implemented Spring MVC API, consistent with ADR 0008. The project uses `org.springdoc:springdoc-openapi-starter-webmvc-api:3.3.0`, the API-only starter, without Swagger UI.

**Security implementation:** `/v3/api-docs`, nested documentation paths and `/v3/api-docs.yaml` are restricted to `ROLE_ADMINISTRATOR`. The existing `anyRequest().denyAll()` rule remains intact. All five API controllers declare the bearer JWT security scheme and endpoint-level descriptions record role and ownership restrictions that Spring Security annotations alone cannot infer.

**Generated-model enrichment:** response statuses and schemas for order creation, cancellation and processing transitions; response media types; paging/sort/filter constraints; request-schema constraints; and documented error responses are explicitly described. The generated contract remains derived from source annotations and implementation, not a speculative hand-authored YAML.

**Validation evidence (2026-12-17):**
- Branch `feat/stage-6-openapi-generation`, validated HEAD `6caaec3`.
- Java 25 `./mvnw clean verify`: 183 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; process exit code 0.
- Generated `backend/target/openapi-generated.json` (approximately 37 KB); JSON syntax validated with `python3 -m json.tool`.
- Focused `SecurityHttpIntegrationTest`: 30 tests, 0 failures/errors/skips.
- PostgreSQL and Keycloak Testcontainers integration suites passed. No GitHub Actions run was triggered.

**Exit status:** Step 02 is complete and ST-06-02 is Verified based on the source-backed inventory, secured generator implementation, generated JSON and successful local verification. The JSON is a reproducible build artifact under `backend/target`; it is not maintained as a separate hand-authored contract file. Step 03 is released.

## 6. Source references

- Controllers: Customers, Catalog, Inventory, Orders, Processing under `backend/src/main/java/com/easadv/enterpriseorderplatform/*/api/`.
- Request/response DTOs in the same `api/` packages.
- Pagination and business behavior: Catalog `ProductPageRequest` / `CatalogProductPageRequest`; Inventory `InventoryQueryService`; Orders `OrderPlacementService`.
- Security/CORS: `security/SecurityConfiguration.java`; `application-local.yml`; `SecurityHttpIntegrationTest.java`.
- Canonical rules: [API Contracts](../architecture/api-contracts.md), [API conventions](conventions.md), [Security Architecture](../architecture/security-architecture.md), ADR 0007 and ADR 0008.

## Customer signup, onboarding and approval — approved target (ADR 0012)

The exact target endpoint paths, request/response DTOs, authorization, lifecycle transitions, pagination, error codes, privacy rules, transaction requirements and audit query boundary are specified in the separate [Customer Onboarding and Approval API Contract](customer-onboarding-and-approval-contract.md).

That contract is the implementation baseline for ADR 0012. It replaces the earlier statement that target paths and DTOs were still undecided. The former `POST /api/customers` administrator-supplied `identitySubject` flow and `PATCH /api/customers/{customerId}/status` ACTIVE/INACTIVE flow have been removed from the HTTP surface; neither satisfies the approved target.

The administrator and authenticated onboarding endpoints are implemented and backend-validated in the current source baseline. The frontend integrates the published API contracts. Public Signup remains mandatory; live acceptance still needs the outstanding CUSTOMER-only role-isolation, email-verification, token/storage and cross-realm evidence. Do not reinterpret those acceptance gaps as missing endpoint implementation.


## Approved Home, Signup, Signin and onboarding journey (ADR 0012)

This inventory is subordinate to the end-to-end product decision in [ADR 0012](../architecture/adr/0012-customer-identity-provisioning.md). The required browser experience is not just an authenticated API form: public Angular Home → Signup or Signin → Keycloak native registration/authentication → OIDC Authorization Code + PKCE callback → complementary EOP commercial-profile completion → PostgreSQL customer account in `PENDING_APPROVAL` → administrator review.

- The public Home must expose both Signup and Signin without requiring an authenticated session.
- Signup invokes Keycloak's native registration flow. Keycloak checks configured username/email uniqueness. Existing-identifier feedback must be safe and route the person to Keycloak Signin/account recovery; never add a public EOP existence-check endpoint.
- After successful registration and verification, OIDC authentication returns the user to Angular. The same callback/signin path resumes onboarding for an existing Keycloak identity with no EOP customer.
- The authenticated onboarding-state API returns `NOT_STARTED` for an unmapped `(iss, sub)`. The profile form submits only commercial profile data; backend derives the principal from the validated bearer token and atomically writes customer + identity link + audit in PostgreSQL.
- The initial commercial account state is `PENDING_APPROVAL`. Pending/rejected/suspended accounts do not gain commercial access. Only a linked `ACTIVE` account can use customer commercial capabilities.
- The ADMINISTRATOR-only customer area reviews and decides commercial-account lifecycle. It never creates Keycloak users, collects passwords, or accepts a manually copied subject.
- Role assignment for self-registration must be least-privilege: exactly `CUSTOMER`, never staff roles or a global default. The current Keycloak runtime/provider compatibility issue is a technical delivery gate, not grounds to omit the public Signup journey or revert to administrator provisioning.
- No distributed Keycloak/PostgreSQL transaction, Saga, compensation or identity cleanup job exists in this design. Unlinked identities are resumable, valid `NOT_STARTED` onboarding states.

When historical entries in this inventory say signup is blocked or onboarding is pending, read them as dated implementation status only. They do not override the accepted target above. Update the inventory as implementation evolves without changing the approved product journey absent an explicit new user decision and ADR supersession.


## OIDC identity population boundary — ADR 0013

The Angular client has two distinct identity entry points. Customer Signup/Signin uses the customer realm (`enterprise-order-platform-customers`); staff Signin uses the existing staff realm (`enterprise-order-platform`). Signup's `prompt=create` parameter must never be sent to the staff issuer. The API contract is issuer-sensitive: customer onboarding/profile endpoints require a customer-realm principal, while administrative customer lifecycle endpoints require a staff-realm ADMINISTRATOR principal. The backend validates issuer, audience and role population together; frontend route guards are not security controls. The OIDC configurations must isolate callbacks and tab-scoped PKCE transaction state. See [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md).
