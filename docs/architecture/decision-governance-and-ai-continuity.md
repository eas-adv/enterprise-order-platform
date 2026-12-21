# Decision Governance and AI Continuity

## Purpose

This policy prevents accepted product and architecture decisions from being silently lost, reinterpreted, or replaced during later implementation, audits, AI-assisted work, or documentation maintenance.

## Authority and precedence

For customer identity registration and commercial-account onboarding, the authoritative decision is [ADR 0012 — Self-Service Identity Registration and Customer Account Approval](adr/0012-customer-identity-provisioning.md). Its end-to-end interpretation is reinforced by the [Customer Onboarding and Approval API Contract](../api/customer-onboarding-and-approval-contract.md), [Security Architecture](security-architecture.md), [API Contracts](api-contracts.md), [Frontend Integration Contract](../api/frontend-integration-contract.md), and [Stage 06 acceptance criteria](../roadmap/acceptance-matrix.md).

A dated implementation note, audit observation, code limitation, environment limitation, generated artifact, or AI interpretation cannot supersede an accepted ADR. Historical notes remain useful evidence of what was implemented or known at that time; they are not new product decisions.

Only an explicit user-approved decision, recorded in a superseding ADR and propagated to affected contracts/roadmaps, may change an accepted product or architecture decision.

## Official customer identity and account journey

The mandatory journey is:

1. Public Angular Home presents Signup and Signin.
2. Signup redirects to Keycloak native self-registration. Keycloak enforces configured username/email uniqueness and credential policy. If the identity already exists, safe Keycloak feedback directs the person to Signin/account recovery; EOP must not expose a public identity-existence endpoint.
3. After registration and required verification, the user authenticates through OIDC Authorization Code + PKCE and returns to Angular.
4. Angular collects the complementary commercial profile (individual/legal entity, applicable CPF/CNPJ, contact and business data).
5. The backend validates the access token and derives the exact issuer + subject (iss, sub); the browser never supplies a trusted identity or owner identifier.
6. The backend atomically creates the commercial customer, Identity-owned principal link and audit fact in PostgreSQL, with initial status PENDING_APPROVAL.
7. If the user leaves before completing the commercial profile, the Keycloak identity remains valid. Later Signin resumes onboarding; the authenticated unmapped principal is NOT_STARTED.
8. An administrator reviews the commercial account and may approve, reject, suspend or reactivate it through audited ADMINISTRATOR-only workflows. Administration never creates Keycloak identities, manages credentials, or manually supplies a subject.

Keycloak identity creation and PostgreSQL commercial-account creation are deliberately separate steps. There is no distributed ACID transaction, Saga, compensation, automatic identity deletion, or cleanup/reconciliation job. ACID applies to the PostgreSQL transaction containing customer + identity link + audit.

## Security invariants

- Self-registration may receive only the fixed CUSTOMER role; users cannot select roles.
- Never grant staff roles through public registration.
- Never use a global default CUSTOMER role if it would affect identities created outside self-registration.
- Never use broad backend Keycloak Users.manage privileges as a shortcut.
- Never expose public account-existence lookups or auto-link by email, username, CPF, CNPJ, name, or profile similarity.
- A CUSTOMER token is not commercial approval: only an identity linked to an ACTIVE EOP customer may use commercial customer capabilities.
- PENDING_APPROVAL, REJECTED, and SUSPENDED do not permit commercial operations.

## Implementation gates are not product decisions

A runtime, provider, dependency, environment, or test limitation may prevent a feature from being safely implemented or accepted at a given time. Record it as an implementation/acceptance gate with evidence, next action, and affected acceptance criteria. Do not rewrite the product requirement as blocked, optional, removed, or indefinitely deferred.

In particular, the unresolved compatibility between the official Keycloak 26.8.3 image (Java 21 runtime) and the Java 25 project baseline for a Java FormAction provider is a technical gate for CUSTOMER-only role assignment. It does not cancel or narrow the approved public Signup journey. Do not silently change the official image, compile a provider for a different Java baseline, grant broad privileges, or weaken role isolation. Research compatible least-privilege alternatives and present any change to approved constraints to the user for an explicit decision.

## Required procedure for AI-assisted work

Before proposing or making changes to this domain, an AI assistant must:

1. Read ADR 0012 and the linked canonical API/security/frontend/roadmap contracts.
2. Recover the latest explicit user-approved decision when the current chat context is incomplete; do not infer a different target from code or a later partial implementation.
3. Separate product requirements, architecture invariants, implementation status, and technical blockers.
4. Treat dated execution-log entries as historical evidence. Reconcile them with the latest accepted ADR and current source before drawing conclusions.
5. Never state that a previously approved requirement was not decided, ask the user to reapprove it, or replace it with a technically convenient alternative.
6. If documentation conflicts, preserve the accepted decision and correct the conflicting documents in the repository. Do not merely add another note while leaving contradictory normative language in place.
7. If a real technical conflict remains, report it as a gate and research options. Do not make an unapproved architecture choice.
8. After propagation, audit every linked normative document and search for stale terms such as signup blocked, manual subject provisioning, administrator creates Keycloak user, orphan cleanup, or distributed Saga. Historical records may retain dated descriptions only when explicitly labeled historical/transitional and clearly subordinate to the accepted ADR.
9. Verify that implementation status is not overstated: API publication, source presence, or unit tests alone do not prove the complete browser journey. Keep acceptance In Progress until the relevant end-to-end evidence exists.

## Change control

A proposed change to the official journey, identity/account boundary, role-assignment security, transaction boundary, or administrator responsibilities must be presented to the user with its impact and alternatives. Only after explicit approval should the ADR be superseded and all dependent documents, contracts, tests, and acceptance criteria be updated together.
