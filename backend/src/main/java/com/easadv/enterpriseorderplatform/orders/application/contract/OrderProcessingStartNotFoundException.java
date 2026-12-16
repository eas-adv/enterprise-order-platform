package com.easadv.enterpriseorderplatform.orders.application.contract;

/** Stable contract outcome when the referenced order does not exist. */
public class OrderProcessingStartNotFoundException extends RuntimeException {
    public OrderProcessingStartNotFoundException() {
        super("Order was not found");
    }
}
