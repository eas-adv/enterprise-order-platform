package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

public interface InventoryAvailability {
    StockBalanceSnapshot getAvailability(UUID productId);
}
