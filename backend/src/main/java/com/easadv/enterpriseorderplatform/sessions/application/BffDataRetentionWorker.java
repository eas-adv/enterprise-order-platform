package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BffMaintenanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Removes expired browser and OIDC transaction state without exposing credential material in logs. */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BffDataRetentionWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(BffDataRetentionWorker.class);

    private final BffMaintenanceRepository repository;
    private final Clock clock;
    private final int batchSize;
    private final boolean providerRevocationAvailable;

    public BffDataRetentionWorker(
            BffMaintenanceRepository repository,
            Clock clock,
            @Value("${app.bff.maintenance.batch-size:100}") int batchSize,
            @Value("${app.bff.oauth2-client.enabled:false}") boolean oauth2ClientEnabled,
            @Value("${app.bff.provider-revocation.enabled:false}") boolean providerRevocationEnabled
    ) {
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("BFF maintenance batch size must be between 1 and 1000");
        }
        this.repository = repository;
        this.clock = clock;
        this.batchSize = batchSize;
        this.providerRevocationAvailable = oauth2ClientEnabled && providerRevocationEnabled;
    }

    @Scheduled(fixedDelayString = "${app.bff.maintenance.poll-interval-ms:60000}",
            initialDelayString = "${app.bff.maintenance.initial-delay-ms:60000}")
    public void cleanupExpiredData() {
        Instant now = clock.instant();
        int expiredTransactions = repository.purgeExpiredOidcAuthorizationRequests(now, batchSize);
        int expiredSessions = repository.expireBrowserSessions(
                now, batchSize, providerRevocationAvailable);
        int emptyRevokedSessions = repository.purgeRevokedBrowserSessionsWithoutAccounts(batchSize);
        if (expiredTransactions + expiredSessions + emptyRevokedSessions > 0) {
            LOGGER.info("BFF retention completed; expiredOidcTransactions={}, expiredBrowserSessions={}, "
                            + "purgedRevokedBrowserSessions={}",
                    expiredTransactions, expiredSessions, emptyRevokedSessions);
        }
    }
}
