package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;

import java.util.Optional;
import java.util.UUID;

public interface CustomerStore {
    Optional<Customer> findById(UUID customerId);

    Customer save(Customer customer);
}
