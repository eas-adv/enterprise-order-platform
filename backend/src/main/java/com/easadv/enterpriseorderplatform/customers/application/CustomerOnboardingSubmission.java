package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;

/** Result distinguishes first creation from an idempotent retry. */
public record CustomerOnboardingSubmission(Customer customer, boolean created) {
}
