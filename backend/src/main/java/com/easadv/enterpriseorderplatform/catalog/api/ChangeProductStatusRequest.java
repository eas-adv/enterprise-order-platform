package com.easadv.enterpriseorderplatform.catalog.api;

import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeProductStatusRequest(@NotNull ProductStatus status) {
}
