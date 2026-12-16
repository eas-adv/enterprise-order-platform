package com.easadv.enterpriseorderplatform.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank @Size(max = 64) String sku,
        @NotBlank @Size(max = 1000) String description,
        @NotBlank @Pattern(regexp = "^(0|[0-9]{1,17})(\\.[0-9]{1,2})?$") String price
) {
    public BigDecimal priceAmount() {
        return new BigDecimal(price);
    }
}
