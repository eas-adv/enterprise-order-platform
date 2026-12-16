package com.easadv.enterpriseorderplatform.customers.application;
import java.util.UUID;
public interface CustomerDirectory {
 CustomerSnapshot getOrderEligibleCustomer(UUID customerId);
}
