package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerOnboardingState;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;

public record CustomerOnboardingResponse(String state, CustomerResponse customer) {
    static CustomerOnboardingResponse from(CustomerOnboardingState state) {
        return new CustomerOnboardingResponse(
                state.state(),
                state.customer() == null ? null : CustomerResponse.from(state.customer()));
    }

    static CustomerOnboardingResponse from(Customer customer) {
        return new CustomerOnboardingResponse(customer.status().name(), CustomerResponse.from(customer));
    }
}
