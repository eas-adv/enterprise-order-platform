# Enterprise Order Platform

A production-minded order management platform built to demonstrate senior-level full-stack engineering with Java, Spring Boot, Angular, PostgreSQL, and cloud-native practices.

> **Project status:** Initial foundation. The implementation will be delivered incrementally, with working software, automated tests, architecture decisions, and reproducible local development as the primary outcomes.

## Product vision

Provide a reliable platform for managing customers, products, inventory, and orders across a clear business workflow. The system is designed as a modular monolith first, preserving explicit domain boundaries and leaving room for selective service extraction when measurable requirements justify the added operational complexity.

## Engineering goals

- Model business capabilities and invariants explicitly.
- Build maintainable APIs with validation, consistent errors, and clear contracts.
- Apply authentication and authorization from the beginning.
- Use PostgreSQL as the transactional source of truth.
- Test business rules and persistence behavior, including integration boundaries.
- Introduce asynchronous messaging only where it provides clear business or operational value.
- Make local execution reproducible with containers.
- Automate build, test, and quality checks in CI.
- Add observability through structured logs, metrics, and distributed tracing.
- Document trade-offs so engineers can understand not only what was built, but why.

## Planned technology baseline

| Area | Planned technology |
|---|---|
| Backend | Java (LTS baseline), Spring Boot |
| Frontend | Angular, TypeScript strict mode |
| Database | PostgreSQL |
| Cache | Redis, when justified by access patterns |
| Messaging | RabbitMQ initially evaluated for asynchronous workflows |
| Containers | Docker and Docker Compose |
| Cloud | AWS |
| CI/CD | GitHub Actions |
| Backend tests | JUnit, Mockito, Testcontainers |
| Frontend tests | Angular testing tools |
| Observability | OpenTelemetry, metrics, structured logging |

Exact versions will be pinned in implementation files after compatibility verification. Technology choices are subject to documented ADRs.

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

The initial architecture is a modular monolith. Modules communicate through explicit application interfaces and domain events rather than reaching into one another's internals. Database ownership and transaction boundaries will be documented. Distributed services will be considered only when independent scaling, deployment, ownership, or fault isolation creates a demonstrable benefit.

See:
- [Architecture overview](docs/architecture/overview.md)
- [Architecture decision records](docs/adr/)
- [Implementation roadmap](docs/roadmap/implementation-plan.md)

## Repository layout

```text
.
├── backend/                 # Java / Spring Boot application
├── frontend/                # Angular application
├── docs/
│   ├── adr/                 # Architecture Decision Records
│   ├── architecture/        # Architecture and domain documentation
│   └── roadmap/             # Delivery plan and acceptance criteria
├── infra/                   # Container and cloud infrastructure
├── .github/workflows/       # Continuous integration
└── README.md
```

Directories will be introduced with their first meaningful files; empty placeholder directories are intentionally avoided.

## Getting started

The runnable application is not yet implemented. Setup instructions will be added with the first executable backend and frontend slices. The intended developer experience is a documented, one-command local environment backed by Docker Compose.

## Delivery principles

- Small, reviewable increments.
- Tests accompany business behavior.
- No secrets committed to the repository.
- Configuration is externalized by environment.
- API and architectural changes are documented.
- A feature is not considered complete until its acceptance criteria and automated checks pass.

## Project roadmap

The initial 30-day plan is an engineering learning and portfolio delivery target, not a claim that a complete enterprise production system can be built in that period. The goal is a credible, working MVP with demonstrable engineering quality.

See [Implementation plan](docs/roadmap/implementation-plan.md).

## License

License to be selected before external reuse or distribution.
