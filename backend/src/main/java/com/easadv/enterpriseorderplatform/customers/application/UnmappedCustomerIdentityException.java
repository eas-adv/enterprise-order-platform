package com.easadv.enterpriseorderplatform.customers.application;
public class UnmappedCustomerIdentityException extends RuntimeException {
 public UnmappedCustomerIdentityException() { super("Authenticated identity is not linked to a customer"); }
}
