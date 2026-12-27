# API Contracts

## Style
Expose resource-oriented REST APIs under /api. Do not add artificial URL versioning; introduce a version only for a real compatibility need. Use explicit request/response DTOs and standard HTTP semantics.

## Boundaries
Controllers translate HTTP to application commands/queries. DTOs are distinct from domain and persistence entities. Boundary validation checks shape and syntax; domain/application layers enforce business invariants. Controllers do not orchestrate transactions or access repositories directly.

## Errors
Use RFC 9457 Problem Details consistently:
- 400 malformed or invalid request;
- 401 missing/invalid authentication;
- 403 authenticated actor lacks permission/ownership;
- 404 resource missing or not visible under access policy;
- 409 business conflict, insufficient inventory, invalid transition, or idempotency key reused with another request.
Never expose stack traces, SQL details, internal class names, secrets, tokens, or unnecessary personal data.

## Pagination
Offset pagination, default size 20, maximum 100. Sorting uses an explicit allowlist. Invalid sizes and unsupported sort fields return validation errors.

## Values
Serialize money as decimal strings with an explicit currency field (initially BRL), never floating-point JSON numbers. Timestamps use ISO 8601 UTC. Initial quantities are integers.

## Order idempotency
Order creation requires Idempotency-Key, scoped by authenticated customer and operation. Persist normalized request hash, order reference, original response status, and response representation needed for replay. Same key/same request returns original result; same key/different request returns 409. Database uniqueness protects concurrent duplicates. Derive customer identity from authenticated identity mapping, not a client-supplied ownership claim.

## Frontend integration inventory

The source-backed endpoint/request/response/role/error/pagination/CORS map for the Angular client is maintained in [Frontend API Integration Contract Inventory](../api/frontend-integration-contract.md). It remains the reviewed integration inventory; the generated OpenAPI document is a complementary machine-readable contract, not a replacement for the business and authorization details in that inventory.

The backend uses Springdoc to generate OpenAPI 3.1 from the running Spring MVC implementation. A successful backend `clean verify` generates `backend/target/openapi-generated.json`; this build artifact is not committed as a hand-maintained specification. At the validation baseline `60b470b493fd87abd04fece63091d6309703f0df` (2026-12-27), the generated document was valid JSON, identified the API as `Enterprise Order Platform API` version `1.0.0`, and described 21 paths. The generated document contained the published `/api/**` business endpoints and no `/bff/**` endpoints.

The BFF security filter chain is currently conditional and disabled by default. Its presence and security integration tests do not imply that BFF session/account HTTP endpoints have been implemented or published. The generated OpenAPI contract is authoritative for the HTTP routes actually exposed by the application at build time; do not document planned BFF routes as available until production controllers exist and the generated specification includes them.

## Authorization and OpenAPI
Enforce roles and resource ownership server-side. Generate OpenAPI from implementation; do not maintain speculative YAML before endpoints exist. Prefer additive compatible contract changes and document externally visible business errors. Implementation conventions are in [API conventions](../api/conventions.md).


## Stage 5.4 order placement contract

- POST /api/orders requires CUSTOMER and Idempotency-Key; GET order resources permit CUSTOMER (owner only), FULFILLMENT_OPERATOR and ADMINISTRATOR.
- Idempotency-Key is scoped by resolved customer UUID and CREATE_ORDER. Canonicalization v1 sorts unique product UUID lines, normalizes UUID strings, includes fulfillment/address and excludes server-derived prices. Same hash replays exact original status/body; mismatch is 409.
- Browser CORS allowlists must include Idempotency-Key in allowed request headers. Keep origins explicit and credentials disabled for the bearer-token API.
- Orders query scope is derived server-side. A CUSTOMER cannot widen visibility by supplying a customer UUID filter.


## Stage 5.5 order cancellation contract

- `POST /api/orders/{orderId}/cancellation` accepts a mandatory approved reason code and an optional trimmed note (maximum 500 characters); it returns 204 on success.
- `CUSTOMER` may cancel only its own order with `CUSTOMER_REQUEST`; `FULFILLMENT_OPERATOR` may use `CUSTOMER_REQUEST`, `DUPLICATE_ORDER` or `OPERATIONAL_ISSUE`; `ADMINISTRATOR` may use all four approved reasons.
- Cancellation is valid only from `CONFIRMED`. The server derives actor issuer+subject from the validated JWT. Client-supplied actor/customer identifiers are not accepted.
- Orders conditionally changes `CONFIRMED -> CANCELLED`, then invokes Inventory's published release contract and records `ORDER_CANCELLED` in the same transaction. Reservation release and both audit facts must commit or roll back with the order.
- Repeated/competing cancellation returns 409; a customer requesting another customer's order receives 404 under the ownership-hiding policy. Errors use RFC 9457 Problem Details.

## Stage 5.5 processing contracts (approved design)

- `POST /api/processing/orders/{orderId}/start` is restricted to `FULFILLMENT_OPERATOR` and `ADMINISTRATOR`; it conditionally changes `CONFIRMED -> PROCESSING` and records actor/time.
- `POST /api/processing/orders/{orderId}/completion` records actual collection/delivery, conditionally changes `PROCESSING -> COMPLETED`, consumes the full reservation and persists immutable evidence atomically. Optional proof reference is opaque and limited to 512 characters; file upload is excluded.
- `GET /api/processing/orders/{orderId}/completion` is owner/operations scoped. Customer ownership is verified through the Orders published contract; operators and administrators may read operational evidence. The response exposes fulfillment method, UTC completion time and optional proof reference, but not internal actor issuer/subject values.
- Both command endpoints derive actor identity from the validated JWT. Invalid state or unavailable reservation returns 409; missing/invisible completion evidence returns 404.

## Customer signup, onboarding and approval — target contract (ADR 0012)

The former `POST /api/customers` administrator-provisioning contract and `PATCH /api/customers/{customerId}/status` ACTIVE/INACTIVE contract have been removed from the HTTP surface. The administrator-supplied `identitySubject` is not part of the approved target and must not be reintroduced. The approved customer self-service onboarding and administrator lifecycle endpoints are specified in the [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md).

The detailed, approved implementation contract—including exact routes, request/response schemas, status transitions, authorization, pagination, errors, transaction rules, audit query boundary, migration requirements and acceptance tests—is maintained in [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md). That document is authoritative for the new Customers API surface and is aligned with ADR 0012.

The mandatory approved target flow is public Angular Home (Signup and Signin) → Keycloak native registration or authentication → OIDC Authorization Code + PKCE → authenticated EOP commercial-profile onboarding. The browser sends the access token as a bearer token. The backend validates the token and derives issuer and subject; it never accepts a client-supplied identity subject or issuer as an ownership key.

The onboarding API returns `NOT_STARTED` for an authenticated, unmapped CUSTOMER principal and supports idempotent creation of a PENDING_APPROVAL account. The backend creates the customer, Identity-owned principal mapping and required audit fact in one PostgreSQL transaction. Repeated identical submissions resolve the existing state; changed submissions after account creation return a conflict rather than silently overwriting the application.

The administrator API provides a paginated review queue, customer detail, approve/reject, suspend/reactivate, and decision history. All decisions require a reason and record the authenticated actor and server timestamp in append-only Audit storage. No public account-existence lookup, auto-linking by personal/commercial attributes, Keycloak Admin REST provisioning, Saga, compensation or reconciliation job is permitted.

The public Signup journey is an accepted product requirement, not a deferred or optional feature. Its secure release/acceptance requires a demonstrated Keycloak 26.8.3-compatible role-isolation mechanism while preserving the official image and Java 25 project baseline; do not use a global CUSTOMER default or grant backend Users.manage. This is an implementation gate only. A Keycloak identity created before commercial-profile completion is a valid NOT_STARTED onboarding state; Signin resumes profile completion. See ADR 0012 and the detailed contract.
