package com.easadv.enterpriseorderplatform.inventory.application.contract;

import com.easadv.enterpriseorderplatform.inventory.application.InventoryReservationConsumption;
import com.easadv.enterpriseorderplatform.inventory.application.ReservationTransitionConflictException;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class OrderInventoryReservationConsumeAdapter implements OrderInventoryReservationConsume {
    private final InventoryReservationConsumption delegate;

    public OrderInventoryReservationConsumeAdapter(InventoryReservationConsumption delegate) {
        this.delegate = delegate;
    }

    @Override
    public void consumeOrderReservations(UUID orderId) {
        try {
            delegate.consumeOrderReservations(orderId);
        } catch (ReservationTransitionConflictException exception) {
            throw new OrderInventoryReservationConsumeException();
        }
    }
}
