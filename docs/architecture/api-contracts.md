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

## Authorization and OpenAPI
Enforce roles and resource ownership server-side. Generate OpenAPI from implementation; do not maintain speculative YAML before endpoints exist. Prefer additive compatible contract changes and document externally visible business errors. Implementation conventions are in [API conventions](../api/conventions.md).


## Stage 5.4 order placement contract

- POST /api/orders requires CUSTOMER and Idempotency-Key; GET order resources permit CUSTOMER (owner only), FULFILLMENT_OPERATOR and ADMINISTRATOR.
- Idempotency-Key is scoped by resolved customer UUID and CREATE_ORDER. Canonicalization v1 sorts unique product UUID lines, normalizes UUID strings, includes fulfillment/address and excludes server-derived prices. Same hash replays exact original status/body; mismatch is 409.
- Browser CORS allowlists must include Idempotency-Key in allowed request headers. Keep origins explicit and credentials disabled for the bearer-token API.
- Orders query scope is derived server-side. A CUSTOMER cannot widen visibility by supplying a customer UUID filter.
