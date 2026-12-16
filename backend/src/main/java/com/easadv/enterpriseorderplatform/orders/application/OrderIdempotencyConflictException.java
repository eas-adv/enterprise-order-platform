package com.easadv.enterpriseorderplatform.orders.application;

public class OrderIdempotencyConflictException extends RuntimeException {
    public OrderIdempotencyConflictException() { super("Idempotency-Key was already used with a different request"); }
}
