-- Persist bounded backoff after definitive OIDC client/provider rejections.
-- Ambiguous outcomes and invalid_grant remain reauthentication transitions.
ALTER TABLE sessions.account_session
    ADD COLUMN provider_rejection_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN provider_retry_after TIMESTAMPTZ;

ALTER TABLE sessions.account_session
    ADD CONSTRAINT ck_account_session_provider_rejection_count
    CHECK (provider_rejection_count BETWEEN 0 AND 6);

CREATE INDEX ix_account_session_provider_retry_after
    ON sessions.account_session (provider_retry_after)
    WHERE provider_retry_after IS NOT NULL;
