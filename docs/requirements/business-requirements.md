# Business Requirements

## Objective
Provide a reliable digital workflow for customers to browse products, place orders, and track commercial/fulfillment status, while authorized staff manage inventory and complete fulfillment. This is a portfolio MVP, not a claim of production readiness.

## Actors
- **Customer:** individual or legal entity managing its own profile and commercial orders.
- **Inventory Operator:** authorized staff member viewing stock and recording manual adjustments.
- **Fulfillment Operator:** authorized staff member advancing eligible orders and recording actual delivery/collection.
- **Administrator:** privileged operator responsible for controlled administrative functions and access oversight.

## Capabilities
1. Maintain individual and legal-entity customer profiles.
2. Maintain products, unique SKUs, active status, and final commercial prices.
3. Show stock availability for one logical warehouse.
4. Place orders with one or more products.
5. Reserve all requested inventory atomically during placement.
6. Track order status through confirmation, processing, completion, or eligible cancellation.
7. Release reservations on eligible cancellation and consume them on actual fulfillment completion.
8. Record auditable manual inventory adjustments.
9. Enforce authentication, role permissions, and customer ownership.
10. Provide audit evidence for material business actions.

## Commercial principles
Prices are final commercial prices with applicable taxes included. Initial currency is BRL. Freight and discounts are excluded. No tax engine, fiscal-document issuance, payment integration, or manual payment registration. Order confirmation is not proof of payment.

## Operational scope
One logical warehouse and two fulfillment methods: CUSTOMER_COLLECTION and DIRECT_DELIVERY. Completion means goods have actually been collected or delivered, not merely picked, packed, or prepared. Partial fulfillment and post-completion returns/restoration are excluded.

## Success criteria
The primary workflow works end to end; concurrent placement cannot oversell inventory; failed multi-item reservations leave no partial effects; state transitions are enforced; customers cannot access others' orders; staff actions are authorized/audited; and a clean environment can build and run from documented instructions.

## Explicit exclusions
Payment, freight, discounts, tax engine, fiscal documents, external CPF/CNPJ registry checks, multiple warehouses, reservation expiry, partial fulfillment, returns, broker messaging, Redis, RabbitMQ, Kubernetes, and production cloud deployment unless separately approved.
