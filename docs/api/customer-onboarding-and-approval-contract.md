# Customer Onboarding and Approval API Contract

- **Status:** Approved implementation contract for ADR 0012. Administrator review/lifecycle endpoints are implemented and backend-validated. Customer self-service onboarding endpoints are now published on `main` and await local backend validation.
- **Date:** 2026-12-21.
- **Scope:** Authenticated customer onboarding, resumable account-state retrieval, administrator review, lifecycle decisions, and decision audit history.
- **Authority:** ADR 0012, Domain Model, Business Rules, Security Architecture, API Contracts, and the existing Customers / Identity / Audit module boundaries.
- **Compatibility:** This contract replaces the transitional administrator-supplied identity-subject provisioning API. It does not add any Keycloak Admin REST integration.

## Implementation status review (2026-12-21)

The administrator portion of this contract is implemented in `AdminCustomerController` and its Customers/Audit application and persistence layers:
- Queue, detail, approve, reject, suspend, reactivate and decision-history endpoints are present.
- Controller authorization is ADMINISTRATOR-only; decision reasons are validated and actor/time are derived from the JWT/server.
- Queue response omits CPF/CNPJ; review detail returns the customer profile.
- Customer state transitions and structured Audit metadata are transactional. The decision-history query uses the Audit application contract.
- Backend validation on GitHub `main` commit `1f5367d710bf3aa1ba7dc88d547e38a48ffcd624` completed with 199 tests, zero failures/errors/skips, BUILD SUCCESS and process exit code 0.

The customer self-service endpoints below are implemented in source on GitHub `main` commit `27122093baebb05df42cba12424a8ef5afd999be` and await the user's local Java 25 `./mvnw -B clean verify` evidence. The implementation includes a PostgreSQL transaction-scoped advisory lock per `(iss, sub)`, normalized retry comparison, pending-state creation, identity linking, and onboarding audit recording. Testcontainers coverage has been added for first submission, `NOT_STARTED`, idempotent retry, changed-payload conflict, role denial, audit rollback, duplicate tax identifiers and concurrent submissions; these tests are not yet validated by a local run.

The legacy `POST /api/customers` manual-subject provisioning and `PATCH /api/customers/{customerId}/status` ACTIVE/INACTIVE controller routes and request DTOs have been removed. Internal transitional application helpers remain for existing test-fixture setup and are not exposed as HTTP endpoints.

## 1. Security and ownership invariants

1. Every endpoint in this document requires a validated bearer access token.
2. The backend derives the exact principal `(iss, sub)` from the validated JWT. No request accepts an issuer, subject, customer owner ID, or actor identity as trusted input.
3. Customer self-service endpoints require `ROLE_CUSTOMER`. Administrator endpoints require `ROLE_ADMINISTRATOR`.
4. The identity module resolves and owns the external-principal-to-customer mapping. The Customers module owns profile and lifecycle state. Customer profile, identity mapping, and the onboarding audit fact are committed in one PostgreSQL transaction.
5. An authenticated CUSTOMER principal with no mapping is a normal onboarding state, not an authorization error. The state endpoint returns `NOT_STARTED`; it does not disclose whether another principal or profile exists.
6. No public or unauthenticated account-existence lookup is introduced. No auto-linking by email, username, CPF, CNPJ, or profile similarity is permitted.
7. Only a linked customer in `ACTIVE` state may place orders or use other commercial customer capabilities. A CUSTOMER role claim alone is insufficient.
8. CPF/CNPJ and contact data are sensitive. They must not be written to logs, browser persistence, telemetry, exception details, or diagnostic output.

## 2. Customer lifecycle

Persisted customer states:

- `PENDING_APPROVAL`: account created by authenticated self-service onboarding; commercial operations denied.
- `ACTIVE`: administrator approved the account; commercial operations allowed for its linked identity.
- `REJECTED`: administrator rejected the pending application; terminal in the MVP; commercial operations denied.
- `SUSPENDED`: previously active account suspended by an administrator; commercial operations denied.

Allowed transitions:

| Current state | Command | Next state |
|---|---|---|
| No linked customer | Submit onboarding profile | PENDING_APPROVAL |
| PENDING_APPROVAL | Approve | ACTIVE |
| PENDING_APPROVAL | Reject | REJECTED |
| ACTIVE | Suspend | SUSPENDED |
| SUSPENDED | Reactivate | ACTIVE |
| REJECTED | Any lifecycle command | No transition; 409 |

Every decision command requires a nonblank reason (1–500 characters). The backend records the authenticated administrator's issuer and subject, event time, action, transition, and reason in the append-only Audit module. The actor and timestamp are server-derived.

Existing transitional `INACTIVE` customer rows must be migrated to `SUSPENDED`, never to ACTIVE or REJECTED. Existing ACTIVE rows remain ACTIVE. The migration must widen the persisted status column and replace the old status constraint with the four approved states. Existing identity links and customer IDs must be preserved.

## 3. Customer self-service endpoints

### 3.1 Read onboarding state

`GET /api/customers/me/onboarding`

Authorization: `CUSTOMER`.

Returns the state of the principal represented by the bearer token. This is the only supported way for the Angular application to decide whether to show the onboarding form or an existing account state.

Response `200`:

```json
{
  "state": "NOT_STARTED",
  "customer": null
}
```

For a linked customer, `state` is one of `PENDING_APPROVAL`, `ACTIVE`, `REJECTED`, or `SUSPENDED`, and `customer` contains the caller's own profile:

```json
{
  "state": "PENDING_APPROVAL",
  "customer": {
    "id": "UUID",
    "type": "INDIVIDUAL",
    "commercialName": "Example Customer",
    "fullName": "Example Customer",
    "legalName": null,
    "tradeName": null,
    "taxIdentifier": "normalized identifier",
    "email": "customer@example.invalid",
    "phone": "+55...",
    "status": "PENDING_APPROVAL",
    "createdAt": "2026-12-21T12:00:00Z",
    "updatedAt": "2026-12-21T12:00:00Z"
  }
}
```

The example values are illustrative only. The response is private to the authenticated owner and must not be cached in persistent browser storage. The frontend must not log or retain the tax identifier beyond the active view state.

For an unmapped principal, return `NOT_STARTED` with `customer: null`; do not return 403 or 404 for this normal state.

### 3.2 Submit the commercial profile

`POST /api/customers/me/onboarding`

Authorization: `CUSTOMER`.

Request body: the existing `CustomerProfileRequest` shape, without `identitySubject`:

- `type`: `INDIVIDUAL` or `LEGAL_ENTITY`.
- `fullName`: required for INDIVIDUAL; forbidden for LEGAL_ENTITY.
- `legalName`: required for LEGAL_ENTITY; forbidden for INDIVIDUAL.
- `tradeName`: optional for LEGAL_ENTITY; forbidden for INDIVIDUAL.
- `taxIdentifier`: required, normalized and validated by the backend; globally unique across all customer states.
- `email`: required valid email.
- `phone`: required.

The backend derives issuer and subject from the authenticated JWT and atomically creates the PENDING_APPROVAL customer, identity link, and audit fact.

- First successful creation: `201 Created`, returning the same representation as the linked response in section 3.1 and a Location pointing to `/api/customers/me/onboarding`.
- Retry after a committed request with the same normalized profile: `200 OK`, returning the already-created account state. This covers a lost response without creating a duplicate.
- If the principal is already linked but submits a materially different profile through this creation endpoint: `409 Conflict` with code `customer-onboarding-already-completed`. The caller must read the current state; profile updates use the separate self-profile endpoint and its existing rules.
- Tax-identifier uniqueness conflicts return a generic `409` code and must not reveal another account's existence or identity.
- Invalid profile: `400` Problem Details.
- Missing/invalid token: `401`; missing CUSTOMER role: `403`.

The implementation must compare normalized request content for retry equivalence without storing the raw request or sensitive values in logs. A retry with a changed payload must not silently overwrite the submitted application.

### 3.3 Existing self-profile endpoints

The existing `GET /api/customers/me` and `PUT /api/customers/me` remain owner-scoped profile operations for linked identities. They must derive ownership from JWT issuer+subject and must never accept client-supplied identity keys. Their DTOs and authorization behavior must be reconciled with the four-state lifecycle during backend implementation. The onboarding state endpoint is authoritative for deciding which customer experience to present.

## 4. Administrator review endpoints

All endpoints in this section require `ROLE_ADMINISTRATOR`. No endpoint accepts an actor identifier from the request.

### 4.1 Paginated review queue

`GET /api/admin/customers?status=PENDING_APPROVAL&page=0&size=20&sortBy=createdAt&direction=ASC`

- `status` is optional; when omitted, default to `PENDING_APPROVAL`. Supported values: the four persisted customer states and `ALL`.
- Offset pagination: zero-based page, default size 20, maximum 100.
- Sort allowlist: `createdAt`, `commercialName`, `status`; default `createdAt,ASC`. Apply customer ID as a stable final tie-breaker.
- Response uses the repository's standard page envelope: `content`, `page`, `size`, `totalElements`, `totalPages`.
- Queue items contain only the fields needed for triage: `id`, `type`, `commercialName`, `email`, `status`, `createdAt`. Do not include CPF/CNPJ in the list response.
- No unbounded search by tax identifier, email, or free text is introduced in this increment.

### 4.2 Customer review detail

`GET /api/admin/customers/{customerId}`

Returns the selected customer's profile, including tax identifier for the explicitly authorized review operation, current lifecycle status, and creation/update timestamps. The response must not expose Keycloak credentials, tokens, or internal identity-link records.

### 4.3 Lifecycle decisions

Each command accepts:

```json
{
  "reason": "A concise administrative justification."
}
```

All reasons are required, trimmed, and limited to 500 characters.

| Method and path | Required source state | Result |
|---|---|---|
| `POST /api/admin/customers/{customerId}/approval` | PENDING_APPROVAL | ACTIVE |
| `POST /api/admin/customers/{customerId}/rejection` | PENDING_APPROVAL | REJECTED |
| `POST /api/admin/customers/{customerId}/suspension` | ACTIVE | SUSPENDED |
| `POST /api/admin/customers/{customerId}/reactivation` | SUSPENDED | ACTIVE |

Successful decisions return `200 OK` with the updated customer review detail. Invalid state transitions return `409 Conflict`; unknown customer IDs return `404 Not Found`; missing/invalid token returns `401`; non-administrator access returns `403`.

Each transition and its audit fact must commit in the same PostgreSQL transaction. A failed audit write must roll back the transition. REJECTED is terminal in the MVP.

### 4.4 Decision history

`GET /api/admin/customers/{customerId}/decisions`

Returns the append-only lifecycle decision events for the selected customer, ordered chronologically. Each item contains:

- `action`: `CUSTOMER_APPROVED`, `CUSTOMER_REJECTED`, `CUSTOMER_SUSPENDED`, or `CUSTOMER_REACTIVATED`.
- `actorSubject`: opaque subject of the authenticated administrator.
- `occurredAt`: UTC instant recorded by the backend.
- `reason`: the required administrative justification.

The query must be implemented through a published Audit application query contract; the Customers module must not access Audit persistence directly. The endpoint must not expose unrelated audit events or raw internal details.

## 5. Error and privacy contract

Use RFC 9457 Problem Details with stable `code` extensions. Relevant codes include:

- `customer-not-found`
- `customer-conflict`
- `customer-onboarding-already-completed`
- `customer-lifecycle-conflict`
- `invalid-customer-request`
- `invalid-customer-decision`

A generic uniqueness conflict must not confirm whether another person or company has an account. Never include submitted CPF/CNPJ, issuer/subject mapping, database constraint names, SQL details, or internal stack traces in error responses.

## 6. Required backend implementation work

1. Remove the transitional customer creation/status use cases and administrator-supplied `identitySubject` request path. **Completed in the current HTTP source; do not reintroduce these routes.**
2. Extend `CustomerStatus` and the Customers domain transition methods to the four-state lifecycle; keep REJECTED terminal and enforce ACTIVE-only commercial eligibility.
3. Add a forward-only Flyway migration: widen the status column, migrate INACTIVE to SUSPENDED, preserve ACTIVE rows, and add the four-state check constraint and queue index.
4. Implemented authenticated onboarding state lookup and idempotent profile submission using JWT issuer+subject and the existing Identity linker/lookup contracts. **Published in source; local Java 25/Testcontainers validation evidence remains pending.**
5. Keep customer, identity link and onboarding audit in one transaction; enforce uniqueness for principal and tax identifier under concurrent requests.
6. Implement administrator page/detail/decision use cases and offset-paginated queries with explicit sorting allowlists. **Completed and backend-validated** in the current source baseline.
7. Extend the Audit module with a published query contract for customer decision history; do not cross module boundaries through repositories. **Completed and backend-validated** for lifecycle decisions.
8. Store decision reason as structured audit data, not by parsing an unstructured details string. Preserve append-only database protections. **Completed and backend-validated** for lifecycle decisions.
9. Update Spring MVC controllers, DTOs, RFC 9457 handlers, method security and generated OpenAPI. **Administrator and authenticated onboarding endpoints are published in source.** Regenerate/reconcile OpenAPI after the onboarding backend validation run.
10. Add Testcontainers PostgreSQL tests for atomicity, concurrent duplicate onboarding, duplicate tax identifier, all valid/invalid lifecycle transitions, audit rollback, pagination, ownership, and role denial. **Lifecycle, audit rollback, pagination and authorization tests are present; onboarding concurrency and tax-identifier onboarding tests remain pending with the onboarding implementation.**
11. Remove the Angular transitional manual-subject provisioning page and its client contracts. **Completed in the published frontend source:** the administrator review queue/detail/decision/history UI and typed clients replace the old form. Local npm validation and live ADMINISTRATOR browser evidence remain pending.
12. Preserve the official Keycloak 26.8.3 image and the project's Java 25 baseline. The selected Keycloak FormAction remains a separate implementation gate: do not ship Java 25 bytecode into the official Java 21 runtime, silently compile a new provider for Java 21, assign CUSTOMER as a realm-wide default, or grant backend Users.manage. Resolve and explicitly approve a compatible role-isolation strategy before accepting public signup.

## 7. Frontend consumption sequence

1. Public landing page exposes Create account and Sign in. Signup is a mandatory approved journey. Secure CUSTOMER-only role assignment remains an implementation/acceptance gate described in section 6; it does not suspend or remove the Signup requirement.
2. After OIDC callback, call `GET /api/customers/me/onboarding`.
3. For `NOT_STARTED`, show the commercial profile form and submit to `POST /api/customers/me/onboarding`.
4. For `PENDING_APPROVAL`, show a non-commercial waiting state and no order-placement affordance.
5. For `REJECTED` or `SUSPENDED`, show a safe account-state page and deny commercial routes.
6. For `ACTIVE`, show the normal customer profile, catalog, order placement, order history and completion-evidence experiences.
7. The administrator page consumes the queue, detail, decision and decision-history endpoints. It must not create Keycloak users or request an identity subject.
8. Frontend guards are usability controls only; backend authorization and ownership checks remain authoritative.

## 8. Acceptance evidence

The contract is not implementation evidence. Acceptance requires:

- Generated OpenAPI reconciled with controllers and DTOs.
- Java 25 `./mvnw -B clean verify` with PostgreSQL 19 Testcontainers coverage.
- Proof that onboarding creates exactly one customer and one identity mapping for a principal under retries/concurrency.
- Proof that an unlinked CUSTOMER receives NOT_STARTED and cannot perform commercial operations.
- Proof that only ACTIVE linked customers can place orders.
- Proof of all four valid lifecycle transitions and rejection of invalid transitions.
- Proof that administrator decisions and reasons are append-only and transactionally atomic.
- Positive and negative authorization tests for every new route.
- Angular component/API tests and live browser checks after backend contracts are available.


## End-to-end product journey authority (ADR 0012)

This API contract describes the PostgreSQL/API portion of a larger mandatory user journey; it does not replace or narrow the product flow. The complete flow is:

1. The unauthenticated Angular Home presents **Signup** and **Signin**.
2. Signup redirects to Keycloak's native self-registration flow. Keycloak enforces configured identity uniqueness and credential/email-verification policy. If the identifier already exists, Keycloak gives safe feedback and directs the person to Signin/account recovery. EOP must not expose an account-existence lookup endpoint.
3. After successful registration and verification, the user authenticates through OIDC Authorization Code + PKCE and returns to Angular.
4. Angular collects the complementary EOP commercial profile (individual/legal entity and the applicable CPF/CNPJ, contact and business fields). Signin by an identity with no linked EOP customer resumes this step.
5. The backend validates the bearer token and derives `(iss, sub)`; the browser cannot submit a trusted subject, issuer, role, or owner identifier.
6. GET /api/customers/me/onboarding returns `NOT_STARTED` when no customer link exists. POST /api/customers/me/onboarding creates the commercial profile, Identity-owned principal link and audit fact in one PostgreSQL transaction, with initial `PENDING_APPROVAL`.
7. The administrator reviews the commercial account through the separate ADMINISTRATOR-only lifecycle APIs. No administrator creates Keycloak identities, handles credentials, or supplies a subject.

Keycloak identity creation precedes PostgreSQL account creation by design. There is no distributed transaction, Saga, compensation or automatic orphan cleanup. An identity without an EOP customer is a valid `NOT_STARTED` state, and the user can sign in later to resume. The role-isolation mechanism must assign only `CUSTOMER` to self-registered users; the unresolved Keycloak 26.8.3 runtime compatibility is a technical implementation/acceptance gate, not a change to this approved journey. Do not ship a global CUSTOMER default, user-selected role, broad `Users.manage` permission, or manual administrator provisioning as a workaround.

The ADR 0012 decision and this end-to-end journey are authoritative when interpreting individual API sections or historical implementation notes. Historical status entries describe the state at their recorded date and must not be treated as a newer product decision.
