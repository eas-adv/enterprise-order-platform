package com.easadv.enterpriseorderplatform.orders.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Published conditional command to complete a processing order. */
public interface OrderProcessingComplete {
    String completeProcessing(UUID orderId, String actorIssuer, String actorSubject, Instant completedAt);
}
