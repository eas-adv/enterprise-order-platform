package com.easadv.enterpriseorderplatform.inventory.application.contract;

import com.easadv.enterpriseorderplatform.inventory.application.InventoryReservationRelease;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class OrderInventoryReservationReleaseAdapter implements OrderInventoryReservationRelease {
    private final InventoryReservationRelease delegate;

    public OrderInventoryReservationReleaseAdapter(InventoryReservationRelease delegate) {
        this.delegate = delegate;
    }

    @Override
    public void releaseOrderReservations(UUID orderId) {
        try {
            delegate.releaseOrderReservations(orderId);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new OrderInventoryReservationReleaseException();
        }
    }
}
