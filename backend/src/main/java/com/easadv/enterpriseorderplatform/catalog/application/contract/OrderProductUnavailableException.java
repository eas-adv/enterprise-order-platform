package com.easadv.enterpriseorderplatform.catalog.application.contract;

public class OrderProductUnavailableException extends RuntimeException {
    public OrderProductUnavailableException() { super("Product is unavailable for ordering"); }
}
