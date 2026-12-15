# ADR 0008: Standardize REST APIs and Problem Details

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Frontend and API need predictable resource semantics, validation, errors, pagination, and idempotent order creation. Inconsistent controller conventions increase coupling and client fragility.

## Decision
Use resource-oriented REST endpoints under /api, explicit DTOs, RFC 9457 Problem Details, offset pagination (default 20, maximum 100), and sorting allowlists. Do not add artificial API versioning. Generate OpenAPI from implementation. Serialize money as decimal strings with explicit currency and timestamps as ISO 8601 UTC.

Order creation requires Idempotency-Key scoped by customer and operation. Same key/same request replays the original result; same key/different request returns 409.

## Consequences
Controllers remain thin adapters. Domain/application layers enforce invariants. Public errors do not leak internal details or sensitive data. Contract changes require compatibility review.

## Revisit when
A real external compatibility requirement or API consumer ecosystem justifies versioning or another contract style.
