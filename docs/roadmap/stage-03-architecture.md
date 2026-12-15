# Stage 03 — Backend Architecture and Module Structure

- **Date opened:** 2026-12-15
- **Status:** In progress — baseline verified; structural guardrails committed; local architecture-test validation pending
- **Repository:** `eas-adv/enterprise-order-platform`
- **Branch:** `main`
- **Baseline commit:** `d4f345c424d1df654dae3ae315c7d663788ecb4f`

## Baseline audit

- One Maven project and one Spring Boot deployable are present, consistent with the modular-monolith decision.
- Java package roots exist for the eight business modules: identity, customers, catalog, inventory, orders, processing, notifications and audit.
- The existing package layout uses `api`, `application`, `domain` and `infrastructure` layers.
- Inventory contains placeholder types only; its TODOs describe future behavior and are not implemented in this stage.
- No executable backend test classes existed at the baseline.
- A clean Maven build and package verification passed on JDK 25.0.5.1 with Java release 25. No tests were discovered at that baseline.
- The Maven Wrapper resolves Maven 3.10.3, while ADR 0003 records the 3.9.x line. This remains an explicit compatibility/documentation discrepancy; it was not silently changed.

## Construction recorded

- Documented consistent package responsibilities and the `application.contract` convention.
- Made the permitted cross-module dependency matrix explicit.
- Added initial ArchUnit guardrails for domain independence from Spring/JPA, API isolation from infrastructure, and cycle prevention.
- Kept the eight modules inside the existing Maven project. No new service, Maven subproject, persistence migration or business behavior was introduced.
- Business implementation and persistence details remain assigned to later roadmap stages.

## Acceptance criteria

- [x] One Maven application remains the only backend deployable.
- [x] Eight business module roots and their intended ownership are documented.
- [x] Package/layer conventions and the permitted dependency matrix are documented.
- [x] Initial ArchUnit test source is present.
- [ ] JDK 25 clean verification passes with the new architecture test.
- [ ] ArchUnit tests execute and pass.
- [ ] Local checkout is synchronized with the validated GitHub commit and clean.

## Scope boundary

This stage establishes structural conventions and executable baseline guardrails. It does not claim that all cross-module contracts have been implemented or that the complete allowed-dependency matrix is already enforced by executable rules. It does not implement inventory behavior, domain aggregates, database schemas, Flyway migrations, OIDC integration or frontend code.
