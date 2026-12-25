# Keycloak Multi-Realm Architecture — Phase 1 Impact Audit

- **Date:** 2026-12-22.
- **Audited repository:** `eas-adv/enterprise-order-platform`.
- **Audited branch/revision:** `main` at `d4fb7ea1302af12337d461f3529a0400349ddcfd`.
- **Status:** Phase 1 source audit completed; architecture documentation recorded. No application code, realm export, Compose configuration, database, Keycloak runtime, user, or volume was changed by this audit.
- **Decision authority:** ADR 0013, approved by the user on 2026-12-22, complements ADR 0012 and defines two application realms in one Keycloak installation.

## 1. Executive result

At the time of this Phase 1 source audit (2026-12-22), the application was single-issuer and single-realm by construction. The implementation and runtime evidence added afterward is recorded in Section 6. The existing Keycloak realm combines CUSTOMER and all staff roles, disables public registration, and contains one public OIDC client. Angular has one OIDC authority/configuration. Spring Security has one issuer, one JWK Set URI, one API audience, and a role converter that recognizes all four application roles without considering the token issuer.

The approved target is two realms in the existing Keycloak 26.8.3 installation:

- `enterprise-order-platform-customers`: customer-only identities, public registration, and realm default role CUSTOMER.
- `enterprise-order-platform`: existing realm retained for staff identities, public registration disabled, and staff roles only.
- `master`: infrastructure administration only.

This is a logical separation of identity populations. It is not equivalent to two independent Keycloak installations or independent failure domains.

The existing Identity persistence model already uses the issuer+subject pair, which is the correct principal key for multiple realms. The main impact is in realm/client provisioning, Angular OIDC configuration and flow selection, Spring Security multi-issuer validation, issuer-specific role mapping, and integrated verification.

## 2. Source-backed current-state findings

| Area | Current repository evidence | Finding |
|---|---|---|
| Keycloak topology | Root `compose.yaml` has one `keycloak` service using `quay.io/keycloak/keycloak:26.8.3`, `--import-realm`, and the existing Keycloak database | Preserve the installation and service for this increment; add a realm, not a second process |
| Realm export | `infrastructure/docker/keycloak/realm-export/enterprise-order-platform-realm.json` | One realm; `registrationAllowed=false`; CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR, ADMINISTRATOR coexist; one public client |
| Angular authority | `frontend/src/environments/environment.ts` | One `oidcAuthority` points to the existing realm |
| Angular OIDC provider | `frontend/src/app/core/auth/auth.config.ts` | One OIDC configuration/client and root callback/logout URL |
| Angular auth service | `frontend/src/app/core/auth/auth.service.ts` | One `OidcSecurityService` flow; Signup sends `prompt=create`; roles are extracted from one UserInfo stream |
| Angular routing | `frontend/src/app/app.routes.ts` and `role.guard.ts` | Route authorization is role-only UX logic; must add issuer/population awareness for correct navigation, without treating it as backend security |
| Backend configuration | `backend/src/main/resources/application-local.yml`, `application-test.yml` | One issuer URI, JWK Set URI, and API audience per profile |
| Backend decoder | `backend/src/main/java/com/easadv/enterpriseorderplatform/security/SecurityConfiguration.java` | One `NimbusJwtDecoder` and one issuer/audience validator |
| Backend role mapping | `KeycloakRealmRoleConverter.java` | Recognizes all four application roles without issuer-specific filtering |
| End-to-end test | `KeycloakEndToEndIntegrationTest.java` | One realm/client/issuer exercised by the live Keycloak-to-backend test |
| Identity persistence | Identity principal mapping and ADR 0012 | Uses validated issuer+subject; naturally supports two issuers when uniqueness and lookup retain both values |
| Customer API contract | Customer onboarding contract | CUSTOMER and ADMINISTRATOR authorization are role-based; contracts must additionally constrain the issuer population |
| Security documentation | `docs/architecture/security-architecture.md` | Describes OIDC and roles but currently describes one Keycloak authority |
| Architecture overview | `docs/architecture/overview.md` | Explicitly states one local Keycloak instance; must distinguish one installation from two realms |
| Local runtime documentation | `docs/development/local-environment.md` and `compose.yaml` | One Keycloak service and one logical Keycloak database; no need for another service in this phase |
| ADR 0012 | `docs/architecture/adr/0012-customer-identity-provisioning.md` | Contains a Java FormAction selection and Java 21/25 runtime gate; realm separation supersedes that mechanism only |

## 3. Target boundaries

| Boundary | Customer realm | Staff realm | Master realm |
|---|---|---|---|
| Application identities | Customers only | Administrators and operators only | No application users |
| Public registration | Enabled | Disabled | Not applicable |
| Application roles | CUSTOMER only | ADMINISTRATOR, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR | Keycloak infrastructure roles |
| Angular client | Dedicated customer public client | Existing staff public client retained after inventory | No Angular client |
| API audience | Customer-specific audience | Staff-specific audience | None |
| Application use | Signup, customer signin, onboarding and customer capabilities | Staff signin and operational/administrative capabilities | Infrastructure administration |

The customer realm's CUSTOMER default role applies to every identity created/imported in that realm. That is acceptable only while realm membership is exclusively customer identities. Staff, infrastructure and general-purpose machine identities must never be placed there.

## 4. Impact and implementation work packages

### 4.1 Keycloak and Compose

- Add a versioned customer-realm export with customer-only role/client/scopes, public registration, and CUSTOMER default role.
- Retain the existing staff realm, but remove CUSTOMER from its application role model and ensure public registration remains disabled after a reviewed inventory/migration.
- Keep the existing Keycloak service, image, host port, Keycloak logical database, and named PostgreSQL volume.
- Inspect effective runtime state before and after applying realm configuration. Startup import does not reconcile an already-existing realm automatically.
- Do not create a second Keycloak container or delete any volume in Phase 1.

### 4.2 Angular

- Replace the single `oidcAuthority` setting with explicit customer and staff authorities and distinct client identifiers.
- Provide separate OIDC configurations and authentication entry points.
- Customer Signup sends `prompt=create` only to the customer realm; customer Signin uses the same realm.
- Staff Signin targets only the existing staff realm.
- Use distinct callback paths and namespaced OIDC transaction storage; verify the pinned `angular-auth-oidc-client` multi-configuration API before implementation.
- Associate route/navigation policies with both allowed role and expected identity population/issuer.
- Use the OIDC library's `sessionStorage`-backed authentication session for access tokens, ID tokens, authentication results and library-managed authenticated user data, so a same-tab reload (including F5) restores authentication. Keep customer and staff configurations isolated with distinct configuration identifiers and verify the pinned library's storage-key behavior. Do not use `localStorage` or custom hybrid storage. The trade-off is that same-origin JavaScript can access the session, so XSS protections are mandatory; tab-scoped storage normally ends when the tab session closes.

### 4.3 Spring Security and API

- Replace the single static decoder with an explicitly allowlisted two-issuer authentication resolver.
- Configure trusted issuer metadata/JWKS and expected API audience independently for each issuer.
- Map CUSTOMER only from the customer issuer; map staff roles only from the staff issuer.
- Reject cross-issuer role claims, unknown issuers, wrong audiences, invalid signatures, expired tokens and malformed claims.
- Require the customer issuer for customer onboarding/profile endpoints and the staff issuer plus ADMINISTRATOR for administrative customer lifecycle endpoints.
- Preserve existing ownership checks, ACTIVE-only commercial eligibility, stateless bearer-token API, explicit CORS and deny-by-default behavior.

### 4.4 Identity, persistence and migration

- Preserve the exact `(iss, sub)` principal key. Equal `sub` values from different realms are distinct identities.
- Inventory existing Keycloak users, service accounts, clients, role mappings, sessions and EOP identity links before modifying the current realm.
- If existing customer identities are found in the staff realm, stop and prepare a separate reviewed migration plan. Do not auto-link or silently rewrite issuer values.
- No database schema migration is currently justified by the realm split alone; confirm this against the actual identity schema and constraints during implementation planning.

### 4.5 Verification

- Extend Testcontainers Keycloak setup to provision both realms and issue real tokens from each.
- Add positive and negative tests for issuer, audience, role population, endpoint restrictions, and cross-realm privilege attempts.
- Add Angular tests for flow selection, callback/config isolation, logout and route population.
- Perform browser smoke/E2E only after both realm configurations and backend trust rules are validated.
- Do not create a real customer account during early realm/provider experiments.

## 5. Documentation consistency findings

The following documents were identified as normative or status-bearing and must remain consistent with ADR 0013:

- ADR 0012 — customer journey and the superseded FormAction role-assignment mechanism.
- ADR 0007 — OIDC authentication and authorization topology.
- Architecture overview and Security Architecture.
- Roadmap Decision Register, Acceptance Matrix, Stage 06 plan, Implementation Plan and Execution Log.
- Customer Onboarding API Contract and Frontend API Integration Contract.
- Local Development Environment and Compose/Keycloak operating guidance.
- README identity baseline.

The Phase 1 documentation increment records the architecture and the source-backed impact inventory. Implementation status remains pending until the relevant code, realm configuration and tests are published and locally validated.

## 6. Explicit non-goals for Phase 1

- No second Keycloak installation or container.
- No change to Keycloak image/version or Java runtime.
- No realm JSON or Compose runtime change.
- No user, role, client, session, credential, database or volume deletion.
- No backend or Angular implementation.
- No real signup or customer account creation.
- No automatic migration or identity auto-linking.
- No claim of production readiness or end-to-end acceptance.

## 7. Phase 1 exit criteria

- [x] Current single-realm/single-issuer architecture inspected in source.
- [x] Existing Keycloak, Angular, backend, identity persistence, API and test impact points identified.
- [x] Two-realm target and security invariants recorded in ADR 0013.
- [x] Runtime/identity migration safeguards and implementation work packages documented.
- [x] Dependent normative and status documents reconciled in ADR 0007, ADR 0012, Architecture Overview, Security Architecture, README, Local Development Environment, Decision Register, Acceptance Matrix, Stage 06 plan, Frontend API Integration Contract, Implementation Plan, and Execution Log.
- [ ] User/local validation of the documentation-only commit and clean synchronized checkout.

The remaining unchecked items are documentation propagation and local repository validation; they are not evidence of application implementation.

## 5. Implementation status — 2026-12-24

The first two-realm application integration increment is now present on `main`; local compilation, tests and runtime acceptance are still pending.

- Angular registers explicit OIDC configurations `customer` and `staff`, uses `checkAuthMultiple()` during application initialization, and routes Signup exclusively to the customer client with `prompt=create`.
- The customer callback remains the already-registered root URL. The staff callback uses `/auth/staff/callback`, covered by the existing staff client's local wildcard redirect URI. The OIDC library matches callback state to the corresponding configuration.
- API clients declare an explicit `customer` or `staff` identity through `API_AUTH_IDENTITY`. The bearer interceptor fails closed when a request has no identity context; it never falls back to the first OIDC configuration.
- Spring Security now resolves only the two fixed issuers through an explicit issuer-to-authentication-manager allowlist. Each decoder has its own JWK Set URI, issuer validator, API audience validator and role allowlist. The customer converter grants CUSTOMER only; the staff converter grants staff roles only.
- Local/test profiles now expose separate customer and staff issuer, JWK Set and audience properties. The configured defaults match the two already-provisioned local realms and clients.
- Added unit coverage for realm-specific role filtering, untrusted issuer rejection, API identity context and customer/staff entry-point selection. Full Maven/Angular validation and live Keycloak-to-API acceptance remain outstanding.

## 6. Runtime and browser acceptance update — 2026-12-25

The implementation has advanced beyond the 2026-12-24 source-audit status above. The following evidence is now available:

- Angular source contains distinct `customer` and `staff` OIDC configurations. Customer Signup reuses the customer configuration and overrides its authorization redirect to `/auth/customer/verification-return`; customer Signin uses the root callback; staff Signin uses `/auth/staff/callback`.
- Spring Security source resolves only the two configured issuers through a fixed issuer-to-authentication-manager allowlist. Each issuer has a dedicated JWK Set URI, issuer/audience validation and role allowlist. Customer authority is restricted to CUSTOMER; staff authority is restricted to staff roles.
- The user-run frontend validation on `main` commit `9958d3cb4b2e192e9092cd2dc445933975490544` passed 152 tests across 22 files, production build, dependency audit (0 vulnerabilities) and `git diff --check`.
- User-observed live browser flows succeeded for staff signin, customer signin, public customer signup, authenticated onboarding to `PENDING_APPROVAL`, and staff administrator approval, suspension and reactivation. The decision history retained all three events.
- No duplicate OIDC configuration warning or browser-console error was reported during the described flows.

This is positive browser/runtime evidence and supersedes the earlier statement that all live acceptance remained pending. It does not close the required security matrix: wrong-issuer and cross-realm denial, exact token claim inspection, verified-email enforcement, duplicate-registration behavior, logout/session-isolation edge cases, and full dual-realm Testcontainers integration remain to be verified. The browser report is [here](../roadmap/browser-acceptance-2026-12-25.md).

No GitHub Actions workflow was triggered.