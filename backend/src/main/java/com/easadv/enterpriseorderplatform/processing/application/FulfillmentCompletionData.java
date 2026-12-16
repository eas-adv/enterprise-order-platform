package com.easadv.enterpriseorderplatform.processing.application;

import java.time.Instant;

public record FulfillmentCompletionData(String fulfillmentMethod, Instant completedAt,
                                        String proofReference) {
}
