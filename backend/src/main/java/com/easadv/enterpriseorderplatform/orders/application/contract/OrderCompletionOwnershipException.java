package com.easadv.enterpriseorderplatform.orders.application.contract;

public class OrderCompletionOwnershipException extends RuntimeException {
    public OrderCompletionOwnershipException() {
        super("Order is not visible to this customer identity");
    }
}
