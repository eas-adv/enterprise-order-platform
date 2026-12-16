package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.domain.OrderCancellationReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CancelOrderRequest(
        @NotNull OrderCancellationReason reason,
        @Size(max = 500) String note) {
}
