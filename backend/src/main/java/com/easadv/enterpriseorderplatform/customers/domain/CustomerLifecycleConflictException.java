package com.easadv.enterpriseorderplatform.customers.domain;

/**
 * Raised when a customer lifecycle command does not match an allowed source state.
 */
public final class CustomerLifecycleConflictException extends IllegalStateException {

    public CustomerLifecycleConflictException() {
        super("Customer lifecycle transition is not allowed");
    }
}