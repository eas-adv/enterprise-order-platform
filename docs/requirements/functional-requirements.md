# Functional Requirements

Stable IDs are used by the acceptance matrix.

## Customer management
- **FR-CUS-01:** Support individual and legal-entity profiles.
- **FR-CUS-02:** Individual requires full name, CPF, email, phone.
- **FR-CUS-03:** Legal entity requires legal name, CNPJ, email, phone; trade name is optional.
- **FR-CUS-04:** Validate CPF and both legacy numeric and current alphanumeric CNPJ formats locally, including check digits; no external registry lookup.
- **FR-CUS-05:** Normalized CPF/CNPJ is unique across all customer account states.
- **FR-CUS-06:** Customers owns profile lifecycle; order stores commercial-name and tax-identifier snapshots.
- **FR-CUS-07:** The public Angular home offers Create account and Sign in. Signup uses Keycloak native OIDC registration; signin uses Authorization Code + PKCE.
- **FR-CUS-08:** Keycloak owns authentication credentials and configured identity-identifier uniqueness; email verification is required before normal EOP onboarding. Public account-existence lookup is prohibited.
- **FR-CUS-09:** After OIDC authentication, the backend derives issuer and subject from the validated token. The client must not submit a trusted subject or issuer, and existing customer accounts must not be auto-linked by email, username, CPF, CNPJ or profile similarity.
- **FR-CUS-10:** An authenticated user without a linked customer can submit the commercial profile. Customer creation, Identity-owned issuer/subject mapping and required audit fact commit in one PostgreSQL transaction. Repeated submissions resolve the existing account state.
- **FR-CUS-11:** An identity without a linked EOP customer is a valid resumable onboarding state; a later signin resumes profile completion. No cleanup or reconciliation of incomplete identities is required.
- **FR-CUS-12:** New customer accounts start PENDING_APPROVAL. States are PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. Only a linked ACTIVE account may use commercial customer capabilities.
- **FR-CUS-13:** Administrators can review a paginated customer queue and approve/reject pending accounts, suspend active accounts and reactivate suspended accounts. Every decision is audited.

## Catalog
- **FR-CAT-01:** Product ID is a server-generated UUID; SKU is required, trimmed, uppercased with Locale.ROOT, 1–64 characters, and unique across active and inactive products.
- **FR-CAT-02:** Only ACTIVE products are eligible for new orders; product status is ACTIVE or INACTIVE, new products start ACTIVE, and physical deletion is not supported.
- **FR-CAT-03:** Description is required, trimmed and limited to 1,000 characters. Administrators may update SKU, description and current price.
- **FR-CAT-04:** Product price is the final commercial price including applicable taxes; it is nonnegative and represented as BigDecimal persisted as NUMERIC(19,2). More than two fractional digits are rejected, not rounded. Initial currency is BRL and explicitly represented; API serializes money as a decimal string.
- **FR-CAT-05:** Catalog changes do not alter historical order-line SKU, description, unit-price or currency snapshots. Catalog publishes an application contract for active-product/current-price lookup; it does not own stock.

## Inventory
- **FR-INV-01:** Support one logical warehouse.
- **FR-INV-02:** Track on-hand and reserved; available = on-hand - reserved.
- **FR-INV-03:** Enforce on-hand >= 0, reserved >= 0, reserved <= on-hand.
- **FR-INV-04:** Authorized inventory operators/admins can record manual adjustments with standardized reason and optional note.
- **FR-INV-05:** Record previous quantity, delta, resulting quantity, actor, timestamp, and reason.
- **FR-INV-06:** Adjustment cannot directly change reserved or reduce on-hand below reserved.

## Orders
- **FR-ORD-01:** Authenticated customer can place an order with one or more products and positive integer quantities.
- **FR-ORD-02:** Placement validates customer eligibility, product active status, and current price.
- **FR-ORD-03:** Order, lines, reservations, idempotency result, and required success audit facts commit/rollback atomically.
- **FR-ORD-04:** Multi-item reservation is all-or-nothing.
- **FR-ORD-05:** States are CONFIRMED, PROCESSING, COMPLETED, CANCELLED; PENDING is not persisted.
- **FR-ORD-06:** Only CONFIRMED→PROCESSING, CONFIRMED→CANCELLED, PROCESSING→COMPLETED are allowed.
- **FR-ORD-07:** Cancellation only while CONFIRMED, by owner or authorized operator, with standardized category and optional note.
- **FR-ORD-08:** Cancellation and reservation release are atomic.
- **FR-ORD-09:** Completion and reservation consumption are atomic.
- **FR-ORD-10:** Order lines preserve product description/SKU and unit-price snapshots.

## Reservations and fulfillment
- **FR-RES-01:** Reservation states are RESERVED, CONSUMED, RELEASED.
- **FR-RES-02:** Only RESERVED→CONSUMED and RESERVED→RELEASED are allowed.
- **FR-RES-03:** No automatic reservation expiry in MVP.
- **FR-FUL-01:** Methods are CUSTOMER_COLLECTION and DIRECT_DELIVERY.
- **FR-FUL-02:** COMPLETED means actual collection or delivery.
- **FR-FUL-03:** Completion records method, timestamp, responsible actor, optional proof reference.
- **FR-FUL-04:** No partial fulfillment or post-completion return/restoration.

## Security, API, audit
- **FR-SEC-01:** Authenticate API requests using validated OIDC bearer tokens.
- **FR-SEC-02:** Customers access only their own commercial resources.
- **FR-SEC-03:** Inventory/fulfillment operations require respective roles or ADMINISTRATOR.
- **FR-SEC-04:** Administrative and material business operations are auditable.
- **FR-SEC-05:** Customer registration grants only CUSTOMER through a restricted Keycloak registration-flow mechanism; CUSTOMER is not a global default role and the EOP backend does not receive Users.manage.
- **FR-API-01:** REST under /api and RFC 9457 Problem Details.
- **FR-API-02:** Order placement requires customer/operation-scoped Idempotency-Key.
- **FR-API-03:** Same key/same request replays original result; same key/different request returns 409.
