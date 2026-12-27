package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL implementation of the BFF session registry.
 *
 * <p>Account switching is a single conditional UPDATE: ownership, account status,
 * session validity and expected context version are checked by PostgreSQL in the
 * same statement, so concurrent tabs cannot silently overwrite a newer selection.</p>
 */
@Repository
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class JdbcBrowserSessionRepository implements BrowserSessionRepository {

    private final JdbcTemplate jdbc;

    public JdbcBrowserSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void create(BrowserSessionRecord session) {
        jdbc.update("""
                INSERT INTO sessions.browser_session
                    (id, cookie_hash, active_account_id, context_version,
                     created_at, last_seen_at, expires_at, revoked_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                session.id(), session.cookieHash(), session.activeAccountId(),
                session.contextVersion(), timestamp(session.createdAt()),
                timestamp(session.lastSeenAt()), timestamp(session.expiresAt()),
                timestamp(session.revokedAt()));
    }

    @Override
    public Optional<BrowserSessionRecord> findActiveByCookieHash(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 cookie hash and current time are required");
        }
        return jdbc.query("""
                SELECT id, cookie_hash, active_account_id, context_version,
                       created_at, last_seen_at, expires_at, revoked_at
                FROM sessions.browser_session
                WHERE cookie_hash = ? AND revoked_at IS NULL AND expires_at > ?
                  AND active_account_id IS NOT NULL
                  AND EXISTS (
                      SELECT 1 FROM sessions.account_session account
                      WHERE account.id = browser_session.active_account_id
                        AND account.browser_session_id = browser_session.id
                        AND account.status = 'ACTIVE'
                  )
                """, (rs, row) -> mapBrowserSession(rs),
                cookieHash.clone(), timestamp(now)).stream().findFirst();
    }

    @Override
    public boolean addAccount(AccountSessionRecord account, Instant now) {
        if (account == null || now == null) {
            throw new IllegalArgumentException("Account session and current time are required");
        }
        return jdbc.update("""
                INSERT INTO sessions.account_session
                    (id, browser_session_id, issuer, subject, client_id, realm,
                     access_token_ciphertext, refresh_token_ciphertext, encryption_key_id,
                     access_token_expires_at, refresh_token_expires_at, status,
                     created_at, updated_at)
                SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?
                FROM sessions.browser_session browser
                WHERE browser.id = ?
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                FOR UPDATE OF browser
                """,
                account.id(), account.browserSessionId(), account.issuer(), account.subject(),
                account.clientId(), account.realm(), account.accessTokenCiphertext(),
                account.refreshTokenCiphertext(), account.encryptionKeyId(),
                timestamp(account.accessTokenExpiresAt()),
                timestamp(account.refreshTokenExpiresAt()),
                timestamp(account.createdAt()), timestamp(account.updatedAt()),
                account.browserSessionId(), timestamp(now)) == 1;
    }

    @Override
    public boolean selectActiveAccount(
            UUID browserSessionId,
            UUID accountSessionId,
            long expectedContextVersion,
            Instant now
    ) {
        if (browserSessionId == null || accountSessionId == null
                || expectedContextVersion < 0 || now == null) {
            throw new IllegalArgumentException("Invalid account selection request");
        }
        return jdbc.update("""
                UPDATE sessions.browser_session browser
                SET active_account_id = ?, context_version = context_version + 1,
                    last_seen_at = GREATEST(last_seen_at, ?), row_version = row_version + 1
                WHERE browser.id = ?
                  AND browser.context_version = ?
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                  AND EXISTS (
                      SELECT 1 FROM sessions.account_session account
                      WHERE account.id = ?
                        AND account.browser_session_id = browser.id
                        AND account.status = 'ACTIVE'
                  )
                """,
                accountSessionId, timestamp(now), browserSessionId,
                expectedContextVersion, timestamp(now), accountSessionId) == 1;
    }

    @Override
    public boolean revoke(UUID browserSessionId, Instant revokedAt) {
        if (browserSessionId == null || revokedAt == null) {
            throw new IllegalArgumentException("Session id and revocation time are required");
        }
        return jdbc.update("""
                UPDATE sessions.browser_session
                SET revoked_at = ?, active_account_id = NULL,
                    context_version = context_version + 1,
                    row_version = row_version + 1
                WHERE id = ? AND revoked_at IS NULL
                """, timestamp(revokedAt), browserSessionId) == 1;
    }

    private static BrowserSessionRecord mapBrowserSession(ResultSet rs) throws SQLException {
        return new BrowserSessionRecord(
                rs.getObject("id", UUID.class),
                rs.getBytes("cookie_hash"),
                rs.getObject("active_account_id", UUID.class),
                rs.getLong("context_version"),
                instant(rs, "created_at"),
                instant(rs, "last_seen_at"),
                instant(rs, "expires_at"),
                instantNullable(rs, "revoked_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    private static Instant instantNullable(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
