-- A short lease prevents concurrent requests from rotating the same provider refresh token.
-- The lease is acquired and released in short database transactions; provider HTTP calls
-- must happen after the claim transaction commits.
ALTER TABLE sessions.account_session
    ADD COLUMN refresh_lease_id UUID,
    ADD COLUMN refresh_lease_until TIMESTAMPTZ;

ALTER TABLE sessions.account_session
    ADD CONSTRAINT ck_account_session_refresh_lease
    CHECK (
        (refresh_lease_id IS NULL AND refresh_lease_until IS NULL)
        OR
        (refresh_lease_id IS NOT NULL AND refresh_lease_until IS NOT NULL)
    );

CREATE INDEX ix_account_session_refresh_lease
    ON sessions.account_session (refresh_lease_until)
    WHERE refresh_lease_id IS NOT NULL;
