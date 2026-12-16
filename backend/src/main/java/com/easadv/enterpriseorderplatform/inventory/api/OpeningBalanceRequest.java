package com.easadv.enterpriseorderplatform.inventory.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record OpeningBalanceRequest(@NotNull @Positive Long quantity, String note) { }
