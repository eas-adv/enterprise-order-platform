package com.easadv.enterpriseorderplatform.orders.application.contract;

import com.easadv.enterpriseorderplatform.orders.application.OrderLifecycleConflictException;
import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementService;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class OrderProcessingStartAdapter implements OrderProcessingStart {
    private final OrderPlacementService orders;

    public OrderProcessingStartAdapter(OrderPlacementService orders) {
        this.orders = orders;
    }

    @Override
    public void startProcessing(UUID orderId, String actorIssuer, String actorSubject) {
        try {
            orders.startProcessing(orderId, actorIssuer, actorSubject);
        } catch (OrderLifecycleConflictException exception) {
            throw new OrderProcessingStartException();
        }
    }
}
