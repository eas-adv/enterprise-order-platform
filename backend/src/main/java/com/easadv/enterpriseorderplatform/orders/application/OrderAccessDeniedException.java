package com.easadv.enterpriseorderplatform.orders.application;
public class OrderAccessDeniedException extends RuntimeException { public OrderAccessDeniedException() { super("Authenticated identity has no customer mapping"); } }
