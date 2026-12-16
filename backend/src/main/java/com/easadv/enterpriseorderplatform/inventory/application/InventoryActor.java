package com.easadv.enterpriseorderplatform.inventory.application;

public record InventoryActor(String issuer, String subject) {
    public InventoryActor {
        if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Authenticated actor is required");
        }
    }
}
