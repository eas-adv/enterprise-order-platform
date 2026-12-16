# Roadmap Execution Log

This log records actual repository changes and validation evidence for the eight construction stages. A stage is not complete merely because its planned files exist.

## Stage 01 — Repository and documentation audit

- **Date:** 2026-12-15
- **Status:** Completed — repository/documentation audit scope only
- **Baseline inspected:** a2d5a5542c2dbc05df1ea130610534ab3e1e2a61
- **Artifacts:** [Stage 01 audit report](stage-01-audit.md); updated root README; backend README; local environment guide; development workflow; decision register.
- **Verified findings:** backend Maven/Spring Boot bootstrap exists; Angular workspace and Compose infrastructure did not exist at the audited baseline; no Flyway migrations or executable backend tests were present; CI only checked selected documentation files.
- **Corrections:** stale statements about the backend build and .gitignore were corrected; workflow guidance now matches direct-to-main and strict GitHub/Ubuntu alternation.
- **Open item:** Maven distribution 3.10.3 in the wrapper conflicts with the Maven 3.9.x line in ADR 0003; no silent version change was made.
- **Validation:** repository tree and documentation were inspected on GitHub. This stage does not claim local Docker, Angular, database, OIDC, or business behavior validation.

## Stage 02 — Development infrastructure

- **Date:** 2026-12-15
- **Status:** Completed — Compose configuration and Ubuntu runtime validation passed
- **Artifacts:** root compose.yaml; placeholder-only .env.example; PostgreSQL initialization script; infrastructure operating guide; updated local environment guide.
- **Services:** PostgreSQL 19.0-alpine3.25; Keycloak 26.8.3 in local development mode.
- **Isolation:** separate enterprise_order_platform and keycloak databases and separate login roles; host ports bind to loopback; PostgreSQL data uses a named volume.
- **Ubuntu validation:** Docker Engine started successfully on demand; docker compose up -d --wait --wait-timeout 300 completed; both services reported healthy.
- **Database validation:** both databases exist; eop_app authenticated to enterprise_order_platform and owns it; keycloak authenticated to keycloak and owns it. Both checks used TCP connections and the credentials from the ignored local .env.
- **Keycloak validation:** HTTP request to http://localhost:8081/ returned 302, confirming an HTTP response from the service; container healthcheck reported healthy.
- **Repository validation:** local checkout reported main...origin/main with no changes after runtime tests.
- **Security boundary:** local credentials remain in ignored .env; no secret values were committed or included in this log. Host ports are loopback-bound. Keycloak uses development mode and is not production-ready.
- **Evidence detail:** [Stage 02 runtime validation report](stage-02-runtime-validation.md).
- **Scope boundary:** this validates local infrastructure startup, health, database provisioning, role authentication and ownership. It does not yet validate application-to-database configuration, Keycloak realm/client provisioning, backend OIDC integration, backups, TLS, or production operations.

## Stage 03 — Backend architecture and module structure

- **Date:** 2026-12-15
- **Status:** Completed — initial architecture guardrails passed and local checkout synchronized
- **Baseline:** d4f345c424d1df654dae3ae315c7d663788ecb4f
- **Construction commit:** a03836cd7a6bb291d9d099a546bcbf4ae4f526ee
- **Correction commit:** bc1bf5b75f3256620844af5b0129a6e32d6e646d
- **Artifacts:** [Stage 03 architecture record](stage-03-architecture.md); expanded [module boundaries](../architecture/module-boundaries.md); ModuleBoundaryTest with initial ArchUnit rules.
- **Construction:** documented layer responsibilities and permitted cross-module contract dependencies; retained the single Maven modular monolith; introduced no business behavior or database migration.
- **Build/test validation:** from backend/, ./mvnw -B clean verify passed with OpenJDK 25.0.5.1 and Java release 25. The build compiled 45 main source files and one test class, ran all three ArchUnit tests, and repackaged the Spring Boot JAR. Surefire reported 3 tests, 0 failures, 0 errors, 0 skipped.
- **Correction:** the first test compilation exposed an invalid static import for ArchUnit slices; corrected in bc1bf5b and rerun successfully.
- **Artifact evidence:** backend/target/enterprise-order-platform-0.1.0-SNAPSHOT.jar generated (59 MB in the local verification).
- **Git validation:** local main and origin/main both at bc1bf5b; working tree clean.
- **Scope limitation:** the three automated rules cover domain independence from Spring/JPA, API isolation from infrastructure, and module-slice cycle prevention. The full permitted cross-module dependency matrix is documented but is not yet fully enforced by executable rules.
- **Open compatibility discrepancy:** Maven Wrapper 3.10.3 versus ADR 0003's Maven 3.9.x line remains unresolved and unchanged.

## Stage 04 — Persistence and security

- **Date:** 2026-12-15
- **Status:** Completed — implementation published to main and local checkout synchronized/verified clean.
- **Baseline:** d478c292fd99457e503b38708126f85d630dbbb8
- **Plan and detailed evidence:** [Stage 04 persistence and security report](stage-04-persistence-security.md).
- **Construction:** environment-driven local/test datasource settings; global Flyway V1 creating eight module schemas; Hibernate validation/OSIV-off/UTC; PostgreSQL 19 Testcontainers tests; Keycloak realm import and public PKCE client; API audience mapper and validator; stateless JWT resource server; approved realm-role converter; method security; explicit CORS.
- **Automated validation:** ./mvnw -B clean verify on OpenJDK 25.0.5.1 / Maven Wrapper 3.10.3 returned BUILD SUCCESS, with 23 tests, 0 failures, 0 errors, 0 skipped.
- **Runtime evidence:** PostgreSQL and Keycloak healthy; eight schemas owned by eop_app; OIDC discovery/JWKS and imported realm/client/roles inspected; backend connected to PostgreSQL; health returned HTTP 200; unauthenticated API returned HTTP 401; allowed CORS preflight returned HTTP 200 and disallowed origin returned HTTP 403.
- **Repository hygiene:** git diff --check passed; local .env is ignored; realm JSON contains no exported users or client secret. The Compose configuration passed docker compose config --quiet.
- **Evidence limitation:** no access token issued by the live Keycloak realm was sent to the live backend. Decoder cryptographic/issuer/expiry/audience tests use a locally generated RSA key and JWKS endpoint. Role conversion and method-level HTTP authorization are tested separately, not as one end-to-end Keycloak-claim-to-HTTP flow.
- **Warnings/open items:** Flyway reports PostgreSQL 19 is newer than its latest verified PostgreSQL version 18; Mockito emits a dynamic-agent self-attachment warning; Maven Wrapper 3.10.3 remains inconsistent with ADR 0003's Maven 3.9.x line. No changes were made to suppress or conceal these warnings.
- **Scope boundary:** no commercial tables, aggregates, inventory/order behavior, frontend browser login, resource ownership enforcement or production security/operations were added.
- **Implementation commit:** `69ca64b` (`feat(stage-04): implement persistence and security foundations`), containing 15 files, 956 insertions and one deletion. Staged diff validation passed; `git push origin main` succeeded (`069d69a..69ca64b`). Post-push verification showed `HEAD`, `origin/main` and `origin/HEAD` all at `69ca64b`, with a clean `main...origin/main` working tree. Only explicitly scoped Stage 04 paths were staged; `.env` remained excluded.
- **Closure:** Stage 04 is completed within its approved scope. The live Keycloak-issued-token/API round trip and integrated realm-claim-to-HTTP authorization remain explicit evidence gaps; they are not represented as verified. No business-domain implementation or Stage 05 work has started.

## Stage 05 — MVP domain and business capabilities

- **Planning baseline:** `21c22c08305511b064f944ff267437fb3286d89e`.
- **Status:** Planning approved; implementation not started.
- **Plan:** [Stage 05 — Domain and MVP](stage-05-domain-mvp.md).
- **Planning actions:** aligned the implementation plan to the eight-stage construction roadmap; documented work packages 5.0–5.7; recorded the approved commercial baseline, architecture constraints, critical acceptance scenarios and explicit exclusions; registered design decisions that must close before affected implementation; added Stage 05 acceptance rows.
- **Audit contract proposal:** Audit owns append-only records and publishes a narrow application recording contract; producer modules call it from their application layer in the same transaction. The dependency matrix and executable ArchUnit rules must be updated before implementation of this integration.
- **Open design closures for Stage 5.0:** identity-to-customer mapping lifecycle; direct-delivery address capture/snapshot semantics; exact adjustment/cancellation reason codes; canonical idempotency representation/hash/replay behavior; auditable opening-stock operation; notification attempt/outcome scope; customer lifecycle/eligibility; complete module dependency enforcement.
- **Repository boundary:** planning/documentation only. No business source code, commercial tables, domain migrations, Angular files or runtime configuration were changed. Ubuntu was not used or modified.
- **Next gate:** complete Stage 5.0 design closure and record required ADR/architecture updates. Only then request authorization for the first implementation slice.
- **Validation:** documentation contents and cross-links must be read back from GitHub; no application build or business behavior is claimed by this planning record.

## Stage 05.0 — Domain design and contract closure

- **Date:** 2026-12-16
- **Status:** Completed — design closure only; Stage 5.1 implementation not started.
- **Approval:** user explicitly approved the consolidated nine-decision package.
- **Decisions recorded:** issuer+subject identity/customer mapping and administrator-provisioned linking; address required/snapshotted for direct delivery; exact inventory adjustment and cancellation reason codes and actor applicability; idempotency canonicalization v1 with SHA-256 and replay/conflict semantics; one-time audited opening balance; ACTIVE/INACTIVE customer lifecycle; notifications deferred with no delivery/attempt persistence; one-way producer-to-Audit contract and same-transaction audit writes.
- **Artifacts updated:** Business Rules; Domain Model; Module Boundaries; Persistence and Transactions; Security Architecture; ADR 0004, 0006, 0007 and 0009; Stage 05 plan; Decision Register; Acceptance Matrix.
- **Validation:** updated documents were fetched back from GitHub after publication and checked for approved rules and consistent Stage 5.0 status. Documentation verification only; no code, migration, API, ArchUnit or runtime behavior is claimed.
- **Next gate:** separately authorize Stage 5.1 (Customers) implementation. No implementation was started by closing this design package.

## Stage 05.1 — Customers

- **Date:** 2026-12-16
- **Status:** In progress — initial vertical slice published to `main`; local validation pending.
- **Authorization:** user explicitly authorized Stage 5.1 implementation after Stage 5.0 closure.
- **Implementation:** PF/PJ customer aggregate; local CPF validation and both legacy numeric/current alphanumeric CNPJ check-digit validation and normalization; normalized identifier database uniqueness across ACTIVE and INACTIVE; ACTIVE/INACTIVE lifecycle; customer self-profile read/update; administrator-only provisioning and status changes; issuer+subject identity link owned by Identity; customer order-eligibility application contract; Customers application service isolated from JPA persistence behind a CustomerStore port; append-only Audit recorder and same-transaction customer audit facts; RFC 9457 customer error responses.
- **Persistence:** Flyway V2 creates Customers profile, Identity customer-link and Audit record tables. Audit UPDATE/DELETE is rejected by a database trigger. Identity link uniqueness is by issuer+subject; a customer may be linked to more than one external identity because no contrary business restriction was approved.
- **Tests implemented:** CPF and numeric/alphanumeric CNPJ domain tests; MockMvc tests for customer-role denial of provisioning, administrator provisioning, linked-customer self-profile access and invalid-CPF Problem Details; PostgreSQL 19 Testcontainers tests for migrations, provisioning/link/audit, normalized uniqueness across inactive records, numeric and alphanumeric CNPJ persistence/uniqueness, unmapped-identity fail-closed behavior, order eligibility and append-only audit behavior.
- **GitHub Actions evidence:** push workflow run #66 completed successfully for code commit `c13b5c229a3466d48bae7d80f4a920f87e6a5999`, but the configured workflow only validates required project documentation; it does not compile or execute backend tests. The current implementation and test refinements are published through code commits `8517521`, `364a5ce`, `74beebf`, `f9c6718`, `c13b5c2`, `3fe69c9`, `a892163`, `066c021`, `bc83cbb` and `45d8a0b`; no backend build/test success is claimed. Local JDK 25 / PostgreSQL 19 verification remains pending.
- **Limitations:** no live Keycloak-issued-token-to-customer API round trip yet; full ArchUnit dependency-matrix enforcement remains outstanding. No catalog, inventory, order or frontend behavior is claimed.
- **Next gate:** synchronize Ubuntu to the latest `main`, run the full backend verification on JDK 25 with Docker available for Testcontainers, inspect the complete output, then fix any failures before expanding the Customers slice.

## Stage status

| Stage | Name | Status |
|---|---|---|
| 01 | Audit and documentation consolidation | Completed |
| 02 | Development infrastructure | Completed — local runtime validated |
| 03 | Backend architecture and module structure | Completed — ArchUnit tests passed; local checkout clean |
| 04 | Persistence and security | Completed — implementation commit `69ca64b` published; local checkout clean and synchronized |
| 05 | MVP domain and business capabilities | Stage 5.0 design closed; Stage 5.1 in progress — local verification pending |
| 06 | Angular frontend | Not started |
| 07 | Tests, integration and quality | Not started |
| 08 | Automation and production-readiness preparation | Not started |
