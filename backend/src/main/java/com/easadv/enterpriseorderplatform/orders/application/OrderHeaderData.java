package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderHeaderData(UUID id, UUID customerId, String customerCommercialName,
        String customerTaxIdentifier, OrderStatus status, FulfillmentMethod fulfillmentMethod,
        OrderAddressView deliveryAddress, String currency, BigDecimal total, Instant createdAt) {}
