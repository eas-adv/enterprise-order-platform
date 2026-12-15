# Stage 03 — Backend Architecture and Module Structure

- **Date opened:** 2026-12-15
- **Date completed:** 2026-12-15
- **Status:** Completed — structural conventions, ArchUnit validation and local synchronization verified
- **Repository:** `eas-adv/enterprise-order-platform`
- **Branch:** `main`
- **Baseline commit:** `d4f345c424d1df654dae3ae315c7d663788ecb4f`
- **Construction commit:** `a03836cd7a6bb291d9d099a546bcbf4ae4f526ee`
- **ArchUnit correction commit:** `bc1bf5b75f3256620844af5b0129a6e32d6e646d`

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
- The initial ArchUnit test build exposed an incorrect static import for `slices`; the import was corrected in commit `bc1bf5b75f3256620844af5b0129a6e32d6e646d`.

## Acceptance criteria

- [x] One Maven application remains the only backend deployable.
- [x] Eight business module roots and their intended ownership are documented.
- [x] Package/layer conventions and the permitted dependency matrix are documented.
- [x] Initial ArchUnit test source is present.
- [x] JDK 25 clean verification passes with the new architecture test.
- [x] ArchUnit tests execute and pass.
- [x] Local checkout is synchronized with the validated GitHub commit and clean.

## Validation evidence

- **Runtime:** OpenJDK 25.0.5.1; Maven Wrapper distribution 3.10.3.
- **Command:** `./mvnw -B clean verify`, executed from `backend/`.
- **Build result:** `BUILD SUCCESS`; 45 main source files compiled; one test class compiled; Spring Boot executable JAR repackaged.
- **ArchUnit report:** `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` in `com.easadv.enterpriseorderplatform.architecture.ModuleBoundaryTest`.
- **Artifact:** `backend/target/enterprise-order-platform-0.1.0-SNAPSHOT.jar` generated (59 MB in the local verification).
- **Git synchronization:** local `main` at `bc1bf5b`, matching `origin/main`; `git status --short --branch` reported `## main...origin/main` with no pending changes.

## Scope boundary and remaining work

This stage establishes structural conventions and executable baseline guardrails. It does not claim that all cross-module contracts have been implemented or that the complete allowed-dependency matrix is already enforced by executable rules. The three passing rules verify domain independence from Spring/JPA, API isolation from infrastructure, and absence of module-slice cycles.

It does not implement inventory behavior, domain aggregates, database schemas, Flyway migrations, OIDC integration or frontend code. The Maven Wrapper 3.10.3 versus ADR 0003's Maven 3.9.x line remains an explicit discrepancy for a separately approved decision.
