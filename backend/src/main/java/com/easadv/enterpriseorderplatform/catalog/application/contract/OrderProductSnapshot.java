package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderProductSnapshot(UUID productId, String sku, String description,
                                   BigDecimal unitPrice, String currency) {
}
