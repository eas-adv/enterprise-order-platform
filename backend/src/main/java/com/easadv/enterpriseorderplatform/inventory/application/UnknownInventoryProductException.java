package com.easadv.enterpriseorderplatform.inventory.application;

public class UnknownInventoryProductException extends RuntimeException {
    public UnknownInventoryProductException() {
        super("Product does not exist in Catalog");
    }
}
