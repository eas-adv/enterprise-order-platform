package com.easadv.enterpriseorderplatform.customers.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Required justification for an administrator lifecycle decision.
 */
public record CustomerDecisionRequest(
        @NotBlank
        @Size(max = 500)
        String reason) {
}
