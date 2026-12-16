package com.easadv.enterpriseorderplatform.orders.api;

import java.util.UUID;

public record OrderLineResponse(UUID productId, String sku, String description,
                                long quantity, String unitPrice, String lineTotal, String currency) {
}
