package com.easadv.enterpriseorderplatform.orders.application.contract;

import java.util.UUID;

/** Published command for the Processing module to start a confirmed order. */
public interface OrderProcessingStart {
    void startProcessing(UUID orderId, String actorIssuer, String actorSubject, java.time.Instant startedAt);
}
