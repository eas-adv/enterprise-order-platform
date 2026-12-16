package com.easadv.enterpriseorderplatform.orders.application;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public record OrderCreatedView(UUID id, UUID customerId, String customerCommercialName, OrderStatus status, FulfillmentMethod fulfillmentMethod, OrderAddressView deliveryAddress, String total, String currency, Instant createdAt, List<OrderLineView> lines) {}
