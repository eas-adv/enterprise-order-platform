package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;

import java.time.Instant;
import java.util.UUID;

public record CustomerQueueItemResponse(
        UUID id,
        CustomerType type,
        String commercialName,
        String email,
        CustomerStatus status,
        Instant createdAt
) {
    static CustomerQueueItemResponse from(Customer customer) {
        return new CustomerQueueItemResponse(
                customer.id(),
                customer.type(),
                customer.commercialName(),
                customer.email(),
                customer.status(),
                customer.createdAt());
    }
}
