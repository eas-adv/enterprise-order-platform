package com.easadv.enterpriseorderplatform.orders.application;
import java.util.UUID;
public record OrderLineCommand(UUID productId, Long quantity) {}
