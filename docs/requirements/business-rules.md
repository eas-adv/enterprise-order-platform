# Business Rules

Canonical business invariants. Implementations and tests must preserve these rules.

## Customers
1. Customer is an individual or legal entity.
2. Individual: full name, CPF, email, phone mandatory.
3. Legal entity: legal name, CNPJ, email, phone mandatory; trade name optional.
4. CPF/CNPJ validation is local (format/check digits); no external registry integration.
5. Normalized CPF/CNPJ unique across active and inactive customers.
6. Address is not mandatory to place an order.
7. Order stores snapshot of customer's commercial name and tax identifier.
8. Customers owns customer profile lifecycle.

## Catalog and price
1. Product ID and SKU are unique; only active products can be ordered.
2. Price is final commercial price including applicable taxes; initial currency BRL and explicit.
3. Discounts and freight are excluded; no tax engine or fiscal documents.
4. Historical order-line description, SKU, and price snapshots are immutable.
5. Total = sum(historical unit price × integer quantity).
6. Use decimal arithmetic with two decimal places; HALF_UP if fractional cents arise at defined boundary. Never use binary floating point.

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
