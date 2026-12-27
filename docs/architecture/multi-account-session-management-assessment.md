# Multi-Account Browser Session Management — Architecture Assessment

- **Status:** Accepted BFF direction; incremental implementation authorized in the existing project, with security gates enforced during implementation and before rollout.
- **Date:** 2026-12-26.
- **Scope:** Multiple customer/staff identities in one browser profile, one globally active identity across all tabs, OIDC session lifecycle, and the Angular/Spring Security/Keycloak integration.
- **Decision authority:** On 2026-12-26, the user approved the global multi-account behavior and BFF direction, then authorized direct construction, correction, and testing in this repository. Work proceeds incrementally on `main`; no new standalone disposable POC environments are to be created. Security gates remain mandatory and cannot be waived.
- **Related decisions:** ADR 0012 (customer self-registration and commercial-account approval); ADR 0013 (customer/staff realm separation and current OIDC integration); accepted ADR 0014 (global multi-account BFF; incremental implementation authorized).

## 1. Approved product behavior

The application must provide an account switcher similar to multi-account consumer applications:

1. A browser profile may have multiple separately authenticated EOP accounts, including multiple staff users from the staff realm and customer users from the customer realm.
2. Exactly one account is active for the browser profile at a time.
3. Switching the active account in any EOP tab changes the active identity for every EOP tab in that browser profile.
4. A newly opened EOP tab discovers the current global active account and renders the matching application context.
5. The active identity determines the dashboard, navigation, route eligibility, user-facing data context, and identity used for API requests.
6. Switching accounts is explicit. No tab may silently replace the identity in another tab.
7. Separate browser profiles and private/incognito contexts have independent account collections and active identities.

This is a browser-profile-wide application session, not a claim that browser tabs or Keycloak SSO cookies are independently authenticated.

## 2. Current implementation facts

Repository inspection on 2026-12-26, at `main` commit `c03582414664045f599829230019af763bea4e02`, found:

- Angular 22.3.4 and `angular-auth-oidc-client` 22.0.3.
- Two OIDC configurations only: `customer` and `staff`. They represent two issuers/realms, not individual user accounts. All staff users share the single `staff` configuration.
- Both configurations use Authorization Code flow. The current browser clients are public clients; the frontend performs the OIDC flow.
- `silentRenew` and `useRefreshToken` are disabled.
- The OIDC library owns browser token and transaction state. The current accepted storage policy uses its `sessionStorage`-backed browser storage and prohibits `localStorage`, custom hybrid storage, and application-managed token copies.
- API requests declare a customer or staff identity context. The bearer interceptor obtains a token from the corresponding OIDC configuration and fails closed when the request has no identity context.
- Spring Security is a stateless JWT Resource Server. It accepts only the two configured issuers, validates issuer/signature/time claims and issuer-specific API audience, and maps only the roles allowed for that issuer.
- CSRF is currently disabled, Spring Security uses `SessionCreationPolicy.STATELESS`, and CORS does not allow credentials. This is appropriate to the current explicit bearer-token API model and is not sufficient as-is for cookie-authenticated browser requests.
- ADR 0013's current browser-session policy describes tab-scoped storage and a tab-oriented identity model. That policy must be superseded only after a new technical decision is explicitly approved.

The current `AuthService` can observe customer and staff configuration authentication separately, but it cannot represent two simultaneously authenticated users of the same realm: all staff accounts use the same `staff` configuration and its one library-managed authentication state.

## 3. Keycloak behavior relevant to the reported issue

The Keycloak 26.5.7 Server Administration Guide documents that authentication pages opened in multiple tabs create authentication sub-sessions. When authentication succeeds in one tab, Keycloak's login-page JavaScript restarts authentication in other tabs; those flows typically complete using the newly established browser SSO session. The guide identifies `prompt=login` as an exception to the automatic re-authentication behavior.

This explains why multiple independent Angular `sessionStorage` areas do not guarantee independent Keycloak login identities across tabs. Tab-scoped storage and browser-wide SSO are separate mechanisms.

The guide also documents user-session management, refresh/session timeouts, revocation, and RP-initiated/front-channel/back-channel logout. These facilities do not, by themselves, establish that the EOP can safely retain and refresh multiple distinct user sessions from the same realm after another user has authenticated in the same browser. That behavior must be tested against the exact pinned Keycloak 26.8.3 runtime before approval.

Reference: [Keycloak 26.5.7 Server Administration Guide — Authentication in more browser tabs](https://www.keycloak.org/docs/26.5.7/server_admin/#_authentication-sessions).

## 4. Candidate architecture: same-origin Backend for Frontend (BFF)

The leading candidate is to move OAuth/OIDC protocol handling and token custody from Angular to a server-side BFF capability in the existing Spring Boot application. This is a candidate, not an accepted implementation decision.

The BFF pattern is described in RFC 10017 (OAuth 2.0 for Browser-Based Applications, August 2026): the BFF acts as a confidential OAuth client, keeps access/refresh tokens associated with a cookie-based server session, and attaches the appropriate access token to requests forwarded to the resource server. The RFC also permits the BFF and resource server to be hosted together, allowing the backend to handle its own protected resources without a separate network hop.

References:
- [RFC 10017 — Section 6.1, Backend for Frontend](https://www.rfc-editor.org/rfc/rfc10017.html#section-6.1).
- [RFC 10017 — Section 6.1.3.3, CSRF protections](https://www.rfc-editor.org/rfc/rfc10017.html#section-6.1.3.3).

### 4.1 Browser session and account registry

- The browser receives one opaque, unpredictable application-session cookie. It contains no user claims, access token, refresh token, account identifier, or other authorization data.
- The cookie is `HttpOnly`, `Secure`, host-only (no `Domain` attribute), and uses an explicitly reviewed `SameSite` policy. Production must use HTTPS.
- The server-side browser-session record contains an account registry and one `activeAccountId`. The browser cannot choose an issuer, subject, role, or token by submitting arbitrary identity data.
- Each account entry is keyed by a server-generated opaque identifier and is bound server-side to the exact validated principal pair `(iss, sub)`, client/realm, and the corresponding token set.
- The display name and roles returned to Angular are derived from validated identity/token claims. They are display metadata only; authorization is never based on the dropdown or browser-supplied role values.
- A new tab calls a session-context endpoint and obtains the current active-account metadata from the server. The server is the source of truth.
- `BroadcastChannel` may announce that the active-account version changed. Messages contain only a non-secret version/event identifier; never tokens, authorization codes, PKCE verifiers, session cookies, or credentials. Tabs re-read the authoritative server context on notification, focus/visibility change, and after a stale-context response.

### 4.2 OIDC account enrollment

- The BFF initiates Authorization Code + PKCE and receives the callback server-side.
- The BFF uses separate confidential OIDC clients for the customer and staff realms. Client credentials remain server-side in environment/secret management; no secret is shipped to Angular.
- PKCE remains required even for confidential clients. Standard Flow remains enabled; Direct Access Grants, Implicit Flow, service accounts, and unnecessary scopes remain disabled.
- Adding an account must force an explicit authentication interaction (initial candidate: `prompt=login`) so the browser's existing Keycloak SSO cookie does not silently authenticate the currently active identity again.
- The callback must validate state, nonce, PKCE, issuer, audience/client, signature, time claims, and the expected realm boundary. The BFF derives `(iss, sub)` from the validated ID/access token and rejects an account enrollment that does not match the initiated realm/client.
- If the same `(iss, sub)` is already present in the browser registry, the application should avoid duplicate entries and offer to activate the existing account.
- The existing public Angular clients must not be converted or deleted until a migration plan covers signup, callbacks, redirects, audience mappers, existing sessions, and rollback.

### 4.3 Token custody and API authorization

- Access tokens and refresh tokens remain server-side only. They are never returned to Angular, stored in browser storage, included in URLs, or sent through cross-tab messages.
- Token material must be encrypted at rest using a managed key/envelope-encryption strategy. Plaintext tokens must not be written to logs, traces, database diagnostics, or ordinary application session attributes without a reviewed protection mechanism.
- The initial candidate is ordinary Keycloak refresh tokens associated with normal online user sessions, with rotation/reuse handling and explicit idle/max session timeouts. Do not request `offline_access` or create offline sessions unless a separately reviewed requirement proves they are necessary.
- The BFF selects the active account's token set from the server-side session and validates the resulting access token through the existing issuer-specific JWT decoder/validators before business authorization. Existing issuer, audience, role allowlists, customer ownership, and ACTIVE commercial-account checks remain authoritative.
- The backend must never accept a browser-supplied `activeAccountId`, username, role, issuer, or subject as proof of identity. The active account is selected only from the server-side session registry.
- A switch increments a server-side context version. Each API request is bound to the version observed by its tab. If the global active identity changed before the request is accepted, the server rejects the stale request with a defined conflict/authentication response rather than executing it under the newly selected account. In-flight requests are cancelled in the frontend where possible; the backend remains the final guard.
- Preserve the exact issuer/subject identity boundary. Equal usernames or equal subject strings from different realms are not the same principal.

### 4.4 Cross-tab behavior

- Server-side `activeAccountId` is global for the opaque browser session cookie, so all tabs share one active identity by construction.
- A switch request is an atomic server-side operation that validates the target account is registered and its session is still usable, then updates the active account and increments the context version.
- The initiating tab updates from the response. Other tabs receive a non-secret notification and re-fetch the context. They discard identity-scoped caches, cancel stale requests, re-evaluate route eligibility, and reload the appropriate dashboard data.
- A newly opened tab does not infer identity from a copied `sessionStorage`; it obtains the active context from the BFF.
- The server session and cookie are scoped to one browser profile/origin. Separate browser profiles and private contexts remain independent.

### 4.5 Logout and lifecycle

The following are distinct operations and must not be conflated:

1. **Switch active account:** change only the server-side active account; retain other valid registered account sessions.
2. **Remove one account:** revoke/terminate that account's token/session as supported by the provider, remove its server-side token material, and select a safe remaining account or leave the browser session unauthenticated.
3. **Sign out all accounts:** revoke/terminate every registered account session where supported, clear token material, invalidate the browser session, and expire the application cookie.
4. **Provider-side logout/revocation:** an administrator or user may terminate a Keycloak session independently. The BFF must detect failed refresh/validation and remove or mark that account as requiring authentication.

The precise Keycloak logout/revocation sequence for one inactive account must not accidentally terminate another account's active browser SSO session. This is a mandatory proof-of-concept gate, not an assumed capability.

### 4.6 CSRF, CORS, and deployment

- Cookie-authenticated API requests require explicit CSRF defenses. Keeping the current `csrf.disable()` configuration is not acceptable for the BFF.
- Prefer serving Angular and the BFF/API on one origin (including a development reverse proxy) to avoid cross-origin credential cookies and simplify the trust boundary.
- If cross-origin deployment remains necessary, use an exact origin allowlist, credentialed CORS only for that origin, and a separately reviewed CSRF design. Wildcard origins are prohibited.
- Use an anti-CSRF token/custom request header for state-changing requests, validate Origin/Referer as appropriate, and retain restrictive SameSite cookie policy. CORS alone must not be treated as a complete CSRF defense.
- Restrict all BFF destinations and routes. Do not build an open proxy or accept arbitrary target URLs.
- Keep rate limiting, audit actor attribution, security headers, CSP, and privacy/logging restrictions.

## 5. Critical proof-of-concept gates

No production or local runtime configuration should change until these gates pass against the exact Keycloak 26.8.3 image and the intended BFF client configuration.

### Gate A — Multiple users in the same realm

1. Authenticate staff account A through the BFF and retain its access/refresh token pair server-side.
2. Start adding staff account B in the same browser profile with `prompt=login`; explicitly authenticate B.
3. Verify the BFF stores B as a separate account and retains A's token/session record.
4. Refresh A's token after B has authenticated; validate the returned access token still has A's `iss`, `sub`, staff client/audience, and roles.
5. Refresh B's token and validate the equivalent claims for B.
6. Repeat in reverse order and with a third staff identity.

**Pass condition:** authenticating or refreshing B never changes A's token principal, and vice versa.

### Gate B — Cross-realm accounts

1. Enroll a CUSTOMER identity and a staff identity in the same browser session.
2. Refresh each independently.
3. Confirm customer/staff audience and role allowlists remain intact.
4. Confirm a CUSTOMER token cannot invoke staff operations and a staff token cannot invoke customer onboarding operations.

### Gate C — Logout/revocation isolation

1. Remove an inactive account while another account is active.
2. Verify the removed account can no longer be refreshed or used.
3. Verify the remaining account can still refresh and access permitted endpoints.
4. Test provider-side logout/revocation and Keycloak session expiration.
5. Test global logout across both realms.

**Pass condition:** account-specific logout cannot invalidate or silently replace another retained account; global logout removes all EOP access.

### Gate D — Global browser context

1. Open multiple independent tabs under the same browser profile.
2. Switch the active account from one tab.
3. Verify all tabs converge on the new server-reported active identity.
4. Start a write request in one tab while another switches identity; verify stale context is rejected and never executed as the new principal.
5. Open a new tab and verify it loads the current global identity.
6. Verify separate browser profiles remain independent.

### Gate E — Security controls

Verify state/nonce/PKCE and callback replay resistance, confidential-client secret isolation, encrypted token storage, cookie flags, CSRF defenses, exact CORS behavior, session fixation protection, brute-force/reauth policy, token refresh rotation/reuse handling, and no sensitive values in logs or telemetry.

## 6. Executed POC evidence — 2026-12-26

A disposable proof of concept was executed against the exact Keycloak `26.8.3` image, using isolated realms, confidential clients, users, PostgreSQL storage, and a local Python BFF harness. The POC environment was removed after testing; its containers, volume, network, harness process, and temporary directory were verified absent. The pre-existing EOP environment was not modified.

The harness stored token sets in process memory only and was a functional experiment, not a production-ready BFF. The evidence below establishes behavior of the tested flow, not production security, durability, or scalability.

### 6.1 Results

| Scenario | Observed result | Assessment |
|---|---|---|
| Two Staff identities in the same realm | Both accounts were retained in one application session after adding `offline_access`; each had a separate offline session. | Passed with the tested offline-token flow. |
| Customer and Staff identities | One Customer and Staff identities coexisted in the same application session across the two issuers. | Passed for the tested cross-realm scenario. |
| Global active identity | Selecting an account changed the server-held active identity; refresh and newly opened tabs observed the selected identity. | Passed in the harness. |
| Already-open tabs | A different tab did not update its rendered context until refreshed. | Not passed; automatic cross-tab notification and re-fetch remain required. |
| Same-realm refresh isolation | Without `offline_access`, authenticating Staff B caused Staff A's regular Keycloak session to disappear; A's online refresh failed with `invalid_grant` / `Session not active`. With `offline_access`, A and B each retained an offline session, and A refreshed successfully after B logged in. | The tested `offline_access` flow passed. This does not establish that offline sessions are the only or preferred production design. |
| Remove inactive A while B is active | The harness removed A from its local account registry; B remained active and refreshed successfully afterward. | Local removal and B continuity passed. |
| Revoke A's provider session | The revocation endpoint returned success, but the Keycloak Admin API still reported one offline session for A. B had two offline sessions, consistent with repeated test logins. | **Not proven; Gate C remains open.** A successful RFC 7009 response alone is not evidence that the intended Keycloak offline session was terminated. |
| UserInfo roles | The realm-role mapper needed `userinfo.token.claim=true` for `realm_access.roles` to appear in UserInfo. After the mapper change in the disposable realms, the expected business roles appeared. | Confirmed in the POC. Auxiliary roles such as `offline_access`, `uma_authorization`, and `default-roles-*` must not be treated as EOP business permissions. |

### 6.2 Interpretation and limitations

- `offline_access` solved the tested same-realm coexistence and refresh scenario. It also creates offline-session lifecycle, expiry, revocation, and operational responsibilities. Its use in production requires an explicit security and product decision; it must not be inferred automatically from this experiment.
- The removal endpoint proved only that the harness removed A from its own registry and that B remained usable. It did not prove provider-side revocation. The remaining offline session for A means account-specific logout/revocation is still an unresolved architecture gate.
- The observed count of two offline sessions for B shows that repeated logins in the experiment accumulated provider sessions. The POC did not establish a safe way to identify and revoke exactly one intended offline session without affecting other sessions.
- The harness held tokens only in process memory. It did not prove encrypted durable storage, multi-instance behavior, restart recovery, production cookie settings, CSRF defenses, or complete authorization integration.
- The cross-tab behavior was globally consistent after a page refresh, but already-open tabs did not automatically converge. The planned non-secret `BroadcastChannel` notification and authoritative server-context re-fetch remain necessary.
- The disposable environment was fully cleaned up after the experiment. The cleanup verification reported zero POC containers, volumes, and networks; the POC directory was absent. Pre-existing `eop-keycloak-export` containers were left untouched.

### 6.3 Gate status after the POC

| Gate | Status | Remaining work |
|---|---|---|
| A — Multiple users in the same realm | **Passed with `offline_access` in the disposable harness** | Decide whether the production design should use offline sessions; define rotation, expiry, revocation, and session limits. |
| B — Cross-realm accounts | **Partially passed** | Complete authorization-negative tests and production integration validation. |
| C — Logout/revocation isolation | **Not passed / unresolved** | Prove targeted provider-side revocation of one inactive account while another remains usable; test global logout. |
| D — Global browser context | **Partially passed** | Implement and test automatic synchronization of already-open tabs and stale-request rejection. |
| E — Security controls | **Not validated for production** | Prove durable encrypted token custody, cookie/CSRF/CORS controls, callback protections, concurrency, and operational controls. |

## 7. Impact on current EOP architecture

If the BFF candidate is approved, the following areas require coordinated design and migration:

- Keycloak: create/review confidential BFF clients for each realm, secret rotation/injection, redirect URIs, PKCE, audiences, logout/revocation behavior, and realm session policies. Preserve the two-realm trust boundary and customer-only registration behavior.
- Backend: add server-side browser/account session management, OAuth authorization-code callbacks, token vault and encryption, refresh/revocation lifecycle, session/context endpoints, cookie authentication, CSRF defenses, and integration with the existing JWT validators and role/ownership checks.
- Angular: replace direct browser OIDC/token handling with BFF session APIs; add account selector; synchronize tabs; handle global context versions, stale requests, route/menu transitions, and identity-scoped caches.
- API contracts: remove per-request customer/staff token selection from the browser; retain issuer-specific server-side authentication and business authorization.
- Operations: provide shared session storage for multi-instance deployment, encryption-key management, cleanup/TTL, monitoring without secrets, and backup/restore policies for session data.
- Tests: add end-to-end tests for multi-account same-realm sessions, cross-realm sessions, account-specific logout, global logout, tab synchronization, race conditions, and all existing backend issuer/audience/role/ownership controls.

The backend can potentially host the BFF and the protected API in the existing Spring Boot application; a separate microservice is not inherently required. The final deployment topology and session store are not decided here.

## 8. Alternatives considered

### A. Keep browser OIDC with one global account

This is simpler, but does not satisfy the approved multiple-account selector requirement. A shared global active-account marker cannot safely create independent token sets for multiple users of the same realm when the frontend has only one `staff` OIDC configuration.

### B. Multiple Angular OIDC configurations and browser storage namespaces

This does not solve the same-realm problem by itself. `configId` distinguishes OIDC configurations, not arbitrary user accounts. It also leaves tokens accessible to browser JavaScript and requires careful handling of Keycloak's shared SSO behavior. Do not add dynamic per-user OIDC configs or custom token storage without a separate security review.

### C. Separate browser profiles

This remains a safe operational workaround for simultaneous distinct users, but does not satisfy the requested in-application account switcher within one browser profile.

### D. BFF with a single active account and multiple server-side account sessions

This best matches the approved product behavior and keeps OAuth tokens out of the browser. It introduces server-side session/token lifecycle, cookie/CSRF, secret management, and Keycloak multi-session proof-of-concept work. It is the recommended candidate for a technical spike, not yet an accepted architecture.

## 9. Recommendation and implementation decision

The disposable POC has been executed and fully cleaned up. Its evidence is retained as implementation input; it will not be repeated in another standalone environment. It established that the tested BFF harness could maintain multiple same-realm and cross-realm account records and that the tested Staff accounts refreshed independently when `offline_access` was requested. This does not authorize production `offline_access`.

The POC did **not** prove account-specific Keycloak offline-session revocation. The successful revocation-endpoint response did not remove the offline session visible through the Keycloak Admin API. The Keycloak 26.8.3 Admin API documentation identifies a candidate sequence to list offline sessions for a specific user/client and delete one identified session with `isOffline=true`; session-ID correlation, least-privilege permissions, and provider behavior remain unproven. Automatic synchronization of already-open tabs and production-grade token persistence/security were also not validated.

The user has now authorized incremental implementation and testing directly in this repository. Accordingly:

1. Continue from the existing POC evidence; do not create another standalone disposable environment.
2. Build the BFF capability in the existing Spring Boot application and integrate Angular incrementally, preserving the current OIDC flow until migration is ready.
3. Keep unresolved capabilities disabled or fail closed. In particular, account removal must not be enabled until targeted provider-side revocation is proven by automated integration tests; an HTTP 2xx response alone is insufficient.
4. Implement and test cookie/CSRF, encrypted durable token custody, session concurrency, global active-account versioning, cross-tab convergence, stale-request rejection, issuer/audience/role isolation, and global logout within the project workflow.
5. Do not modify or revoke sessions for existing users, change primary Keycloak realm/client settings, enable `offline_access`, or alter existing customer data without a separately scoped operational approval.
6. Keep ADR 0013's current browser OIDC flow operational until the BFF migration, regression suite, and rollback path are validated. Supersede its browser-session policy only as part of that controlled migration.

The implementation may proceed while gates are being addressed, but no unproven behavior may be represented as complete or enabled for normal use. Record test evidence, unresolved risks, and rollout decisions in the ADR and roadmap as work progresses.
