package com.easadv.enterpriseorderplatform.customers.application.contract;

import com.easadv.enterpriseorderplatform.customers.application.CustomerDirectory;
import com.easadv.enterpriseorderplatform.customers.application.CustomerSnapshot;
import com.easadv.enterpriseorderplatform.customers.application.CustomerNotEligibleException;
import com.easadv.enterpriseorderplatform.customers.application.CustomerNotFoundException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CustomerOrderDirectoryAdapter implements CustomerOrderDirectory {
    private final CustomerDirectory delegate;
    public CustomerOrderDirectoryAdapter(CustomerDirectory delegate) { this.delegate = delegate; }

    @Override
    public OrderCustomerSnapshot getOrderEligibleCustomer(UUID customerId) {
        try {
            CustomerSnapshot snapshot = delegate.getOrderEligibleCustomer(customerId);
            return new OrderCustomerSnapshot(snapshot.id(), snapshot.commercialName(), snapshot.taxIdentifier());
        } catch (CustomerNotEligibleException | CustomerNotFoundException exception) {
            throw new OrderCustomerUnavailableException();
        }
    }
}
