package com.easadv.enterpriseorderplatform.inventory.application.contract;

public class OrderInventoryConflictException extends RuntimeException {
    public OrderInventoryConflictException() { super("Inventory cannot reserve the requested quantities"); }
}
