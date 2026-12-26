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
- **Status:** Stage 5.0 design closure completed; Stage 5.1 Customers implemented and locally verified; Stage 5.2 Catalog implementation published and locally verified; Stage 5.3 Inventory design approved and implementation authorized but not started.
- **Plan:** [Stage 05 — Domain and MVP](stage-05-domain-mvp.md).
- **Planning actions:** aligned the implementation plan to the eight-stage construction roadmap; documented work packages 5.0–5.7; recorded the approved commercial baseline, architecture constraints, critical acceptance scenarios and explicit exclusions; added Stage 05 acceptance rows.
- **Stage 5.0 closure:** all nine design decision areas were explicitly approved and recorded in requirements, architecture and ADRs. See the Stage 05.0 record below.
- **Stage 5.1 evidence:** Customers vertical slice passed local JDK 25 `./mvnw -B clean verify` with PostgreSQL 19 Testcontainers: 46 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS. See the detailed Stage 05.1 record below.
- **Remaining Stage 05 scope:** Catalog implementation/verification, Inventory, Orders, Processing, full cross-module dependency enforcement, integrated security/ownership evidence and Stage 5.7 acceptance/closure remain open. Each next work package is gated by its own authorization where specified.
- **Repository boundary:** implementation and documentation are published directly to `main`; local Ubuntu validation is performed by the user after synchronization. No Stage 06 frontend work is claimed.
- **Validation boundary:** Stage 5.1 success does not mean Stage 05 as a whole is complete. Stage 05 closes only after the principal commercial workflow and all required acceptance evidence are complete.
## Stage 05.0 — Domain design and contract closure

- **Date:** 2026-12-16
- **Status:** Completed — design closure only; Stage 5.1 implementation not started.
- **Approval:** user explicitly approved the consolidated nine-decision package.
- **Decisions recorded:** issuer+subject identity/customer mapping and administrator-provisioned linking (the then-approved rule, superseded by ADR 0012 on 2026-12-20); address required/snapshotted for direct delivery; exact inventory adjustment and cancellation reason codes and actor applicability; idempotency canonicalization v1 with SHA-256 and replay/conflict semantics; one-time audited opening balance; ACTIVE/INACTIVE customer lifecycle; notifications deferred with no delivery/attempt persistence; one-way producer-to-Audit contract and same-transaction audit writes.
- **Artifacts updated:** Business Rules; Domain Model; Module Boundaries; Persistence and Transactions; Security Architecture; ADR 0004, 0006, 0007 and 0009; Stage 05 plan; Decision Register; Acceptance Matrix.
- **Validation:** updated documents were fetched back from GitHub after publication and checked for approved rules and consistent Stage 5.0 status. Documentation verification only; no code, migration, API, ArchUnit or runtime behavior is claimed.
- **Next gate:** separately authorize Stage 5.1 (Customers) implementation. No implementation was started by closing this design package.

## Stage 05.1 — Customers

- **Date:** 2026-12-16
- **Status:** Implementation and local automated verification completed; Stage 5.2 awaits separate authorization.
- **Authorization:** user explicitly authorized Stage 5.1 implementation after Stage 5.0 closure.
- **Implementation:** PF/PJ customer aggregate; local CPF validation and both legacy numeric/current alphanumeric CNPJ check-digit validation and normalization; normalized identifier database uniqueness across ACTIVE and INACTIVE; ACTIVE/INACTIVE lifecycle; customer self-profile read/update; administrator-only provisioning and status changes; issuer+subject identity link owned by Identity; customer order-eligibility application contract; Customers application service isolated from JPA persistence behind a CustomerStore port; append-only Audit recorder and same-transaction customer audit facts; RFC 9457 customer error responses.
- **Persistence:** Flyway V2 creates Customers profile, Identity customer-link and Audit record tables. Audit UPDATE/DELETE is rejected by a database trigger. Identity link uniqueness is by issuer+subject; a customer may be linked to more than one external identity because no contrary business restriction was approved.
- **Automated verification:** local `./mvnw -B clean verify` on OpenJDK 25.0.5.1 with Docker Engine 29.10.2 returned **BUILD SUCCESS**. Surefire reported **46 tests, 0 failures, 0 errors, 0 skipped**. Test groups: Customer domain 5; CPF/CNPJ 8; Customers application integration 10; Spring persistence context 1; Flyway PostgreSQL 1; JWT decoder 5; Keycloak role converter 3; audience validator 3; HTTP security 7; module boundaries 3.
- **PostgreSQL evidence:** Testcontainers started `postgres:19.0-alpine3.25`; Flyway and Spring persistence tests passed. Customer integration tests exercised provisioning, issuer+subject link, audit facts, ACTIVE/INACTIVE eligibility, uniqueness across statuses, append-only audit, API role restrictions and profile access. Current alphanumeric CNPJ `00.000.000/E08G-12` was normalized to `00000000E08G12`; PostgreSQL uniqueness was verified.
- **Build artifact:** Spring Boot executable JAR was packaged successfully at `backend/target/enterprise-order-platform-0.1.0-SNAPSHOT.jar`.
- **Known non-fatal warnings:** Flyway reports PostgreSQL 19 is newer than its latest verified PostgreSQL major 18; Mockito/Byte Buddy dynamically attached an agent. Maven Wrapper 3.10.3 versus ADR 0003's Maven 3.9.x line remains unresolved.
- **Limitations:** no live Keycloak-issued-token-to-customer API round trip yet; full ArchUnit dependency-matrix enforcement remains assigned to Stage 5.6. No catalog, inventory, order or frontend behavior is claimed. Stage 5.1 verification does not close Stage 5.6 or Stage 5.7.
- **Next gate:** Stage 5.1 is complete within its stated scope. Stage 5.2 Catalog was subsequently authorized and is recorded in the following execution entry.
## Stage 05.2 — Catalog

- **Date:** 2026-12-16
- **Status:** Implementation published to main and locally verified — JDK 25 clean Maven build and PostgreSQL 19 Testcontainers suite passed on 2026-12-16.
- **Authorization:** user explicitly approved the consolidated Catalog decision package and authorized advancement.
- **Specification:** [Stage 5.2 Catalog Domain and Implementation Specification](stage-05-2-catalog-design.md).
- **Approved rules:** server UUID; normalized unique SKU across all statuses; required bounded description; final nonnegative BRL price using BigDecimal/NUMERIC(19,2) with excess scale rejected; ACTIVE/INACTIVE lifecycle; authenticated reads; administrator-only writes; same-transaction Audit facts; published product eligibility/current-price contract.
- **Published implementation:** Product domain and lifecycle; ProductStore port and ProductDirectory/ProductSnapshot contract; application service; JPA persistence adapter and Flyway V3; REST create/list/read/update/status endpoints; scoped RFC 9457 exception handling; domain and PostgreSQL/MockMvc integration tests; Flyway and Spring persistence tests updated for migration V3.
- **Implementation boundary:** Catalog owns product identity and commercial data only. Inventory owns stock. Orders will own immutable order-line snapshots. Categories, brands, media, variants, barcode, promotions, discounts, freight, tax/fiscal logic and multiple currencies remain excluded.
- **GitHub Actions:** push-triggered CI run 133 completed successfully for commit `212648a`; its only job was Repository validation/documentation checks. It did not compile the backend or execute Java/Testcontainers tests.
- **Local verification evidence (2026-12-16):** user synchronized Ubuntu to `e6a6365a3934927ccb642d79b9ed878503bff73d` (matching `origin/main`) and ran `./mvnw -B clean verify` from `backend/` with OpenJDK/Javac 25.0.5.1 and Docker Engine 29.10.2. Testcontainers started `postgres:19.0-alpine3.25`. Surefire reported **66 tests, 0 failures, 0 errors, 0 skipped**; the executable Spring Boot JAR was packaged and Maven returned **BUILD SUCCESS** (49.419 seconds). Test groups: Customer domain 5; CPF/CNPJ 8; Customers integration 10; Product domain 7; Catalog integration 13; persistence context 1; Flyway PostgreSQL 1; JWT decoder 5; Keycloak role converter 3; audience validator 3; HTTP security 7; module boundaries 3. Catalog integration evidence includes normalized SKU uniqueness, lifecycle/eligibility, pagination and sorting, API authorization/validation, audit facts and audit-failure rollback. The run emitted non-fatal Flyway PostgreSQL-19-verification, Mockito/Byte Buddy dynamic-agent and Maven Wrapper/ADR version discrepancy warnings; none caused test/build failure. This is automated local verification with PostgreSQL Testcontainers, not a live Keycloak-issued-token-to-API round trip.

## Stage status

| Stage | Name | Status |
|---|---|---|
| 01 | Audit and documentation consolidation | Completed |
| 02 | Development infrastructure | Completed — local runtime validated |
| 03 | Backend architecture and module structure | Completed — ArchUnit tests passed; local checkout clean |
| 04 | Persistence and security | Completed — implementation commit `69ca64b` published; local checkout clean and synchronized |
| 05 | MVP domain and business capabilities | Stage 5.0 design closed; Stage 5.1 Customers and Stage 5.2 Catalog implemented and locally verified; Stage 5.3 Inventory design approved; initial implementation slice published; local verification pending |
| 06 | Angular frontend | Not started |
| 07 | Tests, integration and quality | Not started |
| 08 | Automation and production-readiness preparation | Not started |


## Stage 05.3 — Inventory design approval

- **Date:** 2026-12-16
- **Status:** Design approved and implementation authorized; no Inventory code or migration has been started.
- **Authorization:** user approved the complete consolidated Stage 5.3 package.
- **Specification:** [Stage 5.3 Inventory Design and Implementation Specification](stage-05-3-inventory-design.md).
- **Decisions:** BIGINT/Java long quantities; missing balance reads as zero; OPENING_BALANCE required before all later adjustments/reservations; one reservation batch per order lifetime; only RESERVED→CONSUMED/RELEASED; append-only adjustment history; authenticated balance reads; operator/admin manual adjustments; same-transaction Audit for every successful material stock operation; Orders FK deferred to Stage 5.4; safe row creation, deterministic SELECT FOR UPDATE and conditional state updates.
- **Persistence design:** V4 planned with stock_balance, stock_adjustment, stock_reservation header and stock_reservation_line. Unique reservation header order_id enforces one batch even after terminal state. Cross-schema Catalog FK allowed; no Orders FK yet.
- **Contracts:** Inventory publishes availability, reserve, consume and release contracts. Orders consumes availability/reserve/release; Processing consumes reservation consumption. Synchronous calls participate in the caller's existing transaction.
- **Concurrency and acceptance:** deterministic ascending UUID locking, DB CHECK constraints, coordinated PostgreSQL 19 Testcontainers tests for oversell, multi-item rollback, duplicate opening/batch, adjustment/reservation contention and consume/release races.
- **Artifacts:** Stage 5.3 specification; Business Rules; Domain Model; Module Boundaries; Persistence and Transactions; Decision Register; Acceptance Matrix; Stage 05 plan.
- **Validation boundary:** documentation and design approval only. No Java implementation, Flyway V4, API, Testcontainers behavior or runtime validation is claimed.
- **Next action:** begin Stage 5.3 implementation on GitHub main, following the approved specification; then synchronize Ubuntu for user-run JDK 25 verification.

## Stage 05.3 — Inventory initial implementation slice

- **Date:** 2026-12-16
- **Status:** Initial implementation published to main; local JDK 25 compilation and PostgreSQL 19 Testcontainers verification pending.
- **Specification:** approved [Stage 5.3 Inventory specification](stage-05-3-inventory-design.md).
- **Published persistence:** Flyway V4 creates stock balance, stock adjustment, reservation header and reservation line tables; balance/reason/state constraints; unique opening-balance index; append-only adjustment trigger; unique order reservation header.
- **Published domain/application:** balance invariants and exact arithmetic; adjustment reason/sign rules; terminal reservation states; availability/reserve/consume/release contracts; transactional opening, adjustment, multi-line reservation, consumption and release use cases; actor provider derived from validated JWT security context.
- **Published infrastructure:** JDBC persistence adapter with safe insert-if-absent, deterministic product UUID row locking, SELECT FOR UPDATE, conditional state update and transaction-scoped advisory lock per order.
- **Published API:** authenticated balance lookup; INVENTORY_OPERATOR/ADMINISTRATOR opening and adjustment endpoints; request DTOs and RFC 9457 Problem Details.
- **Tests added:** domain unit tests; PostgreSQL 19 Testcontainers integration scenarios for opening, D3 prerequisite, adjustment vs reserved quantity, multi-product reserve, consume/release, one-batch-per-order, insufficient-item rollback, audit-failure rollback and final-unit contention. Flyway and Spring persistence tests now expect V4.
- **Known incomplete scope:** paginated balance listing, full API authorization/validation tests, concurrent opening race, adjustment/reservation race, consume/release race, and full dependency-matrix ArchUnit enforcement remain. Product existence semantics for balance reads need final boundary review because Inventory must not read Catalog internals.
- **Validation boundary:** no local Maven run has yet been performed against this commit series. CI repository-documentation validation, if any, is not backend build evidence. Do not mark Stage 5.3 complete until user-run `./mvnw -B clean verify` and all remaining acceptance evidence pass.


## Stage 05.5 — Processing, fulfillment and cancellation (consolidated local verification)

- **Date:** 2026-12-16
- **Status:** All implementation increments 5.5.1–5.5.4 published to `main`; consolidated local automated verification passed. Final documentation synchronization to the user's local checkout is pending.
- **Approved scope delivered:** conditional lifecycle `CONFIRMED -> PROCESSING -> COMPLETED` and `CONFIRMED -> CANCELLED`; role/reason/ownership-controlled cancellation; atomic reservation release/consumption; immutable fulfillment completion evidence; actor/time/proof reference; same-transaction audit; owner/operations evidence read; cross-module race, rollback, state-machine and security acceptance tests.
- **Final corrections:** migration integration expectation updated to seven migrations through V7; Orders PostgreSQL test reset includes `processing.fulfillment_completion` before truncating referenced order rows; completion evidence ownership resolves issuer+subject customer mapping before querying order evidence so an unmapped CUSTOMER is denied with 403.
- **Local verification evidence (2026-12-16):** user synchronized implementation fixes and ran `./mvnw -B clean verify` on Java 25.0.5.1. Maven returned **BUILD SUCCESS**; **155 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL 19 Testcontainers suites, HTTP security, module-boundary checks and executable JAR packaging all passed.
- **CI policy:** no Stage 5.5 GitHub Actions run was triggered. Workflow remains manual-dispatch-only; one consolidated CI run remains deferred to conserve GitHub Actions Free quota.
- **Non-fatal warning:** Flyway reports PostgreSQL 19 is newer than its latest verified PostgreSQL major version 18. No failing test or build issue remains from this warning.
- **Closure gate:** after the final documentation commits are synchronized locally, verify `HEAD == origin/main` and a clean working tree before formally closing Stage 5.5.


## Stage 05 — Consolidated status after Stage 5.5 (2026-12-16)

- **Status:** Stage 5.0 design closure and implementation increments 5.1 Customers, 5.2 Catalog, 5.3 Inventory, 5.4 Orders and 5.5 lifecycle/fulfillment are complete and locally verified. The consolidated Stage 5.5 JDK 25 `./mvnw -B clean verify` passed with 155 tests, 0 failures, 0 errors and 0 skipped; PostgreSQL 19 Testcontainers suites and executable JAR packaging passed.
- **Synchronization:** the user confirmed local `main` and `origin/main` both at `c4bc1c884e5d7dd5f9bafc74af61d75ddfaeb06e`, with a clean working tree. Stage 5.5 is closed.
- **Next Stage 05 work:** 5.6 cross-cutting audit/security/integration closure (complete ArchUnit dependency matrix, audit atomicity/append-only acceptance across operations, authorization/ownership matrix, sensitive-log review, Notifications dependency isolation, and live Keycloak-issued-token-to-backend HTTP round trip); then 5.7 final Stage 05 acceptance and evidence report.
- **Later roadmap:** Stage 06 Angular 22 frontend; Stage 07 integrated tests and quality; Stage 08 automation and production-readiness preparation.
- **CI quota policy:** `.github/workflows/ci.yml` remains manual-dispatch-only. No CI run was triggered for Stage 5.5. One consolidated Actions run remains deferred until the user authorizes the final point after the relevant implementation/validation work.
- **Known non-blocking alignment items:** Flyway's PostgreSQL 19 support-verification warning (latest verified major 18), Mockito/Byte Buddy dynamic-agent warning, and Maven Wrapper distribution 3.10.3 versus ADR 0003's Maven 3.9.x line discrepancy remain visible and unresolved; do not silently suppress or alter them.

## Stage 05.6.1 — Complete executable module dependency matrix

- **Date:** 2026-12-16
- **Status:** Source implementation and documentation published to `main`; consolidated local verification pending after Stage 5.6.6.
- **Scope:** Convert the approved eight-module dependency matrix into executable ArchUnit guardrails without changing production behavior.
- **Implementation:** Replaced the partial provider-specific checks with a rule for each consumer module (identity, customers, catalog, inventory, orders, processing, notifications and audit). Undeclared provider dependencies are rejected. For declared providers, direct imports of provider API, domain, infrastructure and application implementation packages are rejected; published application contracts remain the only permitted cross-module entry points. Audit's existing `AuditRecorder`/`AuditEvent` contract in `audit.application` is documented as the current package-layout exception.
- **Preserved rules:** domain framework independence; API isolation from infrastructure; application isolation from HTTP API; absence of module cycles.
- **Files:** `backend/src/test/java/com/easadv/enterpriseorderplatform/architecture/ModuleBoundaryTest.java`; `docs/architecture/module-boundaries.md`; `docs/roadmap/stage-05-domain-mvp.md`; `docs/roadmap/acceptance-matrix.md`.
- **Commits:** implementation `bde15bd5cbc5cdef002d78493234e8f343caf32f`; architecture documentation `6624a676e09b75a780f6cdcdeb58ec6a6d2724f6`; Stage 05 roadmap `2025828043de76f6fff0a98607a92bdc3f4f9042`; acceptance matrix `879ff257484b9a741a60b085841427dc1938f7e1`.
- **Verification boundary:** no Maven compilation, test execution or GitHub Actions run was performed for this increment. It will be included in the single consolidated Stage 5.6 local verification after all six increments. Do not treat source publication as build success.
- **Next:** Stage 5.6.2 — audit append-only behavior, operation coverage and same-transaction rollback acceptance.


## Stage 05.6.2 — Audit append-only behavior, coverage and transaction atomicity

- **Date:** 2026-12-16
- **Status:** Migration, integration tests and documentation published to `main`; consolidated local verification pending after all Stage 5.6 increments.
- **Audit append-only hardening:** V2's row-level UPDATE/DELETE trigger remains unchanged. New migration V8 adds a statement-level BEFORE TRUNCATE trigger using the same rejection function, closing the table-truncation bypass.
- **Acceptance coverage:** customer integration tests now assert action, actor issuer, actor subject and timestamp; UPDATE, DELETE and TRUNCATE are rejected. Failure injection verifies customer provisioning rolls back both customer profile and identity link, and profile/status changes roll back. Catalog failure injection verifies commercial update and status change rollback. Existing tests already cover Catalog create rollback, Inventory opening/adjustment/reserve/consume/release rollback, Orders placement/cancellation rollback and Processing start/completion rollback across the real Inventory/Orders/Processing transaction.
- **Migration/test alignment:** V8 added to the global Flyway sequence; Spring persistence and Flyway integration expectations updated from seven to eight migrations.
- **Files:** `backend/src/main/resources/db/migration/V8__protect_audit_append_only_truncate.sql`; Customer, Catalog, Flyway and Spring persistence integration tests; `docs/architecture/security-architecture.md`; `docs/roadmap/stage-05-domain-mvp.md`; `docs/roadmap/acceptance-matrix.md`.
- **Commits:** migration `c1670b2ca828e90c3e009ffa773a7c670d8ffcf4`; customer audit tests `18e44bb42cc23b1bba8ed7b0bdc4db872dca6193`, `3c8b944c0c6577aeeaa71a34f44bff457d16d6d8`, `43c1f5b17b6de67b43d46da8099b97274fea5174`; Catalog rollback tests `1346ec9931f1033459d9592fb948b491af8b1a63`; migration expectations `06f5c6dd9443ec4cfae55234d7f6347fbff8f159`, `b77ec719c1bdb4d128a9705c92571a707939f8ef`.
- **Verification boundary:** no Maven build or CI run was performed. The final consolidated JDK 25/PostgreSQL 19 verification remains scheduled after 5.6.6.
- **Next:** Stage 5.6.3 — role authorization matrix and customer/resource ownership isolation.


## Stage 05.6.3 — Role authorization matrix and resource ownership isolation

- **Date:** 2026-12-16
- **Status:** Role/ownership acceptance tests and architecture documentation published to `main`; consolidated local verification pending after all Stage 5.6 increments.
- **Role gates added:** route-level negative tests for INVENTORY_OPERATOR against Orders/Processing/Customer administration/Catalog administration; FULFILLMENT_OPERATOR against Inventory/Catalog/Customer administration and order placement; CUSTOMER against Inventory and administrative mutations. Cancellation route tests prove FULFILLMENT_OPERATOR/ADMINISTRATOR pass the route gate and an unmapped CUSTOMER fails closed. Administrator tests assert authorized calls pass method security and reach resource lookup (404 for nonexistent IDs rather than 403).
- **Cancellation rules added:** unit tests for CUSTOMER_REQUEST-only customer cancellation, operational-reason-only fulfillment cancellation, and administrator-only ADMINISTRATIVE_CORRECTION.
- **Existing ownership evidence reviewed:** PostgreSQL-backed order detail test confirms customer can read own order and a different mapped customer receives not found; completion-evidence integration test confirms owner access and hides evidence from another customer; unmapped CUSTOMER receives forbidden. Identity mapping remains exact issuer+subject and fail-closed.
- **Documentation:** complete capability matrix added to `docs/architecture/security-architecture.md`; Stage 5.6 roadmap and acceptance row updated.
- **Files:** `backend/src/test/java/com/easadv/enterpriseorderplatform/security/SecurityHttpIntegrationTest.java`; `backend/src/test/java/com/easadv/enterpriseorderplatform/orders/application/OrderPlacementServiceTest.java`; security architecture and Stage 05 roadmap documents.
- **Commits:** HTTP role matrix `c55f52950d6a486ff2e140643a0e3572f5a8464b`, administrator route gate `be576596635d6d5ca3bf356b9dc57809cbb69edd`, cancellation rules `8bbafdbbe32d7fe9a0e9b8185f43aceb736e80bf`, customer cancellation restriction `c3d99758fc3cc7a19e638ba4f0303f3644003109`.
- **Verification boundary:** tests have not yet been compiled or run; no GitHub Actions run was triggered. Live Keycloak-issued-token-to-backend testing remains Stage 5.6.5.
- **Next:** Stage 5.6.4 — sensitive-data/logging, exception and repository secret review.

## Stage 05.6.4 — Sensitive-data, logging, exception and repository-secret review

- **Date:** 2026-12-16
- **Status:** Logging/configuration guardrails, privacy test and documentation published to main; consolidated local verification pending after all six Stage 5.6 increments.
- **Logging controls:** local application package level changed from DEBUG to INFO. Added an ArchUnit rule prohibiting business modules from referencing SLF4J, Log4j or JUL logging APIs; no safe-logging policy currently exists, so direct application logging is intentionally disallowed rather than risking PII/token disclosure.
- **Exception review:** CustomerTaxIdentifier returns generic required/invalid messages without embedding the supplied CPF/CNPJ. Added an API integration assertion that the invalid tax identifier response detail is generic. Customer, Product and Inventory exception handlers expose rule messages or generic conflict details; Orders and Processing map ownership, persistence and lifecycle failures to generic Problem Details.
- **API exposure review:** Customer tax/contact details are returned only to the mapped customer at /api/customers/me or to administrators on provisioning/status operations. Issuer/subject internals are not returned. Order responses exclude CPF/CNPJ; fulfillment completion responses exclude actor issuer/subject; no Audit read API is present.
- **Secret/configuration review:** tracked tree contains only .env.example among environment files, with placeholders; populated .env* is ignored. Compose and application profiles inject secrets via environment variables. Keycloak realm export has a public PKCE client, Direct Access Grants disabled, no demo users and no client secret. No external secret-scanner or penetration-test result is claimed.
- **Files:** application-local.yml; ModuleBoundaryTest.java; Customer integration test; security-architecture.md; Stage 05 roadmap and acceptance matrix.
- **Commits:** local logging 6338ead05bfaec6cea4d60596c90a4c422727820; first logger guard be67f4addccc05668c00ec244a6970bbc034eac6; complete business-module/console guard e3f5ec50156588e17741ad22c01c9578d7720ebd; CPF error privacy test 8a017ecf8ea0c4de6da0c94b6871e81d1b879e43.
- **Verification boundary:** no Maven build or CI run was performed. The final consolidated verification remains after 5.6.6.
- **Next:** Stage 5.6.5 — real Keycloak-issued JWT through the live backend HTTP security chain.

## Stage 05.6.5 — Real Keycloak-issued JWT through live backend HTTP

- **Date:** 2026-12-16
- **Status:** Isolated E2E execution passed (1 test, 0 failures/errors/skips) on JDK 25.0.5.1 with Keycloak 26.8.3 and PostgreSQL 19 Testcontainers; consolidated Stage 5.6 verification remains pending.
- **Implementation:** Added `KeycloakEndToEndIntegrationTest`, which starts Keycloak 26.8.3 and PostgreSQL 19 Testcontainers, imports the approved public-client realm, and generates a random ephemeral CUSTOMER user/password at runtime. The test performs Authorization Code + PKCE S256, exchanges the authorization code with the verifier, and sends the actual access token over HTTP to a randomly port-bound Spring Boot backend.
- **Assertions:** live backend accepts the token only after issuer/JWKS signature/time/audience validation; returned claims preserve the subject and API audience; Keycloak realm role becomes ROLE_CUSTOMER; unauthenticated request returns 401; CUSTOMER token is rejected by an ADMINISTRATOR-only route with 403.
- **No weakened flow:** public web client remains without a client secret; Direct Access Grants remain disabled. No password-grant flow is used to obtain the application access token. No static test account/password is committed.
- **Files:** `backend/src/test/java/com/easadv/enterpriseorderplatform/security/KeycloakEndToEndIntegrationTest.java`; `backend/src/test/resources/keycloak/enterprise-order-platform-realm.json`; security architecture and Stage 05 roadmap/acceptance documents.
- **Commits:** realm fixture `b55f777822254790127b72b7e1fbc772f16eb56b`; E2E test `beac5baaeb12ac4facff43cc57e0beccd57a8d77`; PKCE encoding correction `dd2323a615c15661f356f2258ff30cb94f388f0c`; OIDC `basic` scope correction `f7a0d3da63a8af56690a6c9cd30b74ca1e9f0334`; direct access-token subject assertion `a4c6be4aba286e86b34d2c9f58c9e66fad9ee666`.
- **Root cause and correction:** Keycloak's explicit `defaultClientScopes` list omitted the built-in `basic` scope, which contains the standard OIDC subject mapper. Adding `basic` restored the standard `sub` claim; the test now asserts the signed access token's subject equals the runtime-generated ephemeral user UUID. No custom mapper, `preferred_username` substitution or backend JWT-validation relaxation was introduced. A test-local `LoopbackSecureCookieManager` models browser Secure-cookie handling for localhost/127.0.0.1 only; it does not change Keycloak or backend security.
- **Isolated verification:** user-run `./mvnw -B -Dtest=KeycloakEndToEndIntegrationTest test` on JDK 25.0.5.1 returned `BUILD SUCCESS`: 1 test, 0 failures, 0 errors, 0 skipped. Keycloak 26.8.3 and PostgreSQL 19 Testcontainers started; live token assertions for issuer, signature/time, audience, subject and ROLE_CUSTOMER passed; CUSTOMER-to-ADMINISTRATOR returned 403 and unauthenticated access returned 401.
- **Verification boundary:** this is isolated test evidence, not the consolidated Stage 5.6 Maven verification. No CI run was triggered.
- **Next:** Stage 5.6.6 — Notifications isolation and consolidated cross-cutting acceptance evidence.

## Stage 05.6.6 — Notifications isolation and cross-cutting acceptance consolidation

- **Date:** 2026-12-16
- **Status:** All six Stage 5.6 increments implemented and documented on main; consolidated local verification pending.
- **Notifications evidence:** repository tree contains only Notifications package descriptors under application/domain/infrastructure; no runtime classes or Spring components. No delivery controller/service, event listener, scheduler, outbox, broker client, email/SMS adapter or worker exists. Backend POM has no messaging or mail delivery dependency.
- **Guardrails:** explicit ArchUnit rule prohibits Identity, Customers, Catalog, Inventory, Orders, Processing and Audit from depending on Notifications. A component-scanning test asserts that Notifications contributes no runtime Spring components. The future extension direction remains Notifications → Customers/Orders contracts only.
- **Consolidated Stage 5.6 coverage:** full module dependency matrix and logger/console guardrails; audit V8 append-only including TRUNCATE and business rollback tests; role matrix and customer ownership isolation; privacy/error/secret review; real Keycloak 26.8.3 Authorization Code + PKCE token through a live Spring Boot HTTP server; Notifications runtime isolation.
- **Final local gate:** one JDK 25 `./mvnw -B clean verify` run with PostgreSQL 19 and Testcontainers after all documentation is synchronized. The real Keycloak test will start its own Keycloak 26.8.3 container. CI remains manual-only and untriggered under the approved quota policy.
- **Files:** `ModuleBoundaryTest.java`; new `NotificationsIsolationTest.java`; `module-boundaries.md`; Stage 05 roadmap; acceptance matrix.
- **Commits:** explicit Notifications dependency rule `45b21a6a1ddfd9a545e1bcb8b6be0e524f16160b`; runtime component scan `668fd1a11e4a813b1f3f7747ac416e696472c64a`.
- **Verification boundary:** source implementation and documentation are complete; no final Maven build or CI result is claimed. Stage 5.6 is not formally closed until the local build passes and final docs sync is confirmed.
- **Next:** consolidated local verification, then Stage 5.7 only after acceptance evidence and formal closure.


## Stage 05.6 — Six-increment source and documentation consolidation

- **Date:** 2026-12-16
- **Status:** All six authorized increments 5.6.1–5.6.6 are implemented and documented on `main`. This records source/documentation completion and the isolated Stage 5.6.5 E2E pass; Stage 5.6 remains open pending the single consolidated local build and the user's clean synchronization confirmation.
- **Reconciled roadmap:** implementation plan, Stage 05 plan, acceptance matrix, decision register, architecture module boundaries and security architecture now consistently report the six increments as implemented and the consolidated JDK 25/PostgreSQL 19 verification as pending. Stage 5.7 remains gated.
- **Final code/test anchors:** ArchUnit dependency matrix `bde15bd5cbc5cdef002d78493234e8f343caf32f`; Audit V8 `c1670b2ca828e90c3e009ffa773a7c670d8ffcf4`; role matrix tests `c55f52950d6a486ff2e140643a0e3572f5a8464b`; sensitive-data/logging guardrails `e3f5ec50156588e17741ad22c01c9578d7720ebd`; Keycloak PKCE end-to-end test `beac5baaeb12ac4facff43cc57e0beccd57a8d77`; Notifications isolation rule/test `45b21a6a1ddfd9a545e1bcb8b6be0e524f16160b` and `668fd1a11e4a813b1f3f7747ac416e696472c64a`.
- **No premature verification claim:** the isolated Stage 5.6.5 E2E test passed, but no consolidated Stage 5.6 Maven verification has been performed and no GitHub Actions run has been started. The workflow remains `workflow_dispatch` only. The user's single consolidated CI quota is preserved.
- **Next action:** user synchronizes `main` locally, verifies clean working tree, then runs one `./mvnw -B clean verify` on JDK 25. This run includes PostgreSQL 19 and the real Keycloak 26.8.3 Testcontainers flow. Any failures must be corrected before Stage 5.6 closure; do not begin Stage 5.7 until the full build passes and documentation sync is confirmed.


### Stage 5.6 consolidated build — first compile correction

- **Date:** 2026-12-16
- **Observed result:** the first local `./mvnw -B clean verify` attempt stopped during test compilation. The new `KeycloakEndToEndIntegrationTest` imported `HttpClient`, `HttpRequest` and `HttpResponse` from `java.net`, but Java 11+ defines these APIs in `java.net.http`.
- **Correction:** changed only the three imports to `java.net.http`; no production code or security behavior changed.
- **Commit:** `e26451eb3e5a44f761057382063f07655597a1c6`.
- **Verification status:** correction is published, but the build has not yet been rerun. Stage 5.6 remains open; no CI was triggered.


### Stage 5.6 consolidated verification — first full test execution

- **Date:** 2026-12-16
- **Environment:** Java 25.0.5.1; Testcontainers Docker 29.10.2; PostgreSQL 19.0-alpine3.25; Keycloak 26.8.3.
- **Observed result:** Maven completed the test phase with **174 tests, 3 failures, 0 errors and 0 skipped**; `BUILD FAILURE`. This is not Stage 5.6 acceptance evidence.
- **Failure A — cancellation authorization ordering:** an unmapped CUSTOMER cancellation request against a nonexistent order returned 404 instead of the required fail-closed 403 because the application queried the order before resolving the principal mapping.
- **Correction A:** resolve and validate the CUSTOMER issuer+subject mapping before looking up the order; mapped owners still receive 404 for absent or non-owned orders. Published in `OrderPlacementService.java`.
- **Failure B — Customers → Identity boundary:** `CustomerApplicationService` depended on the private `identity.application.CustomerIdentityRegistry`, while the executable matrix correctly permits only published provider contracts.
- **Correction B:** published `identity.application.contract.CustomerIdentityLinker`; the Identity infrastructure adapter now implements the public linker and lookup ports, and Customers consumes those ports rather than the internal registry. This preserves the approved one-way dependency and does not weaken ArchUnit.
- **Failure C — real Keycloak login (resolved in isolated rerun):** the Authorization Code + PKCE test reached the Keycloak login page but its credential POST initially returned HTML instead of the expected redirect. Follow-up diagnosis found two test-client/fixture issues: Java `CookieManager` did not apply the browser Secure-cookie exception for loopback HTTP, and the realm's explicit default client scopes omitted `basic`, so the access token lacked `sub`. A loopback-only cookie manager and the standard `basic` client scope corrected the test without weakening OIDC, PKCE or backend JWT validation. The isolated live Keycloak-to-backend test subsequently passed 1/1.
- **Published correction commits:** contract `0c17b3ecb02fcdeeded89b16f89806fc0069dbed`; Identity adapter `1269036d55be6c77e09a989613f62cfd7ecba3e1`; Customers contract consumption `853b20bae6ec6dbf02d3888f3afadad2c6f8a93f`; cancellation authorization ordering `be8e5136aee90b3d312be107fed2de2b165f079e`.
- **Other observed results:** Notifications isolation test passed; Inventory integration (24 tests), Orders→Inventory integration (19), Orders PostgreSQL integration (6), Customers integration (12), Catalog integration (14), persistence/Flyway, JWT decoder, role converter and audience validator passed in this run. The ArchUnit suite failed only on the now-corrected Customers → Identity implementation-package dependency.
- **Next:** synchronize the corrected source and documentation, then perform the one consolidated JDK 25 `./mvnw -B clean verify` after 5.6.6. Stage 5.6 remains open; Stage 5.7 is gated. GitHub Actions remains untriggered under the approved quota policy.


## Stage 05.6 — Consolidated local verification passed

- **Date:** 2026-12-16 (local execution completed at 23:42, America/Sao_Paulo).
- **Status:** The single consolidated Stage 5.6 local verification passed. Final documentation synchronization and clean-checkout confirmation remain the administrative closure gate; Stage 5.7 remains gated until that synchronization is confirmed.
- **Environment:** OpenJDK 25.0.5.1; Maven Wrapper; Docker/Testcontainers; PostgreSQL 19.0; Keycloak 26.8.3 for the live OIDC end-to-end test.
- **Command:** `./mvnw -B clean verify`, executed from `backend/`.
- **Result:** **BUILD SUCCESS**; **174 tests, 0 failures, 0 errors, 0 skipped**; total Maven time 2 minutes 17 seconds.
- **Coverage:** Customers, Catalog, Orders, PostgreSQL/Flyway persistence, JWT decoder, role conversion, API audience validation, live Keycloak Authorization Code + PKCE token through the running backend HTTP security chain, HTTP security, Notifications isolation, Inventory, and the complete ArchUnit module-boundary suite all passed.
- **Keycloak evidence:** `KeycloakEndToEndIntegrationTest` passed 1/1 using Keycloak 26.8.3 and PostgreSQL 19 Testcontainers. The live access token passed issuer, JWKS signature/time, audience, subject and ROLE_CUSTOMER checks; unauthenticated access returned 401 and CUSTOMER access to an administrator-only operation returned 403.
- **Architecture evidence:** `ModuleBoundaryTest` passed 14/14 and `NotificationsIsolationTest` passed 1/1.
- **Test correction:** the consolidated run initially exposed one Mockito `UnnecessaryStubbing` in `customerMayOnlyUseCustomerRequestCancellationReason`. The test had stubbed `store.findDetail` even though the service correctly rejects non-`CUSTOMER_REQUEST` reasons before order lookup. The unused fixture/stub was removed; production behavior and authorization rules were not changed. The complete suite then passed.
- **Artifact:** Spring Boot executable JAR packaged at `backend/target/enterprise-order-platform-0.1.0-SNAPSHOT.jar`.
- **Non-fatal environment warnings:** Flyway reports PostgreSQL 19 is newer than its latest verified major version 18. Hikari emitted connection-validation warnings for connections closed by the Testcontainers lifecycle. Neither warning caused a test failure or build failure.
- **CI policy:** no GitHub Actions run was triggered. The workflow remains manual-only and the approved Actions quota policy is preserved.
- **Next gate:** synchronize these final source/documentation commits into the user's local `main`, confirm `HEAD == origin/main` and a clean working tree, then formally close Stage 5.6 and begin the separately scoped Stage 5.7 acceptance work.


## Stage 05.6 — Formal synchronization reconciliation

- **Date:** 2026-12-17.
- **Status:** The consolidated Stage 5.6 technical verification passed. The user confirmed the local synchronization checkpoint: `HEAD` and `origin/main` both point to `79a61ea`; the working tree is clean; `git diff --check` reports no issues.
- **Consolidated verification evidence:** JDK 25.0.5.1 `./mvnw -B clean verify` completed with BUILD SUCCESS: 174 tests, 0 failures, 0 errors and 0 skipped. PostgreSQL 19/Testcontainers, live Keycloak 26.8.3 Authorization Code + PKCE, audit append-only and rollback, role/resource ownership, 14 ArchUnit boundary tests and Notifications isolation passed.
- **CI policy:** No GitHub Actions workflow was triggered. The manual-dispatch-only workflow and approved Actions quota policy remain unchanged.
- **Documentation reconciliation:** Current status references in the acceptance matrix, implementation plan, decision register and Stage 05 plan are aligned with the verified result and synchronization evidence. Earlier execution entries are intentionally preserved as historical records of the state observed at those dates.
- **Closure boundary:** Technical verification and local synchronization gates are satisfied. Formal documentary closure remains pending publication of this reconciliation update to `origin/main`. Stage 5.7 must not begin before that publication is confirmed.


## Stage 05.6 — Formal documentary closure published

- **Date:** 2026-12-17.
- **Status:** Stage 5.6 is formally closed. The documentary reconciliation required by the prior closure gate has now been published to `main`; the six increments 5.6.1–5.6.6 remain technically verified and unchanged.
- **Technical evidence:** the user-run JDK 25.0.5.1 `./mvnw -B clean verify` completed with **BUILD SUCCESS: 174 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL 19/Testcontainers, Keycloak 26.8.3 Authorization Code + PKCE through the live backend HTTP security chain, audit append-only/rollback, role and ownership checks, 14 ArchUnit boundary tests and Notifications isolation passed.
- **Synchronization evidence:** the user confirmed `HEAD` and `origin/main` at `79a61ea`, clean working tree and clean `git diff --check` before the subsequent documentation-only commit `7cecd554`. That commit is the current published `main` parent of this reconciliation. The local checkout must fast-forward to the resulting published `main` before any further local validation; this does not invalidate the already recorded clean synchronization checkpoint.
- **Documentation scope:** current status statements in the acceptance matrix, decision register, implementation plan and Stage 05 plan are reconciled with the passed technical evidence and publication. Earlier execution entries are intentionally preserved as historical snapshots and are not retroactively rewritten.
- **CI policy:** no GitHub Actions workflow was triggered. The workflow remains manual-dispatch-only and the approved Actions quota policy is preserved.
- **Stage 5.7 gate:** the sole formal-publication prerequisite is satisfied. Stage 5.7 is now unblocked and ready for its separately scoped acceptance audit; no Stage 5.7 acceptance result is claimed by this closure record.


## Stage 05.7 — GitHub source audit and documentation alignment

- **Date:** 2026-12-17.
- **Source baseline:** `main` at `7db369ea73409319f4c8779f21951726bbd0dd2d`.
- **Status:** GitHub source review identified documentation drift in the local environment status, authenticated-read policy wording, Maven distribution baseline, and current Stage 5.6/5.7 synchronization references. The audit also identified an empty, unreferenced `InventoryAdjustmentController` placeholder; it is removed in the same source-alignment publication.
- **Changes:** align local-environment documentation with the implemented eight-module backend and Flyway V1–V8; state that active catalog and inventory-balance reads are available to any authenticated JWT principal while retaining role-restricted writes; align ADR 0003 and the decision register with Maven Wrapper distribution 3.10.3, supported by the successful 174-test JDK 25 verification; refresh acceptance-matrix and roadmap status without rewriting historical execution checkpoints.
- **Acceptance boundary:** this is a static GitHub source/documentation audit. It does not constitute the Stage 5.7 JDK 25 build, fresh Flyway/Testcontainers run, deterministic concurrency execution, or local synchronization confirmation. Stage 5.7 remains open.
- **CI policy:** no GitHub Actions workflow was run or dispatched. The approved quota policy remains unchanged.


## Stage 05.7 — Consolidated backend acceptance and closure

- **Date:** 2026-12-17.
- **Status:** **TECHNICAL ACCEPTANCE PASSED; final local synchronization gate pending.** The consolidated local verification and source/documentation audit are complete. The documentation reconciliation is now published to `main`; the user must fast-forward the local checkout to this documentation publication and confirm a clean working tree before Stage 05 is formally closed.
- **Execution:** user-run `./mvnw -B clean verify` from `backend/`, using process-scoped OpenJDK 25.0.5.1. Maven Wrapper implementation 3.3.4 selected the committed Maven distribution 3.10.3. Docker Engine 29.10.2 was available for Testcontainers; PostgreSQL 19.0-alpine3.25 and Keycloak 26.8.3 containers were exercised.
- **Result:** **BUILD SUCCESS; 179 tests, 0 failures, 0 errors, 0 skipped; process exit code 0; Maven time 3m02s; finished 2026-12-17 14:58:43 (-03:00).** The persisted evidence is `~/.local/state/enterprise-order-platform/validation/stage-5-7-clean-verify-20261217-02.log` and the matching `.exit` file. The run began with Maven's `clean` goal, recompiling 207 production and 22 test source files before the full verification lifecycle.
- **Persistence and infrastructure:** the clean run exercised the complete Flyway V1–V8 migration chain against PostgreSQL 19 through Testcontainers and the Keycloak 26.8.3 integration fixture. No migration/test failure was reported.
- **Cross-module and lifecycle evidence:** `OrdersInventoryContractIntegrationTest` passed **19/19**. It covers real Orders→Inventory reservation, insufficient-stock rollback, cancellation and reservation release, processing start, fulfillment completion and reservation consumption, audit-failure atomic rollback, immutable fulfillment evidence, ownership-scoped evidence reads, invalid transitions and coordinated competing lifecycle requests.
- **Cross-cutting evidence:** the consolidated suite includes security/JWT and live Keycloak HTTP integration, authorization and ownership, audit append-only/rollback, module dependency boundaries, Notifications isolation, API validation/error behavior and PostgreSQL-backed transactional/concurrency scenarios. The 174-test Stage 5.6 result remains preserved as a historical checkpoint; the 179-test result is the subsequent Stage 5.7 acceptance run.
- **Operational documentation:** corrected the Maven Wrapper working directory and invocation to use `backend/mvnw` from `backend/`; retained Java 21 as the machine-wide default and Java 25 as a process-scoped validation runtime; documented on-demand Docker activation and persistent validation evidence paths.
- **Synchronization checkpoint:** immediately before this documentation-only reconciliation, the user's local `HEAD` was `d8494c98381d6eab4c184d5deba987403c375e1a`, matching the then-published `main`, and the local working tree was clean. This publication advances GitHub `main`; the user must now fast-forward and confirm `HEAD == origin/main` with a clean working tree. No application source changes are required.
- **CI policy:** no GitHub Actions workflow was triggered. The approved quota policy remains unchanged; local acceptance evidence is not represented as CI evidence.
- **Closure boundary:** backend technical acceptance is complete, but formal Stage 05 closure is held only on final local synchronization. Angular browser workflows remain Stage 06; broader integrated quality and automation/production-readiness work remain Stages 07–08. This does not claim production penetration testing, production OIDC readiness, or deferred MVP capabilities.


## Stage 05.7 — Local synchronization and formal closure

- **Date:** 2026-12-17.
- **Status:** **Stage 05 formally closed.** After the Stage 5.7 documentation reconciliation was published, the user confirmed the local checkout was synchronized with GitHub main at `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`, the working tree was clean, and `git diff --check` reported no issues.
- **Technical acceptance:** the existing persisted JDK 25.0.5.1 clean Maven verification remains the acceptance evidence: BUILD SUCCESS, 179 tests, 0 failures, 0 errors, 0 skipped, process exit code 0. PostgreSQL 19 and Keycloak 26.8.3 Testcontainers, Flyway V1–V8, lifecycle/concurrency, security/ownership/audit and module-isolation checks passed.
- **CI policy:** no GitHub Actions workflow was triggered. The approved Actions quota policy remains unchanged.
- **Boundary:** this closes the backend MVP stage; it does not claim frontend implementation, production OIDC readiness, penetration testing, or deferred business capabilities.

## Stage 06 — Planning baseline published

- **Date:** 2026-12-17.
- **Source baseline:** GitHub main at `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`.
- **Status:** planning baseline published; implementation not started.
- **Deliverables:** detailed 13-step plan, endpoint and role-scope audit, Stage 6 acceptance IDs, risk controls, explicit exclusions, Stage 7 handoff, and reconciled roadmap/acceptance/decision documentation.
- **Audit findings carried into execution:** frontend directory is a placeholder without an Angular workspace; the backend APIs exist for Customers, Catalog, Inventory, Orders and Processing; CustomerController has no customer list/detail endpoint; InventoryController has no adjustment-history endpoint; ProcessingController accepts only an optional proof reference, not a file upload; the committed realm export omits the `basic` client scope described by the security execution evidence and must be reconciled before browser OIDC acceptance.
- **Scope boundary:** no Angular source, runtime configuration, dependency, backend API or test code was changed by this planning publication. No Maven, Docker or GitHub Actions execution was performed.
- **Next action:** begin Stage 06 Step 01 only after the planning package is reviewed; complete Step 02 contract inventory before initializing Angular implementation.


## Stage 06 — Step 01 scope, entry gates and acceptance baseline

- **Date:** 2026-12-17.
- **Source publication reviewed:** GitHub `main` at `a5411690641926d730132c43db2d189c6ec6a871`; Stage 06 planning source baseline remains the earlier implementation snapshot `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`. The current publication adds planning/status documentation and does not alter the backend implementation baseline.
- **Status:** **Step 01 complete.** Reviewed the business requirements, functional requirements, non-functional requirements, business rules, glossary, API contracts, security architecture, technology baseline, ADRs 0003/0007/0008/0010/0011, acceptance matrix, decision register and Stage 06 plan.
- **Traceability:** added explicit mapping of requirement groups FR-CUS, FR-CAT, FR-INV, FR-ORD, FR-RES, FR-FUL, FR-SEC, FR-API and NFR-REL/SEC/MNT/REP/OBS/PER/ACC to the dependent Stage 06 steps and ST-06 acceptance IDs. Backend invariants remain backend-owned; the UI is not a trusted duplicate of business/security rules.
- **Entry gates:** Stage 05 closure is recorded; approved technology/runtime/identity/API/testing decisions are present; role workflows and API limitations are explicit; all 13 ST-06 IDs remain distinct. The customer directory, inventory adjustment history and fulfillment file upload are not supported by current APIs and remain excluded. No unsupported feature is introduced.
- **Known downstream gate:** the committed Keycloak realm export's `defaultClientScopes` omission of `basic` remains a documented Step 05 OIDC acceptance gate. Exact Angular package pins, OIDC library and test runner remain deferred to their dependent steps. Neither issue is hidden or incorrectly treated as a Step 01 blocker.
- **Acceptance status:** ST-06-01 is **Verified** as a planning/contract review only. ST-06-02 through ST-06-13 remain **Not started**. No frontend implementation or runtime evidence is claimed.
- **Scope boundary:** documentation-only changes. No Angular workspace, backend/API source, dependencies, tests, runtime configuration, Maven, Docker or GitHub Actions were changed or executed. The approved Actions quota policy remains intact.
- **Next action:** Step 02 — API contract inventory and OpenAPI review, before initializing the Angular workspace.


## Stage 06 — Step 02 API contract inventory and OpenAPI review

- **Date:** 2026-12-17.
- **Source revision:** GitHub `main` at `169e52b8870d56151e09726ab688e706abddad8c`.
- **Reviewed source:** all five API controllers and their request/response DTOs; Catalog pagination contracts; Inventory query composition; Order placement/query/cancellation behavior; Processing completion behavior; Spring Security/CORS configuration; local/test properties; API conventions; ADRs 0007/0008; existing security HTTP integration tests.
- **Published artifact:** [Frontend API Integration Contract Inventory](../api/frontend-integration-contract.md), linked from [API Contracts](../architecture/api-contracts.md) and the Stage 06 plan.
- **Confirmed:** route inventory, payload fields, response shapes, role gates, customer ownership hiding, product visibility, sort allowlists, offset pagination, decimal-string money, UTC timestamps, order idempotency, cancellation reason restrictions, processing transitions, optional proof reference, CORS allowlist and Idempotency-Key preflight behavior.
- **Important findings:** Inventory list returns stock snapshots for all products (including inactive), not product metadata; no customer list/detail, inventory movement history or proof upload endpoints exist. Orders/Processing ProblemDetail type handling differs from Customer/Catalog/Inventory; filter-chain 401/403 are not normalized by controller advices.
- **OpenAPI gap:** no generated OpenAPI artifact/source and no springdoc dependency exist in the source revision. ADR 0008 requires generated documentation. Official springdoc docs list version 3.3.x for Spring Boot 4.2.x and the 3.3.0 release is built on Spring Boot 4.2.0. Recommended candidate: `springdoc-openapi-starter-webmvc-api:3.3.0`, with documentation generation/export protected from public access. No dependency, backend source, runtime configuration or tests were changed.
- **Acceptance:** ST-06-02 is **Partially verified**. Source-level API contract inventory is complete, but generated OpenAPI and secure export/review remain outstanding. Step 02 is not closed; Step 03 Angular workspace initialization remains blocked by the approved sequencing rule.
- **Validation boundary:** documentation-only GitHub changes. No Maven, Docker, local Ubuntu operation or GitHub Actions run.
- **Next action:** implement and validate the selected OpenAPI generation/export mechanism without weakening API security, then review the generated artifact against the published inventory before starting Step 03.


## Stage 06 — OpenAPI generator and documentation security implementation

- **Date:** 2026-12-17.
- **Base:** `main` at `bc9dee5df97d90878295337527a8ad2c849d638c`.
- **Feature branch:** `feat/stage-6-openapi-generation`.
- **Implementation commit:** `8c6b2ad4a6be93602784aba3b9a5336d5acee1dd`.
- **Changes:** add `springdoc-openapi-starter-webmvc-api:3.3.0` (API-only, no Swagger UI); define API title/version and HTTP bearer JWT scheme; tag all five API controller groups; document endpoint-level role/ownership constraints; explicitly restrict `/v3/api-docs`, nested docs paths and `/v3/api-docs.yaml` to ADMINISTRATOR; add HTTP integration tests for unauthenticated rejection, non-admin denial and administrator access.
- **Security boundary:** `anyRequest().denyAll()` remains unchanged. OpenAPI is not anonymously exposed. No production secrets, token values or real customer data are added.
- **Compatibility basis:** springdoc 3.3.x supports Spring Boot 4.2.x; 3.3.0 is built on Spring Boot 4.2.0. API-only starter intentionally avoids Swagger UI.
- **Acceptance boundary:** implementation is on a feature branch only. It is not merged to `main`, not yet compiled or tested locally, and no generated OpenAPI JSON/YAML artifact has yet been exported or reviewed. ST-06-02 remains Partially verified; Step 03 remains blocked.
- **Validation policy:** next run the backend Maven verification with process-scoped Java 25. Docker should be started only if the selected tests require Testcontainers. Do not trigger GitHub Actions.


## Stage 06 — Step 02 API contract and OpenAPI acceptance

- **Date:** 2026-12-17.
- **Status:** **Step 02 complete and accepted; ST-06-02 Verified locally.**
- **Branch and revision:** `feat/stage-6-openapi-generation`, validated HEAD `6caaec3`.
- **Implementation:** springdoc API-only 3.3.0; bearer JWT metadata for all five API controller groups; endpoint-level role/ownership descriptions; administrator-only JSON/YAML documentation endpoints; generated-model enrichment for response status/schema, media types, pagination/sorting/filtering, request constraints and error responses.
- **Validation:** user-run Java 25 Maven `clean verify` completed with **183 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; process exit code 0**. PostgreSQL and Keycloak Testcontainers integration suites passed. Focused `SecurityHttpIntegrationTest` passed 30/30. The generated `backend/target/openapi-generated.json` (approximately 37 KB) passed `python3 -m json.tool`.
- **Security:** unauthenticated and non-administrator access to OpenAPI documentation remained denied; administrator access was covered by the focused integration suite. Existing `anyRequest().denyAll()` was preserved.
- **Warnings:** Flyway PostgreSQL support notice, Mockito/Byte Buddy dynamic-agent warnings, SpringDoc default endpoint notice, expected negative-test SQL errors and Hikari connection warnings were non-blocking; no test failed.
- **CI policy:** no GitHub Actions workflow was triggered.
- **Step 03 gate:** released. The Angular workspace/toolchain work may begin under the approved six-substep plan. No Angular workspace or frontend dependency has yet been created.


## Stage 06 — Step 03 toolchain baseline and authorization

- **Date:** 2026-12-17.
- **Status:** **Authorized; workspace generation not yet started.**
- **Step 02 gate:** accepted; ST-06-02 Verified locally, with the evidence recorded above.
- **Local environment audit:** branch `feat/stage-6-openapi-generation`; HEAD `6caaec3`; clean worktree; Node.js `24.19.0` selected through NVM; npm `12.0.2`; npm registry `https://registry.npmjs.org/`; NVM and Corepack available; global Angular CLI `22.1.6`; 583 GB free disk space. No frontend package manifest, lockfile or Angular workspace exists.
- **Approved implementation baseline:** project-scoped Node.js `24.23.0` via `.nvmrc`; Angular/CLI `22.1.6`; TypeScript `6.0.x`; Angular-supported RxJS `7.x`; npm with committed `package-lock.json`; Vitest + jsdom; standalone Angular and feature-oriented organization; no NgRx, UI framework, OIDC client or Dockerized frontend in this step.
- **Isolation:** no global Node/Java setting will be changed. Angular CLI will be a local project dependency; exact transitive and patch versions will be captured in the lockfile.
- **Next execution:** synchronize the documentation commits to the Ubuntu checkout; install/select the project-scoped Node version; then create and validate the Angular workspace on this feature branch.
- **CI policy:** no GitHub Actions run will be triggered.


## Stage 06 — Step 03 Angular workspace implementation and acceptance

- **Date:** 2026-12-17.
- **Status:** **Step 03 complete and accepted; ST-06-03 Verified locally. Step 04 released.**
- **Branch and published commit:** `feat/stage-6-openapi-generation`; `feec364e0682f179ed1280bc8aaa8a0c820da006` — `feat(frontend): establish Angular 22 workspace baseline`. The user-run publication completed with push exit code 0; a subsequent fetch confirmed local HEAD and `origin/feat/stage-6-openapi-generation` both at the same commit. The working tree was clean after publication.
- **Workspace:** generated the Angular 22 standalone application under `frontend/`, with routing, strict TypeScript/Angular template checks, Vitest/jsdom unit-test integration, npm manifest and lockfile, NVM version file, editor/format/git configuration, and operational README linked to the Stage 06 plan. No competing root-level package manifest or lockfile was introduced.
- **Exact runtime and dependencies:** Node.js 24.23.0; npm 11.21.3; Angular framework packages 22.3.4; Angular CLI and Build 22.3.2; TypeScript 6.0.3; RxJS 7.8.2; Vitest 5.1.2; jsdom 31.3.0; Prettier 3.10.3; tslib 2.9.1. All 15 direct dependencies are exact versions in `package.json`; the lockfile is version 3 and contains no direct-version divergences.
- **Validation:** `npm ls --depth=0`, clean `npm ci --no-audit --no-fund`, `npm run build`, `npm test -- --no-watch --no-progress`, `npm audit`, manifest/lockfile consistency check and `git diff --check` all returned exit code 0. Vitest reported 1 test file and **2 tests passed**. npm audit reported **0 vulnerabilities**. Lockfile SHA-256: `270c2b63717531d752bbd8e87a1d394a64c4a85757d4a36775e2401fbf8809b7`.
- **Warnings and coverage boundary:** npm reported four install scripts not covered by the current allowlist (`@parcel/watcher`, `esbuild`, `lmdb`, `msgpackr-extract`); they were not automatically approved. Installation, build and tests passed without that approval. The two current tests verify scaffold creation/basic rendering only; they do not constitute business workflow or feature coverage.
- **CI policy:** no GitHub Actions workflow was triggered. No machine-wide Node.js or Java defaults were changed; frontend validation used the project-scoped Node runtime.
- **Acceptance decision:** the workspace, exact dependency baseline, reproducible lockfile, README and required local technical checks satisfy Step 03. ST-06-03 is Verified locally. This does not mark ST-06-04 or any business/OIDC/API workflow complete.
- **Next action:** proceed to Step 04 — application shell and frontend architecture, preserving the approved host-native runtime and feature-oriented structure.

## Stage 06 — Step 04 application shell implementation increment

- **Date:** 2026-12-18.
- **Branch:** `feat/stage-6-openapi-generation`.
- **User decision:** approved the consolidated Step 04 architecture package and selected Brazilian Portuguese (`pt-BR`) for the interface. Repository code, identifiers and documentation remain in English.
- **Implementation published:** replaced the Angular starter screen with a responsive application shell; added desktop sidebar/mobile horizontal navigation, top context bar, footer, skip link and main-content landmark; added lazy route composition and route titles for overview, profile, catalog, inventory, orders, processing, customer administration and not-found handling.
- **Presentation foundation:** introduced global semantic design tokens, base styles and visible focus treatment. No visual framework, icon dependency or global state library was added.
- **Configuration:** added typed development and production environment constants; development API origin matches the documented local backend origin (`http://localhost:8080`); production API origin remains unset pending an approved deployment origin. This is configuration only; no HTTP client is implemented.
- **Scope controls:** feature pages are explicit non-functional placeholders and do not fabricate business data. No OIDC client, login/logout, token handling, bearer interceptor, API service, role guard or role-filtered navigation was introduced. Steps 05, 06 and 07 remain separate.
- **Tests authored:** shell creation and presence of Portuguese navigation/main landmark. These tests have not yet been executed locally.
- **Documentation:** updated `frontend/README.md`, Stage 06 plan and acceptance matrix. ST-06-04 is In progress, not Verified.
- **Validation boundary:** GitHub source publication only. User-run local `npm ci`, production build, Vitest, route verification, responsive browser review, accessibility review and `git diff --check` remain pending. No Docker, Maven or GitHub Actions execution was performed.
- **Next action:** synchronize this feature branch to the Ubuntu checkout, inspect the resulting diff, and run the frontend validation using project-scoped Node.js 24.23.0. Record actual command outputs before deciding ST-06-04 acceptance.

## Stage 06 — Step 04 application shell and frontend architecture

- **Date:** 2026-12-18.
- **Status:** **Step 04 complete and accepted; ST-06-04 Verified locally.**
- **Authorization and boundary:** the user approved the consolidated Step 04 architecture package with a Brazilian Portuguese (`pt-BR`) interface. Work remained limited to the application shell, route skeleton, shared presentation foundations and environment configuration. No browser OIDC, login/logout, token handling, authentication/authorization guards, role-filtered navigation, API client/interceptors or business workflows were introduced; those remain in Steps 05–11.
- **Published implementation:** standalone Angular application shell; desktop sidebar and compact mobile navigation; top context bar and footer; semantic navigation/main landmarks; skip link; shared neutral feature placeholder; lazy route skeleton and route titles; Portuguese labels; global design tokens; responsive styles; typed development/production environment configuration. No UI framework, icon package, global state library or additional frontend dependency was added.
- **Automated local validation (user-run):** at commit `13839af4cd0a679dc1a9fc14f6b984cbfd5c5d3c`, Vitest passed **2 test files / 4 tests**; production build succeeded; `npm audit` reported **0 vulnerabilities**; `git diff --check` passed. The user confirmed local HEAD matched `origin/feat/stage-6-openapi-generation` and the working tree was clean.
- **Manual browser evidence (user-reviewed):** desktop shell inspected at 1366×828; mobile layout inspected at 390×844; user confirmed `/catalogo` renders correctly and `/rota-inexistente` presents the expected not-found page. Keyboard review confirmed the skip link appears on initial Tab and moves focus to the main landmark; navigation links expose visible focus, can be traversed with Tab and activated with Enter, and focus neither disappears nor becomes trapped.
- **Accessibility boundary:** semantic landmarks, keyboard operation, visible focus, skip navigation and responsive presentation were manually reviewed. This is not a formal WCAG conformance audit and no such certification is claimed.
- **Acceptance:** ST-06-04 is **Verified locally**. Step 04 is complete within its approved scope. ST-06-05 through ST-06-13 remain governed by their own dependencies and acceptance gates; no work in Steps 05–07 is implied by this closure.
- **CI policy:** no GitHub Actions workflow was triggered. The approved quota policy remains unchanged.
- **Next action:** proceed only with the separately authorized Step 05 browser OIDC design/implementation gate; role-aware routing and shared API behavior remain subsequent Steps.


## Stage 06 — Step 05 browser OIDC implementation increment

- **Date:** 2026-12-18.
- **Status:** **In progress; no technical acceptance claimed.**
- **Branch:** `feat/stage-6-openapi-generation`.
- **Authorization:** the user approved the consolidated Step 05 architecture and implementation package, including the public Keycloak client, Authorization Code + PKCE S256, volatile in-memory token storage and strict separation from Steps 06 and 07.
- **Realm reconciliation:** updated `infrastructure/docker/keycloak/realm-export/enterprise-order-platform-realm.json` to include the built-in `basic` client scope in `defaultClientScopes`, matching `backend/src/test/resources/keycloak/enterprise-order-platform-realm.json`. Preserved the public client, standard flow, disabled Direct Access Grants, disabled implicit flow, no client secret and PKCE S256.
- **Frontend dependency and implementation:** added `angular-auth-oidc-client@22.0.3` to the exact dependency manifest; added custom volatile `AbstractSecurityStorage`, static OIDC configuration, app-initializer callback processing, an authentication service exposing sign-in/sign-out and access-token retrieval, and Portuguese shell controls for login/logout. The development authority is `http://localhost:8081/realms/enterprise-order-platform`; client ID is `enterprise-order-platform-web`; requested scopes are `openid profile email`; refresh-token and silent-renew behavior are disabled.
- **Storage policy:** no use of `localStorage` or `sessionStorage` is introduced. The in-memory store is intentionally lost on reload. This means the application does not silently restore an OIDC token after a browser reload; a new authentication flow is required. No refresh token or persistent credential is enabled.
- **Environment limitation:** production OIDC authority and API origin remain empty until approved deployment endpoints are supplied. Production deployment is blocked until these values are configured.
- **Scope controls:** no role guards, role-aware navigation, HTTP client, bearer interceptor, API services or business workflows were introduced. Backend authorization remains authoritative. The authenticated API acceptance item remains pending and must be demonstrated without prematurely implementing the shared Step 07 HTTP layer.
- **Tests authored:** memory-storage unit tests and an OIDC service mock in the root shell test. These have not yet been run locally.
- **Documentation:** frontend README, Stage 06 roadmap and acceptance matrix updated. ST-06-05 is marked In progress, not Verified.
- **Validation boundary:** GitHub source publication only. The npm lockfile has not yet been regenerated; clean dependency installation, TypeScript/build, Vitest, npm audit, real browser PKCE callback/login/logout, browser storage inspection and authenticated API evidence remain pending. No local execution, Docker or GitHub Actions run is claimed.
- **Next action:** synchronize the branch to Ubuntu, regenerate `frontend/package-lock.json` with the project-scoped Node/npm version, then run the frontend build, tests and dependency audit. Resolve any compiler/test findings before live Keycloak browser verification.

## Stage 06 — Step 05 hybrid OIDC storage clarification

- **Date:** 2026-12-18.
- **Status:** In progress; no technical acceptance claimed.
- **Reason for clarification:** the first browser callback attempt exposed that a purely in-memory OIDC transaction store loses the state required to validate the authorization response after the full-page redirect to Keycloak.
- **Storage decision:** use a custom hybrid `AbstractSecurityStorage`. Only `authStateControl`, `authNonce`, `codeVerifier`, `storageCodeFlowInProgress` and the public discovery metadata `authWellKnownEndPoints` are temporarily persisted in a namespaced `sessionStorage` entry. Access tokens, ID tokens, authentication results and user data remain in memory only. Refresh tokens and silent renewal remain disabled. The implementation does not restore an authenticated application session after reload.
- **Isolation:** the storage adapter removes only its own namespaced transaction entries; it does not clear unrelated browser session storage.
- **Automated local validation (user-run):** 10 Vitest tests passed across 3 files; production build succeeded; `git diff --check` passed. The build emitted a non-blocking application-shell CSS budget warning of 16 bytes.
- **Remaining acceptance evidence:** real browser login and callback, transaction cleanup, logout, reload behavior, browser storage inspection and authenticated API request. ST-06-05 remains In progress until all acceptance evidence is collected.
- **Historical note:** this clarification supersedes the earlier Step 05 planning/implementation statements that no `sessionStorage` was used. Those entries remain unchanged as a record of the earlier implementation increment.


### 2026-12-18 — OIDC browser validation and logout storage cleanup

- **Automated validation:** all 12 frontend tests passed; production build passed with a non-blocking 16-byte CSS budget warning; `git diff --check` passed.
- **Browser validation:** successful initial login, logout and subsequent new login through Keycloak.
- **Storage inspection after logout:** `authStateControl`, `authNonce`, `codeVerifier` and `storageCodeFlowInProgress` were absent; `authWellKnownEndPoints` remained; no token-related fields were found; `localStorage` was empty.
- **Logout implementation:** `HybridSecurityStorage.clearAuthenticationTransactionState()` removes the transient authorization transaction fields while preserving public discovery metadata before OIDC logout.
- **Remaining acceptance evidence:** page-reload behavior and authenticated API request remain pending. Step 05 is not declared fully accepted.

### 2026-12-18 — Step 05: live Keycloak-to-Spring authorization validation

- **Status:** ST-06-05 Verified locally; ST-06-06 and subsequent criteria remain pending.
- **Runtime identity:** Keycloak user `eop.oidc.test`, with the realm role `CUSTOMER` directly assigned (`Inherited: False`).
- **Live token validation:** access token obtained from the authenticated Angular application and supplied locally to the backend test commands; token was not included in the execution record.
- **Positive authorization:** `GET /api/products` with the CUSTOMER token returned HTTP 200.
- **Negative authorization:** `GET /v3/api-docs` with the same CUSTOMER token returned HTTP 403, consistent with the `ADMINISTRATOR` restriction.
- **Unauthenticated behavior:** `GET /api/products` without a token returned HTTP 401 (previously verified).
- **Reload behavior:** after browser F5, the application returned to the `Entrar` state, consistent with the documented memory-only authentication session.
- **Conclusion:** live evidence confirms acceptance of the Keycloak-issued JWT by Spring, recognition of the CUSTOMER authority, and enforcement of the tested endpoint authorization boundary. This does not validate every realm role, frontend role-aware navigation/guards, or business workflows.
- **CI:** no GitHub Actions workflow was triggered.


### 2026-12-18 — Step 06: role-aware navigation and route authorization

- **Status:** ST-06-06 Verified locally; implementation and local acceptance evidence recorded.
- **Authorization basis:** Security Architecture and backend method-level authorization. The frontend route guard and menu are navigation/UX controls only; the backend remains the authoritative security boundary.
- **Role model:** frontend role extraction reads the `realm_access.roles` claim from the access token and allowlists `CUSTOMER`, `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR` and `ADMINISTRATOR`.
- **Route authorization:** `/perfil` is restricted to `CUSTOMER`; `/catalogo` and `/estoque` are available to all four application roles; `/pedidos` and `/processamento` are available to `CUSTOMER`, `FULFILLMENT_OPERATOR` and `ADMINISTRATOR`; `/administracao/clientes` is restricted to `ADMINISTRATOR`.
- **Public routes:** `/` (overview) and `/acesso-negado` are public. The landing page and its navigation entry remain available without authentication; the shell continues to expose the `Entrar` control.
- **Navigation:** menu entries are filtered according to the authenticated user's recognized application roles. The `Início` entry is always visible.
- **Automated validation (user-run):** 32 tests passed across 4 files: 8 hybrid security storage tests, 18 role-guard tests, 4 route tests and 2 application-shell tests. The role-guard tests cover positive authorization for each of the four roles, cross-role denials and missing role metadata.
- **Build and repository checks (user-run):** `npm run build` succeeded; `git diff --check` passed. The build continues to emit a non-blocking warning because `application-shell.css` is 4.02 kB against a 4.00 kB budget (16 bytes over).
- **Live browser validation:** with a real Keycloak-authenticated `CUSTOMER` session, the user confirmed the expected six navigation entries (Início, Catálogo, Estoque, Pedidos, Processamento and Meu perfil); direct navigation to `/administracao/clientes` was denied and redirected to `/acesso-negado`; direct navigation to `/perfil` was permitted. After logout, the user confirmed the public landing page `/` displayed the overview and `Entrar` control. This verifies the tested CUSTOMER and unauthenticated flows only.
- **Coverage boundary:** `INVENTORY_OPERATOR`, `FULFILLMENT_OPERATOR` and `ADMINISTRATOR` were covered by automated guard tests, but no live browser session for those roles was exercised. No claim is made that all role-specific business operations have been validated; those belong to subsequent API/business workflow steps.
- **CI and publication:** no GitHub Actions workflow was triggered. No commit or push is included in this step.


### 2026-12-18 — frontend construction budgets and role source

- **Construction budget:** approved temporary Angular `anyComponentStyle` limits of 32 kB warning and 64 kB error. Initial bundle budgets remain unchanged at 500 kB warning and 1 MB error.
- **Final review:** component-style and initial-bundle budgets must be reassessed during frontend quality consolidation; temporary construction limits are not final performance acceptance criteria.
- **Automated validation (user-run):** 38 frontend tests passed across 5 files; `npm test -- --watch=false` returned exit code 0.
- **Production build:** the build passed before the budget adjustment, with the previous CSS budget warning. A production build using the new budget configuration remains pending.
- **Role source change:** frontend role extraction now uses the OIDC library's `userData$` result and the `realm_access.roles` claim from UserInfo, with an allowlist of application roles. Real Keycloak UserInfo delivery of this claim remains unverified.
- **Acceptance:** ST-06-06 returns to In progress until the updated role source is validated against a live Keycloak UserInfo response and the relevant browser authorization flows.


## 2026-12-20 — Stage 06 authentication, role navigation and documentation reconciliation

- **Current source baseline:** GitHub `main`; authentication/navigation implementation commit `c03f886d5d7e93cf373e6a0a93b6fcbc1bb64531`. The current source is the authority for the active implementation; older entries below remain as chronological records of earlier increments and are superseded where this addendum says so.
- **Accepted OIDC storage policy:** the current Angular configuration uses `angular-auth-oidc-client` 22.0.3 default storage. The OIDC session is tab-scoped in browser `sessionStorage`, which preserves the authenticated session after a same-tab reload (F5). `localStorage` is not used. Refresh-token use and silent renewal remain disabled. The custom `HybridSecurityStorage` adapter and its memory-only-token policy were removed; they are not the current architecture. The earlier entries describing that adapter are historical and must not be used as current implementation guidance.
- **OIDC flow:** public Keycloak client `enterprise-order-platform-web`; Authorization Code + PKCE S256; scopes `openid profile email`; committed realm includes the built-in `basic` default client scope. No client secret or Direct Access Grants.
- **Role source and route policy:** `AuthService` reads the OIDC library's UserInfo `userData$` result and allowlists `realm_access.roles`. `/perfil` is CUSTOMER-only; `/catalogo` and `/estoque` allow all four roles; `/pedidos` allows CUSTOMER, FULFILLMENT_OPERATOR and ADMINISTRATOR; `/processamento` allows FULFILLMENT_OPERATOR and ADMINISTRATOR; `/administracao/clientes` is ADMINISTRATOR-only. `/` and `/acesso-negado` are public. Backend authorization remains authoritative.
- **Automated validation (user-run):** 37 Vitest tests passed across 5 files; production build succeeded; `git diff --check` passed.
- **Browser validation (user-confirmed):** authenticated CUSTOMER navigation shows Início, Meu perfil, Catálogo, Estoque and Pedidos, without Processamento. Logout returns to the unauthenticated landing state, showing Entrar and only Início. Direct unauthenticated navigation to `/processamento` redirects to `/acesso-negado`, showing Entrar and only Início. The authenticated session survives F5. Automated route/guard tests cover positive and negative cases for all four roles; live browser sessions for the other three roles are not claimed.
- **Acceptance:** ST-06-05 and ST-06-06 are Verified locally within the evidence boundary above. Steps 01–06 are complete. Step 07 is the next task: shared typed API client, bearer integration, RFC 9457 Problem Details mapping, pagination and Idempotency-Key behavior. Steps 08–11 business workflows, Step 12 consolidated verification and Step 13 handoff remain pending.
- **Publication and local synchronization:** this documentation reconciliation updates the Stage 06 plan, acceptance matrix, implementation roadmap, frontend README and this execution log. The user's local checkout must be fast-forward synchronized from `origin/main` before any further local validation or frontend work. No GitHub Actions workflow was triggered.



## 2026-12-20 — Stage 06 Step 07 shared API integration validation

- **Status:** ST-06-07 Verified locally; Steps 01–07 are complete within their documented acceptance boundaries. Step 08 is the next implementation step.
- **Source baseline:** GitHub `main`, commit `61fbe28b1a9e569b7aa98685b0b7f2124df8cbd1`; the local checkout was synchronized with `git fetch origin` and `git pull --ff-only origin main` before validation.
- **Implemented shared HTTP behavior:** bearer-token interceptor with API-origin/path restrictions; RFC 9457-compatible API error mapping; typed shared HTTP client; typed pagination and query-parameter factories; order Idempotency-Key factory and retry-safe order submission handling.
- **Typed domain API layer:** customer, catalog, inventory, orders and processing contracts/clients, with focused HTTP tests for methods, endpoint paths, request bodies, query parameters and order idempotency behavior.
- **Toolchain:** Node.js 24.23.0 and npm 11.21.3, selected through the `frontend/.nvmrc` configuration.
- **Automated validation (user-run):** Vitest passed 70 tests across 11 test files (0 failures); production Angular build succeeded; `git diff --check` succeeded. Final repository status was clean and synchronized with `origin/main`. Overall validation exit code: 0.
- **Evidence:** `~/.local/state/enterprise-order-platform/validation/stage-6-step-07-domain-clients-20261220-145443.log`; matching `.exit` contains `0`.
- **Acceptance boundary:** this evidence validates the shared API integration layer and automated HTTP-client behavior. It does not claim live end-to-end business workflows against the running Spring API; those are the subject of Steps 08–11. The current frontend business pages remain placeholders until their respective vertical slices are implemented.
- **CI policy:** no GitHub Actions workflow was triggered.
- **Next action:** begin Step 08 — customer experience — starting with the authenticated customer's own profile read/update workflow, then continue through the customer product, order and fulfillment-evidence capabilities defined by the Stage 06 plan.


## 2026-12-20 — Stage 06 Step 08 customer experience implementation progress

- **Status:** ST-06-08 In progress; no acceptance or live-integration success is claimed.
- **Source baseline:** GitHub `main` after the Step 07 validation commit and subsequent customer-feature commits; current documentation update follows the local Keycloak test-account documentation publication.
- **Implemented source increments:** CUSTOMER profile read/update; active catalog and availability browsing; order placement with catalog/stock join, paginated product selection, delivery-address validation and retry-safe Idempotency-Key handling; paginated order history and order details; customer-requested cancellation for confirmed orders. Corresponding component tests and focused fixes are present in the commit history.
- **Not yet accepted:** a fresh synchronized local Vitest run and production build for the current `main`; live CUSTOMER API round trips; browser verification against the running Spring API; customer completion-evidence presentation; and the administrator provisioning flow needed to establish the CUSTOMER identity-to-customer mapping.
- **Environment identities:** local Keycloak test accounts are documented in `docs/development/local-environment.md`; their current realm user IDs were confirmed by the user in this conversation. Do not record passwords, tokens or customer tax identifiers in this log.
- **Next action:** fast-forward the clean local checkout to `main`, run the current frontend test/build/audit checks, then provision the CUSTOMER profile through `POST /api/customers` using an ADMINISTRATOR token and the verified CUSTOMER subject. Continue with live API/browser checks and implement the missing completion-evidence presentation before accepting Step 08.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-20 — Stage 06 Step 08 frontend validation and completion-evidence presentation

- **Automated validation (user-run):** synchronized local `main` to `edaaf840abfaecb825256585dda85bdbc251b94b`; Node.js 24.23.0 and npm 11.21.3; `npm ci` completed; Vitest passed **100 tests across 15 files**; Angular production build succeeded; `npm audit` reported **0 vulnerabilities**; `git diff --check` passed; final local HEAD matched `origin/main`, working tree was clean, and the command exit code was **0**.
- **Evidence:** `~/.local/state/enterprise-order-platform/validation/stage-6-step-08-customer-frontend-20261220-163757.log`; matching `.exit` contains `0`.
- **Implementation increment after that validation:** customer order details now request `GET /api/processing/orders/{orderId}/completion` for COMPLETED orders and present fulfillment method, completion timestamp and optional opaque proof reference. Loading, safe error and retry states were added; evidence is not requested for non-completed orders. Focused component tests cover successful presentation, non-completed orders and retry. Commits: `2c38b769ae079b5903be45eae104467c6da94b62` and `9451975184d2aaf50bf22010b20cecd58526914b`.
- **Validation boundary:** the 100-test/build/audit evidence predates the completion-evidence UI increment. A fresh synchronized test/build is required before claiming that increment validated.
- **Still pending:** provision the CUSTOMER profile through the administrator-only `POST /api/customers` endpoint using the verified Keycloak subject; verify `GET /api/customers/me`; execute customer profile/catalog/availability/order/history/cancellation and completion-evidence workflows against the running API; inspect the browser experience. Do not insert identity mappings directly into PostgreSQL or enable Direct Access Grants as a workaround.
- **Status:** ST-06-08 remains In progress. No live API or browser success is claimed. Steps 09–11 remain pending.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-20 — Stage 06 Step 10 administrator customer administration UI

- **Status:** ST-06-10 In progress. Implementation is published on GitHub `main`; no local validation or live browser/API success is claimed yet.
- **Source commits:** `e4a9d5cf69e6e8870cea162b526ac727c9f79814` added the standalone administrator page; `324b72aa5e7938d5b76282ccf436349f2ed5ce2b` added component tests; `372d1a4c14d0bcfbac3349bc198b2b4a9404f52a` connected the existing administrator route.
- **Behavior:** the page uses the existing `CustomersApiClient.provision` contract to call `POST /api/customers` with a supplied Keycloak identity subject and customer profile. It displays the returned customer identity/status without rendering the tax identifier, and uses `PATCH /api/customers/{customerId}/status` to activate/deactivate the returned customer.
- **Scope boundary:** no customer list or customer-by-ID read endpoint exists. The UI intentionally does not implement a directory, search or persistent customer lookup; it can manage only the customer returned by the current provisioning operation. The backend remains authoritative for role authorization, tax identifier validity, uniqueness, identity mapping, lifecycle rules and audit.
- **Test coverage authored:** individual and legal-entity form behavior, required fields, trimming/normalization, provisioning success, safe conflict handling, status transition and overlapping-operation guard. Test results are pending local execution.
- **Next action:** synchronize clean local `main` using the mandatory GitHub-first command, run all frontend tests, production build, `npm audit` and `git diff --check`; correct failures on GitHub and repeat. Then test the live provisioning/status flow using the authenticated ADMINISTRATOR session. Do not use direct SQL or enable Keycloak Direct Access Grants.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-20 — Stage 06 Step 10 administrator customer administration automated validation

- **Status:** automated frontend validation passed; ST-06-10 remains In progress until the live administrator provisioning and status-change workflows are exercised against the running Spring API and Keycloak.
- **Validated source:** GitHub `main`, commit `36e7ebe700a8b2334d29b6f6a7da3181af9ab5cc`.
- **Synchronization:** the user-run validation verified a clean local `main), fetched and fast-forwarded from `origin/main`, and confirmed final `HEAD` equals `origin/main`.
- **Runtime:** Node.js `24.23.0`; npm `11.21.3`; `npm ci` succeeded.
- **Automated validation:** Vitest passed **110 tests across 16 files** (zero failures); Angular production build succeeded; `npm audit` reported **0 vulnerabilities**; `git diff --check` passed; final working tree was clean; process exit code **0**.
- **Evidence:** `~/.local/state/enterprise-order-platform/validation/stage-6-customer-administration-final-20261220-171858.log`; matching `.exit` contains `0`.
- **Implementation corrections validated:** email input whitespace is trimmed before Angular's email validator runs; status-update completion explicitly marks the view for change detection.
- **Scope boundary:** automated evidence does not prove a live provisioning request, persisted identity mapping, customer self-service access or status transition. No customer directory/read API exists, and the UI does not fabricate one. No direct database writes, password/token handling or customer tax identifiers are part of this validation.
- **Next action:** verify the live ADMINISTRATOR page and provision the designated test CUSTOMER identity through the UI; then verify the customer self-service endpoint and the administrator status transition. Continue Steps 08, 09 and 11 after this workflow.
- **CI policy:** no GitHub Actions workflow was triggered.

## 2026-12-20 — Previous ADR 0012 decision superseded

- **Historical status:** the administrator-driven identity-provisioning design was approved and documented at this point in the execution history. It has since been withdrawn and is not the active architecture.
- **Superseding decision:** ADR 0012 now defines self-service Keycloak identity registration, authenticated/resumable EOP customer onboarding, and administrator approval of the business account.
- **Documentation:** the ADR and dependent architecture, security, persistence, API, frontend, roadmap, acceptance and README documents were rewritten to remove the former target model. Historical implementation/validation entries remain factual records of the transitional code that existed at the time.
- **Implementation status:** documentation-only decision update. No source code, database migration, live Keycloak realm configuration, frontend behavior or API implementation was changed.
- **Validation:** no build, test, browser or live API validation was performed for this documentation-only update. Existing evidence remains scoped to the previously implemented manual-subject flow.
- **CI policy:** no GitHub Actions workflow was triggered.

## 2026-12-20 — ADR 0012 self-service identity registration and customer-account approval approved

- **Decision:** customers create authentication identities through Keycloak's public OIDC registration flow. After authentication, they complete the EOP commercial profile; the backend derives issuer+subject from the validated token and creates the customer plus Identity-owned mapping in one PostgreSQL transaction.
- **Customer lifecycle:** PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. Administrators review, approve/reject pending applications, and suspend/reactivate accounts. Only a linked ACTIVE account may use commercial capabilities.
- **Resumption and consistency:** an unlinked Keycloak identity is a valid resumable onboarding state. Repeated submissions resolve the existing issuer+subject link. No Saga, remote user provisioning, compensation, cleanup job or reconciliation scheduler is required.
- **Security constraints:** no public account-existence lookup or attribute-based auto-linking; Keycloak owns credentials and email verification; backend never trusts client-supplied subject; CUSTOMER assignment must be restricted to the registration flow, with exact Keycloak 26.8.3 mechanism still an implementation gate. No global CUSTOMER default and no backend Users.manage.
- **Administrator experience:** preserve `/administracao/clientes` as an ADMINISTRATOR-only route, replacing manual identity provisioning with a paginated review queue, account details, approval/rejection, suspension/reactivation and audit. Required APIs are not yet implemented.
- **Documentation updated:** ADR 0012, ADR 0007, Business Rules, Domain Model, Module Boundaries, Security Architecture, API Contracts, Persistence and Transactions, frontend API inventory, Stage 06 plan, Acceptance Matrix, Decision Register, root/backend/frontend READMEs.
- **Implementation status:** target design approved; no source code, database migration, API endpoint, live Keycloak realm configuration or frontend behavior changed. The existing manual-subject API/UI remain transitional and must be replaced in a separately executed implementation increment.
- **Validation:** documentation-only. No build, test, browser or live API validation was performed. Existing 110-test frontend evidence applies only to the transitional manual-subject page; it does not validate signup, resumable onboarding or approval.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-21 — ADR 0012 decision propagation and documentation audit

- **Purpose:** reconcile later documentation drift with the already approved Self-Service Identity Registration and Customer Account Approval model. This publication does not reopen the product decision.
- **Authoritative journey:** public Angular Home with Signup/Signin; Keycloak native registration and configured identity uniqueness; safe existing-account feedback to Signin/account recovery; OIDC Authorization Code + PKCE; complementary Angular commercial-profile completion; backend-derived `(iss, sub)`; atomic PostgreSQL customer + Identity link + Audit creation in `PENDING_APPROVAL`; valid `NOT_STARTED` state and resumption on later Signin; ADMINISTRATOR-only commercial-account review.
- **Security/consistency:** self-registration receives only CUSTOMER; no user-selected roles, staff roles, global CUSTOMER default, or broad backend Users.manage. Keycloak and PostgreSQL are separate lifecycle steps; only the PostgreSQL write is atomic. No distributed ACID/Saga, compensation, automatic identity deletion or cleanup job. Administration never provisions Keycloak users or manually supplies subjects.
- **Implementation gate:** the official Keycloak 26.8.3 Java 21 runtime versus Java 25 provider compatibility remains a secure role-assignment implementation/acceptance gate. It is not a product decision to omit or indefinitely defer Signup, and no unapproved image/runtime/privilege change is made by this documentation update.
- **Documents propagated:** ADR 0012; API Contracts; Security Architecture; Customer Onboarding and Approval API Contract; Frontend Integration Contract; Business Rules; Persistence and Transactions; Stage 06 plan; Acceptance Matrix; root README; new Decision Governance and AI Continuity policy.
- **AI continuity rule:** an AI assistant must read the authoritative ADR and linked contracts, distinguish requirements from implementation gates, preserve dated execution entries as history, correct normative contradictions, and never claim a previously approved decision was undecided or replace it without explicit user approval and a superseding ADR.
- **Audit outcome:** the normative documents now state the full approved journey and current implementation boundaries. Remaining Stage 06 work is tracked as implementation/validation (public Signup role isolation, Angular onboarding integration, local backend/frontend validation and live end-to-end browser acceptance), not as unresolved product scope.
- **Validation boundary:** documentation-only GitHub publication. No source code, database migration, Keycloak realm/runtime configuration, build, test, browser, or live API behavior was changed or validated by this update. The local checkout must fast-forward to the final published `main` SHA and run the repository documentation checks before work resumes.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-21 — Follow-up audit of ADR 0012 propagation

- **Reason:** the first local documentation-check command exited 1 because its test searched for the literal `decision-continuity` while the Stage 06 document uses the heading `Decision-continuity rule for Stage 06`. The decision-continuity content was present; this was a validation-script marker error, not a missing requirement or failed Git synchronization.
- **Additional drift found and corrected:** removed a stale Stage 06 exclusion claiming the administrator review/decision APIs were not implemented; updated the Stage 06 target-UI dependency note to reflect that the API contracts and backend endpoints are published; labeled the old 2026-12-20 manual-subject browser action as historical and explicitly prohibited resuming it; corrected stale Security Architecture and API Contracts statements describing the removed manual-subject endpoint as transitional; corrected the onboarding API implementation checklist and changed the Signup statement from “gated” to mandatory scope with a separate technical role-isolation acceptance gate; labeled pre-ADR lifecycle test statements as historical to their 2026-12-16 execution date.
- **Re-audit:** reviewed ADR 0012, AI continuity policy, Security Architecture, API Contracts, Persistence and Transactions, Business Rules, customer onboarding API contract, frontend integration inventory, Stage 06 plan, acceptance matrix, implementation plan, execution log and README. The remaining mentions of blocked/pending Signup are explicitly historical or accurately describe the unimplemented technical work; none supersedes the mandatory public Signup decision. The remaining ST-06-05 implementation status is correctly In Progress because secure CUSTOMER-only role assignment and public Signup/browser acceptance have not yet been delivered.
- **Current technical status:** onboarding backend endpoints are published but still require local Java 25/Testcontainers validation; administrator backend API is validated; replacement administrator Angular UI is published but still requires local frontend validation and live ADMINISTRATOR browser evidence; Angular public Home/Signup/Signin and complementary onboarding journey remain implementation/acceptance work. These are delivery states, not undecided product requirements.
- **AI continuity:** ADR 0012 remains authoritative. Any future assistant must distinguish accepted scope from implementation gates, read the decision-governance policy, and correct contradictory normative documentation rather than asking the user to reapprove the already accepted journey.
- **Validation boundary:** GitHub documentation-only changes. No application source, Keycloak configuration, database migration, build, test, or browser behavior changed or was validated in this follow-up.


## Identity architecture — Phase 1 impact audit and documentation

- **Date:** 2026-12-22
- **Status:** Documentation published; local validation pending. No realm export, Compose file, application code, database, Keycloak runtime, user, or volume was changed.
- **Baseline:** GitHub `main` at `d4fb7ea1302af12337d461f3529a0400349ddcfd`.
- **Decision:** ADR 0013 approves two application realms in the existing Keycloak 26.8.3 installation: `enterprise-order-platform-customers` for customer identities and the retained `enterprise-order-platform` for staff identities. The `master` realm remains infrastructure-only.
- **Findings:** The current Angular and Spring Security implementations are single-issuer. The current realm export combines all four application roles and disables registration. Identity persistence already uses issuer+subject and is the correct multi-realm principal key.
- **Artifacts:** [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md), [Phase 1 impact audit](../architecture/keycloak-multi-realm-impact-audit.md), updated ADR 0012, Architecture Overview, Security Architecture, Decision Register, Acceptance Matrix, Stage 06 plan, Frontend API Integration Contract, and Implementation Plan.
- **Next:** synchronize and validate the documentation-only commit locally; then proceed to the separately scoped realm/configuration implementation only after the audit/documentation baseline is accepted.


## 2026-12-25 — Stage 06 live browser acceptance: customer/staff identity and customer lifecycle

- **Application baseline:** user-run frontend validation was performed on GitHub `main` commit `9958d3cb4b2e192e9092cd2dc445933975490544`, before this documentation-only update.
- **Automated frontend validation (user-run):** 22 test files and 152 tests passed; Angular production build succeeded; `npm audit --audit-level=low` reported 0 vulnerabilities; `git diff --check` passed; final local `main` was clean and matched `origin/main`. Log: `~/.local/state/enterprise-order-platform/validation/customer-oidc-config-20261225-094710.log`. No GitHub Actions workflow was triggered.
- **OIDC configuration correction:** customer Signup reuses the customer OIDC configuration with a dedicated callback override; the duplicate customer OIDC configuration was removed. The user confirmed the duplicate-config console warning was absent after synchronization.
- **Manual browser evidence (user-observed):** staff signin completed and displayed operational/administrative navigation; customer signin completed and displayed customer navigation; public customer registration completed and returned to authenticated EOP onboarding showing `PENDING_APPROVAL`; the administrator reviewed and approved the account; the administrator then suspended and reactivated it. The detail displayed `ACTIVE` after reactivation and retained three chronological decision-history events (approval, suspension, reactivation) with administrator actor and timestamps. No browser-console errors were reported during the described flows.
- **Acceptance interpretation:** positive live paths for staff/customer signin, public Signup, authenticated onboarding, administrator review/approval, suspension and reactivation are manually evidenced. This does not establish verified-email enforcement, duplicate-identifier behavior, exact issuer/role claims, storage contents, cross-realm negative authorization, rejection, onboarding resumption/retry/outage, catalog/orders, inventory maintenance, fulfillment, or complete integrated regression/accessibility/responsive acceptance.
- **Queue observation:** during the lifecycle review, the queue displayed no results for the selected filter while the detail panel remained open and showed the customer's current state and decision history. No conclusion about queue refresh/filter correctness is drawn from this single observation.
- **Evidence report:** [Browser Acceptance Evidence — 2026-12-25](browser-acceptance-2026-12-25.md); [Acceptance Matrix](acceptance-matrix.md); [Stage 06 plan](stage-06-frontend.md).
- **Next:** continue with the remaining Stage 06 workflows and explicit security/negative tests; then execute the integrated acceptance and handoff steps. Do not mark Stage 06 closed from this partial browser run.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Current-source documentation audit and reconciliation

- **Baseline:** GitHub `main` at `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`. A source review of the Angular route table, feature pages, API clients, backend controllers and current local validation output found that several older status statements were stale. In particular, customer onboarding, customer administration, catalog administration, inventory operations and processing/fulfillment UI are present in source; they are not pending implementation.
- **Current automated evidence reported by the user:** backend `./mvnw -B clean verify`: 214 tests, zero failures/errors/skips, BUILD SUCCESS; focused `ModuleBoundaryTest`: 14/14; frontend `npm ci`, 24 Vitest files / 165 tests, production build and `npm audit --audit-level=low` (zero vulnerabilities) passed. `git diff --check` passed; `main` synchronized and clean. Logs: `step-09-backend-verify-20261225-112501.log`, `step-09-module-boundary-20261225-112359.log`, `step-09-inventory-catalog-frontend-20261225-112945.log`.
- **Source-backed feature inventory:** routes include public Home and distinct customer/staff callbacks; `/cadastro`, `/perfil`, `/catalogo`, `/estoque`, `/pedidos`, `/meus-pedidos`, `/processamento`, `/administracao/catalogo` and `/administracao/clientes`. Processing includes queue/details/start/completion/evidence. Inventory includes balance/opening/adjustment, with inactive product metadata restricted to INVENTORY_OPERATOR/ADMINISTRATOR. Customer catalog uses active products and batch stock enrichment. Admin catalog supports product maintenance. Customer admin implements review and lifecycle decisions.
- **Correct acceptance boundary:** implementation and automated verification are not equivalent to live browser acceptance. Remaining live evidence is listed per criterion in `docs/roadmap/acceptance-matrix.md`. Stage 06 remains in progress; Steps 12–13 remain open. No GitHub Actions workflow was triggered.
- **Documentation changes:** updated the current status in Stage 06, acceptance matrix, implementation plan, API integration contract and frontend README. Older execution-log entries remain chronological history; this addendum is the current status authority where they conflict.


## 2026-12-25 — Stage 06 acceptance-status consistency correction

- **Documentation correction:** the Stage 06 summary previously grouped Steps 06–07 as accepted while also describing Steps 05–06 as partially accepted. This was contradictory. The summary now correctly identifies Steps 01–04 and Step 07 as accepted/verified within their recorded evidence boundaries; Steps 05–06 remain partially verified, matching ST-06-05 and ST-06-06 in the Acceptance Matrix.
- **ADR index correction:** ADRs 0012 and 0013 remain accepted architectural decisions. Their implementation is present; their remaining live security/negative acceptance evidence is partial. The Decision Register no longer describes their implementation as pending.
- **Current evidence boundary:** Steps 08–11 have implemented source and automated validation, but their remaining live workflow checks are still open. Step 12 is partially evidenced but not accepted. Step 13 documentation reconciliation is complete, while formal Stage 06 closure and final synchronized-checkout confirmation remain pending.
- **Validation baseline:** implementation and user-run automated evidence remain tied to `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64`; the documentation-only commits do not change that application-source baseline. The latest pre-correction `main` documentation head was `7b7dfcd622c7688097fb7a0eeac936b76a9a669c`.
- **CI policy:** no GitHub Actions workflow was triggered.

## 2026-12-25 — OIDC native browser session-storage acceptance

- **Application baseline:** GitHub `main` commit `b560e00227da221f64dca04b6607b22aa7d7bc11`, which removed the custom hybrid storage and restored the pinned OIDC library's native `sessionStorage` implementation.
- **Automated frontend validation (user-run):** 24 Vitest files / 165 tests passed; Angular production build completed successfully. Log: `~/.local/state/enterprise-order-platform/validation/step-05-oidc-native-storage-20261225-125802.log`. The Angular development server remained running. No GitHub Actions workflow was triggered.
- **Manual browser evidence (user-observed):** staff authentication and role-appropriate navigation worked; same-tab F5 preserved the authenticated session; OIDC session state was present in `sessionStorage`; `localStorage` remained empty; logout ended the authenticated session. No token values or session secrets were collected.
- **Code review:** ADR 0007 and ADR 0013 require native OIDC library storage in `sessionStorage`, distinct `customer` and `staff` configuration identifiers, no `localStorage`, no custom hybrid storage, and disabled refresh tokens/silent renewal. The hybrid implementation and its dedicated tests were removed from the frontend.
- **Acceptance interpretation:** browser storage, same-tab reload persistence and logout are now verified. ST-06-05 remains partially verified: verified-email registration enforcement, duplicate-identifier feedback, exact live issuer/role claims, cross-realm negative API authorization, callback/session-isolation edge cases, and live INVENTORY_OPERATOR/FULFILLMENT_OPERATOR sessions remain outstanding. ST-06-ID-03 and ST-06-ID-04 remain partial pending the negative cross-realm endpoint checks.
- **Documentation:** browser evidence, Acceptance Matrix and Stage 06 summary were reconciled to this user-reported result. No application backend source changed in this increment.

## 2026-12-25 — Dual-realm backend security test-scope audit

- **Source reviewed:** `SecurityConfiguration`, `ApiAudienceValidator`, `KeycloakRealmRoleConverter`, `SecurityConfigurationTest`, `ApiAudienceValidatorTest`, `KeycloakRealmRoleConverterTest`, and `KeycloakEndToEndIntegrationTest` on `main`.
- **Confirmed implementation:** a fixed two-issuer authentication-manager resolver selects independent JWK Set URIs, issuer validators, API audience validators and role allowlists. Customer authorities are limited to `ROLE_CUSTOMER`; staff authorities are limited to the three staff roles.
- **Existing automated evidence:** the Testcontainers E2E suite starts Keycloak with both realms, obtains real Authorization Code + PKCE tokens for an ephemeral customer and administrator, and sends them to the live backend. It checks issuer, subject, audience and mapped authorities; customer tokens fail the synthetic ADMINISTRATOR gate, staff tokens fail the synthetic CUSTOMER gate, and tokens fail validation against the opposite realm's keys/audience. The suite also verifies that an unverified customer cannot obtain an authorization code. A separate resolver test rejects an issuer outside the explicit allowlist; converter unit tests simulate unexpected opposite-realm roles and prove they are filtered.
- **Evidence boundary:** these tests provide positive real-token claim/mapping evidence and opposite-role denial on dedicated synthetic endpoints. They do not yet inject opposite-realm roles into real Keycloak-issued tokens and exercise actual customer-onboarding/admin-lifecycle endpoints with those tokens. The effective running realm settings and live duplicate-registration feedback also remain unverified.
- **Documentation:** Acceptance Matrix and Stage 06 summary were refined to distinguish existing automated coverage from the remaining security-negative and browser gaps. No backend source changed in this audit.



## 2026-12-25 — Real Keycloak token authorization on business endpoints

- **Validated source commit:** `911c35fab613529fc9faf0f6e9ae5d02dbffbb0a` on GitHub `main`; the user synchronized and validated this exact commit locally.
- **Test:** focused Maven execution of `KeycloakEndToEndIntegrationTest` using the Testcontainers Keycloak realms and real Authorization Code + PKCE tokens.
- **Customer token:** `GET /api/customers/me/onboarding` returned HTTP 200; `GET /api/admin/customers` returned HTTP 403.
- **Staff ADMINISTRATOR token:** `GET /api/admin/customers` returned HTTP 200; `GET /api/customers/me/onboarding` returned HTTP 403.
- **Result:** 3 tests, 0 failures, 0 errors, 0 skipped; Maven `BUILD SUCCESS`; process exit code 0. User-run log: `~/.local/state/enterprise-order-platform/validation/cross-realm-business-endpoints-20261225-141113.log`.
- **Acceptance impact:** this closes the previously missing real-token cross-role checks against the actual customer-onboarding and administrator-queue business endpoints. It does not prove deliberate opposite-realm role-claim injection into a real Keycloak-issued token, full administrator lifecycle endpoint denial, browser callback/session-isolation edge cases, or live INVENTORY_OPERATOR/FULFILLMENT_OPERATOR sessions. ST-06-05/ST-06-06 and the related ADR 0013 security criteria therefore remain partially verified.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Forged cross-realm role-claim integration test passed

- **Purpose:** close the specific security-test gap identified in the dual-realm test-scope audit: a valid token issued by one trusted realm must not gain application authority from an opposite-realm role claim.
- **Source commit:** `b3f2b3185b4a9dca5929a6cd58253aedf0f069f0` on GitHub `main`. The change is confined to `backend/src/test/java/com/easadv/enterpriseorderplatform/security/KeycloakEndToEndIntegrationTest.java`; no production source or frontend source changed.
- **Local synchronization:** the user-run command confirmed branch `main`, clean working tree, fast-forward synchronization, and `HEAD == origin/main == expected commit` before test execution; final checks retained the expected HEAD and clean tree.
- **Test execution:** from `backend/`, `./mvnw -B -Dtest=KeycloakEndToEndIntegrationTest test`, using process-scoped `JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`. Testcontainers started Keycloak 26.8.3, PostgreSQL 19.0 and Mailpit.
- **Forged-role fixtures:** the ephemeral customer realm's customer fixture carries CUSTOMER plus ADMINISTRATOR; the ephemeral staff realm's administrator fixture carries ADMINISTRATOR plus CUSTOMER. Both tokens are legitimately issued by their respective Keycloak realm, with the opposite role present in the token claims.
- **Observed assertions:** customer token maps to ROLE_CUSTOMER and not ROLE_ADMINISTRATOR, succeeds on `GET /api/customers/me/onboarding`, and is denied (403) by `GET /api/admin/customers`. Staff token maps to ROLE_ADMINISTRATOR and not ROLE_CUSTOMER, succeeds on `GET /api/admin/customers`, and is denied (403) by `GET /api/customers/me/onboarding`.
- **Result:** 3 tests, 0 failures, 0 errors, 0 skipped; Maven `BUILD SUCCESS`; `VALIDATION=PASS`; completed at 2026-12-25 15:45:13 -03:00. User-run log: `~/.local/state/enterprise-order-platform/validation/cross-realm-forged-roles-20261225-154318.log`.
- **Safety and scope:** extra role mappings exist only in isolated Testcontainers realm imports. No live Keycloak realm, user, credential, database, volume, runtime configuration, or production application code was modified. This does not prove denial on every administrator lifecycle mutation route or complete browser/production security acceptance.
- **Acceptance impact:** ST-06-ID-02 and ST-06-ID-03 are Verified within their local automated-test scope; ST-06-ID-04 remains Partially verified because the forged-claim test exercises the administrator queue route rather than every lifecycle mutation. ST-06-05/ST-06-06 remain partially verified for their outstanding browser/session and live-role criteria. Steps 08–11 remain implemented/automated with live workflow gaps; Steps 12–13 remain open for integrated acceptance and formal closure.
- **Frontend stage status:** this commit does not change Angular source or supersede the last user-run frontend validation at `4a204f50edaa03635b4bfaf3b1efc0aaa5919d64` (24 Vitest files / 165 tests, production build, npm audit with zero vulnerabilities). See the current Stage 06 summary and Acceptance Matrix for per-step status.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Non-enumerating customer registration feedback implemented

- **Source:** GitHub main; customer-only Keycloak login theme eop-customer added under infrastructure/docker/keycloak/themes, based on the official Keycloak 26.8.3 keycloak.v2 theme.
- **Behavior implemented:** when Keycloak reports a duplicate username and/or email during registration, the customer registration page suppresses the field-specific duplicate message and its field-level invalid state, then displays one generic message with Sign in and password-recovery links. Other profile validation errors remain attached to their respective fields. English and Brazilian Portuguese message bundles are included.
- **Runtime wiring:** Compose mounts the versioned theme read-only at /opt/keycloak/themes; the customer realm export selects it as loginTheme. The staff realm is unchanged. The local infrastructure README documents that an existing realm is not reconciled by startup import and describes the controlled local rollout.
- **Security boundary:** Keycloak still enforces username/email uniqueness. No public existence lookup, backend identity provisioning, custom Java provider, realm-wide role change, user/credential mutation, or database operation was introduced.
- **Acceptance status:** implementation is committed but not yet validated locally or rendered by the running Keycloak. ST-06-ID-05 / Stage 05 remain Partially verified until duplicate username, duplicate email, both-duplicate, ordinary validation-error, and sign-in/recovery behavior are exercised in the browser. Theme rendering/template compatibility with Keycloak 26.8.3 must also be observed before acceptance.
- **Next:** synchronize main, validate Compose and realm JSON, recreate only the Keycloak container to mount the theme, select the login theme for the already-existing customer realm if needed, then execute the browser cases. Never remove persistent volumes or re-import over the existing realm.


## 2026-12-25 — Customer registration duplicate-feedback browser validation and presentation cleanup

- **Runtime baseline:** Keycloak 26.8.3 was recreated from GitHub main commit 0d3357fb7428c7ea7237043cab1bde45ac39c3e1; it reached healthy. Only the Keycloak container was recreated. PostgreSQL container 9dcc3a1c884bad2febb41427e1cbaea1b22aa4c23a12bd2a9c45b6bb3e02fc00 and Mailpit container 1ce6beef55e25b79865c29431888888c8f4b15ea68bbf0500aab6cbd0d696c46 were unchanged. The theme mount remained read-only. User-run log: ~/.local/state/enterprise-order-platform/validation/customer-registration-keycloak-js-fix-20261225-164831.log.
- **Browser evidence (user-observed):** a registration attempt with both username and email already in use displayed only the generic non-enumerating message; the registration form fields remained visible and interactive; the browser Console contained no messages, including no Cannot read properties of null (reading 'addEventListener') error. The generic-feedback behavior and password-validator guard are therefore verified for this combined-duplicate scenario. Individual username-only and email-only cases, ordinary validation errors, and the signin/recovery links' destination workflows have not been separately exercised.
- **Presentation cleanup:** the duplicate Back to Login link inside the generic alert was removed; the standard footer Back to Login link remains, and the password-recovery link remains in the alert when enabled. GitHub main commit: 713c78851443a1acd42e7a04601e0ee2c3c3be36. This visual-only change has not yet been synchronized, rolled out to the local Keycloak container, or browser-confirmed. No staff theme, realm configuration, user, credential, PostgreSQL data, or application source was changed.
- **Acceptance impact:** duplicate-feedback browser evidence is positive for the combined-duplicate case, but ST-06-05 remains Partially verified pending individual duplicate cases, ordinary validation-error behavior, callback/session-isolation and live role-session checks. Stage 06 remains open; no overall frontend or security closure is claimed.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Stage 05 closure synchronization reconfirmed

- **Purpose:** reconcile the Stage 05 plan and acceptance matrix with the already-recorded Stage 5.7 formal closure and the user's subsequent repository synchronization.
- **Historical technical acceptance retained:** the JDK 25.0.5.1 `./mvnw -B clean verify` from 2026-12-17 passed with **179 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; exit code 0**. The complete Flyway V1–V8 chain, PostgreSQL 19 and Keycloak 26.8.3 Testcontainers, transactional/concurrency, security/ownership/audit and module-isolation evidence remain the technical acceptance basis. This documentation reconciliation does not rerun or misdate that test.
- **Formal closure:** Stage 05 was already formally closed in the Stage 5.7 record after local synchronization at `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`. On 2026-12-25, the user subsequently confirmed local branch `main`, clean working tree and `HEAD == origin/main == 39d5a43bfddd494e6a03100fe1b7405c04899eae`; this later clean synchronization reconfirms the repository is current and supersedes the older synchronization checkpoint as the latest repository state.
- **Documentation impact:** Stage 05 plan and ST-05-07 acceptance status now consistently say **Completed / Verified**. Stage 06 remains independently in progress; no Stage 06 acceptance criterion is closed by this Stage 05 reconciliation.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Customer registration UX acceptance: duplicate, validation and navigation cases

- **Scope:** manual browser acceptance of the customer-only Keycloak 26.8.3 registration theme and its recovery/sign-in navigation. Evidence is based on the user-reported rendered page content; no credentials, email addresses, tokens or account secrets were collected.
- **Duplicate username and email together:** the registration response displayed the generic message, "We could not complete registration with the information provided. If you already have an account, sign in or recover access." No field-specific duplicate message was shown; the four registration fields remained available; the page contained the password-recovery link and only one standard Back to Login link.
- **Username-only duplicate:** with a new username and an already-registered email-independent username collision, the same generic message was displayed without a username-existence disclosure. The form fields and navigation links remained available.
- **Email-only duplicate:** with a new username and an email already associated with an existing account, the same generic message was displayed without an email-existence disclosure. The form fields and navigation links remained available.
- **Ordinary required-field validation:** submitting the empty registration form displayed the expected field-level messages: Username — "Please specify username."; Email — "Please specify email."; First name and Last name — "Please specify this field." The generic anti-enumeration message remained present, while ordinary required-field validation continued to work.
- **Forgot Password? destination:** following the link opened the "Forgot Your Password?" page in realm `enterprise-order-platform-customers`, client `enterprise-order-platform-customers-web`, with a Username or email field and instructions explaining that reset instructions would be sent. The form was not submitted; no password reset was initiated.
- **Back to Login destination:** following the link opened "Sign in to your account" in the same customer realm/client, with Username or email and Password fields plus Forgot Password? and New user? Register links. No login was performed.
- **Acceptance interpretation:** the browser UX cases for simultaneous/individual duplicate identifiers, required-field validation, and recovery/sign-in navigation are accepted within the observed scope. The three duplicate cases consistently avoid disclosing which identifier is already registered. This does not close all of ST-06-05: callback/session-isolation edge cases and live INVENTORY_OPERATOR/FULFILLMENT_OPERATOR sessions remain outstanding; onboarding interruption/resumption/retry/outage, remaining lifecycle negative authorization, other Stage 06 business workflows and integrated browser/accessibility/responsive regression also remain open. Stage 06 is not closed.
- **Documentation reconciliation:** Acceptance Matrix (FR-CUS-07..13, ST-06-05 and ADR 0012 public signup row) and Stage 06 current-status summary were updated to reflect these observations. No application source, Keycloak realm configuration, user, credential or database record was changed during these browser checks.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Stage 06 OIDC, role-navigation and evidence reconciliation

- **Purpose:** supersede stale acceptance statements that continued to list already-completed browser checks as outstanding. This entry records the current evidence boundary; earlier dated entries remain chronological history.
- **Frontend synchronized validation:** user-run validation at GitHub `main` commit `ffaf5ea7335ddde0015601b0a86d3c569777435c` confirmed branch `main`, clean worktree and local/remote/expected HEAD equality. Angular Vitest passed **167 tests across 24 files**; production build and `git diff --check` passed. Log: `~/.local/state/enterprise-order-platform/validation/stage-06-angular-async-rendering-audit-20261225-201650.log`. One pre-existing reactive-form disabled-attribute test warning was non-blocking. No backend source changed in this frontend validation.
- **ST-06-05 / ST-06-ID-05 accepted locally:** customer and staff OIDC callbacks succeeded; customer and staff sessions were independently exercised in separate tabs; native tab-scoped `sessionStorage`, same-tab F5, empty `localStorage` and logout were confirmed. Customer registration browser cases passed for simultaneous, username-only and email-only duplicates (same generic non-enumerating message), empty required fields, Forgot Password? destination and Back to Login destination. These outcomes supersede older log statements that these UX cases, callbacks or live role sessions were outstanding.
- **ST-06-06 accepted locally:** automated role guards cover all four roles. The user confirmed live route/menu behavior with CUSTOMER, ADMINISTRATOR, FULFILLMENT_OPERATOR and INVENTORY_OPERATOR accounts. ADMINISTRATOR reached `/administracao/clientes`; FULFILLMENT_OPERATOR reached `/processamento` and saw `Não há pedidos nesta página.`; INVENTORY_OPERATOR reached `/estoque` and saw `Nenhum saldo de estoque cadastrado.`. The two empty states are expected because no eligible orders or stock balances were available; they do not prove the create/adjust/fulfill business operations. No repeat role login/navigation check is required.
- **Cross-realm security test remains accepted within its boundary:** backend test commit `b3f2b3185b4a9dca5929a6cd58253aedf0f069f0`; user-run `KeycloakEndToEndIntegrationTest`: 3 tests, 0 failures/errors/skips, Maven BUILD SUCCESS. Forged opposite-realm role claims were filtered; customer onboarding/admin queue and staff admin queue/customer onboarding produced the expected 200/403 outcomes. ST-06-ID-02 and -03 are Verified. ST-06-ID-04 remains partial only for explicit denial on each lifecycle mutation route (approve, reject, suspend, reactivate); do not repeat onboarding/queue endpoint checks or positive lifecycle actions.
- **ST-06-ID-06 remains pending:** a read-only inventory of actual local Keycloak realm users and EOP identity links, followed by an explicit migration disposition, is still required under ADR 0013. Repository documentation alone cannot establish the live inventory. No cleanup, deletion, identity relinking or migration is authorized.
- **Stage 05:** remains formally Completed/Verified. No Stage 05 build, test or re-acceptance is required.
- **Remaining Stage 06 work:** (1) customer profile, active catalog/availability, order placement/list/detail/cancellation/completion evidence and onboarding interruption/resumption/retry; (2) administrator product create/update/activate/deactivate and inventory opening/adjustment plus inactive-product visibility; (3) administrator rejection and queue pagination/filter edge cases; (4) fulfillment queue/detail/start/complete/evidence and invalid-transition checks when an eligible order exists; (5) ST-06-ID-04 lifecycle mutation negative authorization matrix; (6) ST-06-ID-06 read-only identity inventory; (7) one integrated responsive/accessibility/error/loading/retry regression pass. Then Step 13 records formal closure and synchronized clean `main`.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Administrator lifecycle cross-realm authorization validation

- **Validated source:** GitHub `main` commit `7391f6502fa121d670d8f19c05e815e796b86ed2`; only the backend integration test was extended for this increment. The user's local checkout was on `main`, clean, and matched the expected commit before test execution; final HEAD remained the expected commit and the worktree was clean.
- **Command:** `./mvnw -B -Dtest=KeycloakEndToEndIntegrationTest test` from `backend/`, with process-scoped JDK 25.
- **Environment:** Testcontainers Keycloak 26.8.3, PostgreSQL 19 and Mailpit.
- **Assertions:** a valid customer-realm token with an injected `ADMINISTRATOR` claim was denied with HTTP 403 on `GET /api/admin/customers`, customer detail, decision history, and POST approval/rejection/suspension/reactivation. Existing cross-realm positive/negative onboarding and administrator queue checks remained included.
- **Result:** **3 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; Maven exit 0; validation exit 0.** User's log: `~/.local/state/enterprise-order-platform/validation/stage-06-admin-lifecycle-cross-realm-20261225-203629.log`. The terminal closed after the command, but the recovered log contains the complete test summary, BUILD SUCCESS and both zero exit markers; no rerun was needed.
- **Acceptance:** ST-06-ID-04 is now Verified locally for the explicit cross-realm endpoint matrix. Stage 06 remains In progress; no other pending business/browser/identity-inventory acceptance is waived.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — Stage 06 live identity inventory and approved disposition

- **Scope:** read-only inventory of the two local Keycloak realms and the EOP PostgreSQL customer identity links, followed by the user's explicit disposition for unlinked test identities. No user, credential, realm, application configuration or database record was modified.
- **Customer realm `enterprise-order-platform-customers`:** five enabled users were found (`customer.test01` through `customer.test05`). `customer.test03` and `customer.test05` are linked by their exact `(issuer, subject)` pairs to the two PostgreSQL customer profiles; both profiles are `ACTIVE`. `customer.test01`, `customer.test02` and `customer.test04` have no customer profile and no identity link.
- **Staff realm `enterprise-order-platform`:** three enabled users were found: `admin`, `fulfillment` and `inventory`.
- **PostgreSQL consistency:** exactly two customer profiles and two identity links were present; both links join to existing profiles. The read-only query completed with `INVENTORY_READ_ONLY=PASS`.
- **Approved disposition:** the user explicitly approved preserving `customer.test01`, `customer.test02` and `customer.test04` as standalone Keycloak test identities. They are not treated as pending migrations. No deletion, relinking, customer-profile creation, realm cleanup or automated reconciliation is required or authorized by this disposition. Existing `customer.test03` and `customer.test05` links remain unchanged.
- **Acceptance impact:** ST-06-ID-06 is **Verified locally** under ADR 0013. The inventory establishes the live identity state and the explicit preservation disposition; it does not authorize or imply any data mutation. Stage 06 remains In progress because the live business workflows in Steps 08–11 and integrated Step 12 acceptance remain open.
- **CI policy:** no GitHub Actions workflow was triggered.


## 2026-12-25 — ST-06-08 CUSTOMER profile, catalog, order and cancellation live acceptance

- **Profile read/update:** the user confirmed that `/perfil` loaded the authenticated customer's profile fields correctly. With explicit user authorization, only the phone field was temporarily changed; save succeeded, the temporary value persisted after F5, the original value was restored and saved, and the original value persisted after another F5. No personal phone value is recorded.
- **Catalog/availability:** CUSTOMER `/catalogo` displayed active product `ST06-TEST-001` (Produto de teste Stage 06), BRL 10.00, physical stock 10, reserved 0, available 10.
- **Order placement:** CUSTOMER placed a pickup order for 2 units. The application confirmed order `e51698b4-30e8-42c8-abe1-fa9a642d001a`, total confirmed by server BRL 20.00.
- **Own history/details:** `/meus-pedidos` listed the order as Confirmado, pickup, BRL 20.00; the detail view confirmed the same order ID, product/SKU, 2 units and total.
- **Cancellation/release:** CUSTOMER cancelled the eligible order; the UI displayed Cancelado. INVENTORY_OPERATOR refreshed `/estoque` and confirmed physical 10, reserved 0, available 10. This is the observed final state after cancellation; no claim is made that the intermediate reserved=2 state was separately captured.
- **Authorized test data preparation:** ADMINISTRATOR created active product `ST06-TEST-001` at BRL 10.00. INVENTORY_OPERATOR registered the one-time opening balance of 10 with observation `Saldo inicial para testes de aceitação ST-06`. The order remains Cancelado; the product remains active with physical 10/reserved 0/available 10. These persistent development records were not deleted.
- **Acceptance boundary:** profile read/update and persistence, active catalog/availability, order placement, own history/detail, eligible cancellation and final stock release are accepted locally for ST-06-08. Interrupted onboarding/later-signin resumption/retry-failure and own fulfillment completion/evidence remain open; therefore ST-06-08 is still **In Progress**. The previously observed public signup and initial `PENDING_APPROVAL` onboarding are not repeated.
- **ST-06-09 boundary:** product creation and opening balance are now positively observed once, but edit/activate/deactivate, permitted adjustments and inactive-product visibility/role checks remain outstanding; ST-06-09 remains partial.
- **Safety/scope:** no customer phone value, credentials, tokens or other personal data are recorded. No additional identity, unrelated customer profile, Keycloak realm setting or unrelated database record was changed. No GitHub Actions workflow was triggered.


## 2026-12-26 — ST-06-08 customer completion evidence and ST-06-11 positive fulfillment acceptance

- **Runtime:** local development environment after workstation restart. Docker Compose infrastructure, backend and Angular were restarted and the user confirmed the services operational; Angular production-independent development server compiled successfully and returned HTTP 200 at `http://localhost:4200/`. Runtime restart is operational context, not a source-validation result.
- **Customer order:** CUSTOMER `customer.test03` placed order `c0f6c99a-8138-4957-9b2a-d5207f6a61fa` for 2 units of `ST06-TEST-001`, pickup, server-confirmed total BRL 20.00. The processing queue and customer history both showed it as Confirmado before fulfillment.
- **Operator queue/detail:** FULFILLMENT_OPERATOR saw the new Confirmado order in `/processamento`, opened its details and confirmed customer `customer.test03`, SKU `ST06-TEST-001`, quantity 2, pickup and BRL 20.00 total.
- **Start transition:** operator invoked “Iniciar processamento”; queue and details showed **Em processamento** and the application displayed “Processamento iniciado.” This is observed positive evidence for Confirmado → Em processamento.
- **Completion transition:** operator invoked “Registrar conclusão” with the optional proof-reference field empty. Queue and details showed **Concluído**; the application displayed “Atendimento concluído.” Completion evidence recorded timestamp **2026-12-26 09:13:47** and reference **Não informada**.
- **Customer evidence read:** CUSTOMER refreshed `/meus-pedidos` and saw the order as **Concluído**. Opening its details displayed status Concluído, pickup, confirmed total BRL 20.00, product `ST06-TEST-001`, 2 units, completion timestamp **2026-12-26 09:13:47**, and proof reference **Não informada**. The same completion evidence is therefore visible to the order owner, not only to the operational role.
- **Cancelled order isolation:** earlier order `e51698b4-30e8-42c8-abe1-fa9a642d001a` remained **Cancelado** in both operational and customer views and was not processed.
- **Acceptance impact:** ST-06-08's own completion-evidence read criterion is now accepted locally. ST-06-08 remains In Progress only for the interrupted-onboarding/later-signin-resumption/retry-failure scenarios. ST-06-11's positive queue/detail/start/complete/evidence path is accepted locally; invalid transitions/conflicts and unauthorized-access denial remain open, so ST-06-11 remains In Progress. Step 12 integrated regression/accessibility/responsive checks and Step 13 final closure remain open. Stage 06 is not closed.
- **Data/scope:** no profile values, credentials, tokens, Keycloak users/realms, or unrelated database records were modified. The optional proof reference was intentionally left blank because the UI/API marks it optional; no reference was invented. No GitHub Actions workflow was triggered.


## 2026-12-26 — ST-06-09 catalog lifecycle acceptance and reported cross-tab session crossover

- **ADMINISTRATOR catalog lifecycle:** the user exercised product activation and deactivation for the existing Stage 06 test product `ST06-TEST-001`. Both status operations were successful.
- **Inactive-product visibility:** while the product was inactive, the user confirmed it did not appear in the catalog for the other staff roles or for CUSTOMER. The user also exercised reactivation successfully. This is positive live evidence for the active-only catalog behavior; it does not establish that the administrator maintenance view exposes every inactive-product detail to every staff role.
- **Previously established test data:** the product had been created by ADMINISTRATOR at BRL 10.00 and the one-time opening balance of 10 units had been registered by INVENTORY_OPERATOR. The post-cancellation balance previously observed was physical 10, reserved 0, available 10. The final active/inactive state after the latest activation/deactivation exercise was not stated and is not inferred here.
- **Remaining ST-06-09 work:** product field editing and an authorized INVENTORY_OPERATOR stock adjustment with verification of the resulting physical/reserved/available values remain outstanding. ST-06-09 remains In Progress.
- **Reported session issue:** during a multi-tab exercise with separate staff identities and a CUSTOMER identity open in different tabs, the user reported that signing in as another identity appeared to make the other tabs operate under the most recently authenticated identity (ADMINISTRATOR was the reported last login). This conflicts with the previously recorded expectation and observation of tab-scoped independent sessions. The report is recorded as an apparent cross-tab identity/session crossover; no browser storage contents, per-tab access-token claims, API bearer principals or network traces have yet been captured to identify the mechanism. Possible causes must not be assumed. Treat cross-tab session isolation as unverified and ST-06-05 as In Progress until a controlled reproduction establishes whether the crossover is real and identifies its source. Do not change OIDC storage/configuration, clear browser data, or alter Keycloak settings before diagnosis.
- **Security/acceptance impact:** pause multi-identity concurrent-tab acceptance and further role-specific business testing that relies on those tabs until session isolation is diagnosed. Existing single-tab and backend issuer/audience/role enforcement evidence is not invalidated by this report, but it does not prove frontend tab isolation.
- **Scope:** this entry records the user's manual observations only. No application source, Keycloak realm/user, customer profile, inventory balance or order record was changed by this documentation update. No GitHub Actions workflow was triggered.
