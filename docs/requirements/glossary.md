# Glossary

| Term | Definition |
|---|---|
| Available quantity | Quantity available for new reservations: on-hand minus reserved |
| Business invariant | Rule that must remain true regardless of application flow or concurrency |
| Customer | Individual or legal entity with a commercial profile and ability to place orders |
| Direct delivery | Fulfillment method in which goods are actually delivered to the customer |
| Idempotency key | Operation key used to ensure retries do not duplicate commercial effects |
| Inventory adjustment | Auditable manual change to on-hand stock |
| Inventory balance | Per-product stock state containing on-hand and reserved quantities |
| Legal entity | Customer represented by legal name and CNPJ; trade name is optional |
| Modular monolith | One deployable application divided into modules with explicit ownership/contracts |
| On-hand | Physical stock quantity recorded by Inventory |
| Order line snapshot | Product identity, SKU/description, unit price, currency, and quantity captured at placement |
| Reserved quantity | Stock committed to active reservations and unavailable to another order |
| Reservation | Stock commitment associated with an order and product |
| Customer collection | Fulfillment method in which the customer actually collects the goods |
| System of record | Authoritative persistence source for a business fact |
| Transactional outbox | Pattern persisting business changes and outgoing messages in one transaction; deferred in MVP |
