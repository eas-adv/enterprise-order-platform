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

The source-backed endpoint/request/response/role/error/pagination/CORS map for the Angular client is maintained in [Frontend API Integration Contract Inventory](../api/frontend-integration-contract.md). It is a reviewed source inventory, not a generated OpenAPI artifact. The repository currently has no OpenAPI generator dependency or generated specification; ADR 0008 remains the requirement to generate OpenAPI from the running implementation. The generation gap and recommended resolution are recorded in the inventory.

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

## Customer identity provisioning — target contract (ADR 0012)

The current customer-administration endpoint is a transitional implementation: `POST /api/customers` currently accepts an administrator-supplied `identitySubject`. The approved target removes that field from the Angular request. The backend must own Keycloak identity creation, assignment of `CUSTOMER`, subject capture, and customer/identity persistence.

The target API contract must be finalized before implementation. It must define an administrator-only provisioning command, an idempotency key scoped to the logical provisioning request, a safe result for confirmed completion, and a correlated pending/uncertain outcome when the remote workflow has not completed. Do not claim the new endpoint or response schema exists until implemented and generated OpenAPI is updated.

The final PostgreSQL transaction must persist the customer, external identity mapping and operation state `COMPLETED` atomically. Do not expose Keycloak administrative credentials, tokens or raw internal diagnostics. Preserve RFC 9457 Problem Details and existing authorization/ownership rules. Detailed workflow and failure semantics are in [ADR 0012](adr/0012-customer-identity-provisioning.md).
