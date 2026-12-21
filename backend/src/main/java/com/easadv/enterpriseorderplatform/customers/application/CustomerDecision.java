package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;

/**
 * Explicit administrative lifecycle decisions and their immutable audit action names.
 */
public enum CustomerDecision {
    APPROVE(CustomerStatus.ACTIVE, "CUSTOMER_APPROVED"),
    REJECT(CustomerStatus.REJECTED, "CUSTOMER_REJECTED"),
    SUSPEND(CustomerStatus.SUSPENDED, "CUSTOMER_SUSPENDED"),
    REACTIVATE(CustomerStatus.ACTIVE, "CUSTOMER_REACTIVATED");

    private final CustomerStatus targetStatus;
    private final String auditAction;

    CustomerDecision(CustomerStatus targetStatus, String auditAction) {
        this.targetStatus = targetStatus;
        this.auditAction = auditAction;
    }

    public CustomerStatus targetStatus() {
        return targetStatus;
    }

    public String auditAction() {
        return auditAction;
    }
}
