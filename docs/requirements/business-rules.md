# Business Rules

Canonical business invariants. Implementations and tests must preserve these rules.

## Customers
1. Customer is an individual or legal entity.
2. Individual: full name, CPF, email, phone mandatory.
3. Legal entity: legal name, CNPJ, email, phone mandatory; trade name optional.
4. CPF validation is local (11 numeric positions and check digits). CNPJ validation supports both legacy numeric identifiers and the current 14-position alphanumeric format: the first 12 positions may contain A-Z or 0-9, while the final two check digits remain numeric. Normalize letters to uppercase and validate locally using the applicable module-11 calculation; no external registry integration.
5. Normalized CPF/CNPJ is unique across all customer account states, including PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED.

Technical reference — CNPJ alphanumeric: [Receita Federal overview](https://www.gov.br/receitafederal/pt-br/acesso-a-informacao/acoes-e-programas/programas-e-atividades/cnpj-alfanumerico) and [SERPRO check-digit calculation manual](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf/%40%40download/file).
6. Address is not mandatory to place an order.
7. Order stores snapshot of customer's commercial name and tax identifier.
8. Customers owns customer profile lifecycle.

## Catalog and price
1. Product ID is a server-generated UUID; products are not physically deleted in the MVP.
2. SKU is required, trimmed, uppercased with Locale.ROOT, 1–64 characters, and unique across active and inactive products. SKU may be changed only if the normalized value remains unique.
3. Description is required, trimmed, non-blank and at most 1,000 characters.
4. Product status is ACTIVE or INACTIVE. New products start ACTIVE; only ACTIVE products are eligible for new orders. Administrators may activate/deactivate products. Activation does not create stock or imply availability.
5. Price is the final commercial price including applicable taxes; freight and discounts are excluded. It is nonnegative and represented with BigDecimal; PostgreSQL stores NUMERIC(19,2). Values with more than two fractional digits are rejected, never silently rounded. The initial currency is BRL and explicitly represented.
6. API money values are decimal strings with a separate currency field; never use floating-point JSON numbers.
7. Price and product description/SKU changes never mutate historical order-line snapshots.
8. Catalog owns product identity and commercial data; Inventory alone owns stock and Orders owns order-line snapshots. Catalog publishes an application contract for eligible product/current-price lookup.
9. Discounts and freight are excluded; no tax engine or fiscal documents.
10. Total = sum(historical unit price × integer quantity).
11. Use decimal arithmetic with two decimal places; HALF_UP if fractional cents arise at defined boundary. Never use binary floating point.

## Inventory
1. One logical warehouse; Inventory owns stock.
2. available = onHand - reserved.
3. Invariants: onHand >= 0; reserved >= 0; reserved <= onHand.
4. Manual adjustments are allowed, auditable, require standardized reason; note optional.
5. Only INVENTORY_OPERATOR or ADMINISTRATOR may adjust; no dual approval.
6. Adjustment cannot reduce onHand below reserved and never directly changes reserved.
7. Record previous quantity, delta, resulting quantity, actor, timestamp, and reason.

## Orders
1. Placement creates and confirms an order in one transaction; PENDING is not persisted.
2. Failed placement does not persist a REJECTED order.
3. States: CONFIRMED, PROCESSING, COMPLETED, CANCELLED.
4. Only transitions: CONFIRMED→PROCESSING; CONFIRMED→CANCELLED; PROCESSING→COMPLETED.
5. Cancellation only from CONFIRMED by order owner or authorized operator.
6. Cancellation requires standardized category; note optional.
7. Cancellation and reservation release are atomic; cancellation after PROCESSING/COMPLETED prohibited.
8. Returns/restoration after completion excluded.
9. Order confirmation does not mean payment confirmation; payment/manual payment registration excluded.

## Reservations
1. States: RESERVED, CONSUMED, RELEASED; only RESERVED→CONSUMED or RESERVED→RELEASED.
2. Reservation increases reserved only.
3. Consumption decreases onHand and reserved equally.
4. Release decreases reserved only.
5. No automatic expiry.
6. Multi-item reservation is all-or-nothing; any insufficient item rolls back entire transaction.

## Fulfillment
1. Methods: CUSTOMER_COLLECTION and DIRECT_DELIVERY.
2. Picking, packing, and preparation remain PROCESSING.
3. COMPLETED means actual delivery or actual customer collection.
4. Completion records method, timestamp, responsible actor, optional proof reference.
5. Partial fulfillment excluded.

## Idempotency, transactions, audit
1. Order placement requires a key scoped by customer and operation.
2. Same key/same normalized request returns original result; same key/different request conflicts.
3. Concurrent duplicates cannot create duplicate orders/reservations.
4. Order, lines, reservations, idempotency result, required success audit facts commit/rollback together.
5. Lock inventory rows in deterministic product-ID order; conditional transitions verify expected state and affected row count.
6. Notification failure cannot invalidate committed commercial operation.
7. Audit records are append-only. Logs must not expose CPF/CNPJ, tokens, credentials, or secrets.

## Customer identity and account lifecycle
8. External authentication identity is uniquely identified by the exact pair (issuer, subject) and maps to exactly one internal customer. Identity owns the external-principal mapping; Customers owns the commercial customer profile and approval lifecycle.
9. Customers self-register their authentication identity through the Keycloak public OIDC registration flow. Keycloak owns credentials, configured username/email uniqueness, email verification, authentication and token issuance. The EOP backend does not create or manage Keycloak users through the Admin REST API for customer signup.
10. After successful OIDC authentication, the backend derives issuer and subject from the validated token. It never trusts client-supplied identity identifiers and never auto-links an existing customer by email, username, CPF, CNPJ, name or profile similarity.
11. The customer completes commercial profile data in the EOP. Customer profile creation, external identity linking and the required audit fact commit in one PostgreSQL transaction. A unique (issuer, subject) constraint and tax-identifier uniqueness prevent duplicates; repeated requests return the existing account state.
12. A Keycloak identity without a linked EOP customer is a valid, resumable onboarding state. The user can sign in later and continue profile completion. No automatic deletion, cleanup, compensation or reconciliation of incomplete identities is performed.
13. New customer accounts start as PENDING_APPROVAL. Only ACTIVE accounts may use commercial customer capabilities. REJECTED and SUSPENDED accounts remain unable to perform commercial operations, even if their Keycloak identity authenticates and carries CUSTOMER.
14. Customer lifecycle states are PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. Administrators may approve (PENDING_APPROVAL→ACTIVE), reject (PENDING_APPROVAL→REJECTED), suspend (ACTIVE→SUSPENDED), and reactivate (SUSPENDED→ACTIVE). Rejection is terminal in this MVP. Every administrative decision is audited.
15. The CUSTOMER role is assigned only to identities created through the customer registration flow. It is not a global default realm role. The exact restricted Keycloak 26.8.3 registration-flow mechanism must be verified before implementation; no broad Users.manage privilege is granted to the EOP backend.
16. An identity without a linked ACTIVE customer fails closed for commercial operations. Customers may update only their own permitted profile fields.

## Fulfillment address
1. CUSTOMER_COLLECTION does not require a delivery address.
2. DIRECT_DELIVERY requires a complete address when the order is placed.
3. The order stores an immutable address snapshot; later customer-profile edits do not change an existing order's destination.
4. Address fields: postal code (CEP), street, number, district, city, state (UF), and country are required; complement and recipient are optional.

## Inventory adjustment reasons
- OPENING_BALANCE — positive delta only; initial stock registration.
- RECEIPT — positive delta only; received stock.
- FOUND_STOCK — positive delta only; stock found during operations.
- DAMAGE — negative delta only; damaged stock.
- LOSS — negative delta only; missing/lost stock.
- COUNT_CORRECTION — positive or negative delta; physical-count correction.
All adjustments record previous quantity, delta, resulting quantity, actor, timestamp, reason code, and optional note. Opening balance is allowed once per product and only through an explicit audited operation. Later stock changes use normal adjustments.

## Cancellation reasons
- CUSTOMER_REQUEST — order owner or authorized operator; a customer may use only this reason.
- DUPLICATE_ORDER — authorized operator only.
- OPERATIONAL_ISSUE — authorized operator only.
- ADMINISTRATIVE_CORRECTION — administrator only.
Cancellation is permitted only from CONFIRMED. It and reservation release are atomic. Notes are optional and do not replace the reason code.

## Order idempotency canonicalization
1. Canonicalization version v1 is applied before hashing.
2. Normalize UUIDs to lowercase canonical hyphenated representation; quantities are positive integers; sort order lines by product UUID.
3. Duplicate product UUIDs in one request are rejected with HTTP 400, not merged.
4. The canonical payload includes customer scope (derived from authenticated identity), operation, fulfillment method, sorted product/quantity lines, and the complete delivery-address snapshot when method is DIRECT_DELIVERY.
5. An absent optional field and explicit null are equivalent. Server-derived prices/catalog data are excluded from the request hash.
6. Hash canonical UTF-8 bytes with SHA-256 and persist the canonicalization version with the record.
7. Same customer + operation + key + hash replays the original HTTP status and response representation. Same scope/key with a different hash returns HTTP 409. Concurrent duplicates produce one order and one reservation set. The key remains associated with the order lifetime.

## Notifications
No notification delivery is part of the MVP. No email/SMS provider, broker, outbox, notification attempt, or delivery-outcome persistence is required. The Notifications module remains an extension seam only; order placement and completion never depend on it. Any future delivery behavior requires a new approved scope and architecture decision.


## Inventory implementation decisions — Stage 5.3 approved

1. Quantities use PostgreSQL BIGINT and Java long; all request quantities are integers. Arithmetic overflow fails safely and is never allowed to wrap.
2. A product without a stock-balance row has on-hand, reserved and available quantities of zero. Reads do not create rows.
3. OPENING_BALANCE is a prerequisite for every later adjustment and reservation for that product. No receipt, found stock, damage, loss, count correction or reservation is accepted before opening.
4. One order may have only one reservation batch. A second batch is rejected even after the first is CONSUMED or RELEASED.
5. Reservation transitions are terminal: RESERVED→CONSUMED or RESERVED→RELEASED only. Repeated/cross-terminal transitions are conflicts without effects.
6. Adjustment history is append-only and UPDATE/DELETE are rejected by PostgreSQL.
7. Any authenticated actor may read inventory balances. Only INVENTORY_OPERATOR or ADMINISTRATOR may perform manual opening/adjustment operations.
8. Every successful material adjustment, reservation, consumption and release records an Audit fact in the same transaction; Audit failure rolls back the operation.
9. Reservation stores order UUID without an Orders foreign key until Orders exists in Stage 5.4.
10. Concurrency uses safe insert-if-absent where needed, SELECT FOR UPDATE, ascending product UUID lock order, conditional transitions and database CHECK constraints.

The reservation persistence model uses one unique reservation header per order plus product-specific lines. This enforces the one-batch-per-order rule across all terminal states. A missing balance row is treated as zero; the opening operation materializes it.

## Official customer signup and commercial-account journey — ADR 0012

The customer journey is public self-service and is mandatory: the Angular Home presents Signup and Signin; Signup invokes Keycloak native registration; Signin uses OIDC Authorization Code + PKCE. Keycloak enforces configured username/email uniqueness and credential/email-verification policy. When an identity already exists, Keycloak provides safe feedback and directs the person to Signin/account recovery. EOP must not expose a public account-existence lookup.

After successful registration and authentication, the customer completes the complementary EOP commercial profile in Angular. The backend derives issuer and subject from the validated access token and atomically creates the commercial customer, Identity-owned principal link and audit fact in PostgreSQL, initially PENDING_APPROVAL. An authenticated identity with no EOP customer is a valid NOT_STARTED state; later Signin resumes profile completion. Administrators review the commercial account, not the Keycloak identity.

Public self-registration may receive only CUSTOMER; users cannot choose roles and must never receive staff roles. A technical Keycloak provider/runtime compatibility issue is an implementation gate, not a product decision to omit Signup. No global CUSTOMER default or broad backend Users.manage privilege is permitted. Keycloak identity creation and PostgreSQL account creation are separate steps: no distributed ACID transaction, Saga, compensation, automatic identity deletion or cleanup job. Only the PostgreSQL customer + identity link + audit write is atomic.
