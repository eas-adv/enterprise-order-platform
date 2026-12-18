# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

This workspace provides the Angular toolchain and the initial application foundation. The application shell, Portuguese navigation, feature route skeleton, shared placeholder page, responsive layout, design tokens and environment configuration are implemented in Step 04. Step 05 is implementing browser OIDC with Keycloak Authorization Code + PKCE and volatile in-memory token storage. Role-aware navigation and guards remain Step 06; shared API behavior remains Step 07.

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

The development server is available at:

`http://localhost:4200`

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

The Step 04 baseline has 2 Vitest files and 4 passing tests. Step 05 adds focused tests for volatile OIDC storage; the current browser login/callback/logout flow is not yet locally validated. These tests do not establish role authorization or API coverage.

## Dependency security audit

```bash
npm audit
```

Review dependency advisories before introducing or upgrading packages.

## Architecture guidelines

- Angular standalone components.
- TypeScript strict mode.
- Angular strict template checking.
- Feature-oriented application organization.
- Angular-native state for the initial implementation.
- Vitest with jsdom for unit/component tests.
- No server-side rendering in this stage.
- No global state framework or visual component framework in the initial baseline.
- Browser OIDC and API integration are implemented in their designated Stage 06 steps.

## Application architecture

The source tree separates:
- `core/`: application-wide layout and technical composition.
- `shared/`: reusable presentation primitives and neutral placeholder pages.
- `features/`: route-level business areas, introduced as implementation progresses.
- `environments/`: typed, non-secret environment configuration.
- `styles/`: global visual foundations and design tokens.

The application shell provides a responsive navigation frame, a skip link, a main-content landmark and route outlet. The visible navigation is a structural scaffold only; it is not role-filtered and must not be interpreted as authorization. Role-aware navigation and route guards belong to Step 06, after OIDC is accepted in Step 05.

Feature route placeholders explicitly state that their workflows are not yet enabled. They do not call the backend, display fabricated business data or imply that an operation is available.

The interface language is Brazilian Portuguese (`pt-BR`). Source code, identifiers and repository documentation remain in English.

### Environment configuration

Development uses `http://localhost:8080` as the API origin, matching the backend's local default. Production configuration deliberately leaves the API origin empty until a deployment origin is approved. No secrets or tokens belong in these files. The environment value is only a configuration foundation; no HTTP client or API integration is implemented in Step 04.

## Runtime and infrastructure boundary

The frontend runs natively on Ubuntu, outside Docker.

Docker Compose is reserved for the project's local infrastructure dependencies, PostgreSQL and Keycloak. Do not introduce a containerized frontend runtime.


## Browser authentication — Step 05

The browser client is `enterprise-order-platform-web`, a public Keycloak client using Authorization Code Flow with PKCE S256. The Angular integration uses `angular-auth-oidc-client` 22.0.3 and a custom `HybridSecurityStorage` implementation. Only the OIDC transaction fields `authStateControl`, `authNonce`, `codeVerifier`, `storageCodeFlowInProgress` and `authWellKnownEndPoints` are temporarily stored in a namespaced `sessionStorage` entry so the same-tab Authorization Code + PKCE callback can complete after the identity-provider redirect. Access tokens, ID tokens, authentication results and user data remain in memory only. No token is stored in `sessionStorage` or `localStorage`; refresh tokens and silent renewal are disabled. A page reload does not restore the authenticated application state: a new authentication flow is required.

The local Keycloak realm export includes the built-in `basic` default client scope, matching the backend integration-test realm fixture and supplying the standard OIDC subject mapper. Do not add client secrets or enable Direct Access Grants.

Step 05 is not accepted until the lockfile is regenerated, clean installation/build/tests and dependency audit pass, and a real browser login/callback/logout plus browser-storage inspection are evidenced. An authenticated API request is also required by the Stage 06 acceptance plan; it must be demonstrated without introducing the shared API client/interceptor reserved for Step 07.

The production OIDC authority and API origin are intentionally unset pending approved deployment endpoints. Production deployment is blocked until both are configured.
