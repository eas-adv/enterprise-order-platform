# API Documentation

This directory contains implementation-level API conventions. Architectural contract and status/error semantics are defined in [Architecture — API Contracts](../architecture/api-contracts.md).

## OpenAPI source
OpenAPI is generated from implemented backend endpoints. Do not add speculative hand-authored API specifications before endpoints and DTOs exist. When generated, document the local URL in the backend README and verify it against the running application.

## Workflow
1. Identify the resource and owning module.
2. Define request/response DTOs and validation.
3. Define authorization and ownership behavior.
4. Define success and Problem Details errors.
5. Add API/application tests.
6. Verify generated OpenAPI.
7. Update conventions when they change.

See [conventions.md](conventions.md) for naming, DTO, validation, pagination, and error rules.
