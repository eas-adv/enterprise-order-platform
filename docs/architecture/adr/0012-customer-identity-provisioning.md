# ADR 0012 — Self-Service Identity Registration and Customer Account Approval

- **Status:** Accepted — authoritative product and architecture decision. Public Home, Keycloak Signup/Signin, authenticated commercial-profile completion, PostgreSQL account creation, and administrator approval are mandatory target behavior. Individual implementation gates affect delivery/acceptance only and do not suspend or supersede this decision.
- **Date:** 2026-12-20.
- **Scope:** Customer identity onboarding, business-account creation, and administrative approval.
- **Supersedes:** The previous ADR 0012 customer identity provisioning/reconciliation design. That design is withdrawn and is not an implementation target.
- **Related decisions:** ADR 0007 (OIDC and authorization), ADR 0008 (REST/API contracts), Business Rules, Domain Model, Security Architecture, API Contracts, Persistence and Transactions, Stage 06 frontend plan.

## Context

The previous workflow required an administrator to create a Keycloak user separately, copy its `sub`, and submit that subject with a customer profile. That made the backend responsible for remote identity creation and introduced cross-system provisioning, compensation, and reconciliation concerns.

The approved product experience is a public home page with **Create account** and **Sign in** actions. A prospective customer creates their own authentication identity through Keycloak. After authenticating, they complete the EOP commercial profile. The EOP creates a business customer account only after validating the authenticated identity. New accounts require administrator approval before commercial use.

Authentication identity and commercial customer account are distinct entities with independent lifecycles. An identity may legitimately exist in Keycloak without an EOP customer account when registration is interrupted or the user has not completed the commercial profile.

## Decision

Adopt **self-service identity registration with business-account approval**.

- Keycloak owns identity registration, credentials, email verification, authentication, sessions, and OIDC token issuance.
- EOP owns the commercial customer account, profile, tax identifier, contact/business data, approval lifecycle, and authorization to use commercial capabilities.
- The backend does not create, update, search, or delete Keycloak users through the Admin REST API as part of customer signup.
- The backend links an authenticated identity to a customer using only the validated `(iss, sub)` pair.
- Customer profile creation and identity linking occur in one local PostgreSQL transaction.
- An account is created in `PENDING_APPROVAL`; only an administrator can approve, reject, suspend, or reactivate it according to the defined lifecycle.
- An unlinked Keycloak identity is a valid, resumable onboarding state, not an orphan requiring cleanup.

## Public application experience

The Angular root route is a public product home page with two actions:

1. **Create account (signup):** initiate Keycloak's native registration flow through the public OIDC client. The Keycloak realm enforces its configured username/email uniqueness and credential policies. Email verification is required before the identity can proceed to normal authenticated onboarding.
2. **Sign in:** initiate the normal OIDC Authorization Code Flow with PKCE S256.

The application must not expose a public endpoint that checks whether an email, username, CPF, or CNPJ already exists. Such lookups enable account enumeration. Keycloak enforces authentication-identifier uniqueness during registration and returns safe, non-enumerating feedback. Existing users use Sign in or account recovery.

After successful registration and required verification, the user completes OIDC authentication and returns to Angular. The same authenticated path is used when an existing user signs in later to resume an unfinished EOP registration.

## Identity registration and role assignment

**Superseded by ADR 0013:** the original single-realm FormAction mechanism and its Java 21/Java 25 compatibility gate are no longer the selected role-assignment architecture. The approved target separates customer and staff identities into distinct realms within the existing Keycloak 26.8.3 installation.

The dedicated customer realm `enterprise-order-platform-customers` is exclusively for EOP customer identities. It assigns the fixed `CUSTOMER` role through that realm's default-role configuration. The existing `enterprise-order-platform` realm is retained for staff identities, keeps public registration disabled, and contains only `ADMINISTRATOR`, `INVENTORY_OPERATOR`, and `FULFILLMENT_OPERATOR`.

This default-role mechanism is acceptable only because the customer realm is an exclusive customer identity boundary: every user created or imported there is a customer identity. No staff, infrastructure, or general-purpose machine identity may be placed in that realm. CUSTOMER must not be configured as a default role in the staff realm. The backend must additionally enforce issuer-specific role allowlists and commercial account state.

The public OIDC client remains a public client using Authorization Code + PKCE S256. Angular never receives Keycloak administrative credentials and never calls the Admin REST API. The backend does not create, update, search, or delete Keycloak users as part of customer signup.

The realm split removes the need for a custom FormAction provider for CUSTOMER assignment. The old Java runtime compatibility gate is therefore superseded for this role-assignment path; the official Keycloak 26.8.3 image and Java 25 project baseline remain unchanged. Runtime proof of realm defaults, token claims, issuer restrictions, and cross-realm denial remains an implementation acceptance gate.

See [ADR 0013 — Customer and Staff Identity Realm Separation](0013-keycloak-customer-and-staff-realm-separation.md) for the authoritative realm topology, issuer/audience rules, migration safeguards, and verification requirements.

## OIDC callback and account onboarding

After OIDC authentication, Angular calls the EOP backend using the access token in the Authorization bearer header. It does not send a trusted `sub` or issuer in the request body.

The backend must validate the JWT signature/JWKS, issuer, audience, expiry and applicable claims, then derive `iss` and `sub` from the validated principal.

The onboarding use case follows these rules:

1. Resolve the authenticated external principal by exact `(issuer, subject)`.
2. If it is already linked, return the existing account's safe onboarding state; never create a duplicate account.
3. If it is not linked, accept the customer profile data and validate type-specific fields, CPF/CNPJ, email/contact rules, and domain uniqueness.
4. Create the customer profile and external identity mapping in the same PostgreSQL transaction, together with the required audit fact.
5. Commit with initial status `PENDING_APPROVAL`.
6. Return the persisted account state only after the local transaction commits.

The transaction is idempotent under repeated requests and uncertain browser/network outcomes. A unique constraint on `(issuer, subject)` is mandatory. Tax-identifier uniqueness is enforced by the database. A repeated authenticated request resolves the existing link and returns its current status. Do not auto-link an existing customer by email, username, CPF, CNPJ, name, or profile similarity; ambiguous pre-existing records require a separately authorized administrative resolution.

One external identity maps to exactly one EOP customer. The existing domain model permits a customer to have more than one external identity; do not add inverse one-to-one uniqueness unless a separate business decision explicitly changes that rule.

## Resumption and failure behavior

- If the user creates a Keycloak identity and closes the browser before completing the EOP profile, the identity remains valid.
- On a later Sign in, the backend reports that no EOP customer account is linked and Angular resumes profile completion.
- If PostgreSQL is unavailable, no customer/link is committed; the user retains the Keycloak identity and can retry after service recovery.
- If the transaction commits but the response is lost, the repeated request finds the existing `(iss, sub)` link and returns the existing account state.
- If the account is already PENDING_APPROVAL, ACTIVE, REJECTED, or SUSPENDED, the application presents that state and does not create another account.
- No scheduled cleanup, identity deletion, remote compensation, or bidirectional reconciliation is required for incomplete onboarding identities.

## Customer account lifecycle and administration

Customer account statuses are:

- `PENDING_APPROVAL`: profile submitted; awaiting administrator review. No commercial operations are permitted.
- `ACTIVE`: approved and eligible for customer capabilities, subject to normal ownership and business rules.
- `REJECTED`: administrator declined the application. Commercial operations are denied.
- `SUSPENDED`: previously approved account is temporarily blocked. Commercial operations are denied.

Allowed administrative transitions are `PENDING_APPROVAL → ACTIVE`, `PENDING_APPROVAL → REJECTED`, `ACTIVE → SUSPENDED`, and `SUSPENDED → ACTIVE`. Rejection is terminal in this MVP; a rejected applicant must be handled through a separately reviewed reapplication policy rather than silently creating a second account. Every decision records the administrator actor, timestamp, outcome, and safe reason/audit details. The Keycloak identity is not deleted or disabled when the EOP account is rejected or suspended.

The existing `/administracao/clientes` route remains ADMINISTRATOR-only, but its purpose changes from identity provisioning to customer-account review and lifecycle management. The target experience requires a paginated customer queue/directory and review details, plus approve, reject, suspend, and reactivate actions. The administrator experience is a review and lifecycle-management surface only; it must never provision Keycloak identities or ask an administrator to copy a subject. Its queue/detail/decision contracts are maintained in the approved customer onboarding API contract.

## Persistence and transaction boundary

PostgreSQL remains the source of truth for customer business data and approval state. Identity owns the external-principal mapping; Customers owns the commercial customer aggregate and lifecycle.

The customer aggregate and external identity link are committed in one PostgreSQL transaction. The external identity is created earlier by Keycloak and is not part of that transaction. Its independent existence is intentional and does not require a distributed transaction.

No Saga, XA/JTA/2PC coordinator, transactional outbox, broker, provisioning-operation table, compensation workflow, or reconciliation scheduler is introduced for this signup path. Existing local transaction and audit rules remain in force.

## Security and privacy

- Require verified email before normal authenticated onboarding, subject to the final Keycloak realm configuration and tests.
- Enforce Keycloak username/email uniqueness during registration; do not offer existence-probing endpoints or distinguish existing accounts in public responses.
- Keep CPF/CNPJ and commercial profile data in EOP, not in Keycloak identity attributes unless a separately reviewed requirement justifies it.
- Never accept issuer/subject as client-controlled ownership data; derive both from the validated token.
- Never auto-link accounts using email or tax identifier.
- Do not store passwords, access tokens, ID tokens, refresh tokens, or Keycloak administrative credentials in PostgreSQL or frontend application data.
- The backend must deny commercial operations unless the identity is linked to an ACTIVE customer, even when the token contains CUSTOMER.
- Rate-limit and protect public registration/onboarding against automated abuse; do not log credentials, tokens, CPF/CNPJ, or unnecessary personal data.
- Audit customer-account submission and every administrative approval/rejection/suspension/reactivation.

## Implementation gates

1. Deliver the public Angular Home with explicit Signup and Signin actions.
2. Verify Keycloak native registration, verified-email policy, duplicate-identifier handling, safe feedback, and return to the Angular OIDC callback. When Keycloak detects an existing identity, explain safely and direct the user to Keycloak Signin/account recovery; never expose a public existence-probing API.
3. Prove a restricted mechanism grants only CUSTOMER to self-registered customer identities, with no global CUSTOMER default, no staff-role assignment, and no EOP backend Users.manage. The current Java 21 official-image / Java 25 provider incompatibility is an implementation gate to solve without silently changing the approved image or Java baseline.
4. After registration/authentication, let the user complete the complementary EOP commercial profile. On subsequent Signin, resume this step whenever the identity has no linked EOP account.
5. Implement/maintain GET /api/customers/me/onboarding and POST /api/customers/me/onboarding as specified by the approved [Customer Onboarding and Approval API Contract](../../api/customer-onboarding-and-approval-contract.md). Derive (iss, sub) only from the validated access token.
6. Commit the commercial customer profile, Identity-owned principal link, and audit fact atomically in PostgreSQL with initial status PENDING_APPROVAL; identical retries are idempotent. A Keycloak identity without a PostgreSQL customer remains a valid NOT_STARTED state.
7. Implement/maintain administrator queue/detail, approve/reject, suspend/reactivate, and decision-history APIs and UI. Administration must not create identities or manually supply subjects.
8. Test duplicate registration feedback, callback/resumption, duplicate submissions, lost responses, PostgreSQL outage, existing identity with no customer, existing linked identity, tax-identifier conflicts, unverified email, rejected/suspended denial, role isolation, audit, privacy, rate limiting, and concurrency.
9. Reconcile generated OpenAPI and frontend integration inventory with implemented endpoints; retain the decision boundaries and no-distributed-transaction rule.

## Consequences

**Benefits:** no backend Keycloak user-management privilege; no cross-system identity-creation Saga; interrupted onboarding is naturally resumable; PostgreSQL owns account approval; customer identity and business data remain separated; retries are idempotent within the local transaction.

**Costs:** Keycloak registration and role assignment require careful realm/extension configuration; the EOP needs an onboarding-state API and administrator review APIs; customer lifecycle changes require implementation and migration; public signup needs abuse controls and explicit pending/rejected UX.

**Implementation status (2026-12-21):** this ADR is the accepted target architecture and must not be interpreted as optional or superseded by a technical blocker. The detailed backend API contract is [Customer Onboarding and Approval API Contract](../../api/customer-onboarding-and-approval-contract.md). Backend self-service onboarding endpoints and administrator APIs have been published; local validation/remaining UI and live-browser acceptance are tracked in the roadmap and execution evidence. Public Home + Signup/Signin + Keycloak registration + complementary PostgreSQL profile completion remain required. The Keycloak role-isolation compatibility issue is an implementation gate, not authorization to omit Signup, change the approved Java/image baseline, or reinstate administrator provisioning. No distributed transaction spans Keycloak and PostgreSQL; only the PostgreSQL profile/link/audit write is atomic.
