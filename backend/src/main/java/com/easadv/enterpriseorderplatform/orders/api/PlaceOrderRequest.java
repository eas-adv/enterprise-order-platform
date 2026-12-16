package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record PlaceOrderRequest(
        @NotNull FulfillmentMethod fulfillmentMethod,
        @NotEmpty List<@Valid @NotNull OrderLineRequest> lines,
        @Valid DeliveryAddressRequest deliveryAddress
) {
}
