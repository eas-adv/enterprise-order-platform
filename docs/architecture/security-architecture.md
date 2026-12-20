# Security Architecture

## Objectives
Protect customer and commercial data, enforce least privilege, prevent cross-customer access, and separate authentication from authorization. Backend enforcement is authoritative.

## Authentication
Use OIDC/OAuth 2.0 Authorization Code Flow with PKCE for Angular. Keycloak is the local development identity provider. The backend is a Spring Security Resource Server validating bearer JWTs, including issuer, signature, expiry, and configured audience/claims. Do not implement custom password authentication.

External identity is identified by (issuer, subject) and maps to an internal identity/customer record. Keycloak is not the commercial customer system of record; Customers owns customer profile lifecycle. Production OIDC provider remains replaceable and deferred.

## Token handling
Angular keeps access tokens, ID tokens, authentication results and user data in memory only. Do not persist tokens or authenticated user state in localStorage or sessionStorage. The browser OIDC implementation may temporarily store only the explicitly allowlisted Authorization Code + PKCE transaction fields (`authStateControl`, `authNonce`, `codeVerifier`, `storageCodeFlowInProgress` and `authWellKnownEndPoints`) in a namespaced sessionStorage entry, because the same-tab full-page redirect to the identity provider requires them to validate and complete the callback. These values are transaction state, not an authenticated session; they must be cleared by the OIDC flow when no longer needed. Refresh tokens and silent renewal are disabled. Initial API uses bearer tokens, not browser session-cookie authentication.

## Authorization
Roles: CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR, ADMINISTRATOR. Combine role checks with resource ownership. Customers access only their own commercial resources. Inventory and fulfillment privileges are separate. Administrative operations are restricted and audited. Deny by default. Route guards are navigation aids, not security controls.

## Browser/API protections
Use explicit CORS allowlists, validate untrusted input, use framework security defaults and secure headers, and require HTTPS outside local development. Do not enable wildcard CORS with credentials. Revisit CSRF/session design before introducing cookie authentication.

## Privacy and audit

Database enforcement rejects row UPDATE, row DELETE and table TRUNCATE operations on the audit record table. Append operations remain available only through the published Audit recording contract.
CPF/CNPJ must not appear in logs, traces, metric labels, or exception messages. Do not log bearer tokens, passwords, or secrets. Keep secrets out of source control and inject per environment. Audit material business changes and security-relevant administrative actions with actor and timestamp; audit records are append-only and access-controlled.

Exact retention periods, deletion/anonymization workflows, legal bases, and production privacy obligations remain unresolved and must be decided before production. This document alone does not claim legal compliance.

## Verification
Test unauthenticated rejection, role matrix, customer ownership, and audit of administrative/inventory/fulfillment actions. Add dependency and secret scanning to CI.

## Customer provisioning and ownership resolution
The trusted principal key is the exact pair (issuer, subject). Identity owns the unique external-principal mapping and resolves the associated internal customer identifier; Customers owns the commercial profile and ACTIVE/INACTIVE lifecycle. One external identity maps to one customer. Initial profile creation and linking are performed only through an administrator-authenticated, audited provisioning use case. Do not auto-link by CPF, CNPJ, email, or matching profile attributes, and do not provide public self-registration in this MVP. A missing or invalid mapping fails closed. An INACTIVE customer cannot place orders. The API derives customer ownership from the validated principal mapping, never from a client-supplied customer ID.


## MVP role and resource authorization matrix

The following matrix is the backend authorization contract. Every API route first requires an authenticated bearer token; method-level authorization and resource ownership then apply. Multiple roles combine their grants, but ownership checks are never bypassed by a CUSTOMER grant. Reads of active catalog products and inventory balances are available to any authenticated JWT principal; the four named application roles below are examples, not an exhaustive allowlist for those two read capabilities. Write operations remain restricted to their explicitly listed roles.

| Capability | CUSTOMER | INVENTORY_OPERATOR | FULFILLMENT_OPERATOR | ADMINISTRATOR |
|---|---|---|---|---|
| Read/update own customer profile | Own issuer+subject mapping only | Denied | Denied | No self-service profile access by admin role alone |
| Provision customer / change customer status | Denied | Denied | Denied | Allowed; audited |
| Read active catalog products | Allowed | Allowed | Allowed | Allowed |
| Create/update/deactivate catalog products | Denied | Denied | Denied | Allowed; audited |
| Read inventory balances | Allowed | Allowed | Allowed | Allowed |
| Open stock / adjust stock | Denied | Allowed; audited | Denied | Allowed; audited |
| Place order | Allowed for mapped ACTIVE customer | Denied | Denied | Denied |
| Read order list/detail | Own orders only | Denied | Operational access | Operational access |
| Cancel order | Own order; CUSTOMER_REQUEST only | Denied | Operational reasons only | All approved reasons, including ADMINISTRATIVE_CORRECTION |
| Start processing / complete fulfillment | Denied | Denied | Allowed; audited | Allowed; audited |
| Read fulfillment completion evidence | Own order only | Denied | Operational access | Operational access |

Ownership is resolved server-side from the validated `(issuer, subject)` identity mapping. Client-supplied customer identifiers never establish ownership. An unmapped CUSTOMER fails closed. A different customer's order or completion evidence is hidden as not found; an unmapped customer principal is forbidden. The route-level role gate and the application-level owner/reason checks are both required.

## Sensitive-data, logging and repository-secret review

- Business modules must not reference SLF4J, Log4j or JUL logging APIs. This is enforced by an ArchUnit rule so a future direct logger/console dependency fails the architecture suite until a reviewed logging policy is introduced.
- Local application logging was reduced from package-level DEBUG to INFO; the test profile remains WARN/INFO. SQL statement logging, request-body logging and bearer-token logging are not enabled in the application configuration reviewed for this MVP.
- CPF/CNPJ validation errors use a generic message and do not echo the submitted identifier. The customer integration test asserts the exact generic Problem Details message. Customer/product/inventory validation messages reviewed expose field/rule descriptions, not supplied tax identifiers, tokens or credentials; database-integrity failures are mapped to generic conflict details.
- CustomerResponse contains tax identifier and contact data only on the authenticated /api/customers/me flow or administrator provisioning/status operations. The API does not expose issuer/subject mapping details. Order responses do not contain CPF/CNPJ; fulfillment completion responses do not expose internal actor issuer/subject. No Audit read endpoint is published in the MVP.
- Repository review: only .env.example is tracked among .env* files; it contains placeholders. .env and .env.* are ignored except .env.example. Compose and local/test application profiles obtain database credentials and OIDC configuration from environment variables. The Keycloak realm export defines a public PKCE client, disables Direct Access Grants and contains no demo users or client secret. Test-container credentials are isolated test fixtures, not deployment credentials.
- This is a repository/source review, not a claim of an external secret-scanner or production penetration-test result. Production secret rotation, retention and deployment controls remain later production-readiness work.

## Live Keycloak-to-backend verification

The Stage 5.6.5 end-to-end integration test starts a pinned Keycloak 26.8.3 container with the approved realm export and a randomly generated, ephemeral CUSTOMER fixture. It obtains an access token through the public client's Authorization Code + PKCE S256 flow, exchanges the authorization code using the PKCE verifier, and sends the resulting bearer token over HTTP to a randomly port-bound Spring Boot backend.

The backend must validate the real Keycloak issuer, JWKS signature, token time claims and API audience; preserve the subject; convert the realm CUSTOMER role to ROLE_CUSTOMER; return 401 without a token; and return 403 when that CUSTOMER token calls an ADMINISTRATOR-only route. The public web client remains public, uses no client secret, and keeps Direct Access Grants disabled. The test user and password are generated at runtime and are not committed.

**Isolated execution evidence (2026-12-16):** the test passed on JDK 25.0.5.1 with Keycloak 26.8.3 and PostgreSQL 19 Testcontainers: 1 test, 0 failures, 0 errors, 0 skipped. The issued access token's `sub` is asserted directly against the ephemeral user's UUID, and the live backend response preserves that same subject. The realm fixture explicitly includes the built-in `basic` client scope in `defaultClientScopes`; this supplies Keycloak's standard OIDC subject mapper. The omission of `basic` was the cause of the earlier token lacking `sub`. No custom `sub` mapper, `preferred_username` substitution, backend claim fallback or security-validator relaxation was introduced.

The test's `LoopbackSecureCookieManager` models the browser secure-cookie exception for `localhost`/`127.0.0.1` only within the Java test client, because Java's `CookieManager` does not apply that browser exception to HTTP loopback. It does not alter Keycloak, the OIDC/PKCE exchange or backend JWT validation. The isolated test is green; the complete Stage 5.6 suite remains pending.

## Customer identity provisioning — ADR 0012

The approved target workflow is documented in [ADR 0012 — Customer Identity Provisioning and Reconciliation](adr/0012-customer-identity-provisioning.md). The administrator submits the customer profile once; the backend creates the Keycloak identity, assigns the fixed `CUSTOMER` role, obtains the subject, and atomically persists the customer plus external identity mapping in PostgreSQL.

The external principal remains the exact `(issuer, subject)` pair. Keycloak remains the authentication identity provider; Customers remains the commercial customer system of record. Do not auto-link by CPF, CNPJ, email or profile similarity. Preserve fail-closed mapping and customer ownership behavior.

The backend uses a least-privilege Keycloak service account. Angular must never call the Admin REST API or receive administrative credentials. Do not enable Direct Access Grants or write to Keycloak's internal database. Technical attributes `eopManaged`, `eopProvisioningId` and `eopProvisioningState` support correlation and reconciliation; they do not replace the EOP customer record.

Provisioning and reconciliation are limited to customer identity creation/linking. Automatic destructive compensation is prohibited whenever PostgreSQL is unavailable or any deletion precondition is uncertain. See ADR 0012 for the complete state model, recovery rules, source-based pattern rationale and implementation gates.
