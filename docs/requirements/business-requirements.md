# Business Requirements

## Objective
Provide a reliable digital workflow for customers to browse products, place orders, and track commercial/fulfillment status, while authorized staff manage inventory and complete fulfillment. This is a portfolio MVP, not a claim of production readiness.

## Actors
- **Prospective Customer:** person or legal representative creating an authentication identity and submitting a commercial account application.
- **Customer:** individual or legal entity with an approved EOP account, managing its own profile and commercial orders.
- **Inventory Operator:** authorized staff member viewing stock and recording manual adjustments.
- **Fulfillment Operator:** authorized staff member advancing eligible orders and recording actual delivery/collection.
- **Administrator:** privileged operator responsible for controlled administrative functions, customer application review/approval, and access oversight.

## Capabilities
1. Provide a public home page with signup and signin entry points.
2. Allow prospective customers to create authentication identities through Keycloak and resume EOP onboarding after later signin.
3. Submit individual and legal-entity customer profiles for administrator approval.
4. Allow administrators to review, approve, reject, suspend and reactivate customer accounts with audit.
5. Maintain individual and legal-entity customer profiles.
6. Maintain products, unique SKUs, active status, and final commercial prices.
7. Show stock availability for one logical warehouse.
8. Place orders with one or more products.
9. Reserve all requested inventory atomically during placement.
10. Track order status through confirmation, processing, completion, or eligible cancellation.
11. Release reservations on eligible cancellation and consume them on actual fulfillment completion.
12. Record auditable manual inventory adjustments.
13. Enforce authentication, role permissions, customer approval state, and customer ownership.
14. Provide audit evidence for material business actions.

## Identity and customer-account principles
Keycloak owns authentication identities and credentials; the EOP owns commercial customer accounts. A customer identity may exist before an EOP account is created. The EOP links the authenticated identity by validated issuer+subject, creates the account as PENDING_APPROVAL, and permits commercial use only after administrator approval. Unlinked identities are resumable; no automatic cleanup is required.

## Commercial principles
Prices are final commercial prices with applicable taxes included. Initial currency is BRL. Freight and discounts are excluded. No tax engine, fiscal-document issuance, payment integration, or manual payment registration. Order confirmation is not proof of payment.

## Operational scope
One logical warehouse and two fulfillment methods: CUSTOMER_COLLECTION and DIRECT_DELIVERY. Completion means goods have actually been collected or delivered, not merely picked, packed, or prepared. Partial fulfillment and post-completion returns/restoration are excluded.

## Success criteria
The primary workflow works end to end; concurrent placement cannot oversell inventory; failed multi-item reservations leave no partial effects; state transitions are enforced; customers cannot access others' orders; staff actions are authorized/audited; and a clean environment can build and run from documented instructions.

## Explicit exclusions
Payment, freight, discounts, tax engine, fiscal documents, external CPF/CNPJ registry checks, multiple warehouses, reservation expiry, partial fulfillment, returns, broker messaging, Redis, RabbitMQ, Kubernetes, and production cloud deployment unless separately approved.
