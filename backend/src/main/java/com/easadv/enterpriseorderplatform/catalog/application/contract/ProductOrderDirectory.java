package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.util.UUID;

/** Published active-product and current-price query for order placement. */
public interface ProductOrderDirectory {
    OrderProductSnapshot getOrderEligibleProduct(UUID productId);
}
