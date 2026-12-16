package com.easadv.enterpriseorderplatform.orders.application.contract;

import com.easadv.enterpriseorderplatform.orders.application.OrderNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.OrderAccessDeniedException;
import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementService;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class OrderCompletionOwnershipAdapter implements OrderCompletionOwnership {
    private final OrderPlacementService orders;

    public OrderCompletionOwnershipAdapter(OrderPlacementService orders) {
        this.orders = orders;
    }

    @Override
    public void assertCustomerOwnsOrder(UUID orderId, String issuer, String subject) {
        try {
            orders.assertCustomerOwnsOrder(orderId, issuer, subject);
        } catch (OrderNotFoundException exception) {
            throw new OrderCompletionOwnershipException();
        } catch (OrderAccessDeniedException exception) {
            throw new OrderCompletionIdentityException();
        }
    }
}
