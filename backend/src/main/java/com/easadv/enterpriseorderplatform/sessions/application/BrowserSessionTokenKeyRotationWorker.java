package com.easadv.enterpriseorderplatform.sessions.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Bounded scheduler; row-level SKIP LOCKED claims make it safe across application instances. */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BrowserSessionTokenKeyRotationWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(BrowserSessionTokenKeyRotationWorker.class);

    private final BrowserSessionTokenKeyRotationService rotationService;
    private final Clock clock;
    private final int batchSize;

    public BrowserSessionTokenKeyRotationWorker(
            BrowserSessionTokenKeyRotationService rotationService,
            Clock clock,
            @Value("${app.bff.token-encryption.rotation-batch-size:20}") int batchSize
    ) {
        if (batchSize < 1 || batchSize > 100) {
            throw new IllegalArgumentException("BFF token key-rotation batch size must be between 1 and 100");
        }
        this.rotationService = rotationService;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${app.bff.token-encryption.rotation-poll-interval-ms:30000}",
            initialDelayString = "${app.bff.token-encryption.rotation-initial-delay-ms:30000}")
    public void rotateBatch() {
        int rotated = 0;
        for (int i = 0; i < batchSize; i++) {
            try {
                if (!rotationService.rotateNext(clock.instant())) break;
                rotated++;
            } catch (RuntimeException failure) {
                LOGGER.warn("BFF token key rotation stopped; failureType={}",
                        failure.getClass().getSimpleName());
                break;
            }
        }
        if (rotated > 0) {
            LOGGER.info("BFF token key rotation completed; rotatedAccountCount={}", rotated);
        }
    }
}
