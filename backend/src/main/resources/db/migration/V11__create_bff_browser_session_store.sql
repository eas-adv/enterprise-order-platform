-- Durable browser-session registry for the BFF.
-- The browser receives only a random opaque cookie; only its SHA-256 hash is stored here.
-- OIDC tokens are ciphertext produced by the application TokenCipher and are never stored
-- as plaintext. Key material remains outside PostgreSQL and outside this repository.

CREATE SCHEMA sessions;

CREATE TABLE sessions.browser_session (
    id UUID PRIMARY KEY,
    cookie_hash BYTEA NOT NULL UNIQUE,
    active_account_id UUID,
    context_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_browser_session_cookie_hash_length
        CHECK (octet_length(cookie_hash) = 32),
    CONSTRAINT ck_browser_session_context_version
        CHECK (context_version >= 0),
    CONSTRAINT ck_browser_session_row_version
        CHECK (row_version >= 0),
    CONSTRAINT ck_browser_session_expiry
        CHECK (expires_at > created_at),
    CONSTRAINT ck_browser_session_last_seen
        CHECK (last_seen_at >= created_at),
    CONSTRAINT ck_browser_session_revocation
        CHECK (revoked_at IS NULL OR revoked_at >= created_at)
);

CREATE TABLE sessions.account_session (
    id UUID PRIMARY KEY,
    browser_session_id UUID NOT NULL,
    issuer VARCHAR(500) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    client_id VARCHAR(200) NOT NULL,
    realm VARCHAR(100) NOT NULL,
    access_token_ciphertext BYTEA NOT NULL,
    refresh_token_ciphertext BYTEA NOT NULL,
    encryption_key_id VARCHAR(100) NOT NULL,
    access_token_expires_at TIMESTAMPTZ NOT NULL,
    refresh_token_expires_at TIMESTAMPTZ,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_refreshed_at TIMESTAMPTZ,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_account_session_browser_session
        FOREIGN KEY (browser_session_id)
        REFERENCES sessions.browser_session (id)
        ON DELETE CASCADE,
    CONSTRAINT uq_account_session_principal
        UNIQUE (browser_session_id, issuer, subject),
    CONSTRAINT uq_account_session_id_browser_session
        UNIQUE (browser_session_id, id),
    CONSTRAINT ck_account_session_issuer
        CHECK (length(trim(issuer)) > 0),
    CONSTRAINT ck_account_session_subject
        CHECK (length(trim(subject)) > 0),
    CONSTRAINT ck_account_session_client
        CHECK (length(trim(client_id)) > 0),
    CONSTRAINT ck_account_session_realm
        CHECK (length(trim(realm)) > 0),
    CONSTRAINT ck_account_session_access_ciphertext
        CHECK (octet_length(access_token_ciphertext) > 0),
    CONSTRAINT ck_account_session_refresh_ciphertext
        CHECK (octet_length(refresh_token_ciphertext) > 0),
    CONSTRAINT ck_account_session_key_id
        CHECK (length(trim(encryption_key_id)) > 0),
    CONSTRAINT ck_account_session_status
        CHECK (status IN ('ACTIVE', 'REAUTH_REQUIRED', 'REVOKED')),
    CONSTRAINT ck_account_session_row_version
        CHECK (row_version >= 0),
    CONSTRAINT ck_account_session_updated
        CHECK (updated_at >= created_at)
);

-- The active account must belong to the same browser session.
-- A null active_account_id represents an authenticated browser session with no
-- currently selected account, for example during enrollment or after account removal.
ALTER TABLE sessions.browser_session
    ADD CONSTRAINT fk_browser_session_active_account
    FOREIGN KEY (id, active_account_id)
    REFERENCES sessions.account_session (browser_session_id, id)
    ON DELETE SET NULL (active_account_id);

CREATE INDEX ix_browser_session_expiry
    ON sessions.browser_session (expires_at)
    WHERE revoked_at IS NULL;

CREATE INDEX ix_account_session_browser_status
    ON sessions.account_session (browser_session_id, status, created_at);

CREATE INDEX ix_account_session_principal
    ON sessions.account_session (issuer, subject);
