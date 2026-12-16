package com.easadv.enterpriseorderplatform.orders.application;
import java.util.UUID;
public record OrderQuery(UUID customerId, int page, int size, String sort, String direction) {}
