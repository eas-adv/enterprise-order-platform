package com.easadv.enterpriseorderplatform.orders.application.contract;

/** Stable contract outcome when an order cannot be completed in its current state. */
public class OrderProcessingCompleteException extends RuntimeException {
    public OrderProcessingCompleteException() {
        super("Order cannot be completed in its current state");
    }
}
