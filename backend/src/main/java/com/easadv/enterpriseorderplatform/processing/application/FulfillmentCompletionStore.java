package com.easadv.enterpriseorderplatform.processing.application;

import java.time.Instant;
import java.util.UUID;
import java.util.Optional;

public interface FulfillmentCompletionStore {
    void insert(UUID orderId, String fulfillmentMethod, Instant completedAt,
                String actorIssuer, String actorSubject, String proofReference);
    Optional<FulfillmentCompletionData> find(UUID orderId);
}
