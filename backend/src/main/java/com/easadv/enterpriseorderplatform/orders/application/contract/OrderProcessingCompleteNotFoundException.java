package com.easadv.enterpriseorderplatform.orders.application.contract;

/** Stable contract outcome when the referenced order does not exist. */
public class OrderProcessingCompleteNotFoundException extends RuntimeException {
    public OrderProcessingCompleteNotFoundException() {
        super("Order was not found");
    }
}
