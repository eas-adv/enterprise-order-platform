package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

public interface InventoryReservationConsumption {
    void consumeOrderReservations(UUID orderId);
}
