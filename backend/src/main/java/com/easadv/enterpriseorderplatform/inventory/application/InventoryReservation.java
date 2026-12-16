package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.List;
import java.util.UUID;

public interface InventoryReservation {
    UUID reserveForOrder(UUID orderId, List<StockReservationLine> lines);
}
