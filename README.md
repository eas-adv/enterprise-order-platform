# Enterprise Order Platform

A portfolio-grade order-management MVP built with Java, Spring Boot, Angular, and PostgreSQL. The project prioritizes business correctness, explicit module boundaries, transactional integrity, security fundamentals, automated verification, and reproducible local development. It is not described as production-ready.

> **Project status (2026-12-15):** The initial backend Maven/Spring Boot foundation is committed. The Angular workspace, executable infrastructure, persistence migrations, business behavior, and meaningful automated tests remain to be delivered and verified incrementally. Documentation is not evidence that a feature is implemented.

## Product vision

Provide a reliable platform for managing customers, products, inventory, and orders across a clear business workflow. The MVP is one deployable modular monolith. Service extraction is considered only when measurable business or operational needs justify it.

## Approved technology baseline

| Area | Baseline | Current repository evidence |
|---|---|---|
| Backend | Java 25, Spring Boot 4.2.x, Maven | Maven POM and Spring Boot entry point committed |
| Maven Wrapper | Wrapper implementation 3.3.4; Maven distribution currently 3.10.3 | Committed under `backend/.mvn` and `backend/mvnw*` |
| Frontend | Node.js 24.x, Angular 22, TypeScript 6.0.x, supported RxJS 7.x | Workspace and lockfile pending |
| Database | PostgreSQL 19 | Compose service pending |
| Identity | Keycloak, OIDC | Compose and realm/client configuration pending |
| Migrations | Flyway, one global version sequence | Dependency present; migrations pending |
| Backend tests | JUnit 5, Mockito, Testcontainers, ArchUnit | Dependencies present; executable tests pending |
| Frontend tests | Angular-supported test tooling | Workspace/tooling selection pending |
| CI | GitHub Actions | Current workflow performs documentation-presence checks only |

**Version alignment item:** ADR 0003 documents Maven 3.9.x, while the committed wrapper selects Maven 3.10.3. Wrapper implementation 3.3.4 is a separate version. This discrepancy is recorded in `docs/roadmap/decision-register.md` and must be resolved explicitly.

Exact dependency and image versions must be pinned in manifests, lockfiles, wrapper configuration, and Compose. Java selection is project-scoped; do not change the operating system's global Java default solely for this repository.

Redis, RabbitMQ, Kubernetes, payment integration, and production cloud deployment are outside the MVP.

## Business capabilities

1. Identity and access management
2. Customer management
3. Product catalog
4. Inventory management
5. Order management
6. Order processing
7. Notifications
8. Audit and reporting

## Architecture

The backend is a single deployable modular monolith. Modules collaborate through synchronous in-process application contracts and share one Spring transaction manager. PostgreSQL is the transactional system of record, with one schema per module. The frontend is a separate Angular application organized by business feature. Backend and frontend run natively on the developer workstation; only local infrastructure dependencies run in containers.

See [Architecture overview](docs/architecture/overview.md), [technology baseline](docs/architecture/technology-baseline.md), [ADRs](docs/adr/), and [implementation plan](docs/roadmap/implementation-plan.md).

## Current repository layout

```text
.
├── backend/                 # Initial Maven/Spring Boot foundation and module package scaffolds
├── frontend/                # Placeholder; Angular workspace pending
├── infrastructure/
│   └── docker/              # Documentation placeholder; Compose implementation pending
├── scripts/                 # Development scripts scaffold
├── docs/                    # ADRs, requirements, architecture, development and roadmap
├── .github/workflows/       # Documentation-only CI check at this stage
├── .gitignore
├── CONTRIBUTING.md
└── README.md
```

## Local infrastructure

The approved target is a root-level `compose.yaml` for PostgreSQL 19 and Keycloak, plus a placeholder-only `.env.example`. Neither executable file exists yet. The committed root `.gitignore` already excludes populated environment files. Do not commit a populated local `.env`.

## Local development

Use Ubuntu as the native development environment for Java/Spring Boot and Angular. Start Docker on demand for PostgreSQL and Keycloak. Docker is not required to start automatically at system boot. A host PostgreSQL server is not required.

The backend Maven foundation exists under `backend/`; the Angular workspace and Compose services are not yet initialized. Consult [Local development environment](docs/development/local-environment.md) and use commands only after their corresponding executable manifests exist.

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

The 30-day / approximately 150-hour envelope is a planning constraint for a credible MVP and learning outcome, not a guarantee of production completeness. See [Implementation plan](docs/roadmap/implementation-plan.md), [Acceptance matrix](docs/roadmap/acceptance-matrix.md), and [stage execution log](docs/roadmap/execution-log.md).

## License

License to be selected before external reuse or distribution.
