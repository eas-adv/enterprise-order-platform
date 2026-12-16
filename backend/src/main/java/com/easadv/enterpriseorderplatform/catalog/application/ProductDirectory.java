package com.easadv.enterpriseorderplatform.catalog.application;

import java.util.UUID;

public interface ProductDirectory {
    ProductSnapshot getOrderEligibleProduct(UUID productId);
}
