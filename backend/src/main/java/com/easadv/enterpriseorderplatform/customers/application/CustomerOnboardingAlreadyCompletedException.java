package com.easadv.enterpriseorderplatform.customers.application;

public class CustomerOnboardingAlreadyCompletedException extends RuntimeException {
    public CustomerOnboardingAlreadyCompletedException() {
        super("Customer onboarding has already been completed with a different profile");
    }
}
