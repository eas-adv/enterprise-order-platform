package com.easadv.enterpriseorderplatform.inventory.application.contract;

public class OrderInventoryReservationConsumeException extends RuntimeException {
    public OrderInventoryReservationConsumeException() {
        super("Order reservation cannot be consumed");
    }
}
