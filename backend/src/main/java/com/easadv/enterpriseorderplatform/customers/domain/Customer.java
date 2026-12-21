package com.easadv.enterpriseorderplatform.customers.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Customer(
        UUID id,
        CustomerType type,
        String fullName,
        String legalName,
        String tradeName,
        String taxIdentifier,
        String email,
        String phone,
        CustomerStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public Customer {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(status);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(updatedAt);
        taxIdentifier = CustomerTaxIdentifier.normalizeAndValidate(taxIdentifier, type);
        email = required(email, "Email", 254).toLowerCase(java.util.Locale.ROOT);
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Email is invalid");
        }
        phone = required(phone, "Phone", 30);
        if (type == CustomerType.INDIVIDUAL) {
            fullName = required(fullName, "Full name", 200);
            if (legalName != null || tradeName != null) {
                throw new IllegalArgumentException("Individual customer cannot have legal-entity names");
            }
        } else {
            legalName = required(legalName, "Legal name", 200);
            if (fullName != null) {
                throw new IllegalArgumentException("Legal entity cannot have an individual full name");
            }
            if (tradeName != null && tradeName.isBlank()) {
                tradeName = null;
            }
            if (tradeName != null) {
                tradeName = required(tradeName, "Trade name", 200);
            }
        }
    }

    public static Customer create(
            UUID id, CustomerType type, String fullName, String legalName, String tradeName,
            String taxIdentifier, String email, String phone, Instant now
    ) {
        return new Customer(id, type, fullName, legalName, tradeName, taxIdentifier, email, phone,
                CustomerStatus.ACTIVE, now, now);
    }

    public static Customer createPending(
            UUID id, CustomerType type, String fullName, String legalName, String tradeName,
            String taxIdentifier, String email, String phone, Instant now
    ) {
        return new Customer(id, type, fullName, legalName, tradeName, taxIdentifier, email, phone,
                CustomerStatus.PENDING_APPROVAL, now, now);
    }

    public Customer updateProfile(
            String fullName, String legalName, String tradeName, String taxIdentifier,
            String email, String phone, Instant now
    ) {
        return new Customer(id, type, fullName, legalName, tradeName, taxIdentifier, email, phone,
                status, createdAt, now);
    }

    public Customer changeStatus(CustomerStatus next, Instant now) {
        Objects.requireNonNull(next, "Next customer status is required");
        if (status == next) {
            return this;
        }
        boolean allowed = switch (status) {
            case PENDING_APPROVAL -> next == CustomerStatus.ACTIVE || next == CustomerStatus.REJECTED;
            case ACTIVE -> next == CustomerStatus.SUSPENDED;
            case SUSPENDED -> next == CustomerStatus.ACTIVE;
            case REJECTED -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("Customer lifecycle transition is not allowed");
        }
        return new Customer(id, type, fullName, legalName, tradeName, taxIdentifier, email, phone,
                next, createdAt, now);
    }

    public String commercialName() {
        return type == CustomerType.INDIVIDUAL
                ? fullName
                : (tradeName == null || tradeName.isBlank() ? legalName : tradeName);
    }

    private static String required(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " exceeds maximum length");
        }
        return normalized;
    }
}
