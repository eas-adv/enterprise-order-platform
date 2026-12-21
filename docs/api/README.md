# API Documentation

This directory contains implementation-level API conventions and source-backed endpoint inventories. Architectural contract and status/error semantics are defined in [Architecture — API Contracts](../architecture/api-contracts.md).

## OpenAPI source
OpenAPI is generated from implemented backend endpoints. Do not add speculative hand-authored API specifications before endpoints and DTOs exist. When generated, document the local URL in the backend README and verify it against the running application.

## Approved target contracts

- [Customer Onboarding and Approval API Contract](customer-onboarding-and-approval-contract.md) defines the approved ADR 0012 target endpoints, DTOs, authorization, lifecycle, audit, migration and acceptance requirements. It is an implementation contract, not evidence that those endpoints already exist. Reconcile it with generated OpenAPI after backend implementation.

## Workflow
1. Identify the resource and owning module.
2. Define request/response DTOs and validation.
3. Define authorization and ownership behavior.
4. Define success and Problem Details errors.
5. Add API/application tests.
6. Verify generated OpenAPI.
7. Update conventions when they change.

See [conventions.md](conventions.md) for naming, DTO, validation, pagination, and error rules.
