# BFF security and operations runbook

## Current operational state

The BFF source implementation is present, but the rollout gates remain closed:

- `app.bff.enabled=false` in development and production Angular environments.
- `app.bff.provider-revocation.enabled=false` unless a separate least-privilege Keycloak permission decision is approved.
- Do not enable the BFF for users until all six deliveries, local validation, browser acceptance, live Keycloak gates and rollback acceptance are complete.
- No Keycloak realm, client, user, credential or session is changed by these source changes.

## External encryption key material

When the BFF is explicitly enabled, the backend requires two external secret values:

- `EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID`: the key identifier used for all new ciphertext.
- `EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON`: a JSON object mapping one or more key identifiers to standard Base64-encoded 32-byte AES-256 keys.

Shape only; replace the placeholder with a secret-manager value and never commit real key material:

```json
{"key-v1":"<base64-encoded-32-byte-key>"}
```

The active key identifier must exist in the JSON map. Key IDs are restricted to 1–100 ASCII letters, digits, dots, underscores or hyphens. The key ring accepts at most ten configured keys. Startup fails closed when the active key is missing, a key is malformed, or key material is not exactly 32 bytes.

The database stores ciphertext and its associated key identifier; it does not store the encryption keys. The key-ring envelope contains a format marker, envelope version and key identifier. The same external key ring must be available after every restart. Losing an old key makes ciphertext encrypted with it unrecoverable.

## Key rotation procedure

1. Generate a new independent 32-byte key in the approved secret manager.
2. Add the new key to `EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON`, retaining every old key still in use.
3. Change `EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID` to the new key ID and restart/deploy the backend with the updated secret values.
4. The scheduled key-rotation worker re-encrypts active and reauthentication-required account access/refresh token pairs under the new key. It does not call Keycloak. Database row locks, `SKIP LOCKED`, refresh-lease checks and row-version checks protect concurrent instances and refresh operations.
5. Verify that no account rows still reference the retired key:

```sql
SELECT encryption_key_id, COUNT(*)
FROM sessions.account_session
GROUP BY encryption_key_id
ORDER BY encryption_key_id;
```

6. Verify that no unexpired OIDC authorization transactions remain. Those short-lived encrypted transactions use the same key ring but are not rewritten by the account-token rotation worker:

```sql
SELECT COUNT(*)
FROM sessions.oidc_authorization_request
WHERE expires_at > now();
```

7. Remove a retired key from the secret-manager key map only after its account-row count is zero and all OIDC transactions created under it have expired and been purged. Keep keys referenced by pending provider-revocation rows until those rows are removed.

Never remove the previous key merely because the backend has restarted successfully.

## Session and transaction retention

When `app.bff.enabled=true`, the BFF scheduling configuration enables bounded maintenance workers:

- OIDC authorization transactions are purged after their configured lifetime (default five minutes).
- Expired browser sessions are processed in bounded batches using `FOR UPDATE SKIP LOCKED`.
- If both the OAuth2 client and provider-revocation gates are enabled, expired sessions are marked revoked and their accounts enter the exact-provider-session revocation queue. The revocation worker processes that queue with leases and bounded retries.
- If provider revocation is unavailable, expired browser sessions and their encrypted local account credentials are deleted. This does not terminate the Keycloak SSO session; the provider's own idle/max-session policy remains authoritative.
- Revoked browser-session rows are removed after their account rows have been deleted.

The maintenance and key-rotation workers run only when the BFF feature gate is enabled. They are safe to run on multiple application instances because claims use row locks and `SKIP LOCKED`.

## Logout and account removal behavior

- Global logout always invalidates the local browser session and clears the opaque cookie.
- When exact provider revocation is enabled, logout queues the stored provider session IDs for targeted revocation; token ciphertext is deleted only after provider-side absence is confirmed.
- When provider revocation is disabled, global logout deletes local encrypted token material immediately. The Keycloak SSO session may remain until Keycloak's own timeout.
- Individual account removal remains HTTP 503 while provider revocation is unavailable. Do not broaden Keycloak permissions to realm-wide `manage-users`/Users.manage without explicit approval.

## Browser and API security controls

- Session cookie: opaque, `HttpOnly`, `Secure`, host-only `__Host-` cookie, root path, `SameSite=Strict`.
- OIDC transaction cookie: `HttpOnly`, `Secure`, host-only `__Host-` cookie, root path, `SameSite=Lax`, short-lived and single-use.
- CSRF: Spring Security CSRF token cookie/header for state-changing cookie-authenticated requests.
- Origin: unsafe requests are checked against the configured exact frontend origin.
- CORS: explicit allowlist and credentials; never use wildcard origins with credentials.
- API binding: requests carry the server-issued context version; browser-supplied Bearer authorization is removed/rejected in BFF mode.
- Response headers: restrictive CSP, `Referrer-Policy: no-referrer`, restrictive `Permissions-Policy`, plus Spring Security's default content-type, frame and cache protections. OIDC transaction responses use `Cache-Control: no-store`.

Production must use HTTPS. Keep the secure cookie setting enabled. Prefer a same-origin reverse proxy for Angular, BFF and API routes.

## Ingress, rate limits and telemetry

The application does not implement a distributed IP rate limiter. Production ingress must apply rate limits to `/oauth2/authorization/**`, `/bff/accounts/authorize` and other authentication-start paths. Enable Keycloak brute-force protection. Do not trust forwarded client-IP headers unless the reverse proxy is explicitly configured as trusted.

Operational logs may contain aggregate cleanup/rotation counts, internal account-session identifiers and failure types. They must never contain access/refresh tokens, cookies, cookie hashes, authorization codes, PKCE verifiers, OIDC nonce/state values, ciphertext or client secrets. Alert on repeated key-rotation failures, growing old-key counts, persistent `REVOCATION_PENDING` rows, and repeated provider cooldown/reauthentication responses.

## Validation and rollout

The source-level tests cover key-ring restart/rotation, account-token re-encryption, refreshed-token active-key persistence, retention SQL, local logout fallback and provider-revocation queue behavior. They have not been executed. Local build/test is intentionally deferred until all six GitHub deliveries are complete.

Before rollout, validate the exact environment secret injection, restart recovery, key rotation, retention scheduling, ingress rate limits, cookie behavior over HTTPS, browser multi-tab acceptance, live Keycloak session isolation/revocation, and rollback. Keep all BFF and provider-revocation feature gates disabled until the corresponding acceptance gates are explicitly passed.
