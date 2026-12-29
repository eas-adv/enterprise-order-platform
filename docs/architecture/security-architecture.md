# Security Architecture

## Objectives
Protect customer and commercial data, enforce least privilege, prevent cross-customer access, and separate authentication from authorization. Backend enforcement is authoritative.

## Authentication
Use OIDC/OAuth 2.0 Authorization Code Flow with PKCE for Angular. The local Keycloak 26.8.3 installation has two application realms: a customer-only realm with public self-registration and a staff-only realm with registration disabled. The backend is a Spring Security Resource Server that trusts only these two explicitly configured issuers, each with its own JWKS and API audience validation. Do not implement custom password authentication.

External identity is identified by (issuer, subject) and maps to an internal identity/customer record. Keycloak is not the commercial customer system of record; Customers owns customer profile lifecycle. Production OIDC provider remains replaceable and deferred.

## Token handling and browser-session migration

**Current operational baseline (ADR 0013):** the Angular OIDC client continues to manage the customer/staff Authorization Code + PKCE sessions using its configured browser `sessionStorage` behavior. This preserves same-tab authentication across reloads. The two realm configurations remain distinct; the current frontend sends access tokens as bearer tokens to the existing `/api/**` business API. Refresh tokens and silent renewal remain disabled. Do not use `localStorage`, custom hybrid token storage, or a second application-managed copy of OIDC tokens/user data. Same-origin JavaScript can access browser-stored tokens, so XSS prevention remains essential.

**Accepted target (ADR 0014), not yet a completed migration:** one opaque application-session cookie identifies a server-side browser session shared by all tabs in the same browser profile. The server owns the registered account sessions and one globally active identity. Tokens remain server-side; Angular receives only minimum display/context metadata. Switching identity changes the server-side active account and increments a context version. Cross-tab notifications carry no secrets; every tab re-fetches authoritative context. The exact issuer/subject pair remains the identity boundary, and existing issuer, audience, role, ownership, and ACTIVE commercial-account checks remain authoritative.

ADR 0014 authorizes incremental implementation in this repository, but it does not supersede ADR 0013's current browser-session policy yet. Keep the existing Angular OIDC flow operational until migration, regression, security, and rollback acceptance is complete.

## Authorization
Roles: CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR, ADMINISTRATOR. Combine role checks with resource ownership. Customers access only their own commercial resources. Inventory and fulfillment privileges are separate. Administrative operations are restricted and audited. Deny by default. Route guards are navigation aids, not security controls.

## Browser/API protections
Use explicit CORS allowlists, validate untrusted input, use framework security defaults and secure headers, and require HTTPS outside local development. Do not enable wildcard CORS with credentials. The conditional BFF cookie path now includes CSRF token/header validation, exact Origin validation, credentialed allowlisted CORS, opaque HttpOnly cookies and restrictive response headers; this path remains disabled until migration acceptance.

## Current BFF implementation boundary

The BFF implementation is now present in the existing Spring Boot and Angular applications, but remains conditional on `app.bff.enabled=true`; the feature gate is still false by default. The current ADR 0013 browser OIDC flow remains the active operational baseline until migration, regression, browser, Keycloak and rollback acceptance is complete.

The implemented backend surface includes:

- Opaque browser-session cookie and durable PostgreSQL browser/account registry.
- `GET /bff/csrf`, `GET /bff/session`, `POST /bff/accounts/select`, `POST /bff/accounts/authorize`, `DELETE /bff/accounts/{accountId}`, and `POST /bff/logout`.
- Separate stateless confidential OIDC authorization/callback chain for customer and staff registrations. Authorization requests, state, nonce and PKCE material are encrypted/bound to a short-lived browser transaction.
- Server-side access/refresh token custody using a versioned AES-GCM key ring. The backend refresh coordinator uses durable leases, row-version checks and provider-rejection cooldowns; the browser never receives token values or ciphertext.
- API authentication that binds requests to the opaque cookie and expected context version, decrypts only the globally active account's access token, injects it into the internal resource-server request, and rejects browser-supplied Bearer authorization.
- Account lifecycle, exact-provider-session revocation queue, bounded revocation worker, local-only logout fallback, expired-session/OIDC-transaction retention, and account-token key rotation.
- Angular BFF session bootstrap, account selector, role-context integration, same-origin development proxy and cross-tab refresh/synchronization. Both Angular environment files keep `bffEnabled=false`.

When provider revocation is explicitly enabled, logout queues exact provider sessions for asynchronous cleanup. When it is unavailable, global logout still invalidates the local browser session and deletes local encrypted token material; the Keycloak SSO session may remain until the provider's own timeout. Individual account removal remains fail-closed with HTTP 503 while provider revocation is unavailable. No broad Keycloak `manage-users`/Users.manage permission has been granted.

Production encryption keys are supplied only through the external secret values `EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID` and `EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON`. The key-rotation worker re-encrypts account token pairs under the active key; old keys must remain available until no account rows or unexpired OIDC transactions reference them. See [BFF security and operations runbook](../operations/bff-security-operations.md).

Automated source tests were added for the new backend and frontend paths, but the latest full local validation has not been run. The earlier user-run 273-test validation at commit `19f5ca9d200b11ba3e2a89d696d3514c43adbce7` is historical evidence for the earlier callback baseline only; it does not validate the current implementation.

Do not enable the BFF for normal users, change primary Keycloak realms/clients, request `offline_access`, grant broader admin permissions, or alter existing users/sessions until all six deliveries, full local validation, live Keycloak/browser gates and rollback acceptance are complete. Keep every unproven provider operation unavailable or fail closed. See [ADR 0014](adr/0014-global-multi-account-browser-session-bff.md) and the [six-delivery plan](bff-delivery-plan.md) for mandatory gates and sequencing.

## Privacy and audit

Database enforcement rejects row UPDATE, row DELETE and table TRUNCATE operations on the audit record table. Append operations remain available only through the published Audit recording contract.
CPF/CNPJ must not appear in logs, traces, metric labels, or exception messages. Do not log bearer tokens, passwords, or secrets. Keep secrets out of source control and inject per environment. Audit material business changes and security-relevant administrative actions with actor and timestamp; audit records are append-only and access-controlled.

Exact retention periods, deletion/anonymization workflows, legal bases, and production privacy obligations remain unresolved and must be decided before production. This document alone does not claim legal compliance.

## Verification
Test unauthenticated rejection, role matrix, customer ownership, and audit of administrative/inventory/fulfillment actions. Add dependency and secret scanning to CI.

## Issuer-specific trust and role boundaries

- The customer issuer is `http://localhost:8081/realms/enterprise-order-platform-customers` in the local topology; it may produce only CUSTOMER application authority.
- The staff issuer is `http://localhost:8081/realms/enterprise-order-platform` in the local topology; it may produce only ADMINISTRATOR, INVENTORY_OPERATOR, and FULFILLMENT_OPERATOR application authorities.
- The backend must use an explicit issuer allowlist and independent issuer/JWKS/audience validation. Never accept arbitrary issuers or map roles without considering the validated issuer.
- Customer onboarding/profile operations require the customer issuer. Administrative customer lifecycle operations require the staff issuer and ADMINISTRATOR.
- The customer realm's CUSTOMER default role is safe only while that realm contains exclusively customer identities. No staff or general-purpose machine identity may be created there.
- A customer token cannot access staff operations even if a CUSTOMER token contains a forged or unexpected staff-role claim; a staff token cannot access customer onboarding even if it contains an unexpected CUSTOMER claim.
- Both realms initially share one Keycloak process and Keycloak logical database. This is not independent infrastructure isolation.

See [ADR 0013](adr/0013-keycloak-customer-and-staff-realm-separation.md). The issuer/subject pair remains the external identity key, and the ACTIVE commercial-account check remains mandatory.

## Customer identity, onboarding and ownership resolution

The trusted external principal is the exact pair (issuer, subject) from a validated OIDC access token. Identity owns the external-principal-to-customer mapping; Customers owns the commercial customer profile and approval lifecycle. One external identity maps to exactly one customer; a customer may have multiple linked external identities unless a later business decision changes that rule.

Customers create their own authentication identity through Keycloak's public OIDC registration flow. Keycloak owns credentials, configured username/email uniqueness, email verification, authentication and token issuance. The EOP backend does not create or manage Keycloak users through the Admin REST API for customer signup. Angular uses Authorization Code + PKCE and sends the access token to the backend as a bearer token; the backend derives issuer and subject from the validated principal.

An identity without a linked EOP customer is a valid, resumable onboarding state. After sign-in, the user can complete the commercial profile. The customer profile, identity link and required audit fact are committed in one PostgreSQL transaction. Do not auto-link by email, username, CPF, CNPJ or profile similarity, and do not expose public account-existence lookup endpoints.

Customer accounts use PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. Only a linked ACTIVE customer may perform commercial customer operations. A CUSTOMER token without a linked ACTIVE account fails closed. REJECTED and SUSPENDED identities may authenticate only to receive safe account-state feedback; they cannot access commercial operations. Administrators approve/reject pending accounts and suspend/reactivate approved accounts through audited backend use cases. The exact registration-flow mechanism that assigns only CUSTOMER to self-registered identities remains an implementation gate; CUSTOMER must not be a global default role. See [ADR 0012](adr/0012-customer-identity-provisioning.md).

## MVP role and resource authorization matrix

The following matrix is the backend authorization contract. Every API route first requires an authenticated bearer token; method-level authorization and resource ownership then apply. Multiple roles combine their grants, but ownership checks are never bypassed by a CUSTOMER grant. Reads of active catalog products and inventory balances are available to any authenticated JWT principal; the four named application roles below are examples, not an exhaustive allowlist for those two read capabilities. Write operations remain restricted to their explicitly listed roles.

| Capability | CUSTOMER | INVENTORY_OPERATOR | FULFILLMENT_OPERATOR | ADMINISTRATOR |
|---|---|---|---|---|
| Read/update own customer profile | Own issuer+subject mapping only | Denied | Denied | No self-service profile access by admin role alone |
| Review, approve/reject, suspend/reactivate customer accounts | Denied | Denied | Denied | Allowed; audited |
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
- CustomerResponse contains tax identifier and contact data only on authenticated self-service or explicitly authorized administrator review operations. The former administrator provisioning endpoint has been removed from the HTTP surface and is not part of the target onboarding contract. The API does not expose issuer/subject mapping details. Order responses do not contain CPF/CNPJ; fulfillment completion responses do not expose internal actor issuer/subject. No Audit read endpoint is published in the MVP.
- Repository review: only .env.example is tracked among .env* files; it contains placeholders. .env and .env.* are ignored except .env.example. Compose and local/test application profiles obtain database credentials and OIDC configuration from environment variables. The Keycloak realm export defines a public PKCE client, disables Direct Access Grants and contains no demo users or client secret. Test-container credentials are isolated test fixtures, not deployment credentials.
- This is a repository/source review, not a claim of an external secret-scanner or production penetration-test result. Production secret rotation, retention and deployment controls remain later production-readiness work.

## Live Keycloak-to-backend verification

The Stage 5.6.5 end-to-end integration test starts a pinned Keycloak 26.8.3 container with the approved realm export and a randomly generated, ephemeral CUSTOMER fixture. It obtains an access token through the public client's Authorization Code + PKCE S256 flow, exchanges the authorization code using the PKCE verifier, and sends the resulting bearer token over HTTP to a randomly port-bound Spring Boot backend.

The backend must validate the real Keycloak issuer, JWKS signature, token time claims and API audience; preserve the subject; convert the realm CUSTOMER role to ROLE_CUSTOMER; return 401 without a token; and return 403 when that CUSTOMER token calls an ADMINISTRATOR-only route. The public web client remains public, uses no client secret, and keeps Direct Access Grants disabled. The test user and password are generated at runtime and are not committed.

**Isolated execution evidence (2026-12-16):** the test passed on JDK 25.0.5.1 with Keycloak 26.8.3 and PostgreSQL 19 Testcontainers: 1 test, 0 failures, 0 errors, 0 skipped. The issued access token's `sub` is asserted directly against the ephemeral user's UUID, and the live backend response preserves that same subject. The realm fixture explicitly includes the built-in `basic` client scope in `defaultClientScopes`; this supplies Keycloak's standard OIDC subject mapper. The omission of `basic` was the cause of the earlier token lacking `sub`. No custom `sub` mapper, `preferred_username` substitution, backend claim fallback or security-validator relaxation was introduced.

The test's `LoopbackSecureCookieManager` models the browser secure-cookie exception for `localhost`/`127.0.0.1` only within the Java test client, because Java's `CookieManager` does not apply that browser exception to HTTP loopback. It does not alter Keycloak, the OIDC/PKCE exchange or backend JWT validation. The isolated test is green; the complete Stage 5.6 suite remains pending.


## Approved public registration journey — ADR 0012

The public customer journey is mandatory: the Angular public Home exposes **Signup** and **Signin**; Signup invokes Keycloak's native registration flow, while Signin invokes OIDC Authorization Code + PKCE. Keycloak owns credentials, configured username/email uniqueness, email verification and authentication. If the identifier is already registered, Keycloak provides safe feedback and directs the person to Signin/account recovery; EOP must not add a public account-existence lookup. After successful registration and authentication, Angular returns to the application and collects the complementary commercial profile. An existing identity that signs in without a linked EOP customer resumes that same profile-completion step.

The backend validates the access token and derives `(iss, sub)`; it never trusts identity fields supplied by Angular. It persists the commercial customer, Identity-owned principal link and audit fact in one PostgreSQL transaction, initially `PENDING_APPROVAL`. `NOT_STARTED` means the authenticated identity has no EOP customer yet and is a valid resumable state. There is no distributed ACID transaction, Saga, compensation or automatic deletion across Keycloak and PostgreSQL.

Self-registration must receive only `CUSTOMER`, without granting staff roles, global default roles, or broad backend Keycloak administration privileges. The approved customer-only realm now assigns CUSTOMER through its effective default composite role; the staff realm's default role excludes CUSTOMER. The 2026-12-25 runtime inspection confirmed public registration and email verification enabled in the customer realm and registration disabled in the staff realm. This is safe only while realm membership remains segregated as defined by [ADR 0013](adr/0013-keycloak-customer-and-staff-realm-separation.md). Never silently substitute administrator-created identities or a manual-subject workflow. See [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md).

## Dual-realm live authorization verification — 2026-12-25

The local Keycloak 26.8.3 runtime inspection confirmed the effective customer/staff realm policies, segregated identities and roles, and both public OIDC client configurations. The user then exercised the backend with real access tokens from the already-authenticated browser sessions:

| Principal | API request | HTTP result |
|---|---|---:|
| CUSTOMER | `GET /api/customers/me/onboarding` | 200 |
| CUSTOMER | `GET /api/admin/customers` | 403 |
| ADMINISTRATOR | `GET /api/admin/customers` | 200 |
| ADMINISTRATOR | `GET /api/customers/me/onboarding` | 403 |

The customer and staff tokens had the expected realm-specific issuer, API audience, web client and role claims. The backend's acceptance of the tokens exercised the configured JWT signature/JWKS, issuer, time-claim and audience validation. The corresponding dual-realm `KeycloakEndToEndIntegrationTest` also passed (3 tests, no failures, errors or skips).

These live results establish the four tested real-token authorization combinations. The subsequent 2026-12-25 forged-role integration test additionally proves that an opposite-realm role claim present in a real Keycloak-issued token is not converted into an application authority, and that the resulting principal is denied by the corresponding business endpoint. Unknown-issuer, wrong-audience, invalid-signature and expired-token rejection are covered by their dedicated automated tests. Coverage remains bounded to the tested routes and token scenarios; it is local development evidence, not a production penetration test or security certification. Detailed logs and scope are recorded in [2026-12-25 browser and runtime acceptance evidence](../roadmap/browser-acceptance-2026-12-25.md).


## Forged cross-realm role-claim integration verification — 2026-12-25

The user-run `KeycloakEndToEndIntegrationTest` at commit `b3f2b3185b4a9dca5929a6cd58253aedf0f069f0` passed 3 tests with 0 failures, 0 errors and 0 skipped (`BUILD SUCCESS`; `VALIDATION=PASS`). Its isolated Testcontainers customer realm assigns both CUSTOMER and an additional ADMINISTRATOR role to the ephemeral customer fixture; its isolated staff realm assigns both ADMINISTRATOR and an additional CUSTOMER role to the ephemeral staff fixture. Both roles are exposed in the corresponding test token so the backend receives the opposite-realm claim as part of a valid Keycloak-issued token.

The backend maps only the authority allowed for the validated issuer: the customer token receives `ROLE_CUSTOMER` but not `ROLE_ADMINISTRATOR`; the staff token receives `ROLE_ADMINISTRATOR` but not `ROLE_CUSTOMER`. The test then exercises the actual business routes: the customer token can access its onboarding endpoint and is denied by the administrator customer queue; the staff token can access the administrator queue and is denied by the customer onboarding endpoint. The opposite-realm role claims do not grant cross-realm access.

The additional role assignments exist only in ephemeral Testcontainers realm fixtures. No production source, live Keycloak realm, user, credential, database, volume or runtime configuration was changed by this test increment. This test does not establish denial on every administrator lifecycle mutation route, all browser callback/session-isolation cases, or production security readiness. User-run log: `~/.local/state/enterprise-order-platform/validation/cross-realm-forged-roles-20261225-154318.log`.
