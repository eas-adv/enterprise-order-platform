# BFF completion plan — six sequential deliveries

- Repository: `eas-adv/enterprise-order-platform`.
- Target branch: `main` only; no feature branches.
- Implement and review each delivery in GitHub before starting the next.
- User-requested local build/test execution is deferred until all six deliveries are implemented.
- BFF feature gates remain disabled by default. No primary Keycloak changes, no `offline_access`, no destructive user/session operations, and no claim that provider gates passed without evidence.

## Delivery status

| # | Delivery | Scope | Status |
|---|---|---|---|
| 1 | BFF HTTP session API | CSRF bootstrap, authoritative session context, safe account metadata, context-version selection, local logout | Source committed; local validation deferred |
| 2 | Multi-account OIDC enrollment | Bind authorization transaction to existing browser session; add another identity without replacing the first; duplicate-principal handling | Pending |
| 3 | Provider lifecycle and authorization | Same-realm session policy, cross-realm authorization matrix, targeted account revocation, global provider logout | Pending; requires provider evidence and explicit policy decision |
| 4 | Angular BFF integration | Session bootstrap, account selector, cross-tab synchronization, stale-request rejection, direct-OIDC migration | Pending |
| 5 | Security and operations | Key management, restart recovery, cleanup, CSRF/cookie/CORS/headers, telemetry, concurrency and multi-instance readiness | Pending |
| 6 | Migration and acceptance | Signup/Signin continuity, staged cutover, regression suite, browser acceptance, rollback, ADR 0013 supersession | Pending |

## Delivery 1 — HTTP contract

- `GET /bff/csrf`: materializes and returns the Spring Security CSRF token and header metadata; does not require an authenticated browser session.
- `GET /bff/session`: returns browser session ID, active account ID, context version, expiry and non-secret account metadata. It never returns subject identifiers, token values, ciphertext or cookie material.
- `POST /bff/accounts/select`: selects a registered account using optimistic context-version control; stale requests return HTTP 409.
- `POST /bff/logout`: revokes the local BFF browser session and clears the opaque cookie. This is not provider-side Keycloak logout.
- State-changing routes remain behind the BFF CSRF and origin filters. Only the CSRF bootstrap GET is explicitly permitted without authentication.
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
