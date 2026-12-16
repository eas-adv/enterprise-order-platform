package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.orders.domain.OrderLineSnapshot;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderStore {
    boolean claimIdempotency(UUID customerId, String operation, String key, byte[] hash, UUID orderId, Instant now);
    Optional<IdempotencyReplay> findIdempotency(UUID customerId, String operation, String key);
    void saveOrder(OrderHeaderData header, List<OrderLineSnapshot> lines);
    void completeIdempotency(UUID customerId, String operation, String key, int status, String body);
    OrderPageData findPage(OrderQuery query);
    Optional<OrderDetailData> findDetail(UUID orderId);
    boolean cancelConfirmedOrder(UUID orderId, String reason, String note, String issuer, String subject, Instant cancelledAt);
    boolean startConfirmedOrder(UUID orderId, String issuer, String subject, Instant startedAt);
    boolean completeProcessingOrder(UUID orderId, String issuer, String subject, Instant completedAt);
}
