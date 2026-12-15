# Domain Model

## Modeling principles
This document describes business concepts and ownership, not the physical database schema. Business invariants are canonical in [Business Rules](../requirements/business-rules.md). Persistence mappings remain in module infrastructure. Do not expose JPA entities across module boundaries.

## Concepts
- **Customer:** individual or legal entity. Individual requires full name and CPF; legal entity requires legal name and CNPJ and may have trade name. Both require email and phone. Normalized tax identifiers are unique across active/inactive records.
- **Product:** unique ID and SKU, description, active status, final commercial price, and explicit currency. Only active products can be ordered.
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
