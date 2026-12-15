# ADR 0001: Start with a Modular Monolith

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

The platform contains multiple business capabilities, but the initial delivery is built by a small team (and initially a single engineer). Independent services would add deployment, networking, observability, data consistency, and local development overhead before independent scaling or ownership has been demonstrated.

## Decision

Build the first release as a modular monolith with explicit business capability boundaries, published module interfaces, and controlled dependency direction.

## Consequences

### Positive
- Simpler local development and deployment.
- Straightforward transactions for initial business invariants.
- Lower operational overhead.
- Easier end-to-end debugging while the domain is evolving.

### Negative
- Requires discipline to prevent modules from becoming tightly coupled.
- Independent scaling and deployment are not available initially.
- A later extraction will require deliberate data and contract design.

## Revisit when

A module has a demonstrable need for independent scaling, deployment cadence, team ownership, fault isolation, or a materially different availability requirement. Any extraction must include a migration and operational plan.
