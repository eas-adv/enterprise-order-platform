package com.easadv.enterpriseorderplatform.orders.application;
import java.util.UUID;
public record OrderLineView(UUID productId, String sku, String description, long quantity, String unitPrice, String lineTotal, String currency) {}
