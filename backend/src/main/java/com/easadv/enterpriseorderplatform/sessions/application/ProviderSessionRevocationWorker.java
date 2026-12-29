package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.ProviderSessionRevoker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Multi-instance-safe asynchronous provider-session revocation worker. */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.provider-revocation", name = "enabled", havingValue = "true")
public class ProviderSessionRevocationWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProviderSessionRevocationWorker.class);
    private static final Duration LEASE_DURATION = Duration.ofSeconds(60);
    private static final int MAX_BATCH_SIZE = 10;

    private final BrowserSessionRepository repository;
    private final ProviderSessionRevoker revoker;
    private final Clock clock;

    public ProviderSessionRevocationWorker(
            BrowserSessionRepository repository, ProviderSessionRevoker revoker) {
        this(repository, revoker, Clock.systemUTC());
    }

    ProviderSessionRevocationWorker(
            BrowserSessionRepository repository, ProviderSessionRevoker revoker, Clock clock) {
        this.repository = repository;
        this.revoker = revoker;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.bff.provider-revocation.poll-interval-ms:5000}",
            initialDelayString = "${app.bff.provider-revocation.initial-delay-ms:5000}")
    public void processPendingRevocations() {
        for (int index = 0; index < MAX_BATCH_SIZE; index++) {
            Instant now = clock.instant();
            AccountSessionRevocationTask task = repository.claimNextAccountRevocation(
                    UUID.randomUUID(), now, now.plus(LEASE_DURATION)).orElse(null);
            if (task == null) {
                return;
            }
            try {
                revoker.revoke(task);
                if (!repository.completeAccountRevocation(task, clock.instant())) {
                    LOGGER.warn("Provider session was revoked but local completion lost its lease; accountSessionId={}",
                            task.accountSessionId());
                }
            } catch (RuntimeException exception) {
                repository.deferAccountRevocation(task, clock.instant());
                LOGGER.warn("Provider session revocation remains pending; accountSessionId={}, failureType={}",
                        task.accountSessionId(), exception.getClass().getSimpleName());
            }
        }
    }
}
