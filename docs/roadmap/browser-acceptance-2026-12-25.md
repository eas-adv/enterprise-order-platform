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
