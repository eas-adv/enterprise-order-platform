package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.List;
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

    /** Resolves a valid browser session for account enrollment, including when the selected account needs reauthentication. */
    Optional<BrowserSessionRecord> findForAccountEnrollment(byte[] cookieHash, Instant now);

    /** Finds an existing account principal without exposing provider subject data outside this persistence boundary. */
    Optional<BrowserSessionAccountIdentity> findAccountByPrincipal(
            UUID browserSessionId, String issuer, String subject);

    /** Replaces credentials after an explicit successful OIDC reauthentication, guarded by row version and refresh lease. */
    boolean replaceAccountCredentials(AccountSessionRecord account, long expectedRowVersion, Instant now);

    /** Lists non-revoked safe account metadata for a valid browser session. */
    List<BrowserSessionAccount> findAccounts(UUID browserSessionId, UUID activeAccountId, Instant now);

    /** Resolves encrypted access-token material for the cookie-bound active account and expected context version. */
    Optional<ActiveAccountTokenContext> findActiveAccessTokenContext(
            byte[] cookieHash, long expectedContextVersion, Instant now);

    /** Returns the expiry of an active account selected by a valid browser session. */
    Optional<Instant> findActiveAccessTokenExpiresAt(UUID accountSessionId, Instant now);

    /** Returns the persisted cooldown deadline for the currently selected active account. */
    Optional<Instant> findActiveProviderRetryAfter(UUID accountSessionId, Instant now);

    /**
     * Records a definitive provider rejection and atomically releases the owned lease.
     * The returned deadline uses bounded exponential backoff.
     */
    Optional<Instant> recordProviderRejection(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion, Instant rejectedAt
    );

    /**
     * Atomically claims a short refresh lease and returns only encrypted token material.
     * The lease claim commits before any provider network request is made.
     */
    Optional<AccountSessionRefreshLease> claimRefreshLease(
            UUID accountSessionId, UUID leaseId, Instant now, Instant leaseUntil
    );

    /**
     * Replaces both token ciphertexts only when the caller still owns the lease
     * and the account row version has not changed.
     */
    boolean completeTokenRefresh(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion,
            byte[] accessTokenCiphertext, byte[] refreshTokenCiphertext,
            String encryptionKeyId, Instant accessTokenExpiresAt,
            Instant refreshTokenExpiresAt, Instant refreshedAt
    );

    /**
     * Permanently blocks the account from using its stored refresh token when the provider
     * outcome is ambiguous or the provider invalidates the grant. The transition is guarded
     * by the current lease and row version so a stale worker cannot invalidate newer state.
     */
    boolean markReauthenticationRequired(
            UUID accountSessionId, UUID leaseId, long expectedRowVersion, Instant markedAt
    );

    /** Releases a lease only when the provider outcome is known not to have consumed the token. */
    boolean releaseRefreshLease(UUID accountSessionId, UUID leaseId);

    /** Marks one account pending provider revocation and selects a remaining ACTIVE account if needed. */
    boolean markAccountRevocationPending(UUID browserSessionId, UUID accountSessionId,
            long expectedContextVersion, Instant now);

    /** Revokes the browser session immediately and queues all its account provider sessions for cleanup. */
    boolean revokeBrowserSessionAndMarkAccountsPending(UUID browserSessionId, Instant revokedAt);

    /** Invalidates a browser session and deletes local account token material when provider revocation is unavailable. */
    boolean revokeBrowserSessionLocally(UUID browserSessionId, Instant revokedAt);

    /** Locks the next live account row encrypted with a non-active key, using SKIP LOCKED across instances. */
    Optional<AccountSessionTokenKeyRotation> findNextAccountForTokenKeyRotation(
            String activeKeyId, Instant now);

    /** Re-encrypts both account tokens and changes the persisted key id under an optimistic row-version check. */
    boolean rotateAccountTokenCiphertexts(
            UUID accountSessionId, long expectedRowVersion,
            byte[] accessTokenCiphertext, byte[] refreshTokenCiphertext,
            String activeKeyId, Instant rotatedAt);

    /** Counts account rows still encrypted with a retired key id for rotation runbook verification. */
    long countAccountsUsingEncryptionKey(String keyId);

    /** Claims one pending provider-session revocation using a lease, safe across application instances. */
    Optional<AccountSessionRevocationTask> claimNextAccountRevocation(UUID leaseId, Instant now, Instant leaseUntil);

    /** Deletes token material and the account row only after targeted provider-session revocation succeeds. */
    boolean completeAccountRevocation(AccountSessionRevocationTask task, Instant revokedAt);

    /** Releases a failed revocation lease and schedules bounded exponential retry. */
    boolean deferAccountRevocation(AccountSessionRevocationTask task, Instant failedAt);
}
