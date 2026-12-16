package com.easadv.enterpriseorderplatform.inventory.application.contract;

public class OrderInventoryReservationReleaseException extends RuntimeException {
    public OrderInventoryReservationReleaseException() {
        super("Order reservation cannot be released");
    }
}
