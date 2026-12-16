package com.easadv.enterpriseorderplatform.processing.api;

import jakarta.validation.constraints.Size;

public record ProcessingCompletionRequest(
        @Size(max = 512, message = "Proof reference cannot exceed 512 characters")
        String proofReference) {
}
