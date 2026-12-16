package com.easadv.enterpriseorderplatform.catalog.application;

public class ProductNotEligibleException extends RuntimeException {
    public ProductNotEligibleException() {
        super("Product is not eligible for new orders");
    }
}
