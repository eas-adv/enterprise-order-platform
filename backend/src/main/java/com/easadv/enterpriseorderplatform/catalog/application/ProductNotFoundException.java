package com.easadv.enterpriseorderplatform.catalog.application;

public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException() {
        super("Product was not found");
    }
}
