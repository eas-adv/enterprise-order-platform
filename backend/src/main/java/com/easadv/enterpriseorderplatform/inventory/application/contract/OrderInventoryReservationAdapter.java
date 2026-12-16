package com.easadv.enterpriseorderplatform.inventory.application.contract;

import com.easadv.enterpriseorderplatform.inventory.application.InventoryReservation;
import com.easadv.enterpriseorderplatform.inventory.application.StockReservationLine;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class OrderInventoryReservationAdapter implements OrderInventoryReservation {
    private final InventoryReservation delegate;

    public OrderInventoryReservationAdapter(InventoryReservation delegate) {
        this.delegate = delegate;
    }

    @Override
    public UUID reserveForOrder(UUID orderId, List<OrderReservationLine> lines) {
        return delegate.reserveForOrder(orderId, lines.stream()
                .map(line -> new StockReservationLine(line.productId(), line.quantity()))
                .toList());
    }
}
