# ADR 0013 — Customer and Staff Identity Realm Separation

- **Status:** Accepted — explicitly approved by the user on 2026-12-22.
- **Date:** 2026-12-22.
- **Scope:** Keycloak realm topology, customer self-registration, staff authentication, token trust boundaries, and application integration.
- **Related decisions:** ADR 0007 (OIDC authentication and authorization), ADR 0011 (local runtime topology), ADR 0012 (self-service customer identity registration and commercial-account approval).
- **Supersedes:** The single-realm identity topology and the Keycloak FormAction role-assignment mechanism selected in ADR 0012. All other customer onboarding, account ownership, approval, transaction, and privacy decisions in ADR 0012 remain in force.

## Context

At the time ADR 0013 was approved (2026-12-22), the local Keycloak 26.8.3 installation contained one application realm, `enterprise-order-platform`. The two-realm implementation and later acceptance evidence are recorded in the implementation notes below. Its realm export declares the CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR, and ADMINISTRATOR roles together, disables public registration, and contains one public OIDC client. Angular configures one OIDC authority. Spring Security configures one issuer, one JWK Set URI, and one API audience. The backend role converter recognizes all four roles without an issuer-specific role allowlist.

ADR 0012 originally selected a registration FormAction to grant CUSTOMER only during public registration. Runtime compatibility was blocked because the approved official Keycloak 26.8.3 image uses Java 21 while the project Java baseline is 25. The user approved separating customer and staff identities into distinct realms as the architecture that removes this role-assignment coupling.

## Decision

Use **one Keycloak 26.8.3 installation with two application realms** for the current MVP:

1. **Customer realm:** `enterprise-order-platform-customers`.
2. **Staff realm:** retain the existing `enterprise-order-platform` realm for administrative and operational identities.

The Keycloak `master` realm remains reserved for infrastructure administration and is not an application login realm.

### Customer realm

- Dedicated exclusively to EOP customer identities.
- Public self-registration enabled.
- Realm default role `CUSTOMER` assigned to identities created in this realm.
- No staff application roles (`ADMINISTRATOR`, `INVENTORY_OPERATOR`, or `FULFILLMENT_OPERATOR`) exist or are mapped to customer clients.
- No staff, infrastructure, or general-purpose technical identities may be created in this realm. Any future machine identity must use a separately reviewed trust design.
- Use a dedicated public OIDC client, provisionally `enterprise-order-platform-customers-web`.
- Use a customer-specific API audience, provisionally `enterprise-order-platform-customers-api`.
- Keep the realm's registration and credential policies, redirect URIs, web origins, scopes, and token claims explicitly configured and least-privileged.

The CUSTOMER default role is safe only because this realm is an exclusive customer identity boundary. It intentionally applies to every identity created or imported into this realm; therefore, realm membership itself must remain restricted to customer identities. Do not copy this default role to the staff realm.

### Staff realm

- Retain the existing realm name and existing staff OIDC client identifier `enterprise-order-platform-web`, subject to migration inventory and compatibility checks.
- Public self-registration remains disabled.
- Contains only the application staff roles `ADMINISTRATOR`, `INVENTORY_OPERATOR`, and `FULFILLMENT_OPERATOR`.
- CUSTOMER is not a staff-realm role and must not be granted to staff identities.
- Use a staff-specific API audience, provisionally `enterprise-order-platform-staff-api`.
- Staff identities are provisioned through a controlled administrative process. The application must not expose public staff registration.

### Installation and persistence boundary

Both application realms initially run in the existing Keycloak 26.8.3 process and use the existing Keycloak logical database. The existing Compose service, image, host port, and PostgreSQL named volume are preserved. This is logical identity isolation, not independent infrastructure fault isolation.

The current PostgreSQL server continues to host separate logical databases for EOP and Keycloak. The application database remains the source of truth for customer commercial profiles, identity links, approval state, and audit. Keycloak remains the source of truth for credentials, authentication, and identity lifecycle.

Two independent Keycloak installations, independent Keycloak databases, separate network boundaries, and separate operational lifecycles are a future hardening option, not part of this implementation increment. Revisit only when operational risk, availability, compliance, or threat-model evidence justifies the additional cost.

## Token trust and authorization invariants

1. The backend accepts tokens only from the two exact configured application issuers. It must not dynamically trust arbitrary issuers or use unbounded issuer discovery.
2. Each issuer has its own trusted discovery/JWKS configuration and expected API audience.
3. The customer issuer may yield only `ROLE_CUSTOMER` application authority. The staff issuer may yield only the three staff authorities.
4. A role claim from the wrong issuer, a token with the wrong audience, an unknown issuer, invalid signature, expired token, or malformed claims is rejected.
5. Authorization combines issuer-specific role mapping with existing method-level authorization, customer ownership, and PostgreSQL commercial-account state. A CUSTOMER token is not evidence of an ACTIVE customer account.
6. Onboarding accepts only a validated customer-realm principal. Administrative customer lifecycle endpoints accept only a validated staff-realm ADMINISTRATOR principal.
7. Identity ownership remains the exact validated `(iss, sub)` pair. Never auto-link by email, username, CPF, CNPJ, name, or profile similarity.
8. Angular route guards remain UX controls only; backend enforcement is authoritative.
9. The browser continues to use Authorization Code + PKCE S256. It must not receive Keycloak administrative credentials or call the Admin REST API.
10. Customer and staff authentication configurations, callbacks, logout handling, and browser transaction state must not accidentally reuse or cross-complete each other's OIDC transactions.

## Browser authentication session storage policy

- Use the pinned `angular-auth-oidc-client` default browser storage backed by `sessionStorage` for the complete OIDC-managed authentication session: access tokens, ID tokens, authentication results, and authenticated user data managed by the library. The intent is to preserve authentication after a same-tab page reload, including F5.
- `sessionStorage` is tab- and origin-scoped. It is not a cross-tab shared session store and normally ends when the tab's browser session is closed. Do not use `localStorage` or a custom hybrid storage implementation.
- Give customer and staff OIDC configurations distinct, explicit configuration identifiers. Verify against the pinned library version that storage keys and authentication operations are isolated by configuration; never allow one issuer's callback, tokens, logout or user data to be reused by the other configuration.
- Let the OIDC library own PKCE transaction state and cleanup. Do not duplicate tokens or authenticated user data into custom storage, logs, URLs or application-managed persistence.
- This is an explicit usability/security trade-off: browser `sessionStorage` is accessible to same-origin JavaScript, so a successful XSS attack can expose the stored session. Apply safe Angular rendering, avoid unsafe DOM/script injection, keep dependencies patched, enforce an appropriate Content Security Policy, and test the production security headers. No browser storage choice substitutes for XSS prevention.
- Refresh tokens and silent renewal remain disabled. The application must not persist passwords, Keycloak administrative credentials, client secrets, or commercial profile data as part of this OIDC storage decision.

## Application integration direction

- Implemented on `main`: Angular exposes separate customer and staff entry points and OIDC configurations with explicit IDs `customer` and `staff`. Customer Signup sends `prompt=create` only to the customer issuer and overrides the authorization redirect to `/auth/customer/verification-return`; normal customer Signin uses the root URL; staff Signin targets the staff issuer and returns through `/auth/staff/callback`. The customer Signup callback override reuses the customer configuration and OIDC transaction store rather than registering a duplicate configuration. Callback processing correlates OIDC state with the matching configuration.
- Implemented on `main`: API clients attach an explicit `customer` or `staff` identity context. The bearer interceptor fails closed when the context is absent and never chooses the first configuration implicitly.
- Implemented on `main`: Spring Security uses a fixed issuer-to-authentication-manager allowlist. Each issuer has its own JWK Set URI, issuer validation, audience validation and role converter. CUSTOMER is granted only for the customer issuer; staff roles only for the staff issuer.
- The identity mapping schema already identifies principals by issuer and subject. Preserve that model; do not collapse subjects across realms or treat equal subject strings as the same identity.
- API error behavior remains fail-closed and must not disclose identity existence.

The implementation uses the pinned `angular-auth-oidc-client` 22.0.3 multi-configuration API and Spring Security's `JwtIssuerAuthenticationManagerResolver`. The 2026-12-25 frontend validation, effective Keycloak runtime inspection, dual-realm Testcontainers tests, and positive/negative live API authorization checks are recorded below. Forged opposite-realm role claims are now covered by a passing Keycloak-issued-token integration test. Unknown-issuer, wrong-audience, invalid-signature and expiry rejection have dedicated automated coverage; remaining browser callback/session-isolation and broader endpoint checks are tracked separately.

## Implementation evidence update — 2026-12-25

- The user-run frontend validation on GitHub main commit `9958d3cb4b2e192e9092cd2dc445933975490544` passed 152 tests across 22 files, Angular production build, dependency audit with zero vulnerabilities, and `git diff --check`.
- The user reported successful browser signin through both staff and customer entry points, with role-appropriate navigation and no duplicate OIDC configuration warning.
- The user completed public customer registration and authenticated EOP onboarding; the application displayed `PENDING_APPROVAL`.
- The user then completed staff ADMINISTRATOR review/approval, suspension and reactivation. The detail view showed the expected states and retained the three decision events with actor/time.
- Source inspection confirms Spring Security uses a fixed two-issuer authentication-manager allowlist, issuer-specific JWK Set URI/audience validation and issuer-specific role allowlists. Angular uses explicit customer/staff API identity contexts and role extraction scoped to the corresponding authenticated configuration.
- These observations are positive acceptance evidence only. They do not establish wrong-issuer/cross-realm denial, exact live token claims, verified-email enforcement, duplicate-registration feedback, all callback/logout/session-isolation cases, or the complete dual-realm Testcontainers matrix. Those remain required verification items.

See [2026-12-25 browser acceptance evidence](../../roadmap/browser-acceptance-2026-12-25.md) and [Phase 1 impact audit](../keycloak-multi-realm-impact-audit.md).
## Live dual-realm verification — 2026-12-25

The following additional evidence was collected against the running local Keycloak 26.8.3 installation and Spring Boot API. It supplements, rather than replaces, automated and browser acceptance evidence.

- **Effective realm configuration:** the customer realm was enabled with public registration and email verification enabled; its effective default composite role included CUSTOMER. The staff realm was enabled with public registration disabled; its default composite role did not include CUSTOMER. The staff application roles were ADMINISTRATOR, INVENTORY_OPERATOR, and FULFILLMENT_OPERATOR. The master realm was used only for infrastructure administration.
- **Identity segregation:** the inspected customer realm contained five development customer identities and no staff identities; the staff realm contained the admin, fulfillment, and inventory identities and no customer identities. All inspected identities were enabled. Customer identities had CUSTOMER; staff identities had only their respective staff application role.
- **OIDC clients:** both customer and staff public clients passed all 12 scripted configuration checks: enabled OIDC public client, Standard Flow enabled, Implicit Flow and Direct Access Grants disabled, service accounts disabled, least-privilege full-scope setting, localhost redirect/web origin, PKCE S256, and the correct realm-specific API audience mapper. The versioned exports explicitly set `authorizationServicesEnabled: false`; the Admin REST authorization-resource endpoints returned 404, consistent with no Authorization Services resource server being configured.
- **Real token claims:** access tokens obtained through the already-authenticated customer and staff browser sessions had the expected issuer, audience, authorized party (`azp`), and realm role: customer issuer/client/audience with CUSTOMER; staff issuer/client/audience with ADMINISTRATOR. The customer token also had `email_verified: true`. Bearer values and personal profile claims are intentionally not recorded.
- **Live API authorization matrix:** using those Keycloak-issued tokens against the running backend, `customer.test05` received HTTP 200 from `GET /api/customers/me/onboarding` and HTTP 403 from `GET /api/admin/customers`; the staff `admin` received HTTP 200 from `GET /api/admin/customers` and HTTP 403 from `GET /api/customers/me/onboarding`. The administrative queue response was an empty page (`totalElements: 0`), consistent with the current queue state. The backend's successful acceptance of the tokens also exercised its configured issuer, signature/JWKS, time-claim, and audience validation.
- **Evidence logs:** `keycloak-effective-realm-inspection-20261225-141642.log`, `keycloak-default-roles-inspection-20261225-141748.log`, `keycloak-oidc-clients-complete-inspection-20261225-142027.log`, `keycloak-authorization-services-audit-20261225-142116.log`, `keycloak-current-realm-identities-20261225-142242.log`, `cross-realm-business-endpoints-20261225-141113.log`, `keycloak-live-cross-realm-authorization-20261225-144413.log`, and `keycloak-live-staff-token-retest-20261225-144455.log`.
- **Automated dual-realm integration:** the user also ran `KeycloakEndToEndIntegrationTest` with 3 tests, 0 failures, 0 errors, and 0 skipped. The test uses Keycloak-issued tokens from both realms and verifies the corresponding positive and cross-realm-denial endpoint paths. Log: `cross-realm-business-endpoints-20261225-141113.log`.

**Acceptance boundary:** the live four-request matrix proves the tested endpoint/role combinations for the unmodified real tokens. The additional automated test described below separately proves that opposite-realm role claims embedded in valid Keycloak-issued tokens are filtered and do not authorize the opposite business endpoint. Dedicated automated tests cover unknown issuers, wrong audiences, invalid signatures and expired tokens. This evidence does not cover every API endpoint, every administrator lifecycle mutation, all callback/logout combinations, or production security readiness. No live Keycloak realm, user, credential, database, volume, or application runtime configuration was changed.
## Migration and rollout safeguards

1. Inventory current realm users, service accounts, role mappings, clients, redirect URIs, and any existing EOP identity links before changing or removing roles. Do not assume the realm contains no users merely because the committed export omits users.
2. Preserve the existing staff realm and its client identifiers where possible. Do not delete the realm, users, sessions, clients, credentials, or PostgreSQL volumes.
3. Determine whether any existing customer identities are in the current realm. If found, prepare an explicit, reviewed migration plan; never auto-link by email or tax identifier and never silently change an identity's issuer.
4. Treat `(iss, sub)` as a new principal after moving an identity to another realm. Any migration of identity links requires an explicit trusted mapping and audit; a subject copied to a new realm is not automatically the same principal.
5. Keycloak startup import is not a general-purpose reconciliation mechanism for an already-existing realm. Validate the effective runtime configuration and use a controlled, documented update procedure; do not assume editing an import JSON and restarting applies changes to an existing realm.
6. Do not use destructive clean-start instructions, named-volume deletion, broad Admin REST privileges, direct access grants, or insecure temporary role assignment as shortcuts.
7. Keep public registration disabled in the existing staff realm throughout the migration.

## Required verification

- Both realm issuer metadata and JWKS endpoints resolve to the expected realm-specific values.
- Customer registration is enabled only in the customer realm; staff registration remains disabled.
- A customer-realm identity receives CUSTOMER and no staff role.
- A staff-realm identity receives only its assigned staff role(s) and never CUSTOMER.
- The backend accepts customer tokens only for customer-authorized operations and staff tokens only for staff-authorized operations. **Verified:** the four positive/negative live endpoint combinations and corresponding dual-realm Testcontainers integration paths described above.
- Unknown issuer, wrong audience, invalid signature and expired token must be rejected. **Verified by dedicated resolver, audience-validator and JWT decoder tests.** Rejection of malformed-claim variants beyond the covered validation cases remains a separate hardening item.
- Customer onboarding rejects a staff-realm token even when the valid staff-realm token contains an additional CUSTOMER role claim. **Verified by the 2026-12-25 Testcontainers integration test:** the token maps only to staff authorities and receives HTTP 403 from the customer onboarding endpoint.
- The administrator customer queue rejects a customer-realm token even when the valid customer-realm token contains an additional ADMINISTRATOR role claim. **Verified by the 2026-12-25 Testcontainers integration test:** the token maps only to CUSTOMER and receives HTTP 403 from `GET /api/admin/customers`. Negative authorization of every administrator lifecycle mutation route remains part of broader endpoint coverage.
- Existing `(iss, sub)` identity mapping and ACTIVE-only commercial eligibility remain enforced.
- Browser tests prove distinct customer Signup/Signin and staff Signin flows, callbacks, logout, and route access without cross-session confusion.
- Testcontainers integration uses both realms and real Keycloak-issued tokens. No real customer account is created during early infrastructure or role-assignment experiments.

## Consequences

**Benefits**
- Public customer registration cannot assign staff roles by realm default configuration.
- Customer and staff issuer, client, audience, role, and authentication boundaries become explicit.
- The Java 21 versus Java 25 FormAction compatibility blocker is removed from the selected role-assignment path; no custom provider is required for CUSTOMER assignment.
- Existing staff realm identity infrastructure can be retained while customer registration is isolated.

**Costs and limitations**
- Angular must support two OIDC configurations and clear login intent.
- Spring Security must validate multiple explicitly trusted issuers and enforce issuer-specific roles/audiences.
- More realm/client configuration and integration tests are required.
- One Keycloak installation remains a shared availability and compromise boundary.
- Realm separation does not replace backend authorization, customer ownership checks, account approval, or operational hardening.

## Revisit conditions

Revisit the single-installation deployment if a documented threat model, compliance obligation, availability target, or operational requirement demands independent Keycloak processes, databases, networks, or administrative control planes. Do not introduce a second installation solely to claim stronger security without defining and validating the additional isolation boundary.


## Forged cross-realm role-claim verification — 2026-12-25

The user synchronized GitHub `main` to `b3f2b3185b4a9dca5929a6cd58253aedf0f069f0` and ran `./mvnw -B -Dtest=KeycloakEndToEndIntegrationTest test` from `backend/` with JDK 25. The test passed: 3 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`; final validation marker `VALIDATION=PASS`.

The test adds an opposite-realm application role to each ephemeral Keycloak fixture and exposes it in the issued token. A customer-realm token containing CUSTOMER and ADMINISTRATOR receives only `ROLE_CUSTOMER`; it succeeds on customer onboarding and receives 403 from the administrator queue. A staff-realm token containing ADMINISTRATOR and CUSTOMER receives only `ROLE_ADMINISTRATOR`; it succeeds on the administrator queue and receives 403 from customer onboarding. This demonstrates issuer-scoped role conversion against valid tokens issued by the real Keycloak 26.8.3 Testcontainers instance, not merely a unit-test JWT mock.

The added role assignments are confined to ephemeral Testcontainers realm imports. No live realm, real user, credential, database, volume, runtime setting or production source was changed. This evidence does not claim denial across every administrator mutation endpoint or complete browser/production security acceptance. Log: `~/.local/state/enterprise-order-platform/validation/cross-realm-forged-roles-20261225-154318.log`.
