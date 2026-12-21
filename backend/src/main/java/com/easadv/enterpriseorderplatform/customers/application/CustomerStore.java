package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;

import java.util.Optional;
import java.util.UUID;

public interface CustomerStore {
    Optional<Customer> findById(UUID customerId);

    Customer save(Customer customer);

    CustomerPage findPage(CustomerStatus status, CustomerPageRequest request);
}
