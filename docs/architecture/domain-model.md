# Domain Model

## Modeling principles
This document describes business concepts and ownership, not the physical database schema. Business invariants are canonical in [Business Rules](../requirements/business-rules.md). Persistence mappings remain in module infrastructure. Do not expose JPA entities across module boundaries.

## Concepts
- **Customer:** individual or legal entity. Individual requires full name and CPF; legal entity requires legal name and CNPJ and may have trade name. Both require email and phone. Normalized tax identifiers are unique across all customer account states.
- **Product:** unique ID and SKU, description, active status, final commercial price, and explicit currency. Only active products can be ordered.
- **Product:** server-generated UUID; normalized unique SKU; required description; nonnegative BRL commercial price; ACTIVE/INACTIVE lifecycle. Catalog owns current commercial data and publishes an active-product/current-price application contract. Orders preserves immutable SKU, description, unit-price and currency snapshots; Inventory separately owns stock.
- **Inventory:** single-logical-warehouse stock balance with onHand and reserved. available = onHand - reserved.
- **Reservation:** stock committed to an order/product, quantity, and state RESERVED, CONSUMED, or RELEASED.
- **Order:** commercial commitment for a customer. States CONFIRMED, PROCESSING, COMPLETED, CANCELLED. No persisted PENDING state.
- **Order Line:** immutable product ID, SKU/description snapshot, unit price snapshot, currency, and integer quantity.
- **Fulfillment:** execution record with method CUSTOMER_COLLECTION or DIRECT_DELIVERY, completion timestamp, responsible actor, and optional proof reference.
- **Inventory Adjustment:** auditable manual change to on-hand quantity, recording previous quantity, delta, result, actor, timestamp, standardized reason, and optional note.
- **Idempotency Record:** customer/operation-scoped key, normalized request hash, resulting order, original response status and replay representation.
- **Audit Record:** append-only fact for a material business action or transition.

## Ownership
| Concept | Owner | Boundary |
|---|---|---|
| Customer | Customers | Other modules use contracts |
| Product | Catalog | Orders preserves commercial snapshots |
| Inventory balance and Reservation | Inventory | Only Inventory mutates stock |
| Order and Order Line | Orders | Orders owns commercial state |
| Fulfillment | Processing | Does not own commercial order state |
| Inventory Adjustment | Inventory | Authorized and audited |
| Idempotency Record | Orders | Scoped by customer and operation |
| Audit Record | Audit | Append-only facts |

## Relationships
One Customer may place many Orders; each Order has one or more Order Lines. An order placement creates a reservation per requested product in the same transaction. Each Order Line preserves the commercial values captured at placement. An order may have one fulfillment completion record in the MVP. Inventory is maintained per product in one logical warehouse.

## Money and quantity
Use decimal arithmetic and PostgreSQL NUMERIC(19,2); currency is separate (initially BRL). Never use binary floating point for commercial amounts. HALF_UP is the approved rounding mode where fractional cents arise at a defined calculation boundary. Initial quantities are positive integers.

## State machines
Order: CONFIRMED → PROCESSING; CONFIRMED → CANCELLED; PROCESSING → COMPLETED.
Reservation: RESERVED → CONSUMED; RESERVED → RELEASED.
No transition leaves a terminal state. Invalid transitions are business conflicts.

## Customer identity and account lifecycle — ADR 0012
- Keycloak owns authentication identities and credentials; the EOP owns commercial customer accounts and approval state. A public Keycloak registration creates the identity before the EOP customer account exists.
- The trusted external principal is the exact (issuer, subject) pair. Identity owns the unique external-principal-to-customer mapping; Customers owns the customer aggregate. One external identity maps to one customer; a customer may have multiple linked external identities unless a later business decision changes that rule.
- The EOP creates and links the customer only after the user authenticates through OIDC and submits the commercial profile. The backend derives issuer and subject from the validated token. No linking by email, username, CPF, CNPJ or profile similarity.
- An identity without an EOP customer is a valid resumable onboarding state. Customer profile, identity link and audit fact are committed atomically in PostgreSQL. No cross-system Saga or cleanup job is needed.
- Customer lifecycle: PENDING_APPROVAL, ACTIVE, REJECTED and SUSPENDED. Only ACTIVE customers are eligible for commercial operations. Administrators approve, reject, suspend and reactivate with audit. REJECTED is terminal in the MVP.
- CUSTOMER_COLLECTION has no address requirement. DIRECT_DELIVERY captures a complete address at order placement and stores it as an immutable order snapshot (CEP, street, number, district, city, UF, country; complement and recipient optional).
- Inventory reasons: OPENING_BALANCE, RECEIPT and FOUND_STOCK are positive-only; DAMAGE and LOSS are negative-only; COUNT_CORRECTION permits either sign. Opening balance is a one-time explicit audited operation per product.
- Cancellation reasons: CUSTOMER_REQUEST (owner/operator), DUPLICATE_ORDER (operator), OPERATIONAL_ISSUE (operator), ADMINISTRATIVE_CORRECTION (administrator). Customers may submit only CUSTOMER_REQUEST; cancellation only from CONFIRMED.
- Idempotency v1: normalize UUIDs, positive integer quantities, sort lines by product UUID, reject duplicate product lines, include fulfillment method and delivery-address snapshot, treat absent optional values and null as equivalent, and exclude server-derived prices. SHA-256 over canonical UTF-8; persist version, scope, key, hash, order reference, original status and replay representation.
- Notifications: no runtime delivery or attempt/outcome persistence in MVP; Notifications remains an extension seam.


## Stage 5.3 Inventory decisions

- Inventory owns one logical warehouse and the only mutable stock balance. For each product, onHand and reserved are BIGINT/Java long; available is derived as onHand - reserved and is not stored independently.
- Invariants: onHand >= 0; reserved >= 0; reserved <= onHand. A missing balance row reads as zero and does not get created by queries.
- OPENING_BALANCE is required before any subsequent adjustment or reservation and is allowed once per product. Reason/sign rules remain OPENING_BALANCE, RECEIPT, FOUND_STOCK positive-only; DAMAGE and LOSS negative-only; COUNT_CORRECTION either sign; zero delta is never allowed.
- A manual adjustment changes onHand only and cannot reduce it below reserved. Only INVENTORY_OPERATOR or ADMINISTRATOR may adjust; actor, reason, timestamp and optional note are recorded.
- Each order has at most one reservation batch for its lifetime, represented by one header and product lines. The batch has RESERVED, CONSUMED or RELEASED state; only RESERVED→CONSUMED and RESERVED→RELEASED are valid.
- Reservation increases reserved; consumption decreases onHand and reserved equally; release decreases reserved only. All multi-product operations are atomic.
- Inventory publishes availability, reserve, consume and release application contracts. Orders consumes reserve/release; Processing consumes consume. No other module mutates Inventory persistence.
- All successful material stock operations are audited in the same transaction. Adjustment history is append-only.
- Multiple warehouses, lots, expiry, transfers, partial fulfillment, returns and automatic reservation expiry are excluded from MVP.