# Non-Functional Requirements

## Reliability and consistency
- **NFR-REL-01:** Order placement, reservation, and required success records are atomic.
- **NFR-REL-02:** Concurrent requests cannot oversell inventory or duplicate orders for one idempotency key.
- **NFR-REL-03:** Cancellation/release and completion/consumption are atomic.
- **NFR-REL-04:** Notification failure cannot invalidate committed commercial operations.

## Security and privacy
- **NFR-SEC-01:** Backend authorization enforces least privilege and resource ownership.
- **NFR-SEC-02:** Tokens, secrets, passwords, and CPF/CNPJ are not logged.
- **NFR-SEC-03:** CORS uses an explicit allowlist.
- **NFR-SEC-04:** Secrets are injected per environment and never committed.
- **NFR-SEC-05:** Retention/anonymization requirements are defined before production.

## Maintainability
- **NFR-MNT-01:** Modules own domain behavior and persistence.
- **NFR-MNT-02:** Cross-module access uses published application contracts.
- **NFR-MNT-03:** Module dependency rules are automatically verified.
- **NFR-MNT-04:** Lasting architectural decisions are recorded as ADRs.

## Reproducibility and delivery
- **NFR-REP-01:** Runtime/dependency versions are pinned.
- **NFR-REP-02:** Clean local setup is reproducible from documentation.
- **NFR-REP-03:** CI builds/tests backend and frontend and runs architecture/security checks as implemented.
- **NFR-REP-04:** Database integration tests use PostgreSQL 19 through Testcontainers.

## Observability
- **NFR-OBS-01:** Structured logs include correlation context without sensitive data.
- **NFR-OBS-02:** Health/readiness endpoints have clear semantics.
- **NFR-OBS-03:** Material operations and failures are diagnosable through logs and audit facts.

## Performance and accessibility
- **NFR-PER-01:** Establish repeatable performance baselines before optimization; do not claim latency targets before measurement and approval.
- **NFR-ACC-01:** Customer forms/workflows provide accessible labels, validation feedback, and keyboard-operable interactions.
- **NFR-ACC-02:** Loading, empty, success, and error states are explicit.

## Qualification
These requirements define the portfolio MVP engineering bar. They do not assert production capacity, regulatory compliance, disaster recovery, high availability, or service-level objectives; those require separate approval.
