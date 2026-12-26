# Stage 06 — Angular Frontend

- **Status (reconciled 2026-12-26; latest synchronized frontend validation `ffaf5ea7335ddde0015601b0a86d3c569777435c`; backend lifecycle authorization validation `7391f6502fa121d670d8f19c05e815e796b86ed2`):** Steps 01–04 and 06–07 remain **Verified** within their defined acceptance boundaries. ST-06-05 has returned to **In Progress** because the latest multi-tab manual exercise reported apparent cross-tab identity/session crossover, contradicting the earlier independent-tab observation; controlled reproduction and diagnosis are required before session isolation can again be accepted. ST-06-06 remains verified for automated role guards and live route/menu behavior, but multi-tab role acceptance is paused pending ST-06-05. ST-06-ID-02, -03, -04 and -05 remain verified locally within their defined evidence boundaries. ST-06-ID-04 includes 403 denial for customer-realm tokens carrying a forged ADMINISTRATOR claim across administrator list/detail/decision reads and approval, rejection, suspension and reactivation mutations (3 integration tests passed, 0 failures/errors/skips). ST-06-ID-06 remains verified: the read-only live inventory found five enabled customer-realm identities, two exact linked ACTIVE PostgreSQL customer profiles, and three unlinked customer test identities explicitly approved for preservation without migration, deletion or relinking; the staff realm contains the three expected enabled staff identities. Latest frontend validation passed 167 tests across 24 files and the production build. Steps 08–11 are implemented and automated-tested, with partial live business acceptance recorded. ST-06-08: CUSTOMER own-profile read/update (including F5 persistence and restoration), active catalog/availability, order creation, own order history/details, eligible cancellation, stock reservation release, and own completed-order evidence read are verified locally; onboarding interruption/resumption/retry remains open. ST-06-09: product creation, one-time opening balance, administrator activation/deactivation, and active-only visibility for non-admin staff/customer have positive live evidence; product field editing and stock adjustment remain open. ST-06-10 rejection and queue edge cases remain open. ST-06-11 fulfillment start/completion/evidence has positive live evidence; invalid transitions/conflicts and unauthorized access remain open. Step 12 integrated regression, accessibility and responsive acceptance remains open. Step 13 requires final documentation and synchronized-checkout closure. Stage 05 remains formally Completed/Verified and is not reopened. Current details are in the [Acceptance Matrix](acceptance-matrix.md) and [2026-12-26 execution log](execution-log.md).
- **Planning date:** 2026-12-17.
- **Current source baseline:** GitHub `main` commit `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64` is the implementation baseline for the 2026-12-25 audit and user-run backend/frontend validations. Earlier commits remain historical implementation milestones; current acceptance evidence is recorded in the execution log and matrix.
- **Parent roadmap:** [Implementation Plan](implementation-plan.md), eight-stage construction roadmap.
- **Related decisions:** ADR 0003 (platform baseline), ADR 0007 (OIDC and authorization), ADR 0008 (REST/API contracts), ADR 0011 (host-native workspace topology), [API Contracts](../architecture/api-contracts.md), [Security Architecture](../architecture/security-architecture.md).
- **Execution boundary:** implementation, automated validation and live browser acceptance remain distinct evidence levels. The latest frontend source/test checkpoint is `ffaf5ea7335ddde0015601b0a86d3c569777435c` (24 Vitest files / 167 tests and production build); the backend cross-realm lifecycle authorization integration test is `7391f6502fa121d670d8f19c05e815e796b86ed2`. Steps 05–06 are no longer blocked on live role sessions or registration-theme UX; those observations are accepted as recorded. The remaining Stage 06 scope is limited to the named live business workflows in Steps 08–11 and Step 12 integrated/accessibility/responsive acceptance. ST-06-ID-06 is verified by the 2026-12-25 read-only inventory and approved preservation disposition. Step 13 closes records and confirms clean synchronized `main`; no broader Stage 7 test program is pulled into Stage 06.

## 2026-12-25 — Live browser acceptance update

The user completed and reported the following manual browser workflows against the local development runtime:

- Staff signin returned to Angular without reported console errors and exposed operational/administrative navigation.
- Customer signin returned to Angular without reported console errors and exposed customer navigation.
- Public customer signup completed and the authenticated complementary onboarding page displayed `PENDING_APPROVAL`.
- An administrator reviewed and approved that customer account; the detail displayed `ACTIVE`.
- The administrator suspended and reactivated the account. The detail displayed `SUSPENDED` and then `ACTIVE`; the history retained approval, suspension and reactivation events in chronological order with the administrator actor and timestamps.
- The previously observed duplicate OIDC configuration warning was absent during the home-page and login observations.

The exact browser evidence and limitations are recorded in [Browser Acceptance Evidence — 2026-12-25](browser-acceptance-2026-12-25.md). This is positive manual evidence, not proof of email verification, exact token claims, storage contents, cross-realm denial, rejection, resumption/retry, or the untested catalog/order/inventory/fulfillment workflows. No production readiness or complete Stage 06 closure is claimed.

## 1. Objective

Deliver a functional Angular 22 browser application integrated with the existing Spring Boot API and local Keycloak realm. The frontend must support the approved customer and staff workflows, use browser OIDC Authorization Code Flow with PKCE, respect the four application roles, and provide reproducible frontend test evidence.

The work is deliberately divided into 13 ordered steps. Each step has an explicit output and exit condition. Do not advance by file presence alone.

## 2. Baseline audit

### 2.1 Repository state

At the source baseline above:
- The frontend directory contains only its README placeholder.
- No Angular workspace, package manifest, lockfile, TypeScript configuration, application source, route configuration, HTTP client, or frontend tests exist.
- The backend exposes Customers, Catalog, Inventory, Orders, and Processing APIs.
- The backend is a Spring Boot modular monolith and its Stage 5.7 technical acceptance passed with 179 tests, zero failures, zero errors, zero skipped, BUILD SUCCESS, and process exit code 0. Stage 5 formal closure is recorded separately in the execution log after the user's local synchronization confirmation.
- The local Keycloak realm export contains a public web client with standard flow enabled, redirect URI and web origin for http://localhost:4200, and the four application roles.
- The committed realm export's defaultClientScopes list does not include basic, while the security architecture and Stage 5.6 execution evidence describe basic as explicitly included for the live PKCE test. Reconcile the actual imported realm, test fixture, and committed export before accepting browser OIDC. Do not silently assume the discrepancy is harmless or change runtime configuration without confirming the required scope and test behavior.

### 2.2 Approved platform baseline

Use the accepted ADR 0003 baseline:
- Node.js 24.x, project-scoped.
- Angular 22.x.
- TypeScript 6.0.x.
- An Angular-supported RxJS 7.x version.
- Exact package versions and npm lockfile pinned when the workspace is created.
- Select the test runner and browser OIDC client only after checking their official compatibility with Angular 22 and the approved token-handling requirements.

Do not invent patch versions in this plan. Record the exact versions in package.json and the lockfile and validate them during the implementation steps.

### 2.3 Existing API surface confirmed from controllers

| Domain | Existing routes | Frontend capability |
|---|---|---|
| Customer self-service | GET/PUT /api/customers/me | View and update the authenticated customer's own profile |
| Customer administration (current source) | GET /api/admin/customers; GET /api/admin/customers/{customerId}; POST lifecycle decisions; GET decision history | ADMINISTRATOR-only review queue, detail, approve/reject, suspend/reactivate and audited decision history; no identity provisioning or manual subject |
| Catalog | GET /api/products; GET /api/products/{productId}; POST /api/products; PUT /api/products/{productId}; PATCH /api/products/{productId}/status | Browse active products; administrator product maintenance |
| Inventory | GET /api/inventory/products; GET /api/inventory/products/{productId}; POST /api/inventory/products/{productId}/opening-balance; POST /api/inventory/products/{productId}/adjustments | Browse balances; authorized opening and adjustment operations |
| Orders | POST /api/orders; GET /api/orders; GET /api/orders/{orderId}; POST /api/orders/{orderId}/cancellation | Place, list, inspect and cancel orders under backend ownership and role rules |
| Processing | POST /api/processing/orders/{orderId}/start; POST /api/processing/orders/{orderId}/completion; GET /api/processing/orders/{orderId}/completion | Start processing, complete fulfillment and inspect completion evidence |

Important API limitations:
- There is no customer list or customer-by-ID read endpoint in the inspected CustomerController. The admin UI must not promise a customer directory or detail lookup until a separately approved backend capability exists.
- There is no inventory-adjustment-history endpoint in the inspected InventoryController. The UI may show current balance and adjustment outcomes, but must not promise a stock movement history.
- There is no file-upload endpoint for fulfillment proof. The API accepts an optional opaque proof reference only.
- Notifications, payments, freight calculation, returns, partial fulfillment and multiple warehouses are outside this stage's approved scope.

### 2.4 API contract behavior the frontend must preserve

- REST resources are under /api; use the existing DTOs and generated/reviewed OpenAPI rather than reproducing backend domain entities.
- Errors follow RFC 9457 Problem Details. Translate safe server messages into useful UI feedback without exposing internals.
- Offset pagination defaults to 20 and has a maximum size of 100. Respect each endpoint's allowlisted sort fields and actual response shape.
- Money is serialized as decimal strings with an explicit currency, initially BRL. Do not parse monetary values through binary floating-point for calculations or silently discard currency.
- Timestamps are ISO 8601 UTC values; format them for display without changing the instant.
- Order creation requires Idempotency-Key. Generate a key for a new logical submission, preserve that same key when retrying the identical request after an uncertain network outcome, and use a new key for a materially changed/new submission.
- The backend is authoritative for roles, ownership, eligibility, transitions and validation. Frontend guards and hidden controls are usability features, never security boundaries.
- CORS must allow the browser origin and the Idempotency-Key request header for order placement. Verify preflight behavior in the local browser flow.

## 2.5 Step 01 — scope and requirement traceability baseline

**Review result (2026-12-17): Step 01 complete.** The approved business, functional, non-functional, business-rule, security, API, technology and runtime sources were reconciled against the 13-step sequence and ST-06 acceptance IDs. The scope below is the frontend consumption/presentation boundary; backend-owned invariants remain enforced by the API and are not reimplemented as trusted client rules.

| Source requirements | Stage 06 coverage | Boundary / treatment |
|---|---|---|
| Business Requirements: customer profile, catalog, stock availability, order placement/tracking, inventory operations, fulfillment and audited staff actions | Steps 05–11; ST-06-05–ST-06-11 | Delivered through the existing APIs and role matrix. Audit facts remain backend-owned; no audit read console is implied. |
| FR-CUS-01–FR-CUS-06 | Steps 08 and 10; ST-06-08/ST-06-10 | Customer self-service onboarding/profile and administrator review queue, detail, lifecycle decisions and decision history. CPF/CNPJ validation, uniqueness, lifecycle and order snapshots remain backend rules. The administrator queue omits CPF/CNPJ; detail is an explicitly authorized review operation. |
| FR-CAT-01–FR-CAT-05 | Steps 08–09; ST-06-08/ST-06-09 | Active catalog browsing and administrator product maintenance. SKU, price, currency, lifecycle and historical snapshots remain API/domain responsibilities. |
| FR-INV-01–FR-INV-06 | Step 09; ST-06-09 | Current balance/availability, one-time opening balance and permitted adjustments. One-warehouse model and stock invariants remain backend-owned; no adjustment-history screen without an endpoint. |
| FR-ORD-01–FR-ORD-10; FR-RES-01–FR-RES-03 | Steps 07–08 and 11; ST-06-07/ST-06-08/ST-06-11 | Customer order placement/list/detail/cancellation and staff operational processing. Atomicity, reservation transitions, ownership, eligibility and idempotency are enforced by the backend; no direct reservation administration or expiry workflow. |
| FR-FUL-01–FR-FUL-04 | Steps 08 and 11; ST-06-08/ST-06-11 | Collection/delivery completion and evidence read. Completion means actual collection/delivery; only the existing optional opaque proof reference is supported, not file upload or partial fulfillment. |
| FR-SEC-01–FR-SEC-04; NFR-SEC-01–NFR-SEC-04 | Steps 05–07 and 08–11; ST-06-05–ST-06-11 | OIDC/PKCE, tab-scoped `sessionStorage` for the OIDC client session, role-aware UX, explicit CORS and privacy-safe handling. Do not use `localStorage`; refresh tokens and silent renewal remain disabled. API authorization and ownership are authoritative. Production retention/anonymization (NFR-SEC-05) remains a production-readiness prerequisite, not a Stage 06 feature. |
| FR-API-01–FR-API-03 | Steps 02 and 07; ST-06-02/ST-06-07 | REST DTOs, RFC 9457, pagination, sorting allowlists, money/time serialization and Idempotency-Key behavior. Exact endpoint schemas and generated OpenAPI are closed in Step 02, not assumed by this scope review. |
| NFR-REL-01–NFR-REL-04 | Steps 07–12; ST-06-07/ST-06-08/ST-06-11/ST-06-12 | Frontend handles success, retry and conflict states without weakening backend atomicity/idempotency. Notification delivery is excluded; notification failure must not be introduced as a dependency. |
| NFR-MNT-01–NFR-MNT-04; NFR-REP-01–NFR-REP-04 | Steps 03–04 and 12–13; ST-06-03/ST-06-04/ST-06-12/ST-06-13 | Frontend feature boundaries, pinned toolchain/lockfile and reproducible local validation. Backend module ownership and PostgreSQL integration testing remain existing backend concerns; full CI verification remains subject to the approved quota policy and later Stage 07/08 scope. |
| NFR-OBS-01–NFR-OBS-03; NFR-PER-01 | Steps 07–12; ST-06-07/ST-06-12 | Do not expose sensitive diagnostics; preserve clear operational/error states. No latency target or frontend telemetry platform is invented; repeatable performance baselines require separate measurement/approval. |
| NFR-ACC-01–NFR-ACC-02 | Steps 04 and 12; ST-06-04/ST-06-12 | Accessible labels, keyboard interaction, validation feedback, responsive layouts, and explicit loading/empty/success/error states are required. |

**Entry-gate review**
- Stage 05 is formally closed; its backend acceptance and the user's local synchronization confirmation are recorded in the execution log.
- Accepted ADRs 0003, 0007, 0008, 0010 and 0011 provide the technology, identity, API, testing and host-native workspace decisions.
- The business and security role matrix is authoritative. The four named roles and their workflow boundaries are explicit; backend authorization remains the security boundary.
- Existing API limitations (no customer directory/detail read, no inventory adjustment-history read, no fulfillment file upload) are explicit scope constraints, not assumed capabilities.
- The Keycloak `basic` default-client-scope discrepancy was reconciled in the committed realm export and live OIDC validation; it is not an open Step 05 gate.
- Exact Angular/npm package pins, OIDC client and test runner are deliberately deferred to their dependent steps; no patch version or library is silently preselected.
- Payments, freight, discounts, tax/fiscal services, returns, partial fulfillment, multiple warehouses, notification delivery, customer directory, inventory history, proof-file upload, production identity/deployment, broad performance targets and full-system quality hardening remain excluded or assigned to later stages as stated below.

**Step 01 exit decision:** scope, role workflows, exclusions, dependencies and all 13 ST-06 IDs are reconciled. No unresolved prerequisite is hidden. Step 01 is closed; proceed to Step 02 API contract inventory and OpenAPI review. This is planning/contract evidence only and does not mark frontend implementation or any other ST-06 criterion as complete.

## 2.6 Step 02 — API contract inventory and OpenAPI review

**Review result (2026-12-17): Step 02 complete and accepted.** The source-backed endpoint/request/response/error/pagination/authorization/idempotency/CORS inventory is maintained in [Frontend API Integration Contract Inventory](../api/frontend-integration-contract.md). The OpenAPI generation implementation is published on `feat/stage-6-openapi-generation` and was validated locally.

**Implementation and security**
- Added `org.springdoc:springdoc-openapi-starter-webmvc-api:3.3.0`, API-only, without Swagger UI.
- All five API controller groups expose bearer JWT metadata and endpoint-level role/ownership descriptions.
- `/v3/api-docs`, nested documentation paths and `/v3/api-docs.yaml` are restricted to `ROLE_ADMINISTRATOR`; the existing `anyRequest().denyAll()` rule remains intact.
- Response statuses/schemas, media types, paging/sorting/filter constraints, request-schema constraints and error responses were refined in the generated model.

**Validation evidence**
- Feature branch: `feat/stage-6-openapi-generation`; validated source HEAD: `6caaec3` (`6caaec3 (fix(api): declare object schemas using OpenAPI 3.1 types)`).
- User-run Java 25 Maven `clean verify`: **183 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; process exit code 0**.
- Testcontainers-backed PostgreSQL and Keycloak integration tests completed successfully.
- Generated `backend/target/openapi-generated.json` (approximately 37 KB) and validated JSON syntax with `python3 -m json.tool`.
- Focused `SecurityHttpIntegrationTest`: 30 tests, 0 failures/errors/skips. Unauthenticated and non-administrator documentation access remained denied; administrator access was covered by the integration suite.
- Local working tree was clean at the recorded validation checkpoint. No GitHub Actions workflow was triggered.

**Exit decision:** Step 02 is **complete and accepted**. The endpoint inventory and generated OpenAPI implementation were reviewed against the backend contract; ST-06-02 is **Verified**. The generated JSON is a build output under `backend/target`, not a hand-maintained source specification. Step 03 is therefore released.

**Known non-blocking warnings:** Flyway's PostgreSQL support-version notice, Mockito/Byte Buddy dynamic-agent warnings, SpringDoc default-endpoint notice, expected SQL errors from negative tests and Hikari connection warnings did not cause test failures. They remain visible for later review; no warning was suppressed as part of this step.

## 2.7 Step 03 — Angular workspace and toolchain baseline

**Acceptance result (2026-12-17): Step 03 complete and accepted.** The Angular workspace under `frontend/` is committed and published. Exact direct-dependency pins, the lockfile, operational README and local validation evidence have been reviewed. ST-06-03 is Verified locally. Step 04 is now released; no business feature implementation is implied by this foundation step.

**Project-scoped runtime**
- Pin Node.js **24.23.0** in the frontend project using `.nvmrc`; use NVM to install/select it. Do not change the machine-wide Node default or any Java configuration.
- Run Angular and npm commands from `frontend/`. Keep the frontend host-native on Ubuntu, outside Docker.
- Use npm as the sole package manager and commit `frontend/package-lock.json`. Reproducible dependency installation uses `npm ci`.
- Keep Angular CLI local to the workspace; do not depend on the globally installed CLI for builds or acceptance.

**Framework and testing**
- Angular framework packages: **22.3.4**; Angular CLI and Build: **22.3.2**. These are the exact versions selected and validated in the generated workspace, replacing the earlier 22.1.6 planning reference.
- TypeScript: **6.0.3**, strict mode with Angular strict template checking.
- RxJS: **7.8.2**.
- Test runner: **Vitest 5.1.2** with **jsdom 31.3.0**, using Angular CLI 22's supported `@angular/build:unit-test` integration. Do not add Karma unless a concrete compatibility requirement emerges.
- Package manager: **npm 11.21.3**, with the project manifest declaring `packageManager` and supported Node/npm engine ranges. Exact direct dependency pins are required in `package.json`; `package-lock.json` records the full resolved dependency graph.
- Use Angular standalone components and feature-oriented organization. Keep initial state Angular-native; do not add NgRx, a UI component framework, or OIDC/authentication libraries in this step.

**Workspace creation and validation**
1. Add `.nvmrc` with `24.23.0` and configure the frontend package manifest's supported Node/npm engine ranges.
2. Generate the Angular 22 standalone workspace under `frontend/`, with routing, strict TypeScript and Vitest.
3. Pin every direct dependency exactly in `package.json` and commit the npm lockfile. Ensure no root-level competing package manifest or lockfile is introduced.
4. Document NVM activation, npm installation, development server, production build, tests and dependency audit in `frontend/README.md`, in English and linked to this plan.
5. Validate a clean `npm ci`, production build, Vitest run and `npm audit`; record actual versions and test totals.

**Step 03 exit evidence and acceptance:** Commit `feec364e0682f179ed1280bc8aaa8a0c820da006` (`feat(frontend): establish Angular 22 workspace baseline`) is published on `feat/stage-6-openapi-generation`; the post-push fetch confirmed local and remote HEAD equality. The commit contains the Angular workspace, project configuration, exact direct-dependency manifest, npm lockfile, initial Vitest spec and operational README. Validated runtime: Node.js `24.23.0`, npm `11.21.3`; Angular framework `22.3.4`, CLI/Build `22.3.2`, TypeScript `6.0.3`, RxJS `7.8.2`, Vitest `5.1.2`, jsdom `31.3.0`, Prettier `3.10.3` and tslib `2.9.1`. `npm ls --depth=0`, clean `npm ci`, production `npm run build`, `npm test -- --no-watch --no-progress` (1 file, 2 tests passed), `npm audit` (0 vulnerabilities), manifest/lockfile consistency (0 divergences; lockfile v3) and `git diff --check` all returned exit code 0. Lockfile SHA-256: `270c2b63717531d752bbd8e87a1d394a64c4a85757d4a36775e2401fbf8809b7`. Four dependency install scripts remain unapproved (`@parcel/watcher`, `esbuild`, `lmdb`, `msgpackr-extract`); clean install, build and tests passed without approving them. The two tests are scaffold-only and do not establish business-feature coverage. No GitHub Actions workflow was triggered. **Exit decision:** Step 03 is complete and accepted; ST-06-03 is Verified locally. Step 04 is released.

## 2.8 Step 04 — Application shell and frontend architecture

**Decision and implementation baseline (2026-12-18):** the user approved the Step 04 architecture package and selected Brazilian Portuguese (`pt-BR`) for the interface. Repository source, identifiers and documentation remain in English.

**Architecture**
- Use Angular standalone components and feature-oriented route composition. Keep `core/` for application-wide composition/layout, `shared/` for reusable presentation primitives, `features/` for route-level business areas, and `environments/` for non-secret configuration.
- Implement a responsive application shell with a desktop sidebar, compact mobile navigation, top context bar, footer, skip link and main-content landmark.
- Use Angular Router lazy component loading and route titles. Feature routes are structural placeholders only; they must not fabricate data or claim business operations are available.
- Centralize visual tokens in global CSS. Do not add a UI component framework, icon package, global state library or other dependency in this step.
- Keep state Angular-native. No OIDC client, bearer interceptor, API client, role guard or role-derived menu is introduced in Step 04.
- Development API origin is `http://localhost:8080`, consistent with the backend local contract. Production API origin remains intentionally empty until a deployment origin is approved. Environment configuration contains no secrets and does not itself implement HTTP integration.
- Backend authorization remains authoritative. The navigation scaffold is not a security boundary; role-aware menus and route guards belong to Step 06 after browser OIDC acceptance in Step 05.

**Accessibility and responsive behavior**
- Use semantic navigation and main landmarks, keyboard-accessible links, visible focus, a skip link, responsive layout and readable mobile navigation.
- Do not claim formal WCAG conformance without a dedicated audit.
- Keep explicit placeholders honest: no invented customer directory, inventory history, fulfillment upload or other unsupported API capability.

**Implementation evidence currently published**
- Responsive application shell and shared route placeholder component.
- Portuguese navigation and route titles for overview, profile, catalog, inventory, orders, processing and customer administration.
- Typed development/production environment constants and Angular production file replacement.
- Global design tokens, focus styling, reduced visual complexity and mobile breakpoints.
- Initial shell tests for component creation and navigation/main landmarks.
- Operational architecture documentation in `frontend/README.md`.

**Acceptance result (2026-12-18): Step 04 complete and accepted; ST-06-04 Verified locally.** User-run local evidence at commit `13839af4cd0a679dc1a9fc14f6b984cbfd5c5d3c`: 2 Vitest files / 4 tests passed; production build succeeded; `npm audit` reported 0 vulnerabilities; `git diff --check` passed; local branch and remote commit matched with a clean working tree. Manual review confirmed desktop layout at 1366×828, mobile layout at 390×844, correct `/catalogo` and unknown-route behavior, visible keyboard focus, Tab/Enter navigation, no focus loss/trap, and skip-link transfer to the main landmark. This is a focused manual accessibility review, not a formal WCAG audit. No GitHub Actions workflow was triggered. Steps 05–07 remain untouched by Step 04.

## 3. User roles and workflow scope

### PUBLIC VISITOR
- View the public Enterprise Order Platform home page.
- Choose Create account to start Keycloak registration or Sign in to authenticate.
- No public account-existence lookup is available.

### CUSTOMER
- Complete/resume commercial onboarding after authentication; a newly submitted account remains pending until administrator approval.
- Read and update own profile only when the account state and backend policy permit it.
- Browse active products and current stock availability.
- Place orders using the supported fulfillment methods and required delivery address fields.
- List and inspect own orders.
- Cancel own eligible order using CUSTOMER_REQUEST only.
- Read own fulfillment completion evidence.

### INVENTORY_OPERATOR
- Browse active products and stock balances.
- Open stock and submit permitted stock adjustments.
- No customer self-service, order placement, order processing or fulfillment access.

### FULFILLMENT_OPERATOR
- Browse active products and stock balances.
- List and inspect operational orders.
- Cancel orders only with the backend-approved operational reasons.
- Start processing and complete fulfillment.
- Read operational completion evidence.

### ADMINISTRATOR
- Review the paginated customer onboarding queue; inspect customer applications; approve, reject, suspend and reactivate accounts with audit.
- Create, update, activate and deactivate products.
- Open stock and submit authorized stock adjustments.
- List and inspect operational orders; cancel with approved administrator reasons.
- Start processing and complete fulfillment; inspect completion evidence.
- Administrator role alone does not grant customer self-service profile access.

The exact role matrix in Security Architecture and the backend method authorization remain authoritative. Do not infer permissions from menu visibility.

## 4. Architecture and implementation constraints

1. Use Angular standalone components and feature-oriented organization.
2. Keep the initial application state Angular-native; NgRx remains excluded unless a concrete cross-feature state requirement is approved.
3. Separate route composition, feature pages, shared UI, API clients, authentication and authorization concerns.
4. Use a typed API integration layer. Avoid ad hoc fetch/HttpClient calls inside feature components.
5. Attach bearer access tokens through the selected OIDC client's supported integration; never manually decode a token to make authorization decisions.
6. Use the supported default storage behavior of `angular-auth-oidc-client` 22.0.3: the OIDC client session (including the authentication state needed to restore the session after reload) is held in browser `sessionStorage`, scoped to the current tab. Do not use `localStorage` or reintroduce the removed custom `HybridSecurityStorage`. Refresh-token use and silent renewal remain disabled. This is an explicit usability/security trade-off: same-tab reload preserves the session, while closing the tab ends the tab-scoped storage lifecycle; same-origin JavaScript can access browser storage, so XSS prevention remains essential. Never log or expose tokens.
7. Keep Keycloak as the local identity provider while preserving the provider-neutral OIDC boundary.
8. Do not commit secrets, real customer data, tokens, or populated environment files.
9. Use explicit UI states: loading, empty, success, validation failure, authorization failure, conflict, network/server failure.
10. Make forms keyboard-operable, label controls, expose validation errors accessibly, and provide responsive layouts for the core workflows.
11. Keep business rules in the backend. Do not duplicate order eligibility, inventory invariants, cancellation rules or fulfillment transitions as trusted client logic.
12. Do not introduce a UI component framework, global state library, or additional service unless the need and compatibility are documented.

## 5. The 13-step execution matrix

| Step | Work package | Main dependencies | Exit condition / evidence |
|---|---|---|---|
| 01 | Scope, entry gates and acceptance baseline | Stage 5 closure record; ADRs; requirements; this plan | Scope, role workflows, exclusions and all Stage 6 acceptance IDs reconciled; no unresolved prerequisite hidden |
| 02 | API contract inventory and OpenAPI review | Backend controllers, DTOs, API conventions, security architecture | Endpoint/request/response/error/pagination/authorization map reviewed; generated OpenAPI obtained or its generation gap explicitly resolved; Idempotency-Key and CORS requirements confirmed |
| 03 | Angular 22 workspace and toolchain | ADR 0003; Node 24 availability | Angular workspace compiles; exact dependencies pinned; lockfile committed; supported test runner selected; reproducible install/build command documented |
| 04 | Application shell and frontend architecture | Step 03 | Standalone application shell, feature route skeleton, layout/navigation, environment configuration and shared UI conventions in place; no business flow falsely marked complete |
| 05 | Browser OIDC, Keycloak signin and public signup | Step 02; Step 04; ADR 0007; ADR 0012 | Signin and signup use Authorization Code + PKCE; signup invokes Keycloak registration and verified-email policy; callback returns to Angular; role assignment is restricted to CUSTOMER; issuer/client/redirect/origin and `basic` scope are reconciled; current tab-scoped session policy remains; authenticated API request succeeds |
| 06 | Role-aware routing and navigation | Step 05; backend role matrix | CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR and ADMINISTRATOR navigation/guards behave as expected; negative navigation cases covered; backend remains authoritative |
| 07 | Shared API client and cross-cutting HTTP behavior | Step 02; Step 05 | Typed clients, bearer integration, Problem Details mapping, pagination, safe error states and Idempotency-Key strategy implemented and tested |
| 08 | Customer signup, resumable onboarding and customer experience | Steps 05–07 | Public signup/signin; authenticated onboarding-state lookup; profile completion creates one PENDING_APPROVAL account; interrupted onboarding resumes on later signin; active-customer profile, browse, order, list/detail, cancellation and own completion evidence work against the real local API |
| 09 | Catalog and inventory operations | Steps 06–07 | Authorized product maintenance, stock balance reads, opening balance and adjustments work; forbidden operations remain unavailable in UI and rejected by backend |
| 10 | Customer administration and approval | Steps 06–07 | Administrator can browse a paginated review queue, inspect a customer application, approve/reject pending accounts, suspend/reactivate accounts and see audited decisions; no identity provisioning or manual subject entry |
| 11 | Processing and fulfillment operations | Steps 06–07 | Fulfillment operator/administrator can list and inspect orders, start processing, complete fulfillment and inspect evidence; invalid transitions show safe conflict feedback |
| 12 | Stage 6 frontend verification | Steps 03–11 | Clean dependency install, production build, unit/component tests, focused browser smoke/critical workflow checks, real Keycloak/API integration and accessibility/responsive review produce reproducible evidence |
| 13 | Acceptance, documentation and handoff | Step 12; local synchronization | Every Stage 6 acceptance row has evidence or an explicitly approved deferral; docs and execution log reconciled; changes published and local checkout synchronized/clean; Stage 6 formally closed |

### Step sequencing rules

- Steps 01–02 are planning/contract work and must be closed before frontend implementation.
- Steps 03–04 create the executable frontend foundation.
- Steps 05–06 are accepted within the explicit local evidence boundaries: both OIDC callbacks and separate-tab customer/staff sessions were observed; registration duplicate/required-field/recovery navigation cases passed; automated role guards and all four live role-navigation sessions were confirmed. Do not repeat these checks. The identity-specific criteria ST-06-ID-04, -05 and -06 are verified within their recorded local evidence boundaries. ST-06-ID-06's inventory and user-approved disposition are recorded in the Acceptance Matrix and 2026-12-25 execution log.
- Step 07 establishes the shared API behavior before feature pages consume backend services.
- Steps 08–11 may be implemented as separate vertical slices after their shared dependencies are stable. Keep the documented order unless an explicit dependency review justifies a change.
- Step 12 is the Stage 6 acceptance run; it does not replace the broader Stage 7 integration and quality work.
- Step 13 is documentary and synchronization closure, not an additional feature sprint.

## 6. Stage 6 acceptance criteria

The stage is complete only when all applicable criteria below are Verified with source references and test or reproducible manual evidence.

| ID | Acceptance criterion | Minimum evidence |
|---|---|---|
| ST-06-01 | Approved scope, workflows, role matrix, exclusions and entry gates are explicit | Reviewed plan and acceptance matrix |
| ST-06-02 | API contracts used by the frontend are inventoried and consistent with backend implementation | OpenAPI artifact/review and endpoint-contract map |
| ST-06-03 | Angular 22 workspace is reproducible with pinned dependencies | package manifest, lockfile, clean install and successful build |
| ST-06-04 | Application shell uses standalone/feature-oriented architecture and supports responsive, accessible navigation | Source review and component checks |
| ST-06-05 | Browser signin and signup use OIDC Authorization Code + PKCE with Keycloak; signup includes verified-email registration and restricted CUSTOMER role assignment | Signin and signup registration/callback flows, verified-email behavior, role isolation, logout, same-tab session restoration, browser-storage inspection and authenticated API evidence |
| ST-06-06 | Four roles receive appropriate navigation and route behavior | Role-based positive and negative route tests; backend authorization remains enforced |
| ST-06-07 | Shared API client handles bearer token, RFC 9457 errors, pagination and order idempotency | Service/interceptor tests and HTTP contract checks |
| ST-06-08 | Customer signup, resumable commercial onboarding and active-customer workflows are functional | Keycloak signup/signin, profile completion, retry/resume, PENDING_APPROVAL handling, and active customer profile/order workflow checks |
| ST-06-09 | Catalog and inventory workflows are functional for permitted roles | Product maintenance, balance, opening and adjustment checks |
| ST-06-10 | Administrator customer review and approval lifecycle is functional | Paginated review queue, details, approve/reject, suspend/reactivate, authorization and audit checks |
| ST-06-11 | Processing and fulfillment workflows are functional | Start, completion and evidence checks, including invalid transition behavior |
| ST-06-12 | Frontend validation and focused browser integration evidence pass | Reproducible build/test reports, browser smoke/critical-flow evidence, accessibility/responsive review |
| ST-06-13 | Documentation, evidence, synchronization and formal stage status are complete | Updated roadmap/matrix/log, clean synchronized checkout and closure record |

## 7. Known risks and controls

| Risk | Control |
|---|---|
| Angular 22 ecosystem compatibility lag | Verify exact OIDC/test/UI library compatibility before pinning; do not guess patch versions |
| Keycloak realm/export drift for basic scope | Compare committed realm, imported local realm and live browser token claims; correct and retest before OIDC acceptance |
| Public signup role escalation | Prove a restricted Keycloak 26.8.3 registration-flow extension grants only CUSTOMER; do not use global default roles or backend Users.manage |
| Account enumeration and registration abuse | No public existence lookup; use safe responses, verified email, rate limits and abuse controls |
| Browser token/session storage | Use the OIDC library's tab-scoped `sessionStorage` behavior; prohibit `localStorage`, keep refresh tokens and silent renewal disabled, inspect storage during acceptance, and apply XSS protections |
| UI role logic diverges from backend | Derive UI affordances from documented role matrix; test negative API authorization independently |
| Duplicate orders on retry | Preserve Idempotency-Key only for the same logical payload; test timeout/retry and changed-payload behavior |
| Contract mismatch | Review generated OpenAPI and actual DTOs; typed client tests |
| Missing API capabilities | Do not invent customer directory, inventory history, uploads or notification screens; request separate backend scope if needed |
| Excessive scope in Stage 6 | Keep payments, returns, reporting, notifications, production identity and broad quality hardening in their approved later stages |
| CI quota | Do not dispatch GitHub Actions without a separately approved quota decision; collect local reproducible evidence |

## 8. Explicit exclusions and Stage 7 handoff

Stage 6 does not include:
- Payment processing, freight calculation, tax/fiscal documents, discounts or returns.
- Partial fulfillment, multiple warehouses, reservation expiry or stock movement history.
- Fulfillment file uploads or proof storage; only the existing optional proof reference is supported.
- Notification delivery, email/SMS integrations or transactional outbox.
- Production identity-provider selection, production secret rotation, retention/anonymization implementation or deployment.
- Full system-wide end-to-end matrix, penetration testing, CI quota expansion, broad performance testing or production observability.

Stage 7 owns broader cross-application integration, completeness of test strategy, security/quality review and consolidated reproducible quality evidence. Stage 6 must nevertheless leave its own build, frontend tests and critical browser/API workflows demonstrably functional.

## 9. Delivery workflow and governance

- Follow the approved GitHub/Ubuntu alternation. Plan and review documentation/source on GitHub first; do not make simultaneous edits in GitHub and the local checkout.
- After a coherent GitHub increment is published, synchronize the Ubuntu checkout and validate locally using the pinned Node/Angular toolchain.
- Do not run GitHub Actions under the existing quota policy.
- Do not run Maven or activate Docker for frontend-only steps unless a specific backend/API integration test requires the local services.
- Update the acceptance matrix only when evidence exists. Planning approval is not implementation verification.
- Record lasting architectural decisions as ADRs and update affected documents.
- Keep repository code and documentation in English.

## 10. Definition of done

Stage 6 can be closed only when:
1. All 13 step exit conditions are met or an explicit scope change is approved and documented.
2. All applicable ST-06 acceptance rows are Verified with traceable evidence.
3. The Angular application builds from a clean dependency installation.
4. Frontend unit/component tests pass.
5. Real browser OIDC and authenticated API workflows are demonstrated locally.
6. The customer and staff workflows listed in this plan are functional and respect backend authorization.
7. Accessibility, responsive behavior, errors and empty/loading states have been reviewed.
8. Documentation is internally consistent, GitHub main contains the accepted work, and the user's local checkout is synchronized with a clean working tree.
9. Stage 7 handoff items and known limitations are recorded.

No implementation or acceptance status is implied by publication of this plan.


## 2026-12-20 — Step 10 administrator customer provisioning UI implementation

- **Status:** ST-06-10 In progress; source implementation published to GitHub `main`, not yet locally validated or browser-accepted.
- **Implemented:** the ADMINISTRATOR-only `/administracao/clientes` route now loads a dedicated customer-administration page. It submits `POST /api/customers` with the Keycloak subject supplied by the administrator and the typed customer profile; it displays the returned customer identifier, commercial name, type, email, status and creation time; and it changes the status of the just-provisioned customer through `PATCH /api/customers/{customerId}/status`.
- **Contract boundary:** the backend has no customer collection or customer-by-ID read endpoint. The page therefore does not claim to provide a directory, search or historical customer lookup. It only manages the customer returned by the current provisioning operation. CPF/CNPJ is never rendered in the result or written to logs by this UI.
- **Tests added:** component tests cover the form, required identity/profile fields, individual and legal-entity payloads, normalization, safe conflict feedback, status transition and prevention of overlapping status updates. These tests are source-only evidence until run locally.
- **Commits:** `e4a9d5cf69e6e8870cea162b526ac727c9f79814` (page), `324b72aa5e7938d5b76282ccf436349f2ed5ce2b` (tests), `372d1a4c14d0bcfbac3349bc198b2b4a9404f52a` (route).
- **Next:** fast-forward the clean local `main`, run the full frontend tests/build/audit/diff checks, correct any failures on GitHub, then exercise provisioning and status change with the live ADMINISTRATOR session. Do not use direct database insertion or enable Direct Access Grants.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-20 — Step 10 administrator customer administration automated validation

- **Status:** ST-06-10 remains In progress; automated validation is accepted, while live API/browser workflow evidence is pending.
- **Validated source:** GitHub `main`, commit `36e7ebe700a8b2334d29b6f6a7da3181af9ab5cc`.
- **User-run synchronized validation:** local `main` was clean before synchronization; `git fetch origin` and `git pull --ff-only origin main` fast-forwarded to the validated commit, and final `HEAD` matched `origin/main`.
- **Toolchain and dependency installation:** Node.js `24.23.0`, npm `11.21.3`; `npm ci` succeeded; `npm audit` reported zero vulnerabilities.
- **Automated tests:** Vitest passed **110 tests across 16 files**, with zero failures.
- **Production build:** `npm run build` succeeded; the administrator page was emitted as a lazy-loaded chunk.
- **Repository checks:** `git diff --check` passed; working tree remained clean; process exit code **0**.
- **Evidence:** `~/.local/state/enterprise-order-platform/validation/stage-6-customer-administration-final-20261220-171858.log`; matching `.exit` contains `0`.
- **Corrections included:** surrounding email whitespace is normalized before Angular email validation; the status-update view now marks the component for change detection after the API result.
- **Acceptance boundary:** these results establish automated frontend correctness and build integrity for the current increment. They do not establish a successful live customer provisioning or status transition against Spring/Keycloak. No customer tax identifier, password or token is recorded.
- **Historical next action as of 2026-12-20:** perform the live ADMINISTRATOR browser flow using the then-existing manual-subject form. This action belonged to the superseded implementation and must not be resumed. The current target is the review queue and lifecycle-decision workflow described by ADR 0012.
- **CI policy:** no GitHub Actions workflow was triggered.

## Approved architecture update — self-service customer onboarding (2026-12-20)

ADR 0012 has been replaced. The previous administrator-driven Keycloak identity provisioning/Saga design is withdrawn and must not be implemented. The active target is public self-service identity registration followed by authenticated EOP business-account creation and administrator approval.

**Target user experience**
- The public home page provides Create account and Sign in actions.
- Create account redirects to Keycloak's native registration flow; Sign in uses the existing OIDC Authorization Code + PKCE integration.
- Keycloak owns credentials, configured username/email uniqueness, email verification and authentication. No public account-existence lookup is permitted.
- After successful authentication, the user completes the EOP commercial profile. The backend derives issuer and subject from the validated access token; Angular never submits a trusted subject.
- If the identity has no EOP account, the user can complete or resume onboarding. If a customer is already linked, the application presents its existing PENDING_APPROVAL, ACTIVE, REJECTED or SUSPENDED state.
- The backend commits the customer, Identity-owned principal mapping and audit fact in one PostgreSQL transaction. Repeated requests are idempotent.

**Target administrator experience**
- Preserve the ADMINISTRATOR-only `/administracao/clientes` route, but replace identity provisioning with a paginated customer review queue and customer details.
- Support approve, reject, suspend and reactivate transitions with actor/time/reason audit.
- Do not ask administrators to create Keycloak users, copy `sub`, or manage credentials.
- The list/detail/onboarding/decision API contracts have been published and the corresponding backend endpoints are present in source. The authenticated onboarding endpoints still require local Java 25/Testcontainers validation; the administrator Angular replacement requires local frontend validation and live ADMINISTRATOR browser evidence before ST-06-10 can be accepted.

**Security and technical gates**
- Keycloak registration must assign only CUSTOMER to self-registered customer identities. The exact restricted Keycloak 26.8.3 extension/flow mechanism must be proven before implementation; no global CUSTOMER default and no EOP backend Users.manage privilege.
- The backend must deny commercial operations unless the identity is linked to an ACTIVE customer, regardless of the CUSTOMER token role.
- Do not auto-link by email, username, CPF, CNPJ or profile similarity. Do not create public account-existence endpoints.
- An unlinked Keycloak identity is a valid resumable state. No Saga, compensation, cleanup job, provisioning operation table or reconciliation scheduler is required.

Historical note for the state recorded on 2026-12-20: the manual-subject page/API then in use and their test evidence did not validate the approved target. Those HTTP routes have since been removed and the manual-subject Angular page has been replaced by the administrator review UI. At the time of this dated entry, implementation and full end-to-end evidence were incomplete. Current source now contains the approved Signup/onboarding/admin UI and APIs; end-to-end acceptance remains In Progress for the specific gaps in the current matrix.

See [ADR 0012](../architecture/adr/0012-customer-identity-provisioning.md), [API Contracts](../architecture/api-contracts.md), [Security Architecture](../architecture/security-architecture.md) and the [frontend API inventory](../api/frontend-integration-contract.md).


## 2026-12-21 — Customer onboarding and approval contract consolidation

- **Historical status at this entry (2026-12-21):** ADR 0012 remained the approved target. At that time, the administrator API had been validated and authenticated onboarding endpoints still awaited local Java 25 validation. This dated status was superseded by the 2026-12-25 current-source reconciliation below.
- **Source revision at the time:** GitHub `main`, customer-administration validation commit `1f5367d710bf3aa1ba7dc88d547e38a48ffcd624`.
- **Canonical contract:** [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md), aligned with ADR 0012.

### Source audit at the time of this dated entry

This subsection records the source state observed before the subsequent publication of the self-service onboarding endpoints; it is historical, not a statement of current source. At that time, the administrator API was implemented while the customer onboarding endpoints were still pending:

**Implemented and validated administrator API**
- `GET /api/admin/customers`: paginated queue; default status PENDING_APPROVAL; filters PENDING_APPROVAL, ACTIVE, REJECTED, SUSPENDED and ALL; page/size and allowlisted sorting.
- `GET /api/admin/customers/{customerId}`: authorized customer review detail.
- `POST /api/admin/customers/{customerId}/approval`, `/rejection`, `/suspension`, and `/reactivation`: explicit lifecycle decisions with required reason.
- `GET /api/admin/customers/{customerId}/decisions`: paginated lifecycle decision history.
- Controller class requires ADMINISTRATOR. Queue DTO omits CPF/CNPJ; detail is the explicit review response. Decision actor and timestamp are server-derived; structured audit metadata is recorded transactionally.
- Customer lifecycle and decision-history behavior, including audit rollback and pagination, are covered by the backend test suite.

**Pending at the time of this historical audit**
- At that point, `GET /api/customers/me/onboarding` and `POST /api/customers/me/onboarding` had not yet been published.
- Generated OpenAPI reconciliation was pending their implementation.

The old `POST /api/customers` manual-subject provisioning and `PATCH /api/customers/{customerId}/status` ACTIVE/INACTIVE operations have been removed from the HTTP surface. Do not reintroduce them.

### Approved target lifecycle and persistence

- Four persisted states: PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. REJECTED is terminal in the MVP; only ACTIVE permits commercial operations.
- Valid decisions: PENDING_APPROVAL → ACTIVE (approve), PENDING_APPROVAL → REJECTED (reject), ACTIVE → SUSPENDED (suspend), SUSPENDED → ACTIVE (reactivate).
- Each decision requires a trimmed 1–500 character reason. Actor identity and timestamp are derived by the backend.
- Decision reason and transition metadata are stored in append-only Audit data; Customers uses the public Audit application query contract rather than Audit persistence.
- Existing INACTIVE records are migrated to SUSPENDED; existing ACTIVE records remain ACTIVE.

### Keycloak runtime compatibility gate

The user selected Option A: preserve the official Keycloak 26.8.3 image. The official container uses OpenJDK 21, while the project requires Java 25 for new Java components. A Java 25 FormAction provider cannot be loaded by the unchanged Java 21 container runtime. Realm-wide default CUSTOMER roles would violate the requirement that non-self-registration users must not receive CUSTOMER. Do not create a custom image, compile a provider for Java 21, assign CUSTOMER globally, or grant backend Users.manage without a separately approved decision. This remains a secure role-assignment implementation gate only; public Signup is still mandatory under ADR 0012 and must not be removed or indefinitely deferred.

### Implementation order

1. Run and accept the published backend customer onboarding state/submission endpoints and their transaction/idempotency tests using the synchronized local Java 25 validation workflow.
2. Regenerate and reconcile OpenAPI for the onboarding endpoints; update the source-backed frontend integration inventory.
3. Validate the published replacement administrator Angular page/client (review queue, details, decisions and history) using the synchronized local frontend workflow and live browser evidence.
4. Implement Angular onboarding states and profile form after the backend endpoints are validated.
5. Continue the already-approved public Signup implementation by resolving the Keycloak role-isolation compatibility gate; do not treat the gate as a change to the product decision.
6. Continue Steps 09 and 11 as independent staff-workflow vertical slices, then complete Step 12 browser/quality acceptance.

The administrator API implementation does not itself mark ST-06-10 Verified: the target Angular UI, component/API tests and live ADMINISTRATOR browser evidence are still required. ST-06-05 signup and ST-06-08 onboarding also remain unverified.


## 2026-12-21 — Step 10 target Angular administration implementation published

- **Status:** implementation published to GitHub `main`; local automated validation and live ADMINISTRATOR browser acceptance are pending. ST-06-10 is not Verified.
- **Backend dependency:** administrator API validated at `1f5367d710bf3aa1ba7dc88d547e38a48ffcd624`; Java 25 Maven `clean verify` passed 199 tests, zero failures/errors/skips, BUILD SUCCESS, exit code 0.
- **Frontend implementation commit:** `957cebe49b0fedac321585ff7010f2daf671701a`.
- **Changes:** typed queue/detail/decision/history DTOs; dedicated `AdminCustomersApiClient`; query builder for lifecycle filtering and offset pagination; removal of the transitional manual-subject provisioning/status methods from the frontend customer client; replacement of the old page with queue, status filters, pagination, authorized detail, reason-required approve/reject/suspend/reactivate commands and paginated decision history.
- **Privacy boundary:** CPF/CNPJ is absent from queue DTOs and appears only in the explicitly authorized detail view. The frontend does not persist customer details or log sensitive payloads.
- **Automated coverage added:** API client endpoint/parameter tests, queue query-builder tests, lifecycle page tests (loading, privacy, detail/history, valid commands, required reason, successful decision refresh and conflict/error behavior), and idempotent safe API-error normalization.
- **Validation boundary:** no npm test/build/audit result is claimed for this published increment. Run the synchronized local frontend validation before treating the implementation as technically accepted.
- **Next action:** validate the exact published source commit locally; then perform the live ADMINISTRATOR browser flow against the running Spring API and verify all four lifecycle transitions and decision history.
- **CI policy:** no GitHub Actions workflow was triggered.


## Decision-continuity rule for Stage 06 (2026-12-21)

The approved ADR 0012 journey is a product requirement and remains the target for all Stage 06 planning and implementation: public Home with Signup/Signin; Keycloak native self-registration and duplicate-identifier handling; OIDC authentication; complementary commercial-profile completion in Angular; backend-derived `(iss, sub)`; atomic PostgreSQL customer + identity link + audit creation in `PENDING_APPROVAL`; resumable `NOT_STARTED` after later Signin; and administrator review of the commercial account. The current Keycloak role-assignment compatibility issue is an implementation gate only. It must not be described as a decision to block, remove, defer indefinitely, or replace Signup. Historical dated entries remain historical status evidence, not authority to change scope.

No administrator-supplied subject, backend Keycloak user provisioning, distributed transaction/Saga, compensation, or automatic deletion of identities is part of the approved journey. Only PostgreSQL writes within the account-creation boundary are atomic. Any proposed change to these invariants requires an explicit user decision and a superseding ADR.


## Identity architecture impact — ADR 0013

Stage 06 now targets two OIDC identity populations in the existing Keycloak installation:

- Customer Signup/Signin uses the dedicated `enterprise-order-platform-customers` realm and its customer public client. Signup sends `prompt=create` only to this issuer.
- Staff Signin uses the retained `enterprise-order-platform` realm and its staff client. Public registration remains disabled there.
- Implemented on `main`: separate OIDC configurations with explicit IDs `customer` and `staff`; customer Signup sends `prompt=create` only to the customer client; staff Signin targets only the staff client; `checkAuthMultiple()` processes both configurations during application initialization.
- Implemented callback routing: customer uses the already-registered root callback; staff uses `/auth/staff/callback`, allowed by the staff client's existing local wildcard redirect URI. The library correlates callback state with the matching configuration.
- Implemented API identity binding: each API client supplies an explicit `customer` or `staff` context; the bearer interceptor does not select a default configuration and sends no token when the identity context is absent.
- Implemented backend trust separation: a fixed issuer allowlist selects independent JWK, issuer, audience and role validation. CUSTOMER is accepted only from the customer issuer; staff roles only from the staff issuer.
- The OIDC library's `sessionStorage`-backed session includes access tokens, ID tokens, authentication results and library-managed authenticated user data, preserving authentication after same-tab reloads such as F5. The explicit configuration IDs isolate storage. Do not use `localStorage` or custom hybrid storage. `sessionStorage` is tab-scoped and normally ends when the tab session closes; same-origin JavaScript can access it, so XSS prevention is mandatory.

The two-realm implementation has passed the recorded local frontend, Keycloak browser and backend Testcontainers acceptance described above. Customer and staff callbacks and separate-tab sessions were observed; no dual identity in one tab is required. The remaining identity-specific gap is the ST-06-ID-06 read-only inventory disposition; the ST-06-ID-04 administrator mutation negative matrix was verified by the later focused integration test at commit `7391f6502fa121d670d8f19c05e815e796b86ed2`. The detailed security contract remains in [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md) and the [Acceptance Matrix](acceptance-matrix.md).


## 2026-12-25 — Current-source audit and implementation/validation reconciliation

- **Authoritative source:** GitHub `main` at `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`. This addendum supersedes earlier status statements that describe public Signup, customer onboarding, customer administration, catalog/inventory and fulfillment UI as unimplemented or pending source implementation. Those earlier entries remain chronological records of the state at their dates; they are not current status.
- **Current frontend source inventory:** public Home and separate customer/staff OIDC configs/callbacks; customer signup verification-return and authenticated onboarding; customer profile; active catalog and availability; customer order placement/history/detail/cancellation/completion-evidence views; inventory balance/opening/adjustment page; administrator customer review/lifecycle page; administrator catalog maintenance page; processing queue/detail/start/completion/evidence page. Routes and role policies are defined in `frontend/src/app/app.routes.ts`.
- **Step 09 current implementation and live acceptance (2026-12-26):** administrator catalog create/update/status UI; inventory balance/opening/adjustment operations; role-gated `includeInactive` inventory metadata; active-only catalog; batch inventory/catalog enrichment. Live browser acceptance now confirms ADMINISTRATOR activation/deactivation of `ST06-TEST-001` and that an inactive product is hidden from the other staff roles and CUSTOMER; reactivation was also exercised. Product field editing and a permitted stock adjustment remain outstanding. The one-time opening balance of 10 is already registered. Inventory's catalog contract exposes a status string and Inventory maps it to its own status enum, preserving the ArchUnit module boundary.
- **Step 11 current implementation:** `/processamento` supports paginated staff order queue, order details, start transition, completion with optional opaque proof reference and completion-evidence read. This is implemented source plus automated test coverage; it is not yet live browser acceptance.
- **Local validation reported by the user:** backend `./mvnw -B clean verify` at the above commit: 214 tests, zero failures/errors/skips, BUILD SUCCESS; focused `ModuleBoundaryTest`: 14/14; frontend at the same commit: `npm ci`, 24 Vitest files / 165 tests passed, production build passed, `npm audit --audit-level=low` reported zero vulnerabilities, `git diff --check` passed, branch `main` and clean synchronized working tree confirmed. Logs: `step-09-backend-verify-20261225-112501.log`, `step-09-module-boundary-20261225-112359.log`, `step-09-inventory-catalog-frontend-20261225-112945.log`.
- **Acceptance boundary (reconciled 2026-12-26):** automated tests and source presence do not substitute for live browser acceptance. Step 09 has partial live catalog lifecycle evidence; product field editing and stock adjustment remain open. Step 11 has positive live fulfillment evidence; invalid transitions/conflicts and unauthorized denial remain open. Step 08 still needs onboarding resume/retry. Step 10 still needs rejection and queue edge cases. ST-06-05 is back In Progress pending diagnosis of the newly reported cross-tab identity/session crossover; do not rely on concurrent multi-identity tabs until isolated. Step 12 integrated browser regression/accessibility/responsive acceptance and Step 13 formal closure remain open.
- **No CI claim:** no GitHub Actions workflow was triggered. The user-run local evidence above is the validation source.


## 2026-12-25 — OIDC, role-navigation and current frontend evidence reconciliation

- **Current synchronized source checkpoint:** GitHub `main` was at `ffaf5ea7335ddde0015601b0a86d3c569777435c` for the user's latest frontend validation. The user-run validation confirmed `main`, clean worktree and local/remote/expected HEAD equality before and after execution; 24 Vitest files / 167 tests passed, the Angular production build passed, and `git diff --check` passed. The log is `~/.local/state/enterprise-order-platform/validation/stage-06-angular-async-rendering-audit-20261225-201650.log`. The single pre-existing reactive-form disabled-attribute test warning is non-blocking.
- **ST-06-05 / ST-06-ID-05:** customer and staff OIDC callbacks completed; separate customer and staff sessions were exercised in separate tabs; native `sessionStorage`, same-tab F5, empty `localStorage` and logout were confirmed. Browser registration acceptance covered simultaneous, username-only and email-only duplicates with one generic non-enumerating message, ordinary required-field errors, Forgot Password? and Back to Login destinations. These observations supersede older dated statements that these cases or callbacks remained untested.
- **ST-06-06:** automated route-guard coverage includes all four roles. Live role-specific navigation was confirmed for CUSTOMER, ADMINISTRATOR, FULFILLMENT_OPERATOR and INVENTORY_OPERATOR. The fulfillment page rendered its expected empty queue state; the inventory page rendered its expected no-stock state. These are valid empty-state acceptance observations, not evidence that the operational workflows have been exercised.
- **ST-06-ID-02/-03/-04:** the user-run Testcontainers test at backend commit `b3f2b3185b4a9dca5929a6cd58253aedf0f069f0` passed 3 tests with no failures/errors/skips. Valid customer tokens containing an injected ADMINISTRATOR claim mapped only CUSTOMER, succeeded on customer onboarding and received 403 on the admin queue; valid staff ADMINISTRATOR tokens containing an injected CUSTOMER claim mapped only ADMINISTRATOR, succeeded on the admin queue and received 403 on customer onboarding. ST-06-ID-02 and -03 are verified locally. ST-06-ID-04 remains partial only because the forged-role denial matrix has not been exercised on each admin lifecycle mutation route (approve, reject, suspend and reactivate). Do not repeat the already-passed queue/onboarding checks or positive approval/suspension/reactivation browser actions.
- **ST-06-ID-06:** verified on 2026-12-25. The read-only inventory found five enabled customer-realm users; two (`customer.test03`, `customer.test05`) have exact identity links to the two ACTIVE PostgreSQL profiles; three (`customer.test01`, `customer.test02`, `customer.test04`) are unlinked standalone test identities. The staff realm contains enabled `admin`, `fulfillment` and `inventory` users. The user explicitly approved preserving the three unlinked identities without deletion, relinking, profile creation or realm cleanup. No migration is required for this inventory.
- **Stage 05:** remains formally Completed/Verified; this reconciliation does not reopen it.
- **Remaining Stage 06 acceptance (reconciled 2026-12-25):** Steps 08–11 live business workflows and Step 12 integrated regression/accessibility/responsive review. ST-06-ID-06 inventory and disposition are verified. The former ST-06-ID-04 gap is closed by the focused test recorded below. Step 13 records closure after those applicable criteria are evidenced. No GitHub Actions workflow was triggered.


## 2026-12-25 — Administrator lifecycle authorization matrix accepted

The user-run focused `KeycloakEndToEndIntegrationTest` passed on commit `7391f6502fa121d670d8f19c05e815e796b86ed2`: 3 tests, 0 failures, 0 errors, 0 skipped; Maven `BUILD SUCCESS`, validation exit code 0. The customer-realm token with a forged `ADMINISTRATOR` role is denied on administrator customer list, detail, decision-history and all four lifecycle mutation endpoints (approval, rejection, suspension and reactivation). ST-06-ID-04 is therefore **Verified locally** within this automated endpoint-authorization scope. No Stage 06 closure is implied; ST-06-ID-06, Steps 08–12 and Step 13 remain open as detailed in the Acceptance Matrix.


## 2026-12-25 — CUSTOMER profile, catalog, order and cancellation acceptance (ST-06-08)

The user completed the following live browser checks against the local Angular + Keycloak + backend runtime. Results are recorded as observed, without claiming full ST-06-08 closure:

- **Own profile read:** the authenticated CUSTOMER opened `/perfil`; the profile fields were retrieved and populated correctly.
- **Own profile update and persistence:** with the user's explicit authorization, only the phone field was temporarily changed. The save succeeded, the temporary value remained after F5, the original value was restored and saved, and the original value remained after another F5. No phone value or other personal data is recorded here.
- **Active catalog and availability:** CUSTOMER opened `/catalogo` and saw active product `ST06-TEST-001` (Produto de teste Stage 06), priced at BRL 10.00, with physical stock 10, reserved 0 and available 10. The server-backed catalog showed the availability state for ordering.
- **Order placement:** CUSTOMER placed an order for 2 units with customer pickup. The application confirmed order `e51698b4-30e8-42c8-abe1-fa9a642d001a` and server-confirmed total BRL 20.00.
- **Own order list and details:** the same order appeared in `/meus-pedidos` with status Confirmado, pickup and BRL 20.00; the detail view showed the same identifier, item/SKU, quantity and total.
- **Eligible cancellation:** CUSTOMER cancelled the order. The UI showed status Cancelado and confirmed the server would update stock availability.
- **Reservation release:** INVENTORY_OPERATOR refreshed `/estoque`; the test product showed physical 10, reserved 0 and available 10. This confirms the final post-cancellation balance. The intermediate reservation state (reserved 2 / available 8) was not separately captured, so it is not claimed as an independently observed browser checkpoint.

**Test data created with the user's explicit authorization:** ADMINISTRATOR created active product `ST06-TEST-001` (Produto de teste Stage 06) at BRL 10.00; INVENTORY_OPERATOR registered one-time opening balance 10 with observation `Saldo inicial para testes de aceitação ST-06`. These are persistent development test records. The test order remains Cancelado; the product remains active with physical 10, reserved 0 and available 10. No cleanup or deletion was performed or authorized.

**Acceptance impact:** the profile, catalog/availability, order placement, own history/detail, cancellation and post-cancellation stock-release checks listed above are accepted locally for ST-06-08. ST-06-08 remains **partially accepted / In Progress**: interrupted onboarding followed by later signin/resumption and retry/failure behavior have not been tested; own fulfillment completion/evidence has not been tested. The prior public signup and initial onboarding to `PENDING_APPROVAL` evidence is retained and is not repeated here. No new Keycloak identity was created for this increment.

**ST-06-09 boundary:** this increment also provides positive live evidence for one ADMINISTRATOR product creation and one INVENTORY_OPERATOR opening-balance operation. It does not close ST-06-09: product edit/activate/deactivate, permitted stock adjustments and inactive-product visibility/role checks remain outstanding.

No source code, test suite, Keycloak identity, or database record outside the explicitly authorized product, opening balance and test order workflow was changed. No GitHub Actions workflow was triggered.


## 2026-12-26 — Customer completion evidence and positive fulfillment acceptance

The live browser workflow supplied additional positive acceptance evidence for Steps 08 and 11. CUSTOMER `customer.test03` placed order `c0f6c99a-8138-4957-9b2a-d5207f6a61fa` (2 × `ST06-TEST-001`, pickup, BRL 20.00). FULFILLMENT_OPERATOR inspected the queue/details, started processing (**Confirmado → Em processamento**) and completed the order (**Em processamento → Concluído**) without an optional proof reference. The application displayed completion timestamp **2026-12-26 09:13:47** and reference **Não informada**. CUSTOMER independently opened the order history and details and confirmed **Concluído**, the total, modality, items and same completion evidence. The earlier order `e51698b4-30e8-42c8-abe1-fa9a642d001a` remained Cancelado and was not processed.

**Status reconciliation:** ST-06-08 now has positive live evidence for the customer's own completion-evidence read; only interrupted onboarding, later-signin resumption and retry/failure behavior remain open within that workflow. ST-06-11 now has positive live evidence for queue, details, start, completion and evidence read; invalid transitions/conflicts and unauthorized access denial remain open. Both steps remain **In Progress**. Step 12 and Stage 06 remain open; no overall closure is claimed. No application source or unrelated runtime/customer/identity data was changed. No GitHub Actions workflow was triggered.
