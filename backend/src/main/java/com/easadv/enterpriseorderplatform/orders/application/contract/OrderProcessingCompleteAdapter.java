package com.easadv.enterpriseorderplatform.orders.application.contract;

import com.easadv.enterpriseorderplatform.orders.application.OrderLifecycleConflictException;
import com.easadv.enterpriseorderplatform.orders.application.OrderNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementService;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.UUID;

@Component
public class OrderProcessingCompleteAdapter implements OrderProcessingComplete {
    private final OrderPlacementService orders;

    public OrderProcessingCompleteAdapter(OrderPlacementService orders) {
        this.orders = orders;
    }

    @Override
    public FulfillmentMethod completeProcessing(UUID orderId, String actorIssuer,
                                                 String actorSubject, Instant completedAt) {
        try {
            return orders.completeProcessing(orderId, actorIssuer, actorSubject, completedAt);
        } catch (OrderNotFoundException exception) {
            throw new OrderProcessingCompleteNotFoundException();
        } catch (OrderLifecycleConflictException exception) {
            throw new OrderProcessingCompleteException();
        }
    }
}
