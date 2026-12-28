-- Short-lived, single-use OIDC authorization requests for the BFF.
-- State and browser transaction identifiers are stored only as SHA-256 hashes.
-- The OAuth2AuthorizationRequest payload (including PKCE verifier and OIDC nonce)
-- is encrypted with the BFF TokenCipher; no HTTP session is used.

CREATE TABLE sessions.oidc_authorization_request (
    state_hash BYTEA PRIMARY KEY,
    browser_transaction_hash BYTEA NOT NULL,
    request_ciphertext BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_oidc_authorization_state_hash
        CHECK (octet_length(state_hash) = 32),
    CONSTRAINT ck_oidc_authorization_transaction_hash
        CHECK (octet_length(browser_transaction_hash) = 32),
    CONSTRAINT ck_oidc_authorization_ciphertext
        CHECK (octet_length(request_ciphertext) > 0),
    CONSTRAINT ck_oidc_authorization_expiry
        CHECK (expires_at > created_at)
);

CREATE INDEX ix_oidc_authorization_request_expiry
    ON sessions.oidc_authorization_request (expires_at);
