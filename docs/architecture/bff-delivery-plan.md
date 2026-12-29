# BFF completion plan — six sequential deliveries

- Repository: `eas-adv/enterprise-order-platform`.
- Target branch: `main` only; no feature branches.
- Implement and review each delivery in GitHub before starting the next.
- User-requested local build/test execution is deferred until all six deliveries are implemented.
- BFF feature gates remain disabled by default. No primary Keycloak configuration or user/session operation has been executed. No `offline_access` was added, and no provider gate is claimed as passed without evidence.

## Delivery status

| # | Delivery | Scope | Status |
|---|---|---|---|
| 1 | BFF HTTP session API | CSRF bootstrap, authoritative session context, safe account metadata, context-version selection, local logout | Source committed; local validation deferred |
| 2 | Multi-account OIDC enrollment | Bind authorization transaction to existing browser session; add another identity without replacing the first; duplicate-principal handling | Source committed; local validation deferred; live Keycloak acceptance pending |
| 3 | Provider lifecycle and authorization | Same-realm session policy, cross-realm authorization matrix, targeted account revocation, global provider logout | Source committed; local validation deferred; admin permission decision and live Keycloak proof pending |
| 4 | Angular BFF integration | Session bootstrap, account selector, cross-tab synchronization, stale-request rejection, direct-OIDC migration | Source committed; local validation deferred; manual browser acceptance pending |
| 5 | Security and operations | Key management, restart recovery, cleanup, CSRF/cookie/CORS/headers, telemetry, concurrency and multi-instance readiness | Source committed; local validation deferred |
| 6 | Migration and acceptance | Signup/Signin continuity, staged cutover, regression suite, browser acceptance, rollback, ADR 0013 supersession | Source committed; local validation and live acceptance deferred |

## Delivery 1 — HTTP contract

- `GET /bff/csrf`: materializes and returns the Spring Security CSRF token and header metadata; does not require an authenticated browser session.
- `GET /bff/session`: returns browser session ID, active account ID, context version, expiry and non-secret account metadata. It never returns subject identifiers, token values, ciphertext or cookie material.
- `POST /bff/accounts/select`: selects a registered account using optimistic context-version control; stale requests return HTTP 409.
- `POST /bff/logout`: immediately invalidates the local BFF browser session and clears the opaque cookie. When exact provider revocation is enabled it queues each provider session for asynchronous cleanup; otherwise it deletes local encrypted token material and leaves the IdP session to expire under Keycloak's own policy.
- Session-management routes validate the opaque cookie hash directly and remain behind CSRF/origin protection for state changes. Context recovery, account selection, enrollment initiation, and logout remain available even when the active account requires reauthentication.
- All routes remain behind `app.bff.enabled=true`; no runtime feature gate was enabled.
- Account enrollment is intentionally implemented in Delivery 2 because the current OIDC callback creates a new browser session instead of attaching a second identity to an existing session.

## Mandatory acceptance gates (unchanged)

A. Independent same-realm Staff sessions and refresh.
B. Customer/Staff coexistence and issuer/audience/role/ownership authorization.
C. Individual provider revocation isolation and global provider logout.
D. Cross-tab convergence and stale-write rejection.
E. Encrypted durable token storage, key/restart recovery, CSRF/cookie/CORS controls, expiry, concurrency and secret-free telemetry.
F. Migration and tested rollback preserving signup, signin, identities and sessions.

Implementation status is not acceptance evidence. Each gate remains open until the required evidence exists.

## Delivery 2 — implemented enrollment contract

- `POST /bff/accounts/authorize` accepts only `CUSTOMER` or `STAFF`, validates the existing browser-session cookie and returns a same-origin authorization path for top-level navigation.
- OIDC authorization requests force `prompt=login` while preserving PKCE S256; same-origin navigation is enforced for the authorization-start path to mitigate login-CSRF.
- The encrypted one-time authorization request binds the SHA-256 digest of the existing browser cookie. The callback uses that encrypted binding and the transaction cookie/state; it never needs the `SameSite=Strict` session cookie to be sent cross-site.
- A successful enrollment attaches the new account to the existing browser session and does not issue a new browser-session cookie.
- A duplicate principal is updated in place with fresh encrypted token material under row-version and refresh-lease checks. The SQL insert uses conflict-safe `ON CONFLICT DO NOTHING` to avoid aborting the transaction on a concurrent duplicate. Revoked entries are not silently resurrected.
- Session context, account selection and local logout are cookie-hash based and remain available when the active account is in `REAUTH_REQUIRED`; session-management routes skip automatic refresh so a provider cooldown cannot block recovery or logout.
- No `offline_access` scope or primary Keycloak configuration changes were introduced.
- Local build/test execution remains deferred. Automated tests were added for request binding, explicit login prompt, same-origin authorization navigation, callback enrollment, and reauthentication without duplicate account rows.
- This implementation does not prove independent same-realm Keycloak refresh or provider-side revocation; Gate A and Gate C remain open.

## Delivery 3 — account lifecycle and provider revocation

- Persist the validated Keycloak OIDC `sid` on every BFF account. The callback fails closed if `sub` or `sid` is not a Keycloak UUID.
- Migration V15 adds `provider_session_id`, revocation lease/retry columns, the `REVOCATION_PENDING` state and a partial work-queue index.
- `DELETE /bff/accounts/{accountId}` disables the account locally immediately, moves the global active context to another ACTIVE account when available, and returns HTTP 202 while provider cleanup runs. It returns HTTP 503 when provider revocation is not explicitly enabled.
- `POST /bff/logout` always invalidates the local browser session/cookie immediately. With both OAuth2 client and provider-revocation gates enabled, it queues exact provider sessions; otherwise it deletes local encrypted account credentials so no permanent `REVOCATION_PENDING` rows remain. Provider-side SSO may persist until Keycloak's own timeout in the local-only fallback.
- A leased worker uses `FOR UPDATE SKIP LOCKED`, 60-second leases, and bounded exponential retries from 30 seconds to 15 minutes. Encrypted tokens/account rows are deleted only after targeted provider-session absence is verified.
- The Keycloak adapter uses the exact OIDC `sid`, subject and BFF client; it never calls user-wide or realm-wide logout.
- BFF business API requests are bound to the opaque browser cookie and mandatory `X-EOP-Context-Version`. The server decrypts only the globally active account's access token and injects it into the internal resource-server request; browser-supplied `Authorization` headers are rejected. The existing issuer, audience and realm-role validators remain the final authorization boundary. CSRF protection is enabled for `/api/**` when BFF mode is enabled.
- Provider revocation is gated by `app.bff.provider-revocation.enabled=true` and separate per-realm admin service-account environment variables: `KEYCLOAK_BFF_CUSTOMER_ADMIN_CLIENT_ID`, `KEYCLOAK_BFF_CUSTOMER_ADMIN_CLIENT_SECRET`, `KEYCLOAK_BFF_STAFF_ADMIN_CLIENT_ID`, `KEYCLOAK_BFF_STAFF_ADMIN_CLIENT_SECRET`.
- **No admin role was granted.** Keycloak's exact-session DELETE endpoint currently requires `auth.users().requireManage()`, which is broader than the previously accepted permission boundary. Do not grant realm-wide `manage-users`/Users.manage without explicit approval. The feature remains disabled until a least-privilege permission decision is made.
- No Keycloak realm/client configuration was changed and no `offline_access` scope was introduced.
- Local build/test execution remains deferred; automated tests cover session selection, queued revocation, lease/backoff, worker outcomes, and the Keycloak HTTP adapter. Gate C and live Keycloak acceptance remain open.

## Delivery 4 — Angular BFF integration

- BffSessionService bootstraps the CSRF cookie and authoritative /bff/session context during Angular application initialization. Its initialized signal prevents route guards from evaluating before session bootstrap completes; it keeps session metadata and the current safe identity summary in memory only.
- GET /api/auth/context returns only the active identity's username, issuer and realm-allowlisted application roles. It never returns a subject identifier or token.
- AuthService selects the BFF session as the source of authentication and role state when environment.bffEnabled=true. The Angular OIDC provider is not registered in that mode, and getAccessToken returns an empty value.
- The API interceptor removes any browser-supplied Authorization header, sends the opaque cookie with credentials and adds X-EOP-Context-Version. It cancels in-flight API calls when the global context changes and refreshes the authoritative context after HTTP 409.
- The account selector supports selecting an active account, adding customer/staff identities, reauthentication, and account removal. Account removal carries `X-EOP-Context-Version`; the service checks the expected version before the provider-revocation queue operation and the JDBC update repeats the check under the browser-session row lock. Stale removal requests return HTTP 409. The shell returns to the home route after an identity-context change so stale role-specific screens are not retained.
- BroadcastChannel synchronizes account changes and logout across tabs; focus and visibility refresh provide a fallback for tabs that miss notifications.
- Customer self-registration preserves Keycloak prompt=create and redirects the callback to the existing email-verification handoff route. Ordinary sign-in and account enrollment retain prompt=login.
- The Angular development server proxies /api, /bff and /oauth2 to the backend. Both environment files keep bffEnabled=false by default; no cutover has been activated.
- Automated tests were added for BFF session bootstrap, context-version account selection, the BFF interceptor boundary, signup callback intent, and the safe identity summary. They have not been executed; local build/test remains deferred until all six deliveries are complete.
- Gate D remains open until the full browser multi-tab acceptance is executed. Gate B still requires live customer/staff realm evidence; no Keycloak environment was changed.

## Delivery 5 — security and operations

- Replaced the single-key cipher configuration with a versioned AES-GCM key ring. Ciphertext envelopes carry a validated key identifier; decryption selects the corresponding configured key and fails closed when it is unavailable. New ciphertext always uses the active key.
- Key material is external-only: inject EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID and EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON from a secret manager. The JSON value maps key IDs to Base64-encoded 32-byte AES-256 keys; no key material is stored in application configuration or this repository.
- Account creation and token refresh persist the active key ID. A bounded key-rotation worker re-encrypts both access and refresh token ciphertexts without calling Keycloak, using row locks, SKIP LOCKED, and row-version checks. Retired keys remain readable until the rotation backlog is zero.
- Added a bounded retention worker for expired OIDC authorization transactions and browser sessions. It uses SKIP LOCKED so multiple backend instances can run safely. With provider revocation enabled, expired sessions enter the exact-session revocation queue; otherwise their local encrypted token material is deleted.
- Added BFF-only scheduling activation. The existing provider-revocation worker now has an enabled scheduler when its feature gates are true; key rotation and retention workers run only while app.bff.enabled=true.
- Global logout now has a safe local-only fallback when provider revocation is disabled: the browser session is invalidated and local ciphertext is deleted rather than leaving permanent pending rows. Individual account removal continues to fail closed with HTTP 503 until provider revocation is explicitly enabled.
- Added restrictive Content-Security-Policy, Referrer-Policy and Permissions-Policy headers to BFF, API and OIDC callback/authorization chains. Spring Security's default content-type, frame and cache protections remain active; OIDC transaction responses explicitly use no-store.
- Operational logs report only batch counts, internal account-session IDs and failure types. They do not log tokens, cookies, authorization codes, PKCE verifiers, ciphertext or client secrets. Production ingress must enforce rate limits on OIDC authorization starts and account-enrollment initiation; Keycloak brute-force protection must also be enabled.
- Key rotation and retention SQL are covered by PostgreSQL integration tests; unit tests cover key-ring rotation/restart recovery, token re-encryption, active-key refresh persistence and the local-only logout fallback. These tests have not been run; local execution remains deferred until all six deliveries are complete.
- The provider-revocation gate remains disabled. No Keycloak permission, client, realm, user or session was changed. Gate E remains pending until the full local validation and deployment-secret/restart exercise are completed.
- Operations procedure: [BFF security and operations runbook](../operations/bff-security-operations.md).


## Delivery 6 — migration and rollback preparation

- Confirmed the Angular BFF mode is selected only by the compile-time `bffEnabled` environment flag. Both development and production environments remain `false`; the legacy Customer and Staff OIDC providers remain registered when the flag is false and are not registered when it is true.
- Preserved separate Customer and Staff OIDC authorities, public-client baseline configuration, role allowlists, and the Customer Signup email-verification handoff. In BFF mode, Signup uses the Customer confidential registration and explicit `SIGN_UP` intent; the authenticated commercial onboarding remains a separate PostgreSQL workflow.
- Added `docs/operations/bff-migration-and-rollback.md` with preconditions, Gate A–F evidence requirements, controlled cohort cutover, rollback triggers, return to the ADR 0013 browser-OIDC baseline, schema/key retention rules, and release evidence checklist.
- The cutover instructions explicitly retain existing public OIDC clients and callbacks, do not transfer BFF tokens into browser storage, do not enable `offline_access`, and do not grant broad Keycloak user-management permissions.
- Rollback retains BFF schema, encrypted records, keyring material, and pending revocation audit data; it does not attempt destructive Flyway rollback or user-wide Keycloak logout.
- No feature gate was enabled and no Keycloak realm, client, user, credential, or session was modified.
- Source implementation and migration/rollback procedure are committed. Local validation, browser acceptance, live Keycloak gates, and an executed rollback rehearsal remain deferred by the agreed sequence. ADR 0013 remains the operational baseline; Gate F is not declared passed.
- **Known production configuration blocker:** `frontend/src/environments/environment.production.ts` currently has empty Customer and Staff OIDC authority values while `bffEnabled=false`. A rollback-ready production artifact cannot be assumed until approved issuer URLs are supplied through reviewed deployment/build configuration and both legacy login flows are verified. No production issuer URL was invented or committed.

