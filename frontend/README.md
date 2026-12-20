# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

The Angular workspace, responsive application shell, Portuguese navigation, OIDC login/logout integration, role-aware routing and shared typed API integration are implemented. Browser authentication uses Keycloak Authorization Code + PKCE through `angular-auth-oidc-client`; the accepted OIDC session uses the library's tab-scoped `sessionStorage` behavior. Steps 01–04 and 06–07 are accepted; Step 05 signin is accepted while the approved public signup extension remains pending. Step 08 (customer experience) remains in progress: customer profile self-service, active product/availability browsing, order placement, order history/details, customer-requested cancellation and customer completion-evidence presentation are implemented on `main`; live CUSTOMER API/browser workflows remain pending. The existing Step 10 administrator manual-subject provisioning/status page is a transitional implementation, not the approved target. Its 110-test/build/audit evidence at `36e7ebe700a8b2334d29b6f6a7da3181af9ab5cc` is historical and does not validate the new workflow. The approved target adds public Keycloak signup/signin, resumable authenticated customer-profile completion, and an ADMINISTRATOR-only paginated review/approval experience. Signup, onboarding APIs, customer review endpoints and approval UI remain pending implementation and acceptance. Steps 09 and 11 remain pending.

The authoritative scope, architecture, execution sequence and acceptance criteria are documented in the [Stage 06 — Angular Frontend plan](../docs/roadmap/stage-06-frontend.md).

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

Exact direct dependency versions are declared in `package.json`. The committed `package-lock.json` records the complete resolved dependency graph.

## Requirements

Use the project-scoped Node.js version declared in `.nvmrc`.

```bash
nvm install
nvm use
node --version
npm --version
```

Expected runtime:
- Node.js `v24.23.0`
- npm `11.21.3`

Do not change the machine-wide Node.js or Java defaults.

## Installation

Run commands from this directory:

```bash
npm ci
```

Use `npm ci` for reproducible installations. Do not use a different package manager.

## Development server

```bash
npm start
```

The development server is available at `http://localhost:4200`.

## Production build

```bash
npm run build
```

## Development build

```bash
npm run watch
```

## Tests

```bash
npm test -- --no-watch --no-progress
```

The workspace uses Angular's supported unit-test builder with Vitest and jsdom.

The latest accepted authentication/authorization increment (commit `c03f886`) passed 37 Vitest tests across 5 files; the production build and `git diff --check` also passed. Browser checks confirmed CUSTOMER navigation, denial of unauthenticated access to `/processamento`, logout behavior and session restoration after F5. Automated role-guard tests cover all four application roles; live browser role coverage is explicitly limited to CUSTOMER and unauthenticated flows. These tests do not establish shared API-client or business-workflow coverage.

## Dependency security audit

```bash
npm audit
```

Review dependency advisories before introducing or upgrading packages.

## Architecture guidelines

- Angular standalone components and strict TypeScript/template checking.
- Feature-oriented application organization.
- Angular-native state for the initial implementation.
- Vitest with jsdom for unit/component tests.
- No server-side rendering, global state framework or visual component framework in this stage.
- The frontend runs natively on Ubuntu, outside Docker.
- Docker Compose is reserved for PostgreSQL and Keycloak; do not introduce a containerized frontend runtime.

## Application architecture

The source tree separates:
- `core/`: application-wide layout and technical composition.
- `shared/`: reusable presentation primitives and neutral placeholder pages.
- `features/`: route-level business areas, introduced as implementation progresses.
- `environments/`: typed, non-secret environment configuration.
- `styles/`: global visual foundations and design tokens.

The application shell provides a responsive navigation frame, a skip link, a main-content landmark and route outlet. Navigation entries are filtered by allowlisted roles obtained from the OIDC library's UserInfo (`userData$`) result. Route guards and menu filtering are UX controls only; the backend remains the authoritative authorization boundary.

Feature route placeholders explicitly state that their workflows are not yet enabled. They do not call the backend, display fabricated business data or imply that an operation is available.

The interface language is Brazilian Portuguese (`pt-BR`). Source code, identifiers and repository documentation remain in English.

### Environment configuration

Development uses `http://localhost:8080` as the API origin, matching the backend's local default. Production configuration deliberately leaves the API origin empty until a deployment origin is approved. No secrets or tokens belong in these files. The environment value is only a configuration foundation; the shared HTTP client is Step 07.

## Browser authentication and authorization — Steps 05–06

The browser client is `enterprise-order-platform-web`, a public Keycloak client using Authorization Code Flow with PKCE S256. The Angular integration uses `angular-auth-oidc-client` 22.0.3. The accepted implementation relies on the library's default tab-scoped `sessionStorage` behavior for the OIDC session, which preserves authentication across a same-tab reload (F5) without using `localStorage`. This supersedes the earlier custom `HybridSecurityStorage` experiment and its memory-only-token policy; the custom adapter is not part of the current implementation. Refresh-token use and silent renewal are disabled. Because same-origin JavaScript can access `sessionStorage`, XSS prevention remains a required security control; never log or expose tokens.

The OIDC client uses the public Keycloak client `enterprise-order-platform-web`, issuer `http://localhost:8081/realms/enterprise-order-platform`, scopes `openid profile email`, Authorization Code + PKCE S256, no client secret and no Direct Access Grants. The committed realm export includes the built-in `basic` default client scope and the standard OIDC subject mapper.

The `AuthService` derives allowlisted application roles (`CUSTOMER`, `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR`, `ADMINISTRATOR`) from the OIDC library's UserInfo `userData$` result and `realm_access.roles`. Current route policy:
- `/perfil`: CUSTOMER.
- `/catalogo` and `/estoque`: all four application roles.
- `/pedidos`: CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR.
- `/processamento`: FULFILLMENT_OPERATOR, ADMINISTRATOR.
- `/administracao/clientes`: ADMINISTRATOR.
- `/` and `/acesso-negado`: public.

The latest accepted increment passed 37 frontend tests across 5 files, production build and `git diff --check`. Browser validation confirmed CUSTOMER navigation (Início, Meu perfil, Catálogo, Estoque and Pedidos; no Processamento), logout to the unauthenticated landing state, denial of unauthenticated `/processamento` with redirect to `/acesso-negado`, and preservation of the authenticated session after F5. Other role-specific browser sessions have not been claimed; automated guard tests cover all four roles. No GitHub Actions workflow was triggered.

The production OIDC authority and API origin remain unset pending approved deployment endpoints. Production deployment is blocked until both are configured.

## Customer onboarding and administration — approved target architecture

[ADR 0012 — Self-Service Identity Registration and Customer Account Approval](../docs/architecture/adr/0012-customer-identity-provisioning.md) defines the target.

- The public home page offers Create account and Sign in.
- Create account redirects to Keycloak's native registration flow; Sign in uses OIDC Authorization Code + PKCE. Keycloak owns credentials, configured identity-identifier uniqueness, email verification and authentication.
- After authentication, the customer completes the EOP commercial profile. Angular sends the access token as a bearer token; the backend derives issuer+subject from the validated token.
- If no customer is linked, profile completion creates the customer and Identity mapping in one PostgreSQL transaction with PENDING_APPROVAL status. The user can resume after interruption by signing in again.
- An unlinked identity is valid and does not require cleanup. The backend does not provision Keycloak users through Admin REST, and the flow has no Saga/reconciliation scheduler.
- `/administracao/clientes` remains ADMINISTRATOR-only but becomes a paginated review queue with details, approve/reject, suspend/reactivate and audit. Target backend endpoints are not yet implemented.
- The Keycloak registration flow must assign only CUSTOMER using a restricted Keycloak 26.8.3 mechanism. This is an implementation gate; no global CUSTOMER default or backend Users.manage privilege is permitted.

The current manual-subject page/API remain transitional until replaced. Do not represent their historical validation as evidence for the approved target.
