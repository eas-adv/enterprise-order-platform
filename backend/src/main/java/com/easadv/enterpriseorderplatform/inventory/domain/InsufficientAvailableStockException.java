package com.easadv.enterpriseorderplatform.inventory.domain;

public class InsufficientAvailableStockException extends RuntimeException {
    public InsufficientAvailableStockException() {
        super("Insufficient available stock");
    }
}
