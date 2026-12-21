package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;

/** The authenticated principal's resumable onboarding state. */
public record CustomerOnboardingState(String state, Customer customer) {
}
