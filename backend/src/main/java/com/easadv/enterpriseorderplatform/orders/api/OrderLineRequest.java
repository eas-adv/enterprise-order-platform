package com.easadv.enterpriseorderplatform.orders.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record OrderLineRequest(@NotNull UUID productId, @NotNull @Positive Long quantity) {
}
