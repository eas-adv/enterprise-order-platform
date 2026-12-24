# ADR 0007: Use OIDC with Keycloak for Local Identity

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Angular needs browser authentication and the API needs verifiable identity claims without implementing password storage and authentication flows in the business application.

## Decision
Use OIDC/OAuth 2.0 Authorization Code Flow with PKCE S256 for Angular and the local Keycloak 26.8.3 installation. The accepted target has two application realms: a customer-only realm with public self-registration and a staff-only realm with registration disabled; the `master` realm is reserved for infrastructure administration. The backend is a Spring Security Resource Server validating bearer JWTs from only the two explicitly configured issuers, with issuer-specific JWKS and API audience validation. Use the `angular-auth-oidc-client` browser session storage backed by `sessionStorage` for the OIDC authentication session, including access tokens, ID tokens, authentication results and the authenticated user data managed by the OIDC client. This allows the same-tab session to be restored after a page reload (including F5). `sessionStorage` is scoped to the browser tab and its origin; it is not shared as persistent application state across independent tabs and normally ends when that tab's session is closed. Use separate, explicit OIDC configuration identifiers and verify that the pinned library version isolates each configuration's stored state. Do not use `localStorage`, a custom hybrid storage, or application code that copies tokens into another persistence layer. Keep Authorization Code + PKCE transaction handling under the OIDC library's control. Refresh tokens and silent renewal remain disabled. Browser storage is readable by same-origin JavaScript, so this usability decision accepts increased token exposure in an XSS incident and requires strict XSS prevention, safe rendering, dependency hygiene and a restrictive Content Security Policy before production. Map external identity by (issuer, subject) to an internal identity/customer record. Keycloak is not the commercial customer source of truth.

Application roles are issuer-specific: the customer realm grants CUSTOMER only; the staff realm grants ADMINISTRATOR, INVENTORY_OPERATOR and FULFILLMENT_OPERATOR only. Authorization combines the validated issuer, its permitted roles, customer account state and resource ownership.

## Consequences
Production identity provider remains replaceable and deferred. Backend authorization is authoritative. CORS is explicitly allowlisted; secrets are not committed; CPF/CNPJ are excluded from logs. Retention and anonymization obligations must be decided before production.

## Revisit when
Production identity provider, threat model, regulatory environment, or authentication client requirements change materially.

## Customer identity and business-account onboarding — ADR 0012

Keycloak owns self-service identity registration, credentials, email verification, authentication and OIDC tokens. The EOP owns the commercial customer account and approval lifecycle. After OIDC authentication, the backend derives the exact (issuer, subject) principal from the validated token and links it to a customer created in the same PostgreSQL transaction. No administrator-created Keycloak user, Admin REST API provisioning, or automatic linking by email/CPF/CNPJ is part of the target signup flow.

An unlinked identity is a valid resumable onboarding state. Customer accounts begin PENDING_APPROVAL; only an ACTIVE linked customer may use commercial capabilities. Under ADR 0013, CUSTOMER is the customer realm's default role because that realm is exclusively reserved for customer identities; it must never be a default role in the staff realm. The backend must enforce issuer-specific role allowlists. See [ADR 0012](../architecture/adr/0012-customer-identity-provisioning.md) and [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md).
