# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

## Current delivery status — 2026-12-25

The frontend is implemented across the customer, inventory, administration and fulfillment workflows. The current source baseline is GitHub `main` commit `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`.

Implemented route-level experiences include:

- Public Home, customer Signup/Signin and staff Signin using separate Keycloak customer/staff OIDC configurations.
- Authenticated customer onboarding and verification return.
- Customer profile self-service.
- Active product catalog and stock availability.
- Customer order placement, order history/details, cancellation and own completion-evidence presentation.
- Inventory balance listing, opening balance and authorized adjustments, including role-restricted inactive-product metadata.
- Administrator customer review queue, detail, approval/rejection, suspension/reactivation and decision history.
- Administrator catalog product creation, editing and activation/deactivation.
- Staff processing queue, order details, start processing, fulfillment completion and completion-evidence read.

The current implementation and validation status is not the same as complete browser acceptance. User-run local evidence at the current commit:

- Backend `./mvnw -B clean verify`: 214 tests, zero failures/errors/skips, BUILD SUCCESS.
- Focused `ModuleBoundaryTest`: 14/14 passed.
- Frontend: `npm ci`; 24 Vitest files / 165 tests passed; production build passed; `npm audit --audit-level=low` reported zero vulnerabilities.
- `git diff --check` passed; local `main` was synchronized with `origin/main` and clean.

Live browser evidence already exists for customer/staff signin, public customer signup and onboarding to `PENDING_APPROVAL`, plus administrator approval, suspension and reactivation with decision history. Remaining browser/security acceptance includes verified-email and duplicate-identifier behavior; token/issuer/role and browser-storage inspection; negative cross-realm checks; customer profile/catalog/order workflows and onboarding resumption; catalog/inventory role workflows; administrator rejection and queue edge cases; live fulfillment; and the integrated accessibility/responsive regression. Stage 06 is not formally closed.

The authoritative scope and remaining acceptance criteria are in the [Stage 06 plan](../docs/roadmap/stage-06-frontend.md), [Acceptance Matrix](../docs/roadmap/acceptance-matrix.md), [execution log](../docs/roadmap/execution-log.md), and [browser evidence](../docs/roadmap/browser-acceptance-2026-12-25.md).

## Technology baseline

| Component | Version |
|---|---:|
| Node.js | 24.23.0 |
| npm | 11.21.3 |
| Angular framework | 22.3.4 |
| Angular CLI | 22.3.2 |
| Angular Build | 22.3.2 |
| Angular compiler-cli | 22.3.4 |
| TypeScript | 6.0.3 |
| RxJS | 7.8.2 |
| Vitest | 5.1.2 |
| jsdom | 31.3.0 |
| angular-auth-oidc-client | 22.0.3 |

Exact direct dependency versions are declared in `package.json`; `package-lock.json` records the resolved dependency graph.

## Requirements and installation

Use the project-scoped Node.js version from `.nvmrc`. Run from this directory:

```bash
nvm install
nvm use
node --version
npm --version
npm ci
```

Expected runtime: Node.js `v24.23.0`, npm `11.21.3`. Do not change machine-wide Node.js or Java defaults. Use `npm ci` for reproducible installs; do not use another package manager.

## Development and production

```bash
npm start
npm run build
```

The development server is available at `http://localhost:4200`. The production API origin and OIDC authorities remain unset until approved deployment endpoints are supplied; production deployment is not enabled by the local-development configuration.

## Tests and dependency audit

```bash
npx ng test --watch=false
npm audit --audit-level=low
```

The workspace uses Angular's supported unit-test builder with Vitest and jsdom. Do not use `npm test -- --run`; this workspace's test builder uses the Angular CLI command above.

## Architecture

- Angular standalone components and strict TypeScript/template checking.
- Feature-oriented route-level organization and Angular-native state.
- Vitest with jsdom for unit/component tests.
- No server-side rendering, global state framework or visual component framework.
- Frontend runs natively on Ubuntu, outside Docker. Docker Compose is reserved for PostgreSQL, Keycloak and supporting local services.
- Interface language: Brazilian Portuguese (`pt-BR`). Source code, identifiers and documentation remain in English.
- The shell provides responsive navigation, skip link, main-content landmark and route outlet. Role-filtered navigation and route guards are usability controls only; backend authorization is authoritative.

Source organization:
- `core/`: application-wide layout, authentication, API clients and HTTP composition.
- `shared/`: reusable presentation primitives and neutral placeholder page.
- `features/`: customer, inventory, administration, processing and public-home experiences.
- `environments/`: typed, non-secret environment configuration.
- `styles/`: global visual foundations and design tokens.

## Browser authentication and authorization

The Angular client uses `angular-auth-oidc-client` 22.0.3 with Authorization Code Flow + PKCE S256. Customer Signup/Signin uses the customer realm `enterprise-order-platform-customers` and client `enterprise-order-platform-customers-web`; staff Signin uses the staff realm `enterprise-order-platform` and client `enterprise-order-platform-web`. Customer and staff configurations use distinct callbacks and identity contexts. Refresh-token use and silent renewal are disabled. The library's tab-scoped `sessionStorage` behavior preserves same-tab session restoration; `localStorage` is not the approved token store. Never log or expose tokens.

Application roles are allowlisted from the OIDC UserInfo `userData$` result and `realm_access.roles`: `CUSTOMER`, `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR`, `ADMINISTRATOR`.

Current route policy:
- Public: `/`, `/auth/customer/verification-return`, `/auth/staff/callback`, `/acesso-negado`, unknown-route page.
- CUSTOMER: `/cadastro`, `/perfil`, `/meus-pedidos`.
- All four application roles: `/catalogo`, `/estoque`.
- CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR: `/pedidos`.
- FULFILLMENT_OPERATOR, ADMINISTRATOR: `/processamento`.
- ADMINISTRATOR: `/administracao/clientes`, `/administracao/catalogo`.

Route guards and menu filtering are not security boundaries. The backend validates issuer, audience, role, ownership and business transitions.

## Customer onboarding and administration — ADR 0012/0013

The public Home offers customer Signup and Signin plus staff Signin. Customer Signup invokes Keycloak native registration; after OIDC callback, the authenticated customer completes the EOP commercial profile. The backend derives issuer and subject from the validated token and creates the PostgreSQL customer/identity link in one database transaction with initial status `PENDING_APPROVAL`. An authenticated identity with no linked EOP customer is a valid resumable onboarding state. Keycloak and PostgreSQL are independent systems; no distributed transaction, Saga, provisioning through Keycloak Admin REST or manual subject entry is part of the target.

The ADMINISTRATOR customer area provides a paginated review queue, details, approve/reject, suspend/reactivate and decision history. Customer Signup must receive only CUSTOMER; no realm-wide default CUSTOMER role or broad backend `Users.manage` permission is approved.

## Scope boundaries

The frontend must not imply capabilities absent from the approved API: no customer directory/search beyond the review queue, no stock movement-history screen, no proof-file upload (only optional opaque proof reference), no payment, freight, returns, partial fulfillment, multiple warehouses or notification-delivery UI. Production identity/deployment configuration and production operational controls are separate readiness work.

## Validation log references

User-run validation logs for the current commit are stored locally under `~/.local/state/enterprise-order-platform/validation/`:
- `step-09-backend-verify-20261225-112501.log`
- `step-09-module-boundary-20261225-112359.log`
- `step-09-inventory-catalog-frontend-20261225-112945.log`

No GitHub Actions workflow was triggered for these validations.
