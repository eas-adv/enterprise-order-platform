package com.easadv.enterpriseorderplatform.orders.application.contract;

import java.util.UUID;

/** Confirms that the authenticated customer identity owns the referenced order. */
public interface OrderCompletionOwnership {
    void assertCustomerOwnsOrder(UUID orderId, String issuer, String subject);
}
