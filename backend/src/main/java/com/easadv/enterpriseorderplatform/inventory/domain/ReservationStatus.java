package com.easadv.enterpriseorderplatform.inventory.domain;

public enum ReservationStatus {
    RESERVED,
    CONSUMED,
    RELEASED;

    public ReservationStatus consume() {
        if (this != RESERVED) throw new IllegalStateException("Only RESERVED reservations can be consumed");
        return CONSUMED;
    }

    public ReservationStatus release() {
        if (this != RESERVED) throw new IllegalStateException("Only RESERVED reservations can be released");
        return RELEASED;
    }
}
