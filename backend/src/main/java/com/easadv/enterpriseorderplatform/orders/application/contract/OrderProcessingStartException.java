package com.easadv.enterpriseorderplatform.orders.application.contract;

/** Stable contract outcome when an order cannot enter processing. */
public class OrderProcessingStartException extends RuntimeException {
    public OrderProcessingStartException() {
        super("Order cannot start processing in its current state");
    }
}
