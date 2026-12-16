package com.easadv.enterpriseorderplatform.inventory.application.contract;

import java.util.List;
import java.util.UUID;

/** Published synchronous reservation command; participates in the caller transaction. */
public interface OrderInventoryReservation {
    UUID reserveForOrder(UUID orderId, List<OrderReservationLine> lines);
}
