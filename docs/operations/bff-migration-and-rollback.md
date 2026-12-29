# BFF migration and rollback runbook

## Purpose and non-negotiable rollout boundary

This runbook defines the controlled cutover from the current Angular browser-OIDC baseline (ADR 0013) to the BFF capability authorized by ADR 0014, and the recovery path back to the baseline.

**This is an implementation and operations procedure, not rollout approval.** The BFF remains disabled by default. Do not execute cutover until all six source deliveries have been locally validated, the required browser and Keycloak acceptance gates have passed, deployment secrets and HTTPS ingress have been verified, and the rollback rehearsal has been approved.

The following constraints remain in force:

- Keep Customer and Staff as separate issuers, confidential BFF registrations, trust boundaries, role allowlists, and authorization policies.
- Preserve public Customer Signup, email verification, authenticated complementary onboarding, and the PostgreSQL `PENDING_APPROVAL` lifecycle. BFF migration must not turn identity registration into commercial-account activation.
- Do not remove, rename, or repurpose the existing public OIDC clients or their redirect URIs during the initial BFF rollout.
- Do not request `offline_access`, change primary Keycloak realm/client settings, grant `Users.manage`/realm-wide `manage-users`, or alter existing Keycloak users/sessions without separate explicit approval.
- Do not enable provider-side revocation until its least-privilege authorization decision and Keycloak 26.8.3 isolation evidence are accepted.
- Do not treat source commits, unit tests, or `clean verify` alone as proof of live browser/Keycloak acceptance.

## Preconditions

Record evidence for each item before scheduling a cutover:

1. The six delivery implementations are present on `main`, and the user's local validation has passed against the exact published commit.
2. Gate A: two same-realm Staff identities coexist and refresh independently without `offline_access`, or a separately approved and documented provider strategy exists.
3. Gate B: Customer/Staff coexistence and positive/negative issuer, audience, role, and resource-ownership authorization tests pass.
4. Gate C: individual account removal cannot terminate another account; global logout behavior is verified. Provider revocation remains disabled if the required Keycloak permission is not approved.
5. Gate D: browser acceptance proves cross-tab convergence, cache clearing, stale-request rejection, new-tab recovery, focus recovery, and logout behavior.
6. Gate E: keyring secret injection, restart recovery, rotation, retention, CSRF, cookies, HTTPS, headers, ingress rate limiting, logs, and multi-instance behavior are verified.
7. Gate F: the regression suite and the rollback rehearsal pass, including Customer Signup/Signin, email verification, onboarding continuation, Staff Signin, existing identities, and existing sessions.
8. The exact frontend and backend artifacts, environment values, schema migration level, and rollback owner are recorded.

If any precondition is missing, keep `bffEnabled=false` in Angular and `app.bff.enabled=false` in Spring Boot.

**Known production rollback prerequisite:** the current checked-in `frontend/src/environments/environment.production.ts` sets both `oidcCustomerAuthority` and `oidcStaffAuthority` to empty strings while `bffEnabled=false`. This source file is therefore not, by itself, a rollback-ready production configuration. Before any production build or rollback rehearsal, supply the approved Customer and Staff public issuer URLs through reviewed deployment/build configuration, verify that the resulting legacy artifact contains both correct authorities, and exercise both legacy login flows. Do not guess or hardcode production issuer URLs in this repository.

## Customer and Staff continuity requirements

The BFF deployment must retain the existing public OIDC clients while the BFF uses its separate confidential `customer-bff` and `staff-bff` registrations.

- Customer Signup continues to use the Customer issuer and the explicit signup intent (`prompt=create`); it returns through the email-verification handoff.
- After identity registration and email verification, the user authenticates and completes the separate EOP PostgreSQL customer onboarding. The business account remains `PENDING_APPROVAL` until an administrator decision.
- A later Customer Signin resumes incomplete onboarding; it must not create a duplicate identity or commercial account.
- Staff Signin and enrollment use only the Staff issuer and Staff role allowlist.
- The BFF must never infer authorization from browser-supplied username, realm, issuer, subject, role, or account metadata.
- Existing OIDC browser sessions are not migrated by copying tokens into the BFF. Users authenticate through the BFF authorization-code flow when they first enter the BFF mode.

## Controlled cutover sequence

Perform only after the preconditions above are approved.

1. Freeze unrelated authentication changes and record the current `main` commit, frontend artifact digest, backend artifact digest, active configuration, database migration version, and Keycloak client configuration snapshots (read-only; do not export secrets).
2. Verify production HTTPS, same-origin reverse proxy routing for Angular, `/bff/**`, `/api/**`, and `/oauth2/**`, exact Origin allowlist, secure host-only cookies, CSRF, CSP, and ingress rate limits.
3. Inject the approved keyring and confidential Customer/Staff client secrets through the secret manager. Never put key material or client secrets in Git, Angular assets, logs, or build arguments.
4. Deploy the backend with `app.bff.enabled=true` and `app.bff.oauth2-client.enabled=true`. Keep `app.bff.provider-revocation.enabled=false` unless its separate approval and acceptance evidence exist.
5. Verify health, startup keyring validation, database connectivity, and absence of secret/token values in logs. Do not enable browser traffic yet.
6. Build and deploy the Angular artifact with `bffEnabled=true`. Keep the previous OIDC Angular artifact available for immediate rollback. The old public OIDC clients and callback registrations remain enabled.
7. Enable traffic for the approved cohort only. Validate Customer Signup and Staff Signin separately, then verify enrollment of a second identity, account selection, business API authorization, and cross-tab behavior.
8. Monitor authentication failures, HTTP 401/403/409/5xx rates, refresh cooldowns, key-rotation backlog, retention batches, and pending provider revocations. Do not log tokens, cookies, authorization codes, state, nonce, PKCE material, ciphertext, or client secrets.
9. Expand traffic only after the cohort acceptance evidence is recorded. Do not supersede ADR 0013 or remove old clients as part of this initial cutover.

## Rollback triggers

Start rollback for any confirmed cross-identity data exposure, wrong-issuer or wrong-role authorization, stale-context request executed under a different identity, Customer Signup/onboarding regression, inability to recover the active session, material cross-tab divergence, token/key recovery failure, or sustained authentication/API failure beyond the approved service threshold.

Security incidents take precedence over preserving active BFF sessions. Stop BFF traffic immediately when identity isolation is uncertain.

## Rollback sequence to the ADR 0013 browser-OIDC baseline

1. Stop further BFF cohort expansion and route browser traffic away from the BFF frontend artifact.
2. If the BFF backend is healthy and the incident permits it, use the BFF logout operation to invalidate local browser sessions and clear the opaque cookie before switching clients. Do not claim that local logout terminates Keycloak SSO sessions.
3. Redeploy the previously validated Angular artifact with `bffEnabled=false`. This restores the existing public Customer and Staff OIDC providers and their established callbacks. Users may need to authenticate again; do not attempt to transfer BFF-held tokens into browser storage.
4. Set `app.bff.enabled=false` for the backend after the old frontend is serving. This disables BFF session endpoints and BFF-only maintenance/rotation scheduling. Keep the ordinary bearer API and the existing OIDC baseline operational.
5. Keep `app.bff.provider-revocation.enabled=false`. Do not broaden Keycloak permissions or trigger user-wide, client-wide, or realm-wide logout as a rollback shortcut.
6. Do not drop BFF tables, reverse Flyway migrations, delete encryption keys, or purge pending revocation records during immediate rollback. Preserve encrypted records and the complete keyring under restricted access until a separately reviewed cleanup decision; retain the audit trail.
7. Verify the old Customer and Staff OIDC flows, API Bearer authentication, Customer email-verification handoff, onboarding continuation, role separation, and existing business workflows.
8. Record the trigger, timestamps, deployed artifact/configuration versions, affected cohort, observed errors, session impact, and recovery evidence. Keep BFF disabled until a corrective change and a new acceptance cycle are approved.

If the BFF backend is unavailable and cannot clear its cookie, the old Angular application must still start the normal OIDC flow. The orphaned host-only BFF cookie is not an authentication credential for the legacy OIDC flow; do not copy or reinterpret it. Preserve server-side BFF records for forensic and controlled cleanup.

## Data and key-retention rules during rollback

- Keep the BFF schema and migrations in place; the legacy bearer/OIDC path must not depend on BFF tables.
- Retain all encryption keys referenced by account rows, unexpired OIDC authorization transactions, or pending provider-revocation work.
- Never remove a retired key until the documented key-rotation and retention queries prove it is no longer referenced.
- Do not delete Keycloak sessions as part of rollback unless an exact-session operation has separate approval and proven isolation.
- Any later BFF data cleanup must be a separate, reviewed maintenance change after the rollback observation window.

## Evidence record

Attach the following to the release record:

- Published `main` commit and source validation logs.
- Backend/frontend artifact digests and effective non-secret configuration.
- Keyring secret version identifiers (never key values).
- Flyway schema version before and after deployment.
- Gate A–F evidence and explicit unresolved limitations.
- Customer Signup/Signin and Staff Signin browser evidence.
- Multi-account, API authorization, cross-tab, logout, and rollback rehearsal results.
- Monitoring snapshot and incident/rollback record, if applicable.

**Current status:** implementation procedure documented; no production cutover or rollback has been executed. The BFF and provider-revocation gates remain disabled pending the acceptance evidence above.
