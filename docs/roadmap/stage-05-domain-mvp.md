# Stage 05 — MVP Domain and Business Capabilities

- **Status: COMPLETED — Stage 05 formally closed.** Stage 5.0 design closure and implementation increments 5.1–5.6 are complete. Stage 5.6 consolidated JDK 25/PostgreSQL 19 verification passed on 2026-12-16 with **174 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. Stage 5.7 technical acceptance passed on 2026-12-17: clean JDK 25.0.5.1 `./mvnw -B clean verify` from `backend/`, **179 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; exit code 0**, including PostgreSQL 19 and Keycloak 26.8.3 Testcontainers, Flyway V1–V8, transactional/concurrency scenarios, security/ownership/audit and module-isolation coverage. Formal closure was recorded after local synchronization at `28c5d5f645f520f0d3678f8076b7fa4f3d98aa7a`; the user's subsequent clean synchronization to GitHub `main` at `39d5a43bfddd494e6a03100fe1b7405c04899eae` on 2026-12-25 reconfirms the repository is current. GitHub Actions remains manual-dispatch-only; no run was triggered under the approved quota policy.
- **Repository:** eas-adv/enterprise-order-platform
- **Branch:** main
- **Planning baseline:** `21c22c08305511b064f944ff267437fb3286d89e`
- **Scope:** backend business capabilities only. Angular browser workflows remain Stage 06; broad cross-cutting quality/delivery automation remains Stage 07/08 as defined by the eight-stage roadmap.

## 1. Objective

Implement one coherent order-management MVP through vertical slices, preserving the accepted modular-monolith, PostgreSQL, transaction, security, API and testing decisions. Stage 05 is complete only when the principal commercial workflow is implemented, integrated and supported by reproducible evidence—not when packages, tables or endpoints merely exist.

## 2. Approved commercial baseline

The following existing business decisions remain in force and are not reopened by this stage:

| Decision | MVP rule |
|---|---|
| Customer types | Individual and legal entity (`both`) |
| Tax treatment | Final commercial prices include applicable taxes (`included`) |
| Freight | Excluded |
| Discounts | Excluded |
| Inventory adjustments | Audited |
| Payment | None; neither integration nor manual payment registration |
| Currency | BRL, explicitly represented |
| Warehouse | One logical warehouse |
| Fulfillment | Customer collection or direct delivery |
| Partial fulfillment / returns | Excluded |
| Reservation expiry | No automatic expiry |
| Messaging/cache infrastructure | No Redis, RabbitMQ or broker in MVP |

Canonical details remain in requirements, ADRs and architecture documents linked below.

## 3. Architecture and implementation constraints

- Keep one Maven/Spring Boot deployable modular monolith; do not create Maven subprojects or microservices.
- Preserve module ownership and communicate across modules only through published application contracts.
- Keep domain packages independent of Spring and JPA; never expose JPA entities, repositories or infrastructure types through contracts.
- Use one PostgreSQL application database, eight module-owned schemas and one global forward-only Flyway migration sequence. Keycloak's database remains separate.
- Use JPA for ordinary aggregate persistence and explicit SQL/locking/conditional updates for concurrency-critical inventory and state transitions.
- Orders coordinates placement, customer/catalog validation, inventory reservation, idempotency and required success audit facts in one transaction.
- Processing coordinates order-state transition and reservation consumption through Orders and Inventory contracts in one transaction.
- Required success audit facts participate in the business transaction. Audit records are append-only.
- No notification delivery is executed in the MVP. Commercial operations do not invoke or depend on Notifications; any future delivery must be isolated from committed commercial state and separately approved.
- Derive actor/customer identity from the validated security context and identity mapping; never trust a client-supplied owner ID.
- Use REST under `/api`, DTOs, RFC 9457 Problem Details, explicit pagination/sort allowlists, decimal-string money with currency, integer quantities and UTC timestamps.
- Add tests with each vertical slice. Use PostgreSQL 19 Testcontainers for persistence, rollback, locking and concurrency evidence.
- Keep repository code and documentation in English. Do not commit secrets or personal data.

## 4. Stage 5 work packages

### 5.0 — Domain design and contract closure

**Status: CLOSED — all nine decision areas approved by the user and recorded in requirements, architecture and ADRs.** Business implementation remains gated on separate authorization for Stage 5.1.

1. Reconcile the eight-stage roadmap with the older nine-phase implementation plan; the eight-stage roadmap is the execution authority.
2. Define module contracts and dependency enforcement, including the audit write path.
3. Close the identity-to-customer mapping lifecycle and ownership-resolution rules.
4. Close fulfillment address semantics, including when an address is required and which immutable snapshot is retained.
5. Approve standardized inventory-adjustment and cancellation reason codes.
6. Define canonical order-request normalization and idempotency hashing/replay behavior.
7. Define initial-stock registration as an auditable operation.
8. Define notification scope and failure isolation without introducing external delivery infrastructure.
9. Map each requirement to module owner, API/use case, migration, tests and acceptance evidence.

**Audit integration direction (approved):** Audit owns its append-only records and publishes a narrow application recording contract. Business modules that must record a success fact call that contract from their application layer inside the existing transaction. Audit does not depend on business-module internals; producers depend only on the published Audit contract. The dependency matrix and application contracts are now updated. Complete executable ArchUnit dependency-matrix enforcement was implemented in Stage 5.6.1 and passed the consolidated local Stage 5.6 verification, including 14/14 ModuleBoundaryTest checks. Do not write audit tables directly from other modules.

**Identity mapping (current approved target, ADR 0012):** external identity is keyed by issuer + subject and resolves to an internal customer association. Keycloak owns self-service identity registration; Customers owns the commercial profile and approval lifecycle; Identity owns the external-subject mapping. After authentication, profile creation and linking occur in one PostgreSQL transaction. Unlinked identities are valid and resumable. A customer request must fail closed unless the mapping resolves to an ACTIVE account. Resource ownership is always checked in the backend.

**Fulfillment address (approved):** CUSTOMER_COLLECTION does not require a delivery address. DIRECT_DELIVERY requires the complete address at order placement and stores that address as an immutable order snapshot.

**Idempotency (approved):** normalize the request into a canonical representation before hashing; include all business-significant placement fields (including fulfillment method and any delivery-address snapshot), sort line items by product identifier, and reject duplicate product identifiers rather than silently merging them. Same customer + operation + key + same canonical request replays the original response; same scope/key with a different canonical request returns 409. Concurrent duplicates are protected by a database uniqueness constraint and transaction-safe handling.

**Initial-stock rule (approved):** create opening balances through an explicit audited adjustment/stock-in operation, never by silently inserting a balance without an actor, timestamp and reason. The approved reason taxonomy includes OPENING_BALANCE, RECEIPT, FOUND_STOCK, DAMAGE, LOSS and COUNT_CORRECTION with the sign restrictions recorded in Business Rules.

**Reason-code rules (approved):** use the exact inventory adjustment and cancellation codes and actor/sign applicability listed in the Stage 5.0 approved decision record and Business Rules. Optional notes remain supplemental and never replace the code.

### 5.1 — Customers

**Status: IMPLEMENTED AND LOCALLY VERIFIED — initial Customers vertical slice published to main; JDK 25 clean verification passed against PostgreSQL 19 Testcontainers. Its administrator-subject provisioning and ACTIVE/INACTIVE lifecycle are historical transitional behavior; ADR 0012 now defines the replacement target.**

- Individual and legal-entity profiles with required fields, local CPF validation, and support for both legacy numeric and current alphanumeric CNPJ check-digit validation.
- The initial implementation normalized tax identifiers and enforced uniqueness across its ACTIVE/INACTIVE states; the approved target requires uniqueness across all customer account states and a lifecycle migration.
- The original Stage 5.1 implementation used ACTIVE/INACTIVE lifecycle and administrator-only status changes. This is transitional; ADR 0012 replaces the target lifecycle with PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED.
- The original Stage 5.1 implementation exposed administrator-only provisioning with a manually supplied OIDC subject. This remains in the current source only as a transitional implementation; it is not the approved onboarding model. Public Keycloak signup followed by authenticated EOP account creation and administrator approval is the active target.
- Publish customer order-eligibility application contracts; only an ACTIVE customer is eligible for commercial operations. This is a fail-closed target invariant.
- Preserve customer commercial-name and tax-identifier snapshots in orders.
- Add domain, validation, persistence, API and authorization tests.

**Stage 5.1 verification evidence (2026-12-16; historical implementation):** `./mvnw -B clean verify` completed with `BUILD SUCCESS` on OpenJDK 25.0.5.1 and Docker Engine 29.10.2. Surefire: 46 tests, 0 failures, 0 errors, 0 skipped. Customers domain (5), CPF/CNPJ (8), Customers PostgreSQL/MockMvc integration (10), persistence context (1), Flyway PostgreSQL (1), JWT decoder (5), role converter (3), audience validator (3), HTTP security (7), and module boundaries (3) all passed. PostgreSQL 19.0 Testcontainers started successfully; Flyway migrations and Spring Boot JAR packaging completed. The alphanumeric CNPJ `00.000.000/E08G-12` was normalized and its database uniqueness verified. This is local automated verification, not a live Keycloak-issued-token-to-customer API round trip. Full ArchUnit dependency-matrix enforcement remains assigned to 5.6. Known non-fatal warnings: Flyway's latest verified PostgreSQL major is 18; Mockito/Byte Buddy dynamically attached an agent. Maven Wrapper 3.10.3 versus ADR 0003's Maven 3.9.x line remains unresolved.

### 5.2 — Catalog

**Status: IMPLEMENTED AND LOCALLY VERIFIED — implementation published to main; JDK 25 clean Maven verification passed with PostgreSQL 19 Testcontainers (66 backend tests, 0 failures/errors/skips) on 2026-12-16.** The complete decision package is recorded in [Stage 5.2 Catalog specification](stage-05-2-catalog-design.md). The approved rules include server UUID, normalized unique SKU (1–64), required description (1–1,000), nonnegative BRL NUMERIC(19,2) price with excess precision rejected, ACTIVE/INACTIVE lifecycle, administrator-only writes, authenticated reads, same-transaction Audit facts and a published product eligibility/current-price contract.

- Product identity, unique SKU, description, active/inactive lifecycle.
- Explicit BRL price using decimal types and NUMERIC(19,2); no floating point.
- Only active products are eligible for new orders.
- Publish product eligibility and current-price query contracts.
- Order lines preserve immutable description, SKU, unit-price and currency snapshots.
- Add domain, uniqueness, persistence, API and snapshot tests.

### 5.3 — Inventory

- One logical warehouse; track on-hand, reserved and available quantities.
- Enforce on-hand >= 0, reserved >= 0, reserved <= on-hand, available = on-hand - reserved.
- Audited manual adjustments require authorized INVENTORY_OPERATOR or ADMINISTRATOR, standardized reason and optional note.
- Adjustments record previous quantity, delta, resulting quantity, actor and timestamp; they never mutate reserved directly or reduce on-hand below reserved.
- Implement reservation, consumption and release contracts with only RESERVED -> CONSUMED or RESERVED -> RELEASED transitions.
- Use deterministic product-ID lock ordering and PostgreSQL row locking/conditional updates.
- Add Testcontainers tests for invariants, insufficient stock, adjustment below reserved, and concurrent contention.

### 5.4 — Orders

- Authenticated, mapped customer places one or more product lines with positive integer quantities.
- Validate customer eligibility, active product and current price.
- Persist CONFIRMED order and immutable customer/product/price snapshots; do not persist PENDING or REJECTED orders.
- Reserve all requested stock atomically; failure leaves no order, reservation, success audit or successful idempotency result.
- Persist scoped idempotency key, canonical request hash and replay representation.
- Publish customer-scoped order queries and enforce owner/operator authorization.
- Add rollback, multi-item atomicity, idempotency replay/conflict and concurrent duplicate tests.

### 5.5 — Order lifecycle and processing

- Enforce only CONFIRMED -> PROCESSING, CONFIRMED -> CANCELLED and PROCESSING -> COMPLETED.
- Cancellation is allowed only from CONFIRMED, by owner or authorized operator, with standardized category and optional note; cancellation and reservation release are atomic.
- Fulfillment methods are CUSTOMER_COLLECTION and DIRECT_DELIVERY.
- Picking, packing and preparation remain PROCESSING; COMPLETED means actual collection or delivery.
- Completion records method, timestamp, responsible actor and optional proof reference.
- Completion and reservation consumption are atomic; partial fulfillment and returns remain excluded.
- Add transition, authorization, race and failure rollback tests.

### 5.6 — Audit, security and integration closure

- Persist append-only audit facts for material business operations and security-relevant administrative actions.
- Verify audit writes share the relevant transaction for required success facts.
- Enforce role permissions and resource ownership server-side.
- Verify customer isolation, inventory operator permissions, fulfillment operator permissions and administrator restrictions.
- Ensure safe logs exclude CPF/CNPJ, tokens, credentials and secrets.
- Ensure commercial use cases do not invoke Notifications in the MVP; external delivery and its failure-isolation implementation are deferred.
- Enforce the approved cross-module dependency matrix with ArchUnit positive and negative tests.

### 5.7 — Stage acceptance and closure

- Run the complete backend verification on JDK 25.
- Run the complete Flyway chain against clean PostgreSQL 19 Testcontainers.
- Execute deterministic transaction/concurrency scenarios.
- Validate API success/error contracts, authorization, ownership and audit evidence.
- Review migrations, module contracts, dependency rules, logs and documentation.
- Update acceptance matrix with evidence-based statuses, Stage 5 report and execution log.
- Publish the implementation and documentation to `main`; user synchronizes Ubuntu and confirms clean, matching HEAD/origin before Stage 05 is closed.

## 5. Critical acceptance scenarios

| Scenario | Required result | Evidence |
|---|---|---|
| Duplicate normalized CPF/CNPJ across customer accounts | Database rejects duplicate across all account states | PostgreSQL uniqueness test; current implementation migration pending for expanded lifecycle |
| Inactive product in new order | Rejected; no side effects | Application/API integration test |
| Two customers compete for final units | No overselling | Coordinated concurrent PostgreSQL test |
| Multi-item order has one insufficient item | Entire placement rolls back | Testcontainers rollback test |
| Adjustment would reduce on-hand below reserved | Rejected; balance unchanged | Domain + PostgreSQL test |
| Same idempotency key and canonical request | Original result replayed | API + persistence test |
| Same key with different canonical request | HTTP 409; no second effect | API integration test |
| Concurrent same-key requests | One order and one reservation set | Unique constraint + race test |
| Customer requests another customer's order | Not visible / denied | Security integration test |
| Cancellation races with processing | Exactly one valid transition; stock consistent | Coordinated race test |
| Completion races with another transition | Stock consumed at most once | Conditional-update test |
| Audit persistence fails during required success operation | Commercial operation rolls back | Fault-injection integration test |
| Commercial operation and Notifications | Placement/completion do not invoke notification delivery in MVP | Dependency/architecture test and code-path inspection |
| Direct delivery lacks required address | Cannot proceed to accepted/fulfillable state | Domain/application test |
| Collection fulfillment has no address | Allowed | Domain/application test |
| Completion before actual collection/delivery | Rejected | Processing transition test |

## 6. Explicit exclusions

- Angular workspace, browser OIDC login, UI screens and frontend workflows (Stage 06).
- Payment integration or manual payment registration.
- Freight, discounts, tax engine, fiscal documents and external CPF/CNPJ registry checks.
- Multiple warehouses, partial fulfillment, returns/restoration and automatic reservation expiry.
- Redis, RabbitMQ, distributed services and transactional outbox absent a new accepted requirement/ADR.
- External email/SMS provider selection and delivery integration.
- Production OIDC provider, production TLS, secret rotation, retention/anonymization policy and cloud deployment.
- Broad CI/security scanning/production-readiness work assigned to later roadmap stages.

## 7. Authoritative sources

- [Business requirements](../requirements/business-requirements.md)
- [Business rules](../requirements/business-rules.md)
- [Functional requirements](../requirements/functional-requirements.md)
- [Domain model](../architecture/domain-model.md)
- [Module boundaries](../architecture/module-boundaries.md)
- [Persistence and transactions](../architecture/persistence-and-transactions.md)
- [API contracts](../architecture/api-contracts.md)
- [Security architecture](../architecture/security-architecture.md)
- [API conventions](../api/conventions.md)
- ADRs 0001–0011
- [Acceptance matrix](acceptance-matrix.md)

## 8. Governance and completion rule

Stage 5.0 must close design decisions and record any required ADR before implementation of the affected behavior. A proposal in this plan is not silently treated as an already accepted business rule until its decision is recorded. Any change to accepted commercial rules requires explicit approval and updates to the source requirements, ADRs, tests and acceptance matrix.

Stage 5.0 design is closed. Stage 5.1 Customers and Stage 5.2 Catalog were explicitly authorized and their implementation plus local automated verification are complete. Stage 5.3 Inventory is the next separately authorized work package. No Stage 06 work begins until Stage 05 implementation and evidence are complete.

## 9. Stage 5.0 approved decision record

The nine original Stage 5.0 decisions were approved on 2026-12-16. The identity/customer onboarding and customer-lifecycle portions below were superseded by ADR 0012 on 2026-12-20; the updated wording is the current target:

1. **Identity/customer mapping (updated by ADR 0012 on 2026-12-20):** exact issuer + subject key; Identity owns mapping, Customers owns profile and approval lifecycle; self-service Keycloak identity registration; authenticated EOP profile submission creates customer and mapping in one PostgreSQL transaction; unlinked identities are resumable; no automatic matching by email/username/CPF/CNPJ; only linked ACTIVE customers can use commercial capabilities. The former administrator-provisioned/no-self-registration rule is withdrawn.
2. **Fulfillment address:** collection requires no address; direct delivery requires a complete address at order placement; immutable snapshot contains CEP, street, number, district, city, UF and country; complement and recipient are optional.
3. **Inventory adjustment reasons:** OPENING_BALANCE, RECEIPT and FOUND_STOCK positive-only; DAMAGE and LOSS negative-only; COUNT_CORRECTION either sign; record before/delta/after, actor, timestamp and reason.
4. **Cancellation reasons:** CUSTOMER_REQUEST (owner/operator), DUPLICATE_ORDER (operator), OPERATIONAL_ISSUE (operator), ADMINISTRATIVE_CORRECTION (administrator); customers may use only CUSTOMER_REQUEST; CONFIRMED-only cancellation with atomic release.
5. **Idempotency v1:** canonical lowercase UUIDs, positive integer quantities, product-ID-sorted lines, duplicate product rejection, fulfillment method and delivery snapshot included, absent/null optional fields equivalent, server-derived prices excluded; SHA-256 over canonical UTF-8; persist version/scope/key/hash/order/original status and response; same request replays, different request returns 409, concurrent duplicates create one order.
6. **Audit direction:** Audit publishes narrow append-only recording contract; producers depend one-way on that contract and call inside business transaction; Audit has no producer dependencies; no direct audit-table writes; required audit failure rolls back operation.
7. **Opening stock:** one-time explicit positive OPENING_BALANCE adjustment per product, authorized and audited; subsequent changes use ordinary adjustments.
8. **Customer lifecycle (updated by ADR 0012 on 2026-12-20):** PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED; only ACTIVE can use commercial capabilities; normalized CPF/CNPJ is unique across all states; approval/rejection/suspension/reactivation is administrator-only and audited; customer may update permitted own profile data.
9. **Notifications:** no MVP delivery, provider, broker, outbox, attempt or outcome persistence; Notifications remains extension seam and cannot affect commercial operations.

**Closure boundary:** this records design approval only. It does not claim business code, migrations, API behavior, ArchUnit enforcement, or runtime tests have been implemented. Stage 5.1 implementation started after separate user authorization on 2026-12-16; design closure does not imply implementation completion.

## 10. Stage 5.0 requirement ownership map

| Requirement group | Owning module | Primary use-case/API responsibility | Persistence/migration ownership | Required verification |
|---|---|---|---|---|
| FR-CUS-01..13 | Customers; Identity for principal mapping; Keycloak for authentication identity | Self-service identity registration, resumable customer onboarding, profile approval lifecycle, eligibility and identity-to-customer resolution | Customers and Identity schemas; forward-only Flyway migrations; Keycloak realm/registration configuration | OIDC signup/signin, issuer+subject uniqueness, idempotent profile linking, account-state authorization, admin approval/audit tests |
| FR-CAT-01..05 | Catalog | Product/SKU lifecycle, active eligibility and BRL price query | Catalog schema | SKU uniqueness, active/inactive behavior and price snapshot tests |
| FR-INV-01..06 | Inventory | Stock balance, opening balance and authorized adjustment | Inventory schema | Invariants, reason/sign applicability, authorization, audit and PostgreSQL concurrency tests |
| FR-RES-01..03 | Inventory | Reserve, consume and release through published contracts | Inventory schema | All-or-nothing reservation, legal transitions, race and rollback tests |
| FR-ORD-01..10 | Orders | Place/cancel/query orders, immutable snapshots and idempotency | Orders schema | Transaction rollback, idempotency replay/conflict/concurrency, ownership and state-transition tests |
| FR-FUL-01..04 | Processing; Orders and Inventory contracts | Start processing and record actual collection/delivery completion | Processing schema; no direct writes to Orders/Inventory | Address semantics, actor authorization, completion/consumption atomicity and transition-race tests |
| FR-SEC-01..04 | Identity plus each resource-owning module; Audit | Principal mapping, role checks, ownership enforcement and administrative audit | Identity and Audit schemas plus owning module schemas | JWT/role/ownership tests, audit transaction rollback, ArchUnit positive/negative tests |
| FR-API-01..03 | Each API-owning module; shared API conventions | REST DTOs, Problem Details, pagination and idempotency HTTP contract | Module-specific schema only | API contract/OpenAPI tests and HTTP status/error tests |
| NFR-REL-01..04 | Orders, Inventory, Processing, Audit | Atomicity, no oversell/duplicate side effects, required audit transaction | Owning schemas in one application DB transaction | Testcontainers rollback, coordinated concurrency and fault-injection tests |
| NFR-MNT-01..04 | All modules | Published contracts and dependency boundaries | No shared business persistence | ArchUnit allowlist/denylist and cycle tests |

This is a responsibility and evidence map, not a claim that the listed endpoints, migrations or tests already exist. Stage 5.1–5.7 implement and verify these requirements incrementally.


**Stage 5.3 authorization:** The user approved the consolidated Inventory design package on 2026-12-16. The binding design and decisions are recorded in [Stage 5.3 Inventory specification](stage-05-3-inventory-design.md). Implementation is authorized but has not started.

> **Historical evidence note:** The increment-level status and evidence boundaries below record what had been implemented and verified when each increment was documented. Statements that consolidated verification was pending are historical snapshots, superseded for current acceptance purposes by the consolidated Stage 5.6 verification record (174 tests passed, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS) and the formal synchronization reconciliation in `execution-log.md`.

### 5.6.1 — Complete executable module dependency matrix

**Status:** Implemented on `main`; final compile/test verification is deferred to the consolidated Stage 5.6 build after all six increments.

- Replaced the partial provider-specific ArchUnit checks with an explicit executable rule for each of the eight modules.
- Enforced all approved consumer/provider edges from `docs/architecture/module-boundaries.md`.
- Rejected undeclared module dependencies and direct imports of provider API, domain, infrastructure and application implementation packages.
- Preserved the existing framework-independence, API/infrastructure, application/API and no-cycle guardrails.
- Documented the Audit contract's current package location (`audit.application`) as the deliberate exception; producer access to Audit API/domain/infrastructure remains prohibited.
- No production behavior, schema, migration, API or runtime configuration changed.
- **Evidence boundary:** source changes are published; no Maven build or CI run has been performed for this increment. Consolidated verification remains scheduled after 5.6.6.


### 5.6.2 — Audit append-only behavior, coverage and transaction atomicity

**Status:** Source implementation, acceptance tests and documentation published to `main`; consolidated compile/test verification remains pending after 5.6.6.

- **Append-only enforcement:** V2 already rejected row UPDATE and DELETE. New V8 adds a statement-level PostgreSQL trigger rejecting TRUNCATE on `audit.audit_record`; the integration test now attempts UPDATE, DELETE and TRUNCATE.
- **Audit metadata:** customer provisioning integration evidence now asserts the recorded action, issuer, subject and timestamp are present and correct.
- **Customer operations:** the original implementation audited administrator provisioning/identity linking, own-profile update and lifecycle status change. The replacement target audits authenticated signup submission and administrator approval/rejection/suspension/reactivation. New failure-injection tests assert that an unavailable Audit insert rolls back customer profile, identity-link and status changes.
- **Catalog operations:** create, commercial update and status change are audited. Existing create rollback coverage is retained; new failure-injection coverage asserts update and status changes roll back when the audit insert fails.
- **Inventory operations:** opening balance, adjustments, reservation, consumption and release already have audit-failure rollback integration coverage, including restoration of stock and reservation state.
- **Orders/Processing operations:** order placement, cancellation, processing start and completion already have audit-failure rollback coverage, including coordinated Inventory reservation/release/consumption and fulfillment evidence.
- **Transaction boundary:** Audit remains called through the published recorder contract inside each business transaction; no producer writes Audit tables directly.
- **Migration chain:** Flyway integration expectations updated from seven to eight migrations.
- **Evidence boundary:** tests and V8 are published but not yet compiled or executed locally. Final results are reserved for the single consolidated Stage 5.6 build; CI remains untriggered.


### 5.6.3 — Role authorization matrix and resource ownership isolation

**Status:** Authorization tests and matrix documentation published to `main`; consolidated compile/test verification remains pending after 5.6.6.

- Added route-level negative tests proving INVENTORY_OPERATOR cannot enter fulfillment, order, customer-administration or catalog-administration routes.
- Added route-level negative tests proving FULFILLMENT_OPERATOR cannot mutate Inventory, Catalog or Customer administration or place orders; cancellation route tests prove fulfillment/admin pass the role gate while an unmapped CUSTOMER fails closed.
- Added route-level negative tests proving CUSTOMER cannot perform Inventory or administrative mutations.
- Added administrator gate tests showing authorized calls pass method security and reach resource lookup (404 for deliberately nonexistent resources rather than 403).
- Added cancellation service tests for the exact reason matrix: CUSTOMER may use only CUSTOMER_REQUEST; FULFILLMENT_OPERATOR may use operational reasons but not ADMINISTRATIVE_CORRECTION; ADMINISTRATOR may use ADMINISTRATIVE_CORRECTION.
- Existing tests retain the positive Inventory operator stock-opening/adjustment path, fulfillment operator/admin processing paths, customer own-order access, cross-customer order hiding, completion-evidence ownership, and unmapped identity fail-closed behavior.
- Documented the full capability matrix in `docs/architecture/security-architecture.md`.
- **Evidence boundary:** source tests are published; they have not yet been executed locally. No live Keycloak token flow is claimed; that remains 5.6.5.

### 5.6.4 — Sensitive-data, logging, exception and repository-secret review

**Status:** Source guardrails, error-privacy test, configuration hardening and documentation published to main; consolidated compile/test verification pending after 5.6.6.

- Local application package logging reduced from DEBUG to INFO; test profile remains WARN/INFO. No SQL, request-body or bearer-token logging is enabled in the reviewed configuration.
- Added an ArchUnit guardrail forbidding business modules from depending on SLF4J, Log4j or JUL logging APIs until a reviewed safe-logging policy exists.
- Reviewed exception handlers and validation paths. CPF/CNPJ validation messages are generic; the Customer API integration test now asserts the submitted tax identifier is not echoed in Problem Details. Database-integrity responses remain generic.
- Reviewed API response boundaries: customer tax/contact data is returned only through own-profile and administrator operations; identity issuer/subject internals are not returned; order responses do not contain CPF/CNPJ; fulfillment completion responses do not reveal internal actor issuer/subject; no Audit read endpoint exists.
- Reviewed tracked configuration: only .env.example is tracked among environment files; it contains placeholders, while populated .env* files are ignored. Compose/application configuration uses environment injection. Keycloak realm export uses a public PKCE client, Direct Access Grants disabled, and no demo users/client secret.
- **Evidence boundary:** source/config changes are published; tests remain unexecuted pending the consolidated build. This was a repository review, not an external secret scan or production penetration test.

### 5.6.5 — Real Keycloak-issued JWT through the live backend HTTP chain

**Status:** Isolated end-to-end test passed (1/1) on JDK 25.0.5.1 with Keycloak 26.8.3 and PostgreSQL 19 Testcontainers; consolidated Stage 5.6 verification remains pending.

- Added a Testcontainers-based Keycloak 26.8.3 instance using the approved realm configuration and PostgreSQL 19 for the backend.
- The realm fixture includes the built-in `basic` client scope in `defaultClientScopes`, which activates Keycloak's standard OIDC `sub` mapper. Omitting `basic` caused the access token to lack `sub`; the test now asserts that the signed token subject equals the ephemeral user UUID. No custom subject mapper or `preferred_username` fallback is used.
- Java's `CookieManager` does not implement the browser secure-cookie exception for loopback HTTP. A test-local `LoopbackSecureCookieManager` applies HTTPS cookie matching only for `localhost`/`127.0.0.1`; Keycloak server configuration, OIDC/PKCE and backend JWT validation remain unchanged.
- The test generates an ephemeral CUSTOMER user and password at runtime; no static demo user or credential is committed.
- Obtains the access token using the public client's Authorization Code + PKCE S256 flow and authorization-code exchange. The web client remains public and Direct Access Grants remain disabled.
- Sends the real bearer token over HTTP to a randomly port-bound Spring Boot backend. The test asserts issuer, subject, API audience and ROLE_CUSTOMER conversion; it also verifies unauthenticated 401 and CUSTOMER-to-ADMINISTRATOR 403.
- This exercises the live Nimbus decoder/JWKS signature path and actual Spring Security filter/method-authorization chain, not a mocked JWT.
- **Isolated evidence:** user-run `./mvnw -B -Dtest=KeycloakEndToEndIntegrationTest test` on JDK 25.0.5.1 passed: 1 test, 0 failures, 0 errors, 0 skipped. Keycloak 26.8.3 and PostgreSQL 19 Testcontainers started; the actual access token passed live backend HTTP security; subject/issuer/audience/ROLE_CUSTOMER assertions passed; CUSTOMER-to-ADMINISTRATOR returned 403 and unauthenticated access returned 401.
- **Evidence boundary:** this isolated pass does not replace the single consolidated Stage 5.6 `./mvnw -B clean verify`; Stage 5.6 remains open and CI remains untriggered under the quota policy.

### 5.6.6 — Notifications isolation and cross-cutting acceptance consolidation

**Status:** All six Stage 5.6 source increments and their documentation are published to main. Consolidated JDK 25/PostgreSQL 19 verification passed: 174 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS. Local documentation/source synchronization was confirmed on 2026-12-17 at `79a61ea`. The formal closure record is published in the Stage 5.6 reconciliation entry in `execution-log.md`; Stage 5.6 is formally closed and Stage 5.7 is unblocked.

- Added an explicit ArchUnit rule prohibiting Identity, Customers, Catalog, Inventory, Orders, Processing and Audit from depending on Notifications.
- Added a component-scanning test asserting that the Notifications package contributes no runtime Spring components.
- Reviewed the module tree: Notifications contains package descriptors only. There are no delivery services, controllers, event listeners, schedulers, outbox tables, broker clients, email/SMS adapters or delivery workers.
- Reviewed backend dependencies: no messaging broker or email/SMS delivery integration is included.
- Consolidated acceptance evidence for 5.6.1–5.6.6 in the architecture matrix, security architecture, acceptance matrix and execution log.
- The final local validation must cover the complete Flyway V1–V8 chain, ArchUnit matrix and logger guardrails, append-only audit/atomicity, role and ownership tests, real Keycloak PKCE token-to-live-backend HTTP test, and Notifications isolation test.
- No CI run has been started. The single manual CI run remains deferred under the explicit quota policy until the consolidated local build succeeds and the user authorizes it.


### Stage 5.6 consolidated verification evidence (2026-12-16)

The single user-run JDK 25.0.5.1 `./mvnw -B clean verify` completed from `backend/` with **BUILD SUCCESS**: 174 tests, 0 failures, 0 errors and 0 skipped; total time 2m17s. PostgreSQL 19 Testcontainers and the real Keycloak 26.8.3 Authorization Code + PKCE flow passed, including the live backend HTTP security chain. `ModuleBoundaryTest` passed 14/14, `NotificationsIsolationTest` passed 1/1, and the executable Spring Boot JAR was packaged. The only source correction after the initial run removed an unused Mockito stub from the cancellation-reason authorization test; no production behavior or business rule changed. Flyway's PostgreSQL 19 verification warning and Hikari connection-validation warnings were non-fatal. No CI run was triggered. The consolidated technical verification passed, and local synchronization was confirmed on 2026-12-17 at `79a61ea`. Formal closure documentation was published to `main` on 2026-12-17; Stage 5.6 is formally closed and Stage 5.7 is unblocked.


### 5.7 — Consolidated acceptance evidence and closure (2026-12-17)

**Status: TECHNICAL ACCEPTANCE PASSED; FORMAL CLOSURE PENDING FINAL LOCAL SYNCHRONIZATION.** All backend Stage 05 technical acceptance gates were checked against the implementation, automated tests and persisted local execution evidence. The documentary reconciliation is published to GitHub `main`; the local checkout must now be fast-forwarded and confirmed clean before formal closure.

- **Complete backend verification:** user-run `./mvnw -B clean verify` from `backend/`, with process-scoped OpenJDK 25.0.5.1 and the committed Maven Wrapper (implementation 3.3.4; Maven distribution 3.10.3), completed with **BUILD SUCCESS: 179 tests, 0 failures, 0 errors, 0 skipped; exit code 0**. Maven total time was 3m02s; finished at 2026-12-17 14:58:43 (-03:00).
- **Persisted evidence:** `~/.local/state/enterprise-order-platform/validation/stage-5-7-clean-verify-20261217-02.log` and `stage-5-7-clean-verify-20261217-02.exit`.
- **Clean persistence verification:** Maven's `clean` goal removed the prior backend target output and the build recompiled 207 production and 22 test source files. The full suite exercised Flyway V1–V8 against PostgreSQL 19 Testcontainers and the Keycloak 26.8.3 integration fixture.
- **Orders/Inventory/Processing integration:** `OrdersInventoryContractIntegrationTest` passed **19/19**. Coverage includes atomic order placement and stock reservation; insufficient-stock rollback; cancellation and reservation release; processing start; fulfillment completion and stock consumption; audit-failure rollback; ownership-scoped completion evidence; immutable evidence; invalid transitions; and coordinated competing lifecycle requests.
- **Cross-cutting acceptance:** the consolidated test suite includes API success/error and validation behavior, JWT/Keycloak HTTP security, role and ownership checks, audit append-only and transaction rollback, ArchUnit module-boundary enforcement, Notifications isolation, database migrations and transactional/concurrency tests.
- **Operational baseline:** Java 21 remains the host-wide default. Java 25 is selected only for each validation process. Docker is started on demand for Testcontainers and may otherwise remain stopped. Maven Wrapper commands are run from `backend/`, where `mvnw` and `.mvn/wrapper/maven-wrapper.properties` are located.
- **Synchronization checkpoint:** before this documentation-only publication, local `HEAD` and GitHub `main` both resolved to `d8494c98381d6eab4c184d5deba987403c375e1a` and the local working tree was clean. The documentation commits recorded here advance `main`; final local fast-forward and clean-tree confirmation remain required.
- **CI:** no GitHub Actions run was triggered. The approved quota policy is preserved; the evidence above is local execution evidence, not CI evidence.

Backend technical acceptance is complete; formal Stage 05 closure follows final local synchronization. Angular workflows, broader end-to-end quality integration and automation/production-readiness remain assigned to Stages 06, 07 and 08 respectively. Deferred production controls and explicitly excluded MVP capabilities are not implicitly accepted by this closure.
