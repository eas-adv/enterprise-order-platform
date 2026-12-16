package com.easadv.enterpriseorderplatform.inventory.application.contract;

import java.util.UUID;

/** Published command to consume the reservation belonging to one completed order. */
public interface OrderInventoryReservationConsume {
    void consumeOrderReservations(UUID orderId);
}
