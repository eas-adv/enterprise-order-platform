# API Implementation Conventions

## Routes and resources
Use nouns and plural collection paths where appropriate. Keep routes under /api and HTTP methods aligned with resource semantics. Avoid action routes unless expressing a genuine domain command. No version segment without an approved compatibility need.

## Controllers and DTOs
Controllers are transport adapters; orchestration belongs in application services/use cases. Use request/response DTOs; never serialize JPA entities or persistence internals. Validate syntax, required fields, ranges, and shape at the boundary, then enforce business invariants in domain/application layers. Derive actor identity from validated security context, never a client-supplied customer ID.

## Errors
Return RFC 9457 Problem Details. Use stable client-safe problem types/codes where useful. Do not expose stack traces, SQL, internal packages, secrets, tokens, or unnecessary personal data. Map invalid input to 400, unauthenticated to 401, forbidden to 403, missing/not-visible resources to 404, and business conflicts to 409.

## Pagination and sorting
Offset pagination: default size 20, maximum 100. Validate page/size. Sorting uses an explicit allowlist; never pass arbitrary client property names to persistence.

## Money, quantity, time
Serialize money as decimal strings with separate currency code; no floating-point JSON numbers. Initial currency BRL. Quantities are integers. Timestamps are ISO 8601 UTC.

## Idempotency
Order placement requires Idempotency-Key scoped by authenticated customer and operation. Same key/same normalized request replays original response; same key/different request returns 409. Persistence protects concurrent duplicates.

## Authorization and logging
Enforce role and ownership checks on backend. Never log tokens, secrets, CPF/CNPJ, or complete sensitive payloads. Include correlation identifiers and safe operational context.
