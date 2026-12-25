# Enterprise Order Platform

A portfolio-grade order-management MVP built with Java, Spring Boot, Angular, and PostgreSQL. The project prioritizes business correctness, explicit module boundaries, transactional integrity, security fundamentals, automated verification, and reproducible local development. It is not represented as production-ready.

> **Project status (2026-12-25):** Backend MVP Stage 05 is formally closed. The Angular 22 application, customer/staff OIDC, public customer signup, authenticated onboarding, role-aware navigation, API clients and customer/catalog/inventory/administration/fulfillment UI are implemented. Latest user-run frontend validation at `ffaf5ea7335ddde0015601b0a86d3c569777435c` passed 167 tests across 24 files and the production build. Stage 06 Steps 01–07 are verified within their recorded scope, including customer/staff OIDC callbacks, separate-tab sessions, registration UX and all four role-navigation sessions. Steps 08–11 still need the listed live business operations; Step 12 integrated accessibility/responsive/browser regression and Step 13 formal closure remain open. The narrow security follow-ups are administrator lifecycle-mutation negative authorization (ST-06-ID-04) and a read-only local identity inventory/migration disposition (ST-06-ID-06). See [Stage 06](docs/roadmap/stage-06-frontend.md), [Acceptance Matrix](docs/roadmap/acceptance-matrix.md), and [execution log](docs/roadmap/execution-log.md).

## Product vision

Provide a reliable platform for managing customers, products, inventory, and orders across a clear business workflow. The MVP is one deployable modular monolith. Service extraction is considered only when measurable business or operational needs justify it.

## Approved technology baseline

| Area | Baseline | Current repository evidence |
|---|---|---|
| Backend | Java 25, Spring Boot 4.2.x, Maven | Implemented and locally verified |
| Maven Wrapper | Wrapper implementation 3.3.4; Maven distribution 3.10.3 | Committed under backend/.mvn and backend/mvnw* |
| Frontend | Node.js 24.x, Angular 22, TypeScript 6.0.x, supported RxJS 7.x | Workspace, lockfile, OIDC signin and shared API integration implemented; Stage 06 workflows in progress |
| Database | PostgreSQL 19 | Compose infrastructure and backend persistence implemented |
| Identity | Keycloak 26.8.3, OIDC | One installation with customer and staff realms is the accepted target (ADR 0013); Angular customer/staff entry points and the live positive browser flows were exercised on 2026-12-25. Token-level issuer/role isolation and cross-realm negative acceptance remain open |
| Migrations | Flyway, one global version sequence | V1–V8 implemented and exercised in Stage 5.7 verification |
| Backend tests | JUnit 5, Mockito, Testcontainers, ArchUnit | 179 tests passed in consolidated local verification |
| Frontend tests | Angular 22-supported tooling, Vitest 5 and jsdom | Implemented and locally validated for current frontend increments |
| CI | GitHub Actions | Manual/quota policy applies; no Actions run is claimed by Stage 5.7 |

Exact dependency and image versions are pinned in executable manifests, lockfiles, wrapper configuration and Compose where applicable. Java selection is project-scoped; do not change the operating system's global Java default solely for this repository.

Redis, RabbitMQ, Kubernetes, payment integration, and production cloud deployment are outside the MVP unless separately approved.

## Business capabilities

1. Identity and access management
2. Customer management
3. Product catalog
4. Inventory management
5. Order management
6. Order processing
7. Notifications — delivery deferred
8. Audit and reporting — audit recording implemented; broader reporting/read capabilities deferred

## Architecture

The backend is a single deployable modular monolith. Modules collaborate through synchronous in-process application contracts and share one Spring transaction manager. PostgreSQL is the transactional system of record, with one schema per module. The frontend is planned as a separate Angular application organized by business feature. Backend and frontend run natively on the developer workstation; Compose is reserved for local infrastructure dependencies.

See [Architecture overview](docs/architecture/overview.md), [technology baseline](docs/architecture/technology-baseline.md), [ADR 0012 — approved self-service registration and account approval](docs/architecture/adr/0012-customer-identity-provisioning.md), [decision governance and AI continuity policy](docs/architecture/decision-governance-and-ai-continuity.md), [ADRs](docs/adr/), and [implementation plan](docs/roadmap/implementation-plan.md).

## Current repository layout

```text
.
├── backend/                 # Implemented Spring Boot modular monolith
├── frontend/                # Angular 22 browser application
├── infrastructure/
│   └── docker/              # Local PostgreSQL and Keycloak infrastructure
├── scripts/                 # Development scripts
├── docs/                    # ADRs, requirements, architecture, development and roadmap
├── .github/workflows/       # Workflow definitions; no Stage 5.7 CI run claimed
├── .gitignore
├── CONTRIBUTING.md
└── README.md
```

## Local development

Use Ubuntu as the native development environment for Java/Spring Boot and, when initialized, Angular. Start Docker on demand for PostgreSQL and Keycloak; Docker is not required to start automatically at system boot. A host PostgreSQL server is not required.

The backend is implemented under backend/. The frontend workspace is implemented and Stage 06 workflows remain in progress. Consult [Local development environment](docs/development/local-environment.md) and the [Stage 06 plan](docs/roadmap/stage-06-frontend.md) before running setup commands.

## Engineering and delivery principles

- Small, reviewable increments with tests alongside behavior.
- PostgreSQL is the source of truth for transactional state.
- No cross-module repository/entity access or direct cross-module writes.
- No secrets or personal data committed to source control.
- Configuration is externalized by environment.
- Acceptance is based on executable tests or reproducible evidence, never file presence alone.
- Architectural changes update their ADRs and affected requirements, architecture, tests, and acceptance evidence.
- A roadmap stage is complete only when artifacts, validation evidence and limitations are recorded.

## Project roadmap

The eight-stage roadmap and current status are maintained in [Implementation plan](docs/roadmap/implementation-plan.md), [Acceptance matrix](docs/roadmap/acceptance-matrix.md), [Decision register](docs/roadmap/decision-register.md), and [stage execution log](docs/roadmap/execution-log.md). Stage 06 has a detailed 13-step baseline in [Stage 06 — Angular Frontend](docs/roadmap/stage-06-frontend.md).

## License

License to be selected before external reuse or distribution.


The accepted identity target separates public customer self-registration from staff authentication using two realms in the existing Keycloak installation. Customer/staff OIDC callbacks, independent sessions in separate tabs, registration UX and role-navigation sessions for all four roles were observed locally. Remaining security follow-ups and business workflow acceptance are tracked in the Stage 06 plan and acceptance matrix.
