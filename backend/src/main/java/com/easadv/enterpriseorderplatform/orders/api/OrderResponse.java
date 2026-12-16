package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(UUID id, UUID customerId, String customerCommercialName,
                            OrderStatus status, FulfillmentMethod fulfillmentMethod, DeliveryAddressResponse deliveryAddress,
                            String total, String currency, Instant createdAt,
                            List<OrderLineResponse> lines) {
}
