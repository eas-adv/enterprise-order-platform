package com.easadv.enterpriseorderplatform.inventory.domain;

public record StockBalance(long onHand, long reserved) {
    public StockBalance {
        if (onHand < 0) throw new IllegalArgumentException("On-hand quantity cannot be negative");
        if (reserved < 0) throw new IllegalArgumentException("Reserved quantity cannot be negative");
        if (reserved > onHand) throw new IllegalArgumentException("Reserved quantity cannot exceed on-hand quantity");
    }

    public long available() {
        return Math.subtractExact(onHand, reserved);
    }

    public StockBalance open(long quantity) {
        if (onHand != 0 || reserved != 0) throw new IllegalStateException("Opening balance requires zero stock");
        if (quantity <= 0) throw new IllegalArgumentException("Opening quantity must be positive");
        return new StockBalance(quantity, 0);
    }

    public StockBalance adjust(long delta) {
        if (delta == 0) throw new IllegalArgumentException("Adjustment delta cannot be zero");
        long resulting = Math.addExact(onHand, delta);
        if (resulting < reserved) throw new InsufficientAvailableStockException();
        return new StockBalance(resulting, reserved);
    }

    public StockBalance reserve(long quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Reservation quantity must be positive");
        if (quantity > available()) throw new InsufficientAvailableStockException();
        return new StockBalance(onHand, Math.addExact(reserved, quantity));
    }

    public StockBalance consume(long quantity) {
        if (quantity <= 0 || quantity > reserved) throw new IllegalStateException("Invalid reserved quantity to consume");
        return new StockBalance(Math.subtractExact(onHand, quantity), Math.subtractExact(reserved, quantity));
    }

    public StockBalance release(long quantity) {
        if (quantity <= 0 || quantity > reserved) throw new IllegalStateException("Invalid reserved quantity to release");
        return new StockBalance(onHand, Math.subtractExact(reserved, quantity));
    }
}
