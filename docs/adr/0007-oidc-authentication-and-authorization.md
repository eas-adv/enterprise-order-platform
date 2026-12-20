# ADR 0007: Use OIDC with Keycloak for Local Identity

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Angular needs browser authentication and the API needs verifiable identity claims without implementing password storage and authentication flows in the business application.

## Decision
Use OIDC/OAuth 2.0 Authorization Code Flow with PKCE S256 for Angular and Keycloak as the local development identity provider. The backend is a Spring Security Resource Server validating bearer JWTs. Access tokens, ID tokens, authentication results and user data remain in Angular memory; they are not persisted in localStorage or sessionStorage. A narrowly scoped, namespaced sessionStorage entry may temporarily hold only `authStateControl`, `authNonce`, `codeVerifier`, `storageCodeFlowInProgress` and `authWellKnownEndPoints` to complete the same-tab Authorization Code + PKCE callback after the identity-provider redirect. These transaction values are not an authenticated session. Refresh tokens and silent renewal are disabled. Map external identity by (issuer, subject) to an internal identity/customer record. Keycloak is not the commercial customer source of truth.

Roles: CUSTOMER, INVENTORY_OPERATOR, FULFILLMENT_OPERATOR, ADMINISTRATOR. Authorization combines role checks and resource ownership.

## Consequences
Production identity provider remains replaceable and deferred. Backend authorization is authoritative. CORS is explicitly allowlisted; secrets are not committed; CPF/CNPJ are excluded from logs. Retention and anonymization obligations must be decided before production.

## Revisit when
Production identity provider, threat model, regulatory environment, or authentication client requirements change materially.

## Customer identity and business-account onboarding — ADR 0012

Keycloak owns self-service identity registration, credentials, email verification, authentication and OIDC tokens. The EOP owns the commercial customer account and approval lifecycle. After OIDC authentication, the backend derives the exact (issuer, subject) principal from the validated token and links it to a customer created in the same PostgreSQL transaction. No administrator-created Keycloak user, Admin REST API provisioning, or automatic linking by email/CPF/CNPJ is part of the target signup flow.

An unlinked identity is a valid resumable onboarding state. Customer accounts begin PENDING_APPROVAL; only an ACTIVE linked customer may use commercial capabilities. CUSTOMER must be assigned only by the restricted customer registration flow, not as a global default role. The exact Keycloak 26.8.3 registration-flow role assignment mechanism remains an implementation gate. See [ADR 0012](../architecture/adr/0012-customer-identity-provisioning.md).
