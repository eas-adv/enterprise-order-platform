package com.easadv.enterpriseorderplatform.processing.application;

import java.time.Instant;
import java.util.UUID;

public interface FulfillmentCompletionStore {
    void insert(UUID orderId, String fulfillmentMethod, Instant completedAt,
                String actorIssuer, String actorSubject, String proofReference);
}
