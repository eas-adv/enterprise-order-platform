package com.easadv.enterpriseorderplatform.inventory.api;

import com.easadv.enterpriseorderplatform.inventory.domain.StockAdjustmentReason;
import jakarta.validation.constraints.NotNull;

public record StockAdjustmentRequest(long delta, @NotNull StockAdjustmentReason reasonCode, String note) { }
