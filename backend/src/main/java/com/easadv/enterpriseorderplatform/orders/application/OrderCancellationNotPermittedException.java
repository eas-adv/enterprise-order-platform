package com.easadv.enterpriseorderplatform.orders.application;

public class OrderCancellationNotPermittedException extends RuntimeException {
    public OrderCancellationNotPermittedException() {
        super("Authenticated role is not permitted to use this cancellation reason");
    }
}
