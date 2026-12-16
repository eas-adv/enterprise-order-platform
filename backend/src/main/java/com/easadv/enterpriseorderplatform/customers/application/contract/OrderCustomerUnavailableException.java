package com.easadv.enterpriseorderplatform.customers.application.contract;

public class OrderCustomerUnavailableException extends RuntimeException {
    public OrderCustomerUnavailableException() { super("Customer is unavailable for order placement"); }
}
