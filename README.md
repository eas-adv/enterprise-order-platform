# Enterprise Order Platform

A portfolio-grade order-management MVP built with Java, Spring Boot, Angular, and PostgreSQL. The project prioritizes business correctness, explicit module boundaries, transactional integrity, security fundamentals, automated verification, and reproducible local development. It is not described as production-ready.

> **Project status:** Architecture and initial repository foundation approved. Executable workspaces and application behavior are delivered incrementally; documentation is not evidence that a feature is implemented.

## Product vision
Provide a reliable platform for managing customers, products, inventory, and orders across a clear business workflow. The MVP is one deployable modular monolith. Service extraction is considered only when measurable business or operational needs justify it.

## Approved technology baseline
| Area | Baseline | Execution model |
|---|---|---|
| Backend | Java 25, Spring Boot 4.2.x, Maven Wrapper 3.9.x | Runs directly on Ubuntu |
| Frontend | Node.js 24.x, Angular 22, TypeScript 6.0.x, supported RxJS 7.x | Runs directly on Ubuntu |
| Database | PostgreSQL 19 | Docker Compose |
| Identity | Keycloak, OIDC | Docker Compose |
| Migrations | Flyway, one global version sequence | Executed by backend |
| Backend tests | JUnit 5, Mockito, Testcontainers, ArchUnit | Local and CI |
| Frontend tests | Angular-supported test tooling | Local and CI |
| CI | GitHub Actions | Build, test, architecture and security checks |

Exact dependency and image versions are pinned in manifests, lockfiles, wrapper configuration, and Compose when those executable files are introduced. The project's Java selection is project-scoped; contributors must not change the operating system's global Java default solely for this repository.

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
├── backend/                 # Backend package scaffold; executable Maven workspace pending
├── frontend/                # Frontend placeholder; Angular workspace pending
├── infrastructure/
│   └── docker/              # Docker infrastructure documentation/scaffold
├── scripts/                 # Development scripts documentation/scaffold
├── docs/
│   ├── adr/
│   ├── architecture/
│   ├── development/
│   └── roadmap/
├── .github/workflows/       # CI
├── CONTRIBUTING.md
└── README.md
```

## Planned local infrastructure files
The approved target is a root-level `compose.yaml` for PostgreSQL 19 and Keycloak, plus a placeholder-only `.env.example`. These files do not yet exist and will be introduced with the executable infrastructure foundation. The populated local `.env` must be excluded through a committed Git ignore rule before anyone creates it.

The backend's internal modules are logical boundaries within one application, not separately deployed services. The exact Maven/Angular workspace files and executable scripts are introduced with the foundation implementation.

## Local development
Use Ubuntu as the native development environment for Java/Spring Boot and Angular. Start Docker on demand for PostgreSQL and Keycloak. Docker is not required to start automatically at system boot. A host PostgreSQL server is not required.

See [Local development environment](docs/development/local-environment.md). Commands, service names, ports, and environment variable names must match the committed Maven, Angular, and Compose files; do not infer commands from this overview before those files exist.

## Engineering and delivery principles
- Small, reviewable increments with tests alongside behavior.
- PostgreSQL is the source of truth for transactional state.
- No cross-module repository/entity access or direct cross-module writes.
- No secrets or personal data committed to source control.
- Configuration is externalized by environment.
- Acceptance is based on executable tests or reproducible evidence, never file presence alone.
- Architectural changes update their ADRs and affected requirements, architecture, tests, and acceptance evidence.

## Project roadmap
The 30-day / approximately 150-hour envelope is a planning constraint for a credible MVP and learning outcome, not a guarantee of production completeness. See [Implementation plan](docs/roadmap/implementation-plan.md) and [Acceptance matrix](docs/roadmap/acceptance-matrix.md).

## License
License to be selected before external reuse or distribution.
