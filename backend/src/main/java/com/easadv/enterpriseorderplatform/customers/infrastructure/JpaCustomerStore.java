package com.easadv.enterpriseorderplatform.customers.infrastructure;

import com.easadv.enterpriseorderplatform.customers.application.CustomerStore;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class JpaCustomerStore implements CustomerStore {

    private final CustomerJpaRepository repository;

    public JpaCustomerStore(CustomerJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Customer> findById(UUID customerId) {
        return repository.findById(customerId).map(CustomerJpaEntity::toDomain);
    }

    @Override
    public Customer save(Customer customer) {
        return repository.saveAndFlush(CustomerJpaEntity.from(customer)).toDomain();
    }
}
