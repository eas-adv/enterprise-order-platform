# Browser Acceptance Evidence — 2026-12-25

- **Repository baseline:** GitHub `main` at `9958d3cb4b2e192e9092cd2dc445933975490544` before this documentation update.
- **Environment:** local development; Angular at `http://localhost:4200`, Spring Boot API and local Keycloak installation; browser execution reported by the user.
- **Evidence type:** user-observed manual browser smoke/acceptance. This report records the observed workflow only; it does not replace automated tests, token inspection, security-negative tests, or a production security assessment.
- **Privacy:** no customer tax identifier, email, account UUID, credentials, tokens, or session material is recorded here.

## Observed results

1. Unauthenticated home page loaded without browser-console errors or duplicate OIDC configuration warnings.
2. Staff sign-in completed through the staff Keycloak realm. The application returned to the home page, recognized the authenticated session, and displayed the operational/administrative navigation including Customer Administration.
3. Customer sign-in completed through the customer Keycloak realm. The application returned to the home page and displayed customer navigation, including Signup/registration completion, profile, catalog, inventory, and customer order entries. No browser-console errors were reported.
4. Public customer registration was completed for a disposable development test identity. The browser returned authenticated to the customer registration/onboarding page and displayed **Aguardando aprovação** / **Recebemos seus dados**. This is positive live evidence that the Keycloak customer registration callback and complementary EOP onboarding path reached the pending state.
5. An administrator opened the customer administration route and inspected the created account. The detail view showed the account as **Ativo** after approval and recorded an approval event with administrator actor and timestamp.
6. The administrator suspended the account. The detail view showed **Suspenso** and the history contained the approval and suspension events.
7. The administrator reactivated the account. The detail view showed **Ativo** and the history contained approval, suspension, and reactivation events in chronological order.

## Acceptance interpretation

- **Verified by this manual run:** successful staff and customer browser sign-in; successful customer self-registration and authenticated onboarding to pending approval; positive administrator review/approval; positive suspension and reactivation; visible decision-history persistence; role-appropriate navigation in the two observed sessions; absence of the previously reported duplicate OIDC configuration warning.
- **Not established by this run:** email-verification enforcement and duplicate-identifier feedback; exact token role/issuer claims; browser storage contents and same-tab reload behavior for both issuers; logout/callback edge cases and cross-tab isolation; cross-realm negative authorization; rejection workflow; onboarding interruption/resumption and retry/outage behavior; customer catalog/order workflows; inventory maintenance; fulfillment; responsive/accessibility regression; full integrated regression.
- The queue displayed **Nenhum cliente encontrado para o filtro selecionado** while the selected customer's detail remained open and showed the successful lifecycle decisions. This report does not infer a queue refresh/filter defect or claim queue pagination/search acceptance from that observation.
- The test customer is development data. Its personal details are intentionally omitted.

## Automated validation context

The manual browser observations above were reported against the application before the subsequent catalog/inventory and frontend validation increments; they must not be interpreted as browser acceptance of features not exercised in that run.

**Subsequent automated validation (2026-12-25):** at GitHub `main` commit `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`, the user ran backend `./mvnw -B clean verify` (214 tests, zero failures/errors/skips, BUILD SUCCESS), focused `ModuleBoundaryTest` (14/14), and frontend `npm ci`, 165 tests across 24 files, Angular production build and `npm audit --audit-level=low` (zero vulnerabilities). `git diff --check` passed; local `main` was synchronized and clean. Logs: `step-09-backend-verify-20261225-112501.log`, `step-09-module-boundary-20261225-112359.log` and `step-09-inventory-catalog-frontend-20261225-112945.log`. These automated results do not extend the manual browser scope above and do not constitute the integrated Stage 06 acceptance matrix.

No GitHub Actions workflow was triggered.

## Subsequent OIDC native session-storage validation — 2026-12-25

After the frontend storage implementation was reconciled with ADR 0007/ADR 0013, the user completed a second browser verification against the native `angular-auth-oidc-client` storage implementation on GitHub `main` commit `b560e00227da221f64dca04b6607b22aa7d7bc11`.

Observed and user-confirmed:

1. Staff login and authenticated application navigation behaved as expected.
2. A same-tab F5 reload preserved the authenticated session.
3. OIDC state was held in `sessionStorage`; `localStorage` remained empty. No token values or session secrets were collected.
4. Logout ended the authenticated application session as expected.

The user also ran the frontend validation at this commit: `npm ci --no-audit --no-fund`, 24 Vitest files / 165 tests passed, and `npm run build` completed successfully. The log was `step-05-oidc-native-storage-20261225-125802.log`.

**Acceptance interpretation:** native OIDC session storage, same-tab reload persistence, absence of localStorage persistence, and logout behavior are now verified by user-reported browser evidence. This does not close ST-06-05 or the two-realm acceptance as a whole. Duplicate-registration feedback, live verified-email registration enforcement, exact live token claims, cross-realm negative API authorization, callback/session isolation edge cases, and live INVENTORY_OPERATOR/FULFILLMENT_OPERATOR sessions remain open. The browser result does not claim a production security assessment.

## Subsequent effective Keycloak runtime and live API authorization audit — 2026-12-25

This read-only audit was performed after the browser and native session-storage checks above. It used the running local Keycloak and backend; no realm, client, user, credential, database, volume, or application configuration was changed.

### Effective runtime configuration

- The customer realm was enabled, with public registration and email verification enabled. Its effective default composite role included CUSTOMER.
- The staff realm was enabled, with public registration disabled. Its default composite role excluded CUSTOMER; the staff application roles were ADMINISTRATOR, INVENTORY_OPERATOR, and FULFILLMENT_OPERATOR.
- The inspected customer identities were segregated in the customer realm and had CUSTOMER. The inspected admin, fulfillment, and inventory identities were in the staff realm and had only their respective staff roles.
- Both public OIDC clients passed all 12 scripted checks, including Authorization Code/Standard Flow, PKCE S256, no Implicit Flow, no Direct Access Grants, no service accounts, localhost redirect/web origin, and their own API audience mapper.
- The versioned realm exports set Authorization Services disabled. The corresponding runtime authorization-resource endpoints returned HTTP 404, consistent with no Authorization Services resource server being configured.

### Actual Keycloak-issued token claims

The two already-authenticated browser sessions supplied current access tokens. Their decoded identity-bound claims matched the intended trust boundaries:

| Claim | Customer session | Staff session |
|---|---|---|
| Issuer | Customer realm | Staff realm |
| Audience | Customer API | Staff API |
| Authorized party | Customer web client | Staff web client |
| Realm role | CUSTOMER | ADMINISTRATOR |

The customer token also reported `email_verified: true`. Bearer tokens and personal profile claims are deliberately excluded from this report.

### Live API authorization matrix

The real tokens were sent to the running Spring Boot backend. All four requests produced the expected status:

| Principal | Endpoint | Expected | Actual |
|---|---|---:|---:|
| CUSTOMER | `GET /api/customers/me/onboarding` | 200 | 200 |
| CUSTOMER | `GET /api/admin/customers` | 403 | 403 |
| ADMINISTRATOR | `GET /api/admin/customers` | 200 | 200 |
| ADMINISTRATOR | `GET /api/customers/me/onboarding` | 403 | 403 |

The administrative endpoint returned an empty page (`totalElements: 0`), consistent with the queue state at the time. Successful backend acceptance of both bearer tokens also exercised the configured JWT issuer, signature/JWKS, time-claim, and audience validation.

The initial combined run had a transcription error in the staff token and returned 401 for its two staff requests; those results were not treated as authorization evidence. The staff token was then retested using the exact original token, and both expected results (200 and 403) passed.

### Automated dual-realm integration

The user-run `KeycloakEndToEndIntegrationTest` completed with 3 tests, 0 failures, 0 errors, and 0 skipped. It uses Keycloak-issued tokens from both realms and verifies the positive and cross-realm-denial endpoint paths. Log: `cross-realm-business-endpoints-20261225-141113.log`.

### Evidence logs

- `keycloak-effective-realm-inspection-20261225-141642.log`
- `keycloak-default-roles-inspection-20261225-141748.log`
- `keycloak-oidc-clients-complete-inspection-20261225-142027.log`
- `keycloak-authorization-services-audit-20261225-142116.log`
- `keycloak-current-realm-identities-20261225-142242.log`
- `cross-realm-business-endpoints-20261225-141113.log`
- `keycloak-live-cross-realm-authorization-20261225-144413.log`
- `keycloak-live-staff-token-retest-20261225-144455.log`

**Acceptance boundary:** the live matrix establishes the tested real-token endpoint/role combinations. It does not establish every endpoint, deliberately forged role claims, unknown issuers, wrong audiences, invalid signatures, expired tokens, every browser callback/logout edge case, or production security readiness. No runtime or persistent Keycloak state was changed.


## Subsequent customer registration UX acceptance — 2026-12-25

The user continued the manual browser checks against the customer-only Keycloak 26.8.3 registration theme. The following results are based on the exact rendered page content reported by the user; no credentials, email addresses, tokens or account secrets were collected.

1. **Simultaneous duplicate username and email:** the page displayed the generic message, "We could not complete registration with the information provided. If you already have an account, sign in or recover access." No field-specific duplicate message appeared. The Username, Email, First name and Last name fields remained available. The password-recovery link and one standard Back to Login link were present.
2. **Username-only duplicate:** the same generic message appeared without disclosing that the username was already registered. The registration form and navigation links remained available.
3. **Email-only duplicate:** the same generic message appeared without disclosing that the email was already associated with an account. The registration form and navigation links remained available.
4. **Empty required fields:** submitting the empty form displayed the ordinary field-level validation messages: "Please specify username.", "Please specify email.", and "Please specify this field." for both First name and Last name. Thus, the generic anti-enumeration feedback did not suppress ordinary required-field validation.
5. **Forgot Password? navigation:** following the link opened "Forgot Your Password?" in realm `enterprise-order-platform-customers`, client `enterprise-order-platform-customers-web`. The page offered a Username or email field and explained that reset instructions would be sent. The form was not submitted and no reset was initiated.
6. **Back to Login navigation:** following the link opened "Sign in to your account" in the same customer realm/client, with Username or email and Password fields, plus Forgot Password? and New user? Register links. No login was performed.

**Acceptance interpretation:** the customer registration UX is browser-verified for both-duplicate, username-only and email-only cases; non-enumerating feedback is consistent across all three. Ordinary required-field validation and the recovery/sign-in navigation destinations are also verified. These results supersede the earlier statements in this report that duplicate feedback and recovery/login navigation had not yet been exercised. They do not close ST-06-05: callback/session-isolation edge cases and live INVENTORY_OPERATOR/FULFILLMENT_OPERATOR sessions remain outstanding. Onboarding interruption/resumption/retry/outage, complete lifecycle negative authorization, remaining Stage 06 business workflows, and integrated browser/accessibility/responsive regression also remain open. Stage 06 is not closed.
