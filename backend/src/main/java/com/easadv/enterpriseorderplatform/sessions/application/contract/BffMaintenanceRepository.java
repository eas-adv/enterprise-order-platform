package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;

/** Bounded, multi-instance-safe retention operations for BFF session data. */
public interface BffMaintenanceRepository {

    int purgeExpiredOidcAuthorizationRequests(Instant now, int batchSize);

    /**
     * Expires browser sessions. If provider revocation is enabled, accounts are queued
     * for exact provider cleanup; otherwise local token material is deleted immediately.
     */
    int expireBrowserSessions(Instant now, int batchSize, boolean providerRevocationAvailable);

    int purgeRevokedBrowserSessionsWithoutAccounts(int batchSize);
}
