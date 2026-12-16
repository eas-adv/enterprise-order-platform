package com.easadv.enterpriseorderplatform.processing.api;

import java.time.Instant;

public record FulfillmentCompletionResponse(String fulfillmentMethod, Instant completedAt,
                                            String proofReference) {
}
