package com.easadv.enterpriseorderplatform.orders.application.contract;

public class OrderCompletionIdentityException extends RuntimeException {
    public OrderCompletionIdentityException() {
        super("Customer identity is not linked to an active customer");
    }
}
