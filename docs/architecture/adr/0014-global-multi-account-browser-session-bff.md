# ADR 0014 — Global Multi-Account Browser Session Using a Backend for Frontend

- **Status:** Accepted; incremental implementation authorized in the existing project. Security gates remain mandatory implementation acceptance and rollout criteria.
- **Date:** 2026-12-26.
- **Scope:** Multiple authenticated customer/staff accounts in one browser profile, one globally active identity across tabs, server-side OIDC token custody, account lifecycle, and Angular/Spring Boot integration.
- **Related decisions:** ADR 0007 (OIDC authentication and authorization), ADR 0011 (local runtime topology), ADR 0012 (customer self-registration and commercial-account approval), ADR 0013 (customer/staff realm separation).
- **Evidence:** [Multi-account session management assessment](../multi-account-session-management-assessment.md), including the disposable Keycloak 26.8.3 POC executed on 2026-12-26.
- **Decision authority:** On 2026-12-26, the user approved the global multi-account behavior, accepted the BFF direction, and subsequently authorized direct construction, correction, and testing in this repository. Implementation must proceed incrementally on `main`; no new disposable POC environments will be created. Security gates remain mandatory and may not be waived by this authorization.

## Context

The approved product behavior requires multiple EOP identities to coexist in one browser profile, with exactly one globally active identity shared by every EOP tab. A new tab must recover the active identity. An explicit switch in any tab must cause all other tabs to converge on the new identity. Separate browser profiles remain independent.

The current Angular OIDC implementation has one OIDC configuration per realm, not per user. Multiple staff users share one library-managed Staff authentication state. Browser `sessionStorage` namespaces do not provide independent Keycloak user sessions for multiple users in the same realm. ADR 0013 remains the accepted current browser OIDC/session policy until a superseding decision is approved.

A disposable POC against Keycloak 26.8.3 established that:
- Multiple Staff identities could coexist and refresh independently in the tested harness when `offline_access` was requested.
- Customer and Staff identities could coexist across the two issuers.
- The server-held active identity was shared by new tabs and after page refresh.
- Already-open tabs did not automatically update without refresh.
- Removing an account from the harness registry did not prove Keycloak offline-session revocation: the Admin API still reported an offline session for the removed account.
- The harness kept tokens in process memory and did not prove production persistence, security, or multi-instance behavior.

The complete evidence and limitations are recorded in the linked assessment. The disposable environment was removed after the experiment.

## Accepted architectural direction — incremental implementation authorized

Adopt a **Backend for Frontend (BFF) capability in the existing Spring Boot application** as the target architecture for global multi-account browser sessions, subject to resolving every required gate in this ADR.

This accepted direction does not require a separate microservice. The BFF is the target owner of browser session state, OIDC authorization-code callbacks, server-side account registry, token custody, active-account selection, refresh, account removal, and browser-context endpoints. The existing backend remains the authority for business authorization and resource ownership.

**Scope of approval:** implementation and automated tests in this repository are authorized, including backend/frontend source, project test fixtures, and reviewed schema/configuration changes needed by the BFF. Testing must remain within the existing project workflow; do not create another standalone disposable POC environment. This does not authorize destructive operations against existing Keycloak users/sessions, customer data, production credentials, or live runtime state. Do not enable `offline_access` or change primary Keycloak realm/client settings without a separately scoped approval. Keep the existing Angular OIDC flow operational until migration acceptance.

### 1. Browser session and global account context

- The browser holds one opaque, unpredictable application-session cookie. The cookie carries no access token, refresh token, user claims, role, issuer, subject, or account authorization data.
- The cookie must be `HttpOnly`, `Secure` in production, host-only (no `Domain` attribute), and use an explicitly reviewed `SameSite` policy.
- The server-side session record owns the account registry and exactly one `activeAccountId`.
- Each account entry uses a server-generated opaque identifier and is bound server-side to the exact validated principal pair `(iss, sub)`, the relevant realm/client, and its own token/session material.
- Angular receives only the minimum display metadata needed to render the account selector and active context. Browser-supplied usernames, roles, issuer, subject, or account IDs are never proof of identity or authorization.
- A session-context endpoint is authoritative for initial page load, tab focus, and recovery. A new tab obtains the current active identity from this endpoint.
- A successful account switch atomically changes the server-side active account and increments a monotonically increasing `contextVersion`.

### 2. Cross-tab synchronization and stale requests

- The initiating tab applies the switch response.
- Other tabs may receive a `BroadcastChannel` notification containing only a non-secret event/version value. It must never carry tokens, authorization codes, PKCE verifiers, cookies, or credentials.
- Each notified tab re-fetches the authoritative session context, clears identity-scoped caches, cancels stale requests where possible, re-evaluates route/menu access, and reloads data for the new active identity.
- Tabs also re-check context on focus/visibility changes and recover after a defined stale-context response.
- Each identity-scoped API request is bound to the context version observed by the tab. If the active identity changed before the server accepts the request, the server rejects the stale request rather than executing it under the newly selected principal.
- Separate browser profiles and private browsing contexts have independent cookies, account registries, and active identities.

### 3. OIDC account enrollment

- The BFF acts as a confidential OIDC client for each existing realm and uses Authorization Code + PKCE S256.
- Staff and Customer remain separate issuers and separate trust boundaries. Client secrets remain exclusively server-side and are supplied through managed secret configuration.
- Account addition requires explicit authentication interaction. `prompt=login` is a candidate to prevent silent reuse of the currently active Keycloak SSO identity; exact behavior must remain covered by tests against Keycloak 26.8.3.
- The BFF validates state, nonce, PKCE, issuer, signature, audience/client, time claims, and the expected realm before adding an account.
- Account identity is derived from validated claims as `(iss, sub)`. If that principal is already registered, the application must avoid duplicate entries and offer to activate the existing account.
- Existing public Angular OIDC clients must not be converted, removed, or have their identifiers changed until an explicit migration/rollback plan covers customer Signup/Signin, callbacks, redirect URIs, audience mappers, existing sessions, and identity continuity.

### OIDC authorization-code callback — implementation evidence (2026-12-28)

The first backend OIDC login/callback slice is now implemented behind both explicit feature gates: `app.bff.enabled=true` and `app.bff.oauth2-client.enabled=true`. The two confidential registrations are isolated by realm/issuer: `customer-bff` for the customer realm and `staff-bff` for the staff realm. The existing Angular public clients and their flows are unchanged.

The implementation now includes:
- A stateless, dedicated Spring Security filter chain for `/oauth2/authorization/**` and `/login/oauth2/code/**`, separate from the existing bearer API and the `/bff/**` chain.
- Authorization-request persistence encrypted through the configured token cipher, with hashed state and browser-transaction binding; the transaction cookie is short-lived, HttpOnly, host-only, and SameSite=Lax.
- A request-scoped authorized-client repository; it does not use an HttpSession or a cross-request in-memory authorized-client store.
- A success handler that accepts only the two allowlisted registration IDs, checks the configured issuer/realm, subject, audience and `azp` where applicable, validates token expiry, requires a refresh token, and creates the server-side browser/account session. It sets the opaque application-session cookie and redirects only to the configured fixed frontend URI. Rejected callbacks clear the transaction cookie and fail closed.
- Automated handler tests for customer/staff success, unexpected issuer, and missing refresh token.

**Validation evidence:** user-run `./mvnw -B clean verify` at commit `19f5ca9d200b11ba3e2a89d696d3514c43adbce7`, Java 25.0.5.1: 273 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`. This is backend build/test evidence, not a live browser-to-Keycloak callback acceptance test.

**Remaining boundary:** this slice does not implement account enrollment into an existing registry, refresh/rotation, provider-side revocation, account removal, global logout, session-context/account APIs, cross-tab convergence, stale-request rejection, or production key management/restart recovery. The BFF gates remain disabled by default; no secrets were extracted and `offline_access` was not enabled. This callback slice does not satisfy or waive any acceptance gate in this ADR.

### 4. Token custody and authorization

- Access and refresh tokens remain server-side. They are never returned to Angular, persisted in browser storage, placed in URLs, or sent through cross-tab messages.
- Durable token material must be encrypted at rest using an approved key/envelope-encryption design. Plaintext tokens must not appear in logs, traces, diagnostics, or unprotected session attributes.
- The BFF selects the token set associated with the server-side active account. The backend validates tokens using the existing fixed issuer/JWKS/audience validation and issuer-specific role allowlists.
- Existing customer ownership, ACTIVE commercial-account eligibility, staff authorization, and audit invariants remain authoritative.
- Only `CUSTOMER`, `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR`, and `ADMINISTRATOR` are EOP business roles. Keycloak auxiliary roles such as `offline_access`, `uma_authorization`, and `default-roles-*` must not become EOP authorities.
- A token from one issuer must never be accepted under the other issuer's trust policy. Equal usernames or subject strings from different issuers do not identify the same principal.

### 5. Refresh-token and offline-session policy — explicitly unresolved

The POC showed that ordinary online refresh tokens did not survive the tested second same-realm login, while the tested `offline_access` flow allowed both Staff accounts to refresh independently.

This is evidence of behavior in the disposable harness, **not approval to enable `offline_access` in production**.

Before enabling the BFF for normal users, choose and document one of the following based on a security review and provider-specific evidence:
- A supported online-session strategy that preserves independently authenticated same-realm accounts; or
- A narrowly scoped offline-session strategy with explicit consent/authorization semantics, maximum lifetime, idle timeout, rotation/reuse handling, storage protection, monitoring, revocation, and operational cleanup.

Do not request `offline_access`, change realm/client scope assignments, or alter Keycloak session policies in the primary environment under this proposed ADR alone.

### 6. Account removal and logout semantics

The following operations are distinct:

1. **Switch active account:** changes only the active account; other registered account sessions remain available.
2. **Remove one account:** marks only that account `REVOCATION_PENDING`, prevents further BFF use/refresh, and switches the active context to another ACTIVE account where possible. Encrypted token material and the account row are deleted only after exact provider-session revocation is confirmed.
3. **Global logout:** immediately invalidates the browser session and cookie, marks every associated account `REVOCATION_PENDING`, and queues targeted provider-session cleanup. Provider token material remains encrypted and inaccessible until the provider confirms removal; the worker then deletes it.
4. **Provider-initiated logout/expiry:** the BFF detects failed refresh or invalid session state and marks the affected account as requiring authentication without silently switching to another identity.

**Implemented local lifecycle:** `DELETE /bff/accounts/{accountId}` returns HTTP 202 while targeted provider cleanup is pending and fails closed with HTTP 503 unless provider revocation is explicitly enabled. `POST /bff/logout` invalidates the local browser session immediately and queues all provider sessions even if Keycloak is unavailable. The durable worker uses a database lease and bounded retry; it never deletes encrypted tokens before provider-side confirmation.

**Implemented Keycloak online-session adapter — not enabled or live-validated:** the OIDC callback persists the validated Keycloak `sid`. The adapter looks up the exact user's sessions, matches `sid`, `userId` and the BFF client, calls `DELETE /admin/realms/{realm}/sessions/{session}`, then re-reads the user's sessions and confirms that the BFF client session is absent. It does not call user-wide, client-wide or realm-wide logout. No `offline_access` scope is requested.

**Mandatory security limitation:** Keycloak's `RealmAdminResource.deleteSession` implementation calls `auth.users().requireManage()`; this requires realm-level user-management permission. No `manage-users`/Users.manage permission has been granted or configured. The provider-revocation feature flag remains disabled by default, and account removal returns HTTP 503 until a least-privilege permission decision is explicitly approved. Do not grant the broad permission without that approval. Global logout remains locally effective while provider cleanup stays queued.

The targeted DELETE removes the exact Keycloak user session, which may also terminate other client sessions attached to that same user session. Its effects on non-EOP clients and the isolation of another same-realm EOP user must be verified against Keycloak 26.8.3 before enabling the feature. Automated HTTP tests are not live provider acceptance evidence.

References: [Keycloak 26.8.3 RealmAdminResource API](https://www.keycloak.org/docs-api/latest/javadocs/org/keycloak/services/resources/admin/RealmAdminResource.html), [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html).

### 7. Cookie, CSRF, CORS, and deployment

- Cookie-authenticated state-changing requests require explicit CSRF defenses. The current `csrf.disable()` configuration cannot simply be retained for BFF cookie authentication.
- Prefer serving Angular and BFF/API through one origin, using a development reverse proxy where appropriate.
- If cross-origin deployment is required, use exact origin allowlists, credentialed CORS only for those origins, and a separately reviewed CSRF design. CORS alone is not CSRF protection.
- Use an anti-CSRF token/custom request header, validate Origin/Referer where appropriate, and apply restrictive cookie policy.
- Production uses HTTPS and secure cookie attributes. Session fixation, callback replay, brute-force, rate limiting, security headers, CSP, audit attribution, and secret redaction require explicit controls.
- Multi-instance operation requires a shared server-side session/token store, concurrency control, TTL/cleanup, encryption-key management, and operational monitoring.

## Consequences

As implemented and rolled out:
- Angular no longer owns Keycloak tokens or performs direct OIDC token management; it uses BFF session/context APIs.
- Spring Boot gains browser-session, account-registry, OIDC callback, token-vault, refresh, revocation, and CSRF responsibilities.
- Existing stateless bearer API paths and the current OIDC browser flow require a coordinated migration and rollback plan.
- The server-side active identity becomes the single authority for all tabs sharing the application cookie.
- Operational complexity increases: shared session persistence, encryption keys, cookie security, CSRF, provider session lifecycle, and multi-instance coordination become production responsibilities.
- ADR 0013's browser OIDC/session-storage policy must be explicitly superseded only after this ADR is accepted and migration gates are satisfied. ADR 0013's two-realm separation and issuer-specific trust boundaries remain in force unless separately changed.

### Delivery 1 — BFF HTTP session API

The first vertical delivery adds the cookie-authenticated HTTP boundary while keeping both BFF feature gates disabled by default. It exposes:
- `GET /bff/csrf` to materialize and return the CSRF token.
- `GET /bff/session` for authoritative active-account context and non-secret account metadata.
- `POST /bff/accounts/select` with optimistic `contextVersion` checking and HTTP 409 for stale tabs.
- `POST /bff/logout` to revoke the local application session and clear the cookie.

The session response excludes provider subject identifiers, access tokens, refresh tokens, cookie values, and ciphertext. The logout endpoint explicitly documents that local revocation is not provider-side Keycloak revocation. Account enrollment remains in Delivery 2 because the existing callback currently creates a new browser session rather than attaching a second identity to an existing session.

**Validation status:** source and automated tests are committed; user-requested local execution is deferred until all six deliveries have been implemented. This delivery does not close acceptance gates C, D, E, or F and does not authorize enabling either BFF feature gate.

### Delivery 2 — multi-account OIDC enrollment

The second delivery adds the account-enrollment path without replacing the current browser session:
- `POST /bff/accounts/authorize` accepts only the Customer or Staff realm, requires the existing valid opaque browser-session cookie, CSRF and exact same-origin checks, and returns the corresponding same-origin BFF OIDC authorization path for top-level browser navigation.
- The authorization request resolver sends `prompt=login` and retains the PKCE S256 customizer so adding an account requires explicit authentication rather than silently reusing the active Keycloak SSO identity. Same-origin Origin/Referer validation protects the top-level authorization-start navigation.
- The encrypted, single-use OIDC authorization-request record now carries the SHA-256 hash of the existing browser-session cookie when enrollment starts from a valid session. The raw cookie is never persisted. The callback transaction cookie and state remain mandatory. Session context, account selection, enrollment initiation and local logout are resolved directly against the cookie hash so account recovery remains possible even when the selected identity requires reauthentication; these management routes do not trigger an unrelated token refresh.
- The callback uses the encrypted session binding to attach the newly validated principal to the existing browser session. It does not issue a replacement browser-session cookie during enrollment. Initial login without a session binding still creates the first browser session.
- Re-authenticating a principal already registered in the same browser session replaces that account's encrypted token pair under an optimistic row-version and refresh-lease guard instead of creating a duplicate. A revoked entry is not silently recreated.
- No `offline_access` scope was added and no Keycloak realm/client configuration was changed.

**Validation status:** source and automated tests are committed; local execution remains deferred until all six deliveries are implemented. This is not live Keycloak 26.8.3 acceptance evidence. Gate A remains open until two or more same-realm Staff sessions are demonstrated to refresh independently; Gates C–F remain open.

### Delivery 3 — account lifecycle and targeted provider-session revocation

The third delivery implements local account removal, global logout, and a durable provider-revocation queue:
- OIDC callback now requires a Keycloak UUID `sid` claim and persists it with the account record. Raw access/refresh tokens remain encrypted; session identifiers are redacted from record/task string representations.
- Migration V15 adds the provider session identifier, revocation lease, retry schedule, and `REVOCATION_PENDING` lifecycle state.
- `DELETE /bff/accounts/{accountId}` disables the account immediately, switches the active identity to another usable account when possible, increments `contextVersion`, and returns HTTP 202 while provider revocation is pending. It returns HTTP 503 unless provider revocation is explicitly enabled.
- `POST /bff/logout` immediately revokes the browser cookie/session and queues all account sessions for provider cleanup. The local browser session cannot be reused even if Keycloak is temporarily unavailable.
- A multi-instance-safe worker claims one account at a time with `SKIP LOCKED` leases, retries with bounded exponential backoff (30 seconds through 15 minutes), and deletes encrypted token material/account rows only after the exact provider session is confirmed absent.
- The Keycloak adapter resolves the exact user session from validated `(iss, sub, client_id, sid)`, deletes only that session, and verifies that the BFF client session is absent. It does not call user-wide, client-wide, or realm-wide logout. No `offline_access` scope was added.

**Mandatory security limitation:** Keycloak's Admin REST implementation of `DELETE /admin/realms/{realm}/sessions/{session}` calls `auth.users().requireManage()` (realm-level user-management authority). No `manage-users`/Users.manage permission was granted or configured. The provider-revocation feature flag therefore remains disabled by default; account removal fails closed until a least-privilege authorization decision is explicitly approved. Global logout still invalidates the local browser session immediately and retains encrypted provider cleanup work. The adapter is code/test coverage, not proof of live Keycloak 26.8.3 revocation.

**Validation status:** source and automated tests are committed; local execution remains deferred until all six deliveries are implemented. Gate C remains open pending the required permission decision and live isolation proof. Gate A remains open pending same-realm independent refresh proof.

## Required implementation acceptance gates

| Gate | Required proof | Current status |
|---|---|---|
| A — Same-realm multi-account | Two or more Staff users remain independently authenticated and refreshable after adding each other, using the selected production session policy. | POC passed only with `offline_access`; production policy unresolved. |
| B — Cross-realm accounts | Customer and Staff coexist; positive and negative issuer/audience/role/ownership authorization tests pass. | POC coexistence passed; full integration matrix remains. |
| C — Individual and global logout | Removing one account revokes only its intended provider session; another same-realm account remains usable; global logout terminates all EOP accounts. | **Open.** Individual revocation was not proven. |
| D — Global browser context | Existing tabs automatically converge; new tabs recover context; stale writes are rejected and never execute as another principal. | **Open.** POC required refresh for existing tabs. |
| E — Security and durability | Encrypted durable token storage, restart recovery, CSRF/cookie/CORS protections, callback validation, concurrency, session expiry, and secret-free telemetry pass. | **Open.** Encrypted authorization-request persistence, transaction binding, stateless callback chain, request-scoped authorized-client handling, callback claim checks, and unit tests are implemented; key management, recovery, full cookie/CSRF/deployment controls, concurrency, and live callback acceptance remain unproven. |
| F — Migration and rollback | Signup/Signin, callback, issuer/audience, existing identity links, sessions, and rollback are covered without destructive changes. | **Open.** |

Implementation proceeds incrementally while the gates are being addressed. A feature remains disabled or fails closed until its relevant gate passes. The BFF must not replace the current Angular OIDC flow or be enabled for normal users until the applicable security, migration, and rollback gates have passed. Any gate that cannot be proven must be reported with evidence and an alternative; it must not be silently waived.

## Incremental implementation sequence

1. Establish backend BFF foundations and in-project automated tests without changing the current production-facing OIDC flow or existing Keycloak users/sessions. Do not create another standalone disposable POC environment.
2. Implement the server-side session/token persistence model, encryption/key management, cookie/CSRF controls, concurrency, and multi-instance semantics with fail-closed defaults.
3. Define and implement BFF session, account enrollment, active-account, refresh, removal, and global-logout API contracts.
4. Add integration tests for OIDC callback validation, refresh, targeted revocation, and global logout using the existing project test workflow and controlled test fixtures.
5. Integrate Angular account selection, authoritative context loading, `BroadcastChannel` notifications, cache invalidation, and stale-request handling.
6. Execute migration, security, regression, and manual browser acceptance against the project implementation; retain a tested rollback path.
7. Supersede ADR 0013's browser-session policy only when the replacement is accepted and migration acceptance is complete.

## Revisit conditions

Revisit this proposal if:
- Keycloak cannot safely maintain and revoke independent account sessions under the required same-realm behavior.
- A different OIDC provider or deployment topology changes the available session/revocation semantics.
- A secure durable token store and CSRF-safe cookie deployment cannot be justified.
- The product requirement changes from one global active identity to a different account/session model.

## References

- [Multi-Account Browser Session Management — Architecture Assessment](../multi-account-session-management-assessment.md)
- [ADR 0013 — Customer and Staff Identity Realm Separation](0013-keycloak-customer-and-staff-realm-separation.md)
- [RFC 10017 — OAuth 2.0 for Browser-Based Applications](https://www.rfc-editor.org/rfc/rfc10017.html)
