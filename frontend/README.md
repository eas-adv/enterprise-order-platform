# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

The Angular workspace, responsive application shell, Portuguese navigation, OIDC login/logout integration and role-aware route/navigation foundation are implemented. Browser authentication uses Keycloak Authorization Code + PKCE through `angular-auth-oidc-client`; the accepted OIDC session uses the library's tab-scoped `sessionStorage` behavior. Steps 05 and 06 are accepted. Shared API behavior is the next step (Step 07); business pages remain placeholders until their respective vertical slices are implemented.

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

The latest accepted authentication/authorization increment (commit `c03f886`) passed 37 Vitest tests across 5 files, and the production build succeeded. Browser checks confirmed CUSTOMER navigation, denied unauthenticated access to `/processamento`, logout behavior and session restoration after F5. The automated role-guard suite covers all four application roles; live browser role coverage is explicitly limited to the CUSTOMER and unauthenticated flows. These tests do not establish shared API-client or business-workflow coverage.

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

The application shell provides a responsive navigation frame, a skip link, a main-content landmark and route outlet. Navigation entries are filtered by allowlisted roles obtained from the OIDC library's UserInfo (`userData# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

The Angular workspace, responsive application shell, Portuguese navigation, OIDC login/logout integration and role-aware route/navigation foundation are implemented. Browser authentication uses Keycloak Authorization Code + PKCE through `angular-auth-oidc-client`; the accepted OIDC session uses the library's tab-scoped `sessionStorage` behavior. Steps 05 and 06 are accepted. Shared API behavior is the next step (Step 07); business pages remain placeholders until their respective vertical slices are implemented.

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

The latest accepted authentication/authorization increment (commit `c03f886`) passed 37 Vitest tests across 5 files, and the production build succeeded. Browser checks confirmed CUSTOMER navigation, denied unauthenticated access to `/processamento`, logout behavior and session restoration after F5. The automated role-guard suite covers all four application roles; live browser role coverage is explicitly limited to the CUSTOMER and unauthenticated flows. These tests do not establish shared API-client or business-workflow coverage.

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

) result. Route guards and menu filtering are UX controls only; the backend remains the authoritative authorization boundary.

Feature route placeholders explicitly state that their workflows are not yet enabled. They do not call the backend, display fabricated business data or imply that an operation is available.

The interface language is Brazilian Portuguese (`pt-BR`). Source code, identifiers and repository documentation remain in English.

### Environment configuration

Development uses `http://localhost:8080` as the API origin, matching the backend's local default. Production configuration deliberately leaves the API origin empty until a deployment origin is approved. No secrets or tokens belong in these files. The environment value is only a configuration foundation; no HTTP client or API integration is implemented in Step 04.

## Runtime and infrastructure boundary

The frontend runs natively on Ubuntu, outside Docker.

Docker Compose is reserved for the project's local infrastructure dependencies, PostgreSQL and Keycloak. Do not introduce a containerized frontend runtime.


## Browser authentication and authorization — Steps 05–06

The browser client is `enterprise-order-platform-web`, a public Keycloak client using Authorization Code Flow with PKCE S256. The Angular integration uses `angular-auth-oidc-client` 22.0.3. The accepted implementation relies on the library's default tab-scoped `sessionStorage` behavior for the OIDC session, which preserves authentication across a same-tab reload (F5) without using `localStorage`. This supersedes the earlier custom `HybridSecurityStorage` experiment and its memory-only-token policy; the custom adapter is not part of the current implementation. Refresh-token use and silent renewal are disabled. Because same-origin JavaScript can access `sessionStorage`, XSS prevention remains a required security control; never log or expose tokens.

The OIDC client uses the public Keycloak client `enterprise-order-platform-web`, issuer `http://localhost:8081/realms/enterprise-order-platform`, scopes `openid profile email`, Authorization Code + PKCE S256, no client secret and no Direct Access Grants. The committed realm export includes the built-in `basic` default client scope and the standard OIDC subject mapper.

The `AuthService` derives allowlisted application roles (`CUSTOMER`, `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR`, `ADMINISTRATOR`) from the OIDC library's UserInfo `userData# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

The Angular workspace, responsive application shell, Portuguese navigation, OIDC login/logout integration and role-aware route/navigation foundation are implemented. Browser authentication uses Keycloak Authorization Code + PKCE through `angular-auth-oidc-client`; the accepted OIDC session uses the library's tab-scoped `sessionStorage` behavior. Steps 05 and 06 are accepted. Shared API behavior is the next step (Step 07); business pages remain placeholders until their respective vertical slices are implemented.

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

The latest accepted authentication/authorization increment (commit `c03f886`) passed 37 Vitest tests across 5 files, and the production build succeeded. Browser checks confirmed CUSTOMER navigation, denied unauthenticated access to `/processamento`, logout behavior and session restoration after F5. The automated role-guard suite covers all four application roles; live browser role coverage is explicitly limited to the CUSTOMER and unauthenticated flows. These tests do not establish shared API-client or business-workflow coverage.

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

The application shell provides a responsive navigation frame, a skip link, a main-content landmark and route outlet. Navigation entries are filtered by allowlisted roles obtained from the OIDC library's UserInfo (`userData# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

The Angular workspace, responsive application shell, Portuguese navigation, OIDC login/logout integration and role-aware route/navigation foundation are implemented. Browser authentication uses Keycloak Authorization Code + PKCE through `angular-auth-oidc-client`; the accepted OIDC session uses the library's tab-scoped `sessionStorage` behavior. Steps 05 and 06 are accepted. Shared API behavior is the next step (Step 07); business pages remain placeholders until their respective vertical slices are implemented.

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

The latest accepted authentication/authorization increment (commit `c03f886`) passed 37 Vitest tests across 5 files, and the production build succeeded. Browser checks confirmed CUSTOMER navigation, denied unauthenticated access to `/processamento`, logout behavior and session restoration after F5. The automated role-guard suite covers all four application roles; live browser role coverage is explicitly limited to the CUSTOMER and unauthenticated flows. These tests do not establish shared API-client or business-workflow coverage.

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

) result. Route guards and menu filtering are UX controls only; the backend remains the authoritative authorization boundary.

Feature route placeholders explicitly state that their workflows are not yet enabled. They do not call the backend, display fabricated business data or imply that an operation is available.

The interface language is Brazilian Portuguese (`pt-BR`). Source code, identifiers and repository documentation remain in English.

### Environment configuration

Development uses `http://localhost:8080` as the API origin, matching the backend's local default. Production configuration deliberately leaves the API origin empty until a deployment origin is approved. No secrets or tokens belong in these files. The environment value is only a configuration foundation; no HTTP client or API integration is implemented in Step 04.

## Runtime and infrastructure boundary

The frontend runs natively on Ubuntu, outside Docker.

Docker Compose is reserved for the project's local infrastructure dependencies, PostgreSQL and Keycloak. Do not introduce a containerized frontend runtime.


 result and `realm_access.roles`. Route guards and menu filtering are UX controls only; the Spring API remains authoritative. Current route policy: `/perfil` — CUSTOMER; `/catalogo` and `/estoque` — all four roles; `/pedidos` — CUSTOMER, FULFILLMENT_OPERATOR, ADMINISTRATOR; `/processamento` — FULFILLMENT_OPERATOR, ADMINISTRATOR; `/administracao/clientes` — ADMINISTRATOR. `/` and `/acesso-negado` are public.

The latest accepted increment passed 37 frontend tests across 5 files, production build and `git diff --check`. Browser validation confirmed CUSTOMER navigation (Início, Meu perfil, Catálogo, Estoque and Pedidos; no Processamento), logout to the unauthenticated landing state, denial of unauthenticated `/processamento` with redirect to `/acesso-negado`, and preservation of the authenticated session after F5. Other role-specific browser sessions have not been claimed; automated guard tests cover all four roles. No GitHub Actions workflow was triggered.

The production OIDC authority and API origin are intentionally unset pending approved deployment endpoints. Production deployment is blocked until both are configured.
