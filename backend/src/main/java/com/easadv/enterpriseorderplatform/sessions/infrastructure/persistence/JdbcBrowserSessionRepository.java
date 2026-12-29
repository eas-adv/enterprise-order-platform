package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.ActiveAccountTokenContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionTokenKeyRotation;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRefreshLease;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccountIdentity;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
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
                    encryption_key_id = ?, provider_session_id = ?, access_token_expires_at = ?,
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
                account.encryptionKeyId(), account.providerSessionId(), timestamp(account.accessTokenExpiresAt()),
                timestamp(account.refreshTokenExpiresAt()), timestamp(now),
                account.id(), account.issuer(), account.subject(),
                expectedRowVersion, timestamp(now)) == 1;
    }

    @Override
    public List<BrowserSessionAccount> findAccounts(
            UUID browserSessionId, UUID activeAccountId, Instant now
    ) {
        if (browserSessionId == null || now == null) {
            throw new IllegalArgumentException("Browser session and current time are required");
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
                WITH inserted AS (
                    INSERT INTO sessions.account_session (
                        id, browser_session_id, issuer, subject, client_id, realm,
                        access_token_ciphertext, refresh_token_ciphertext, encryption_key_id, provider_session_id,
                        access_token_expires_at, refresh_token_expires_at, status, created_at, updated_at
                    )
                    SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?
                    FROM sessions.browser_session browser
                    WHERE browser.id = ?
                      AND browser.revoked_at IS NULL
                      AND browser.expires_at > ?
                    FOR UPDATE OF browser
                    ON CONFLICT (browser_session_id, issuer, subject) DO NOTHING
                    RETURNING browser_session_id
                )
                UPDATE sessions.browser_session browser
                SET context_version = CASE WHEN browser.context_version > 0
                                           THEN browser.context_version + 1
                                           ELSE browser.context_version END,
                    row_version = browser.row_version + 1
                FROM inserted
                WHERE browser.id = inserted.browser_session_id
                """,
                account.id(), account.browserSessionId(), account.issuer(), account.subject(),
                account.clientId(), account.realm(), account.accessTokenCiphertext(),
                account.refreshTokenCiphertext(), account.encryptionKeyId(), account.providerSessionId(),
                timestamp(account.accessTokenExpiresAt()), timestamp(account.refreshTokenExpiresAt()),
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
    public boolean markAccountRevocationPending(UUID browserSessionId, UUID accountSessionId,
            long expectedContextVersion, Instant now) {
        if (browserSessionId == null || accountSessionId == null || expectedContextVersion < 1 || now == null) {
            throw new IllegalArgumentException("Browser session, account, context version and current time are required");
        }
        return jdbc.query("""
                WITH locked_browser AS (
                    SELECT id, active_account_id
                    FROM sessions.browser_session
                    WHERE id = ? AND revoked_at IS NULL AND expires_at > ?
                      AND context_version = ?
                    FOR UPDATE
                ),
                target AS (
                    SELECT account.id, account.browser_session_id
                    FROM sessions.account_session account
                    JOIN locked_browser browser ON browser.id = account.browser_session_id
                    WHERE account.id = ?
                      AND account.status IN ('ACTIVE', 'REAUTH_REQUIRED')
                    FOR UPDATE OF account
                ),
                fallback AS (
                    SELECT candidate.id
                    FROM sessions.account_session candidate
                    JOIN target ON target.browser_session_id = candidate.browser_session_id
                    WHERE candidate.id <> target.id AND candidate.status = 'ACTIVE'
                    ORDER BY candidate.created_at, candidate.id
                    LIMIT 1
                ),
                marked AS (
                    UPDATE sessions.account_session account
                    SET status = 'REVOCATION_PENDING',
                        refresh_lease_id = NULL, refresh_lease_until = NULL,
                        provider_retry_after = NULL,
                        revocation_lease_id = NULL, revocation_lease_until = NULL,
                        revocation_attempt_count = 0, revocation_next_attempt_at = ?,
                        updated_at = ?, row_version = row_version + 1
                    FROM target
                    WHERE account.id = target.id
                    RETURNING account.id, account.browser_session_id
                )
                UPDATE sessions.browser_session browser
                SET active_account_id = CASE
                        WHEN browser.active_account_id = marked.id
                        THEN (SELECT id FROM fallback)
                        ELSE browser.active_account_id
                    END,
                    context_version = context_version + 1,
                    row_version = row_version + 1,
                    last_seen_at = GREATEST(last_seen_at, ?)
                FROM marked
                WHERE browser.id = marked.browser_session_id
                RETURNING browser.id
                """, (ResultSetExtractor<Boolean>) ResultSet::next, browserSessionId, timestamp(now), expectedContextVersion,
                accountSessionId, timestamp(now), timestamp(now), timestamp(now));
    }

    @Override
    public boolean revokeBrowserSessionAndMarkAccountsPending(UUID browserSessionId, Instant revokedAt) {
        if (browserSessionId == null || revokedAt == null) {
            throw new IllegalArgumentException("Browser session and revocation time are required");
        }
        return jdbc.query("""
                WITH locked_browser AS (
                    SELECT id
                    FROM sessions.browser_session
                    WHERE id = ? AND revoked_at IS NULL
                    FOR UPDATE
                ),
                marked AS (
                    UPDATE sessions.account_session account
                    SET status = 'REVOCATION_PENDING',
                        refresh_lease_id = NULL, refresh_lease_until = NULL,
                        provider_retry_after = NULL,
                        revocation_lease_id = NULL, revocation_lease_until = NULL,
                        revocation_attempt_count = 0, revocation_next_attempt_at = ?,
                        updated_at = ?, row_version = row_version + 1
                    FROM locked_browser browser
                    WHERE account.browser_session_id = browser.id
                      AND account.status IN ('ACTIVE', 'REAUTH_REQUIRED')
                    RETURNING account.id
                )
                UPDATE sessions.browser_session browser
                SET revoked_at = ?, active_account_id = NULL,
                    context_version = context_version + 1,
                    row_version = row_version + 1
                FROM locked_browser
                WHERE browser.id = locked_browser.id
                RETURNING browser.id
                """, (ResultSetExtractor<Boolean>) ResultSet::next, browserSessionId,
                timestamp(revokedAt), timestamp(revokedAt), timestamp(revokedAt));
    }

    @Override
    public Optional<AccountSessionRevocationTask> claimNextAccountRevocation(
            UUID leaseId, Instant now, Instant leaseUntil
    ) {
        if (leaseId == null || now == null || leaseUntil == null || !leaseUntil.isAfter(now)) {
            throw new IllegalArgumentException("A valid provider-revocation lease is required");
        }
        return jdbc.query("""
                WITH candidate AS (
                    SELECT id
                    FROM sessions.account_session
                    WHERE status = 'REVOCATION_PENDING'
                      AND (revocation_next_attempt_at IS NULL OR revocation_next_attempt_at <= ?)
                      AND (revocation_lease_id IS NULL OR revocation_lease_until <= ?)
                    ORDER BY COALESCE(revocation_next_attempt_at, created_at), created_at, id
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE sessions.account_session account
                SET revocation_lease_id = ?, revocation_lease_until = ?,
                    row_version = row_version + 1
                FROM candidate
                WHERE account.id = candidate.id
                RETURNING account.id, account.browser_session_id, account.issuer,
                    account.subject, account.client_id, account.realm, account.provider_session_id,
                    account.revocation_lease_id, account.row_version
                """, (rs, row) -> new AccountSessionRevocationTask(
                rs.getObject("id", UUID.class), rs.getObject("browser_session_id", UUID.class),
                rs.getString("issuer"), rs.getString("subject"), rs.getString("client_id"),
                rs.getString("realm"), rs.getString("provider_session_id"),
                rs.getObject("revocation_lease_id", UUID.class), rs.getLong("row_version")),
                timestamp(now), timestamp(now), leaseId, timestamp(leaseUntil)
        ).stream().findFirst();
    }

    @Override
    public boolean completeAccountRevocation(AccountSessionRevocationTask task, Instant revokedAt) {
        if (task == null || revokedAt == null) {
            throw new IllegalArgumentException("Revocation task and completion time are required");
        }
        return jdbc.update("""
                DELETE FROM sessions.account_session
                WHERE id = ? AND browser_session_id = ?
                  AND status = 'REVOCATION_PENDING'
                  AND revocation_lease_id = ? AND row_version = ?
                """, task.accountSessionId(), task.browserSessionId(),
                task.leaseId(), task.rowVersion()) == 1;
    }

    @Override
    public boolean deferAccountRevocation(AccountSessionRevocationTask task, Instant failedAt) {
        if (task == null || failedAt == null) {
            throw new IllegalArgumentException("Revocation task and failure time are required");
        }
        return jdbc.update("""
                UPDATE sessions.account_session
                SET revocation_attempt_count = LEAST(revocation_attempt_count + 1, 10),
                    revocation_next_attempt_at = ? + make_interval(secs =>
                        LEAST(900, (30 * power(2, LEAST(revocation_attempt_count, 5)))::integer)),
                    revocation_lease_id = NULL, revocation_lease_until = NULL,
                    updated_at = ?, row_version = row_version + 1
                WHERE id = ? AND status = 'REVOCATION_PENDING'
                  AND revocation_lease_id = ? AND row_version = ?
                """, timestamp(failedAt), timestamp(failedAt),
                task.accountSessionId(), task.leaseId(), task.rowVersion()) == 1;
    }


    @Override
    public boolean revokeBrowserSessionLocally(UUID browserSessionId, Instant revokedAt) {
        if (browserSessionId == null || revokedAt == null) {
            throw new IllegalArgumentException("Browser session and revocation time are required");
        }
        return jdbc.query("""
                WITH locked_browser AS (
                    SELECT id
                    FROM sessions.browser_session
                    WHERE id = ? AND revoked_at IS NULL
                    FOR UPDATE
                ),
                revoked AS (
                    UPDATE sessions.browser_session browser
                    SET revoked_at = ?, active_account_id = NULL,
                        context_version = context_version + 1,
                        row_version = row_version + 1
                    FROM locked_browser
                    WHERE browser.id = locked_browser.id
                    RETURNING browser.id
                ),
                deleted_accounts AS (
                    DELETE FROM sessions.account_session account
                    USING revoked
                    WHERE account.browser_session_id = revoked.id
                    RETURNING account.id
                )
                SELECT revoked.id
                FROM revoked
                CROSS JOIN (SELECT COUNT(*) FROM deleted_accounts) cleanup
                """, (ResultSetExtractor<Boolean>) ResultSet::next, browserSessionId, timestamp(revokedAt));
    }

    @Override
    public Optional<AccountSessionTokenKeyRotation> findNextAccountForTokenKeyRotation(
            String activeKeyId, Instant now
    ) {
        if (activeKeyId == null || activeKeyId.isBlank() || now == null) {
            throw new IllegalArgumentException("Active encryption key id and current time are required");
        }
        return jdbc.query("""
                SELECT account.id, account.browser_session_id, account.issuer, account.subject,
                       account.client_id, account.realm, account.access_token_ciphertext,
                       account.refresh_token_ciphertext, account.encryption_key_id,
                       account.access_token_expires_at, account.refresh_token_expires_at,
                       account.row_version
                FROM sessions.account_session account
                JOIN sessions.browser_session browser
                  ON browser.id = account.browser_session_id
                WHERE account.encryption_key_id <> ?
                  AND account.status IN ('ACTIVE', 'REAUTH_REQUIRED')
                  AND (account.refresh_lease_id IS NULL OR account.refresh_lease_until <= ?)
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                ORDER BY account.updated_at, account.id
                LIMIT 1
                FOR UPDATE OF account SKIP LOCKED
                """, rs -> rs.next()
                        ? Optional.of(new AccountSessionTokenKeyRotation(
                                rs.getObject("id", UUID.class),
                                rs.getObject("browser_session_id", UUID.class),
                                rs.getString("issuer"),
                                rs.getString("subject"),
                                rs.getString("client_id"),
                                rs.getString("realm"),
                                rs.getBytes("access_token_ciphertext"),
                                rs.getBytes("refresh_token_ciphertext"),
                                rs.getString("encryption_key_id"),
                                instant(rs, "access_token_expires_at"),
                                instantNullable(rs, "refresh_token_expires_at"),
                                rs.getLong("row_version")))
                        : Optional.empty(),
                activeKeyId, timestamp(now), timestamp(now));
    }

    @Override
    public boolean rotateAccountTokenCiphertexts(
            UUID accountSessionId, long expectedRowVersion,
            byte[] accessTokenCiphertext, byte[] refreshTokenCiphertext,
            String activeKeyId, Instant rotatedAt
    ) {
        if (accountSessionId == null || expectedRowVersion < 0
                || accessTokenCiphertext == null || accessTokenCiphertext.length == 0
                || refreshTokenCiphertext == null || refreshTokenCiphertext.length == 0
                || activeKeyId == null || activeKeyId.isBlank() || rotatedAt == null) {
            throw new IllegalArgumentException("Invalid account token key-rotation update");
        }
        byte[] accessCopy = accessTokenCiphertext.clone();
        byte[] refreshCopy = refreshTokenCiphertext.clone();
        try {
            return jdbc.update("""
                    UPDATE sessions.account_session
                    SET access_token_ciphertext = ?, refresh_token_ciphertext = ?,
                        encryption_key_id = ?, updated_at = ?, row_version = row_version + 1
                    WHERE id = ? AND row_version = ? AND encryption_key_id <> ?
                      AND status IN ('ACTIVE', 'REAUTH_REQUIRED')
                      AND (refresh_lease_id IS NULL OR refresh_lease_until <= ?)
                    """,
                    accessCopy, refreshCopy,
                    activeKeyId, timestamp(rotatedAt), accountSessionId, expectedRowVersion,
                    activeKeyId, timestamp(rotatedAt)) == 1;
        } finally {
            java.util.Arrays.fill(accessCopy, (byte) 0);
            java.util.Arrays.fill(refreshCopy, (byte) 0);
        }
    }

    @Override
    public long countAccountsUsingEncryptionKey(String keyId) {
        if (keyId == null || keyId.isBlank()) {
            throw new IllegalArgumentException("Encryption key id is required");
        }
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.account_session WHERE encryption_key_id = ?",
                Long.class, keyId);
        return count == null ? 0 : count;
    }

    @Override
    public Optional<ActiveAccountTokenContext> findActiveAccessTokenContext(
            byte[] cookieHash, long expectedContextVersion, Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32
                || expectedContextVersion < 1 || now == null) {
            throw new IllegalArgumentException("Cookie hash, context version and current time are required");
        }
        return jdbc.query("""
                SELECT browser.id AS browser_session_id,
                       account.id AS account_session_id,
                       browser.context_version,
                       account.issuer,
                       account.subject,
                       account.client_id,
                       account.realm,
                       account.access_token_ciphertext,
                       account.encryption_key_id,
                       account.access_token_expires_at
                FROM sessions.browser_session browser
                JOIN sessions.account_session account
                  ON account.browser_session_id = browser.id
                 AND account.id = browser.active_account_id
                WHERE browser.cookie_hash = ?
                  AND browser.context_version = ?
                  AND browser.revoked_at IS NULL
                  AND browser.expires_at > ?
                  AND account.status = 'ACTIVE'
                  AND account.access_token_expires_at > ?
                """, rs -> rs.next()
                        ? Optional.of(new ActiveAccountTokenContext(
                                rs.getObject("browser_session_id", UUID.class),
                                rs.getObject("account_session_id", UUID.class),
                                rs.getLong("context_version"),
                                rs.getString("issuer"),
                                rs.getString("subject"),
                                rs.getString("client_id"),
                                rs.getString("realm"),
                                rs.getBytes("access_token_ciphertext"),
                                rs.getString("encryption_key_id"),
                                instant(rs, "access_token_expires_at")))
                        : Optional.empty(),
                cookieHash, expectedContextVersion, timestamp(now), timestamp(now));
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
