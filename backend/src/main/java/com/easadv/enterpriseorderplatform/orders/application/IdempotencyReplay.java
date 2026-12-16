package com.easadv.enterpriseorderplatform.orders.application;
public record IdempotencyReplay(byte[] requestHash, Integer responseStatus, String responseBody) {}
