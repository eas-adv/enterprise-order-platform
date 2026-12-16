package com.easadv.enterpriseorderplatform.inventory.domain;

public enum StockAdjustmentReason {
    OPENING_BALANCE,
    RECEIPT,
    FOUND_STOCK,
    DAMAGE,
    LOSS,
    COUNT_CORRECTION;

    public void validateDelta(long delta) {
        if (delta == 0) throw new IllegalArgumentException("Adjustment delta cannot be zero");
        switch (this) {
            case OPENING_BALANCE, RECEIPT, FOUND_STOCK -> {
                if (delta < 0) throw new IllegalArgumentException(name() + " requires a positive delta");
            }
            case DAMAGE, LOSS -> {
                if (delta > 0) throw new IllegalArgumentException(name() + " requires a negative delta");
            }
            case COUNT_CORRECTION -> { }
        }
    }
}
