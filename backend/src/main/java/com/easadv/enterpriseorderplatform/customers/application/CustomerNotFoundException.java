package com.easadv.enterpriseorderplatform.customers.application;
public class CustomerNotFoundException extends RuntimeException {
 public CustomerNotFoundException() { super("Customer was not found"); }
}
