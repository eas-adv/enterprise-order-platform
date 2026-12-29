package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRefreshLease;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccountIdentity;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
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
    public Optional<BrowserSessionRecord> findForAccountEnrollment(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 cookie hash and current time are required");
        }
        return jdbc.query("""
                SELECT browser.id, browser.cookie_hash, browser.active_account_id,
                       browser.context_version, browser.created_at, browser.last_seen_at,
                       browser.expires_at, browser.revoked_at
                FROM sessions.browser_session browser
                WHERE browser.cookie_hash = ?
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                  AND browser.active_account_id IS NOT NULL
                  AND EXISTS (
                      SELECT 1 FROM sessions.account_session account
                      WHERE account.id = browser.active_account_id
                        AND account.browser_session_id = browser.id
                        AND account.status <> 'REVOKED'
                  )
                """, (rs, row) -> mapBrowserSession(rs),
                cookieHash.clone(), timestamp(now)).stream().findFirst();
    }

    @Override
    public Optional<BrowserSessionAccountIdentity> findAccountByPrincipal(
            UUID browserSessionId, String issuer, String subject
    ) {
        if (browserSessionId == null || issuer == null || issuer.isBlank()
                || subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Browser session and validated principal are required");
        }
        return jdbc.query("""
                SELECT id, status, row_version
                FROM sessions.account_session
                WHERE browser_session_id = ? AND issuer = ? AND subject = ?
                """, (rs, row) -> new BrowserSessionAccountIdentity(
                rs.getObject("id", UUID.class), rs.getString("status"), rs.getLong("row_version")),
                browserSessionId, issuer, subject).stream().findFirst();
    }

    @Override
    public boolean replaceAccountCredentials(
            AccountSessionRecord account, long expectedRowVersion, Instant now
    ) {
        if (account == null || expectedRowVersion < 0 || now == null) {
            throw new IllegalArgumentException("Reauthenticated account credentials and row version are required");
        }
        return jdbc.update("""
                WITH valid_browser AS (
                    SELECT id
                    FROM sessions.browser_session
                    WHERE id = ? AND revoked_at IS NULL AND expires_at > ?
                    FOR UPDATE
                )
                UPDATE sessions.account_session account
                SET access_token_ciphertext = ?, refresh_token_ciphertext = ?,
                    encryption_key_id = ?, access_token_expires_at = ?,
                    refresh_token_expires_at = ?, status = 'ACTIVE',
                    refresh_lease_id = NULL, refresh_lease_until = NULL,
                    provider_rejection_count = 0, provider_retry_after = NULL,
                    updated_at = ?, row_version = row_version + 1
                FROM valid_browser browser
                WHERE account.id = ? AND account.browser_session_id = browser.id
                  AND account.issuer = ? AND account.subject = ?
                  AND account.status IN ('ACTIVE', 'REAUTH_REQUIRED')
                  AND account.row_version = ?
                  AND (account.refresh_lease_id IS NULL OR account.refresh_lease_until <= ?)
                """,
                account.browserSessionId(), timestamp(now),
                account.accessTokenCiphertext(), account.refreshTokenCiphertext(),
                account.encryptionKeyId(), timestamp(account.accessTokenExpiresAt()),
                timestamp(account.refreshTokenExpiresAt()), timestamp(now),
                account.id(), account.issuer(), account.subject(),
                expectedRowVersion, timestamp(now)) == 1;
    }

    @Override
    public List<BrowserSessionAccount> findAccounts(
            UUID browserSessionId, UUID activeAccountId, Instant now
    ) {
        if (browserSessionId == null || activeAccountId == null || now == null) {
            throw new IllegalArgumentException("Browser session, active account and current time are required");
        }
        return jdbc.query("""
                SELECT account.id, account.issuer, account.realm, account.status,
                       account.created_at, account.access_token_expires_at
                FROM sessions.account_session account
                JOIN sessions.browser_session browser
                  ON browser.id = account.browser_session_id
                WHERE browser.id = ?
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                  AND account.status <> 'REVOKED'
                ORDER BY account.created_at, account.id
                """, (rs, row) -> {
                    UUID accountId = rs.getObject("id", UUID.class);
                    return new BrowserSessionAccount(
                            accountId, rs.getString("issuer"), rs.getString("realm"),
                            rs.getString("status"), instant(rs, "created_at"),
                            instant(rs, "access_token_expires_at"), accountId.equals(activeAccountId));
                }, browserSessionId, timestamp(now));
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
                ON CONFLICT (browser_session_id, issuer, subject) DO NOTHING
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

    @Override
    public Optional<Instant> findActiveAccessTokenExpiresAt(UUID accountSessionId, Instant now) {
        if (accountSessionId == null || now == null) {
            throw new IllegalArgumentException("Account session id and current time are required");
        }
        return jdbc.query("""
                SELECT account.access_token_expires_at
                FROM sessions.account_session account
                JOIN sessions.browser_session browser
                  ON browser.id = account.browser_session_id
                WHERE account.id = ?
                  AND browser.active_account_id = account.id
                  AND account.status = 'ACTIVE'
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                """, rs -> rs.next()
                        ? Optional.of(instant(rs, "access_token_expires_at"))
                        : Optional.empty(),
                accountSessionId, timestamp(now));
    }

    @Override
    public Optional<Instant> findActiveProviderRetryAfter(UUID accountSessionId, Instant now) {
        if (accountSessionId == null || now == null) {
            throw new IllegalArgumentException("Account session id and current time are required");
        }
        return jdbc.query("""
                SELECT account.provider_retry_after
                FROM sessions.account_session account
                JOIN sessions.browser_session browser
                  ON browser.id = account.browser_session_id
                WHERE account.id = ?
                  AND browser.active_account_id = account.id
                  AND account.status = 'ACTIVE'
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                  AND account.provider_retry_after > ?
                """, rs -> rs.next()
                        ? Optional.of(instant(rs, "provider_retry_after"))
                        : Optional.empty(),
                accountSessionId, timestamp(now), timestamp(now));
    }

    @Override
    public Optional<Instant> recordProviderRejection(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion, Instant rejectedAt
    ) {
        if (accountSessionId == null || leaseId == null || expectedRowVersion < 0 || rejectedAt == null) {
            throw new IllegalArgumentException("A valid refresh lease and rejection time are required");
        }
        return jdbc.query("""
                UPDATE sessions.account_session
                SET provider_rejection_count = LEAST(provider_rejection_count + 1, 6),
                    provider_retry_after = ?::timestamptz + make_interval(secs =>
                        LEAST(900, (30 * power(2, LEAST(provider_rejection_count, 5)))::integer)),
                    refresh_lease_id = NULL, refresh_lease_until = NULL,
                    updated_at = ?, row_version = row_version + 1
                WHERE id = ? AND status = 'ACTIVE'
                  AND refresh_lease_id = ? AND row_version = ?
                RETURNING provider_retry_after
                """, rs -> rs.next()
                        ? Optional.of(instant(rs, "provider_retry_after"))
                        : Optional.empty(),
                timestamp(rejectedAt), timestamp(rejectedAt),
                accountSessionId, leaseId, expectedRowVersion);
    }

    @Override
    public Optional<AccountSessionRefreshLease> claimRefreshLease(
            UUID accountSessionId, UUID leaseId, Instant now, Instant leaseUntil
    ) {
        if (accountSessionId == null || leaseId == null || now == null
                || leaseUntil == null || !leaseUntil.isAfter(now)) {
            throw new IllegalArgumentException("A valid account refresh lease is required");
        }
        return jdbc.query("""
                WITH selected_browser AS (
                    SELECT browser.id
                    FROM sessions.browser_session browser
                    JOIN sessions.account_session selected_account
                      ON selected_account.browser_session_id = browser.id
                     AND selected_account.id = browser.active_account_id
                    WHERE selected_account.id = ?
                      AND selected_account.status = 'ACTIVE'
                      AND browser.revoked_at IS NULL
                      AND browser.expires_at > ?
                    FOR UPDATE OF browser
                )
                UPDATE sessions.account_session account
                SET refresh_lease_id = ?, refresh_lease_until = ?,
                    row_version = account.row_version + 1
                FROM selected_browser browser
                WHERE account.id = ?
                  AND account.browser_session_id = browser.id
                  AND account.status = 'ACTIVE'
                  AND (account.refresh_lease_id IS NULL
                       OR account.refresh_lease_until <= ?)
                  AND (account.provider_retry_after IS NULL
                       OR account.provider_retry_after <= ?)
                RETURNING account.id, account.browser_session_id, account.issuer,
                    account.subject, account.client_id, account.realm,
                    account.access_token_ciphertext, account.refresh_token_ciphertext,
                    account.encryption_key_id, account.access_token_expires_at,
                    account.refresh_token_expires_at, account.row_version,
                    account.refresh_lease_id, account.refresh_lease_until
                """, (rs, row) -> new AccountSessionRefreshLease(
                rs.getObject("id", UUID.class),
                rs.getObject("browser_session_id", UUID.class),
                rs.getString("issuer"), rs.getString("subject"),
                rs.getString("client_id"), rs.getString("realm"),
                rs.getBytes("access_token_ciphertext"),
                rs.getBytes("refresh_token_ciphertext"),
                rs.getString("encryption_key_id"),
                instant(rs, "access_token_expires_at"),
                instantNullable(rs, "refresh_token_expires_at"),
                rs.getLong("row_version"),
                rs.getObject("refresh_lease_id", UUID.class),
                instant(rs, "refresh_lease_until")),
                accountSessionId, timestamp(now), leaseId, timestamp(leaseUntil),
                accountSessionId, timestamp(now), timestamp(now)
        ).stream().findFirst();
    }

    @Override
    public boolean completeTokenRefresh(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion,
            byte[] accessTokenCiphertext, byte[] refreshTokenCiphertext,
            String encryptionKeyId, Instant accessTokenExpiresAt,
            Instant refreshTokenExpiresAt, Instant refreshedAt
    ) {
        if (accountSessionId == null || leaseId == null || expectedRowVersion < 0
                || accessTokenCiphertext == null || accessTokenCiphertext.length == 0
                || refreshTokenCiphertext == null || refreshTokenCiphertext.length == 0
                || encryptionKeyId == null || encryptionKeyId.isBlank()
                || accessTokenExpiresAt == null || refreshedAt == null
                || !accessTokenExpiresAt.isAfter(refreshedAt)
                || (refreshTokenExpiresAt != null && !refreshTokenExpiresAt.isAfter(refreshedAt))) {
            throw new IllegalArgumentException("Invalid refreshed account token material");
        }
        return jdbc.update("""
                UPDATE sessions.account_session
                SET access_token_ciphertext = ?, refresh_token_ciphertext = ?,
                    encryption_key_id = ?, access_token_expires_at = ?,
                    refresh_token_expires_at = ?, last_refreshed_at = ?,
                    updated_at = ?, refresh_lease_id = NULL,
                    refresh_lease_until = NULL, provider_rejection_count = 0,
                    provider_retry_after = NULL, row_version = row_version + 1
                WHERE id = ? AND status = 'ACTIVE'
                  AND refresh_lease_id = ? AND row_version = ?
                """,
                accessTokenCiphertext.clone(), refreshTokenCiphertext.clone(),
                encryptionKeyId, timestamp(accessTokenExpiresAt),
                timestamp(refreshTokenExpiresAt), timestamp(refreshedAt),
                timestamp(refreshedAt), accountSessionId, leaseId, expectedRowVersion) == 1;
    }

    @Override
    public boolean markReauthenticationRequired(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion, Instant markedAt
    ) {
        if (accountSessionId == null || leaseId == null || expectedRowVersion < 0 || markedAt == null) {
            throw new IllegalArgumentException("A valid refresh lease and transition time are required");
        }
        return jdbc.update("""
                UPDATE sessions.account_session
                SET status = 'REAUTH_REQUIRED', refresh_lease_id = NULL,
                    refresh_lease_until = NULL, updated_at = ?,
                    row_version = row_version + 1
                WHERE id = ? AND status = 'ACTIVE'
                  AND refresh_lease_id = ? AND row_version = ?
                """,
                timestamp(markedAt), accountSessionId, leaseId, expectedRowVersion) == 1;
    }

    @Override
    public boolean releaseRefreshLease(UUID accountSessionId, UUID leaseId) {
        if (accountSessionId == null || leaseId == null) {
            throw new IllegalArgumentException("Account and lease identifiers are required");
        }
        return jdbc.update("""
                UPDATE sessions.account_session
                SET refresh_lease_id = NULL, refresh_lease_until = NULL,
                    row_version = row_version + 1
                WHERE id = ? AND refresh_lease_id = ?
                """, accountSessionId, leaseId) == 1;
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
