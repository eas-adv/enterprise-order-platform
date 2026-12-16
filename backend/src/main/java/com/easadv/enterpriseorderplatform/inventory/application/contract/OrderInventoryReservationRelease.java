package com.easadv.enterpriseorderplatform.inventory.application.contract;

import java.util.UUID;

/** Published command to release all reservations belonging to one order. */
public interface OrderInventoryReservationRelease {
    void releaseOrderReservations(UUID orderId);
}
