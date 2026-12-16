package com.easadv.enterpriseorderplatform.processing.application;

import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import java.time.Instant;
import java.util.UUID;

public interface FulfillmentCompletionStore {
    void insert(UUID orderId, FulfillmentMethod fulfillmentMethod, Instant completedAt,
                String actorIssuer, String actorSubject, String proofReference);
}
