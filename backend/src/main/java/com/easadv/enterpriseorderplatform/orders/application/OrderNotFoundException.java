package com.easadv.enterpriseorderplatform.orders.application;

public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException() { super("Order not found"); }
}
