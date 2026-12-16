package com.easadv.enterpriseorderplatform.orders.application;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import java.time.Instant;
import java.util.UUID;
public record OrderListItem(UUID id, OrderStatus status, FulfillmentMethod fulfillmentMethod,
        String total, String currency, Instant createdAt) {}
