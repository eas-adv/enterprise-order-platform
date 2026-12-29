package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BffMaintenanceRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.sql.Timestamp;

/** PostgreSQL retention statements use SKIP LOCKED so multiple instances can run safely. */
@Repository
public class JdbcBffMaintenanceRepository implements BffMaintenanceRepository {

    private final JdbcTemplate jdbc;

    public JdbcBffMaintenanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int purgeExpiredOidcAuthorizationRequests(Instant now, int batchSize) {
        validate(now, batchSize);
        return jdbc.update("""
                WITH expired AS (
                    SELECT state_hash
                    FROM sessions.oidc_authorization_request
                    WHERE expires_at <= ?
                    ORDER BY expires_at, state_hash
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                )
                DELETE FROM sessions.oidc_authorization_request request
                USING expired
                WHERE request.state_hash = expired.state_hash
                """, timestamp(now), batchSize);
    }

    @Override
    public int expireBrowserSessions(Instant now, int batchSize, boolean providerRevocationAvailable) {
        validate(now, batchSize);
        if (!providerRevocationAvailable) {
            Integer deleted = jdbc.queryForObject("""
                    WITH expired AS (
                        SELECT id
                        FROM sessions.browser_session
                        WHERE expires_at <= ? AND revoked_at IS NULL
                        ORDER BY expires_at, id
                        LIMIT ?
                        FOR UPDATE SKIP LOCKED
                    ),
                    deleted AS (
                        DELETE FROM sessions.browser_session browser
                        USING expired
                        WHERE browser.id = expired.id
                        RETURNING browser.id
                    )
                    SELECT COUNT(*) FROM deleted
                    """, Integer.class, timestamp(now), batchSize);
            return deleted == null ? 0 : deleted;
        }

        Integer queued = jdbc.queryForObject("""
                WITH expired AS (
                    SELECT id
                    FROM sessions.browser_session
                    WHERE expires_at <= ? AND revoked_at IS NULL
                    ORDER BY expires_at, id
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                ),
                revoked AS (
                    UPDATE sessions.browser_session browser
                    SET revoked_at = ?, active_account_id = NULL,
                        context_version = context_version + 1,
                        row_version = row_version + 1
                    FROM expired
                    WHERE browser.id = expired.id
                    RETURNING browser.id
                ),
                marked AS (
                    UPDATE sessions.account_session account
                    SET status = 'REVOCATION_PENDING',
                        refresh_lease_id = NULL, refresh_lease_until = NULL,
                        provider_retry_after = NULL,
                        revocation_lease_id = NULL, revocation_lease_until = NULL,
                        revocation_attempt_count = 0, revocation_next_attempt_at = ?,
                        updated_at = ?, row_version = row_version + 1
                    FROM revoked
                    WHERE account.browser_session_id = revoked.id
                      AND account.status IN ('ACTIVE', 'REAUTH_REQUIRED')
                    RETURNING account.id
                )
                SELECT (SELECT COUNT(*) FROM revoked) + 0 * (SELECT COUNT(*) FROM marked)
                """, Integer.class, timestamp(now), batchSize, timestamp(now), timestamp(now), timestamp(now));
        return queued == null ? 0 : queued;
    }

    @Override
    public int purgeRevokedBrowserSessionsWithoutAccounts(int batchSize) {
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("BFF retention batch size must be between 1 and 1000");
        }
        Integer deleted = jdbc.queryForObject("""
                WITH removable AS (
                    SELECT browser.id
                    FROM sessions.browser_session browser
                    WHERE browser.revoked_at IS NOT NULL
                      AND NOT EXISTS (
                          SELECT 1
                          FROM sessions.account_session account
                          WHERE account.browser_session_id = browser.id
                      )
                    ORDER BY browser.revoked_at, browser.id
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                ),
                deleted AS (
                    DELETE FROM sessions.browser_session browser
                    USING removable
                    WHERE browser.id = removable.id
                    RETURNING browser.id
                )
                SELECT COUNT(*) FROM deleted
                """, Integer.class, batchSize);
        return deleted == null ? 0 : deleted;
    }

    private static void validate(Instant now, int batchSize) {
        if (now == null || batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("BFF retention time and bounded batch size are required");
        }
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.from(instant);
    }
}
