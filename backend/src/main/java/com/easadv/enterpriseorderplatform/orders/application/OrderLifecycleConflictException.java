package com.easadv.enterpriseorderplatform.orders.application;

public class OrderLifecycleConflictException extends RuntimeException {
    public OrderLifecycleConflictException() {
        super("Order lifecycle transition is not valid for the current state");
    }
}
