package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

public interface InventoryReservationRelease {
    void releaseOrderReservations(UUID orderId);
}
