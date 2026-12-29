-- Persist the exact Keycloak user-session identifier for targeted account revocation.
-- Revocation is queued locally first; encrypted token material is deleted only after the
-- provider confirms that the exact session is absent.

ALTER TABLE sessions.account_session
    ADD COLUMN provider_session_id VARCHAR(255),
    ADD COLUMN revocation_lease_id UUID,
    ADD COLUMN revocation_lease_until TIMESTAMPTZ,
    ADD COLUMN revocation_attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN revocation_next_attempt_at TIMESTAMPTZ;

ALTER TABLE sessions.account_session
    DROP CONSTRAINT ck_account_session_status;

ALTER TABLE sessions.account_session
    ADD CONSTRAINT ck_account_session_status
        CHECK (status IN ('ACTIVE', 'REAUTH_REQUIRED', 'REVOCATION_PENDING', 'REVOKED')),
    ADD CONSTRAINT ck_account_session_revocation_attempt_count
        CHECK (revocation_attempt_count BETWEEN 0 AND 10),
    ADD CONSTRAINT ck_account_session_revocation_lease_pair
        CHECK ((revocation_lease_id IS NULL) = (revocation_lease_until IS NULL));

CREATE INDEX ix_account_session_pending_revocation
    ON sessions.account_session (revocation_next_attempt_at, revocation_lease_until, created_at)
    WHERE status = 'REVOCATION_PENDING';
