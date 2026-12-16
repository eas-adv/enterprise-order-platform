package com.easadv.enterpriseorderplatform.customers.application.contract;

import java.util.UUID;

/** Published order-eligibility query; inactive customers are rejected by the provider. */
public interface CustomerOrderDirectory {
    OrderCustomerSnapshot getOrderEligibleCustomer(UUID customerId);
}
