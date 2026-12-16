package com.easadv.enterpriseorderplatform.customers.application;
public class CustomerNotEligibleException extends RuntimeException {
 public CustomerNotEligibleException() { super("Customer is not eligible to place orders"); }
}
