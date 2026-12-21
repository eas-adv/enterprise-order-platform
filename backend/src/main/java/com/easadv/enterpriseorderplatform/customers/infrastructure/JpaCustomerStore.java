package com.easadv.enterpriseorderplatform.customers.infrastructure;

import com.easadv.enterpriseorderplatform.customers.application.CustomerPage;
import com.easadv.enterpriseorderplatform.customers.application.CustomerPageRequest;
import com.easadv.enterpriseorderplatform.customers.application.CustomerStore;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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

    @Override
    public CustomerPage findPage(CustomerStatus status, CustomerPageRequest request) {
        Page<CustomerJpaEntity> page = repository.findReviewPage(
                status == null ? "ALL" : status.name(),
                request.sortBy(),
                request.direction(),
                PageRequest.of(request.page(), request.size()));
        return new CustomerPage(
                page.getContent().stream().map(CustomerJpaEntity::toDomain).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
