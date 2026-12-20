# ADR 0012 — Customer Identity Provisioning and Reconciliation

- **Status:** Accepted — design decision; implementation pending.
- **Date:** 2026-12-20.
- **Scope:** Customer identity provisioning only.
- **Related decisions:** ADR 0007 (OIDC and authorization), ADR 0008 (REST/API contracts), Security Architecture, API Contracts, Persistence and Transactions, Stage 06 frontend plan.

## Context

The current administrator workflow requires a Keycloak user to be created separately, its subject (`sub`) copied, and that value submitted with the customer profile. The approved target is one Angular workflow in which the EOP backend creates the identity, assigns `CUSTOMER`, obtains the subject, and persists the customer and identity mapping.

PostgreSQL and Keycloak are independent systems. The EOP accesses Keycloak through its Admin REST API; this HTTP interaction is not an XA resource and cannot join the EOP PostgreSQL transaction. Keycloak's internal use of PostgreSQL does not make its Admin REST API part of the EOP transaction. Direct writes to Keycloak's internal database are prohibited.

## Decision

Adopt a **durable, orchestrated Saga**, implemented inside the existing Spring Boot modular monolith, exclusively for customer identity provisioning. PostgreSQL is the durable source of truth for the operation and commercial customer record; Keycloak remains the identity provider.

The backend owns identity creation, assignment of the fixed `CUSTOMER` role, subject capture, customer persistence, identity linking, recovery and compensation. Angular must not call the Keycloak Admin API or receive administrative credentials.

### Provisioning sequence

1. Validate administrator authorization, customer profile and idempotency key.
2. Persist a durable provisioning operation in PostgreSQL; confirm its commit before any Keycloak call.
3. Create the Keycloak identity with a stable EOP provisioning identifier in custom attributes.
4. Assign the `CUSTOMER` role.
5. Persist customer, external identity mapping and `COMPLETED` status in one PostgreSQL transaction.
6. Return confirmed success only after that transaction commits. Pending or uncertain outcomes must be represented safely and correlated.

If the initial commit outcome is uncertain, query by idempotency key before any remote side effect. Never assume rollback and create a second operation.

### Durable operation record

Use a dedicated table provisionally named `identity_provisioning_operations`. Final schema, constraints, indexes and retention belong to the persistence design.

Conceptual fields: operation UUID, unique idempotency key, correlation ID, Keycloak user ID/subject when known, customer ID when created, status, attempt count, safe error detail/classification, next attempt time, created/updated timestamps. Do not store passwords, tokens, client secrets or unnecessary personal data.

### State model

- `PROVISIONING`: durable intent exists; remote provisioning may be active, uncertain or awaiting recovery.
- `IDENTITY_CREATED`: identity is found/created and subject is known; customer/link completion is pending.
- `COMPLETED`: customer, identity mapping and completed operation state committed atomically in PostgreSQL.
- `COMPENSATION_PENDING`: a managed Keycloak identity requires compensation.
- `COMPENSATED`: compensation completed and verified.
- `MANUAL_REVIEW`: outcome is ambiguous or cannot safely be resolved automatically.

There is no durable `CUSTOMER_PERSISTED` intermediate state: customer persistence, identity linking and transition to `COMPLETED` are one local transaction.

### Keycloak correlation attributes

Create identities with technical attributes such as `eopManaged=true`, `eopProvisioningId=<operation-UUID>` and `eopProvisioningState=IN_PROGRESS`. These are correlation/recovery metadata, not customer business data or a second system of record. Verify Keycloak 26.8.3 User Profile configuration and Admin REST behavior before implementation.

### Recovery, retry and compensation

Prefer forward recovery when a step can safely be retried. Before retrying identity creation after an uncertain response, search Keycloak by `eopProvisioningId`; never blindly create another user. Role assignment and other repeatable steps must be idempotent or preceded by a state check.

Automatic deletion or disabling of a remote identity is forbidden unless all conditions are proven: (1) `eopManaged=true`; (2) valid `eopProvisioningId` mapped to an EOP operation; (3) identity created by this EOP workflow; (4) no linked customer; (5) no legitimate operation in progress; (6) configured grace period elapsed (initial proposal: 30 minutes); (7) PostgreSQL query succeeded; and (8) conditions rechecked immediately before the destructive action. If PostgreSQL is unavailable, a query fails, or evidence is ambiguous, do not delete or disable automatically. Keep the operation pending or route it to manual review.

### Bidirectional reconciliation

An internal idempotent process handles both directions:

- **PostgreSQL → Keycloak:** inspect incomplete operations, look up identity by provisioning identifier, recover subject, retry safe steps, or route to compensation/manual review.
- **Keycloak → PostgreSQL:** enumerate only EOP-managed identities using search and pagination, verify the operation and customer mapping, and identify genuine orphans.

Initial proposal: incremental reconciliation every 10 minutes with an overlap window (initially up to 24 hours), plus a full daily scan. Do not limit the incremental scan to only the immediately preceding 10 minutes. Tune intervals based on volume and operational evidence. Multiple backend instances must prevent concurrent processing of the same operation with a PostgreSQL-backed lock/claim strategy.

### Security and audit

Use a dedicated Keycloak service account with least privilege for user creation, lookup and CUSTOMER role assignment. Credentials and tokens remain backend-only. Never enable Direct Access Grants as a workaround, write directly to Keycloak's internal database, or log passwords, tokens, secrets, CPF/CNPJ or unnecessary personal data. Audit the business provisioning action and security-relevant outcomes. The administrator cannot choose an arbitrary role in the customer form.

## Market patterns and source-based rationale

| Pattern/source | Decision | Technical rationale |
|---|---|---|
| **Saga Pattern** — [AWS Prescriptive Guidance](https://docs.aws.amazon.com/prescriptive-guidance/latest/modernization-data-persistence/saga-pattern.html); [microservices.io](https://microservices.io/patterns/data/saga.html) | Adopt the core pattern | Independent PostgreSQL and Keycloak effects cannot share one ACID transaction. Local transactions, durable progress, retry and compensation fit this consistency problem. |
| **Saga Orchestration** — [AWS orchestration](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/saga-orchestration.html) | Adopt | The sequence is short and linear. An internal coordinator makes progress and recovery explicit without an external workflow platform. |
| **Saga Choreography** — [AWS choreography](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/saga-choreography.html) | Do not adopt | There are no autonomous event participants requiring decentralized event reactions. Broker delivery and event correlation add complexity without proportional benefit. |
| **Two-Phase Commit / XA** — [PostgreSQL](https://www.postgresql.org/docs/16/two-phase.html), [PREPARE TRANSACTION](https://www.postgresql.org/docs/16/sql-prepare-transaction.html), [Spring JTA](https://docs.spring.io/spring-boot/reference/io/jta.html) | Do not adopt | Keycloak Admin REST is not an XA resource. JTA cannot enlist an ordinary HTTP request; PostgreSQL prepared transactions cannot make the remote effect atomic. |
| **Transactional Outbox** — [AWS](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html); [microservices.io](https://microservices.io/patterns/data/transactional-outbox.html) | Adopt durable-intent principle only | Persisting intent before the remote call is essential. A generic event outbox, broker, publisher and consumer are unnecessary; Outbox does not make an already committed HTTP side effect atomic with PostgreSQL. |
| **Idempotency and retry** — Saga/Outbox guidance above | Adopt as cross-cutting requirements | Lost responses and retries can create duplicate identities/customers. Stable idempotency and provisioning identifiers enable lookup-before-retry. |
| **Reconciliation** — [Keycloak 26.8 Admin REST API](https://www.keycloak.org/docs-api/26.8.0/rest-api/index.html), [Server Administration Guide](https://www.keycloak.org/docs/26.8.0/server_admin/) | Adopt as recovery complement | User search, custom attributes and pagination enable reverse discovery of EOP-managed identities. Reconciliation supplements rather than replaces durable operation records. |

No Kafka, RabbitMQ, Redis, microservice, external workflow engine, XA/JTA coordinator or generic distributed-transaction platform is introduced. This is a scope decision, not a claim that those technologies are universally unsuitable.

## Scope boundary

This decision applies only to customer identity provisioning and its identity mapping. It does not create a generic Saga framework or change transaction design for Catalog, Inventory, Orders, Processing/Fulfillment, Notifications or Audit. Those modules retain their existing local PostgreSQL transaction contracts. Future cross-system requirements must be evaluated separately.

## Consequences

**Benefits:** one administrator workflow; no manual subject copying; durable progress and recovery; safer uncertain-outcome handling; no new infrastructure platform.

**Costs:** additional persistence, orchestration and reconciliation code; Keycloak service-account and user-profile configuration; focused retry, compensation, manual-review and scheduler tests; conservative destructive-compensation rules.

## Implementation gates

1. Verify Keycloak 26.8.3 Admin REST endpoints, service-account permissions, role mapping and custom-attribute profile configuration.
2. Finalize API request/response and idempotency contract.
3. Finalize schema, uniqueness constraints and operation retention.
4. Test uncertain HTTP outcomes, process restart, PostgreSQL outage, duplicate requests, role-assignment failure and concurrent reconciliation.
5. Test both reconciliation directions and prove PostgreSQL unavailability never triggers deletion.
6. Replace Angular's manual-subject field with the single provisioning workflow.
7. Preserve existing authorization, external identity mapping, audit and fail-closed ownership invariants.

**Implementation status:** this ADR records an accepted design only. Existing API and frontend behavior remain unchanged until separately implemented and validated.
