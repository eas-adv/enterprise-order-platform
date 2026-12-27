package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for the globally active browser identity and its account sessions. */
public interface BrowserSessionRepository {

    void create(BrowserSessionRecord session);

    /**
     * Resolves a browser session only while it is unexpired, not revoked, and has
     * a selected account belonging to it whose status is ACTIVE.
     */
    Optional<BrowserSessionRecord> findActiveByCookieHash(byte[] cookieHash, Instant now);

    /**
     * Inserts an account only while its parent browser session is valid.
     * The implementation must serialize the insert against concurrent revocation.
     */
    boolean addAccount(AccountSessionRecord account, Instant now);

    /**
     * Atomically selects an account only when the caller's context version is current.
     * Returns false for stale versions, expired/revoked sessions, or accounts not owned
     * by this browser session and in ACTIVE state.
     */
    boolean selectActiveAccount(
            UUID browserSessionId,
            UUID accountSessionId,
            long expectedContextVersion,
            Instant now
    );

    /** Revokes the browser session and invalidates its active-account context atomically. */
    boolean revoke(UUID browserSessionId, Instant revokedAt);
}
