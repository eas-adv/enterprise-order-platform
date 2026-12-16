package com.easadv.enterpriseorderplatform.inventory.application;

public class ReservationTransitionConflictException extends IllegalStateException {
    public ReservationTransitionConflictException() {
        super("Reservation is missing or is no longer in RESERVED state");
    }
}
