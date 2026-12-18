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

## Stage 5.0 clarification — Customer provisioning
The external principal is the exact (issuer, subject) pair and maps uniquely to one internal customer. Identity owns this mapping; Customers owns the commercial profile and ACTIVE/INACTIVE lifecycle. Initial profile creation/linking is administrator-authenticated and audited. Public self-registration and automatic linking by CPF, CNPJ or email are excluded. An unmapped principal fails closed; an INACTIVE customer cannot place orders. Customer ownership is derived server-side from the validated mapping and never trusted from request data.
