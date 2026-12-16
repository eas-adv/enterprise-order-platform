CREATE TABLE inventory.stock_balance (
    product_id UUID PRIMARY KEY REFERENCES catalog.product(id),
    on_hand BIGINT NOT NULL,
    reserved BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_stock_balance_on_hand_nonnegative CHECK (on_hand >= 0),
    CONSTRAINT ck_stock_balance_reserved_nonnegative CHECK (reserved >= 0),
    CONSTRAINT ck_stock_balance_reserved_lte_on_hand CHECK (reserved <= on_hand)
);

CREATE TABLE inventory.stock_adjustment (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES catalog.product(id),
    previous_quantity BIGINT NOT NULL,
    delta BIGINT NOT NULL,
    resulting_quantity BIGINT NOT NULL,
    reason_code VARCHAR(24) NOT NULL,
    note VARCHAR(500),
    actor_issuer VARCHAR(500) NOT NULL,
    actor_subject VARCHAR(255) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_stock_adjustment_previous_nonnegative CHECK (previous_quantity >= 0),
    CONSTRAINT ck_stock_adjustment_delta_nonzero CHECK (delta <> 0),
    CONSTRAINT ck_stock_adjustment_result_nonnegative CHECK (resulting_quantity >= 0),
    CONSTRAINT ck_stock_adjustment_arithmetic CHECK (resulting_quantity = previous_quantity + delta),
    CONSTRAINT ck_stock_adjustment_reason CHECK (reason_code IN
        ('OPENING_BALANCE', 'RECEIPT', 'FOUND_STOCK', 'DAMAGE', 'LOSS', 'COUNT_CORRECTION')),
    CONSTRAINT ck_stock_adjustment_reason_sign CHECK (
        (reason_code IN ('OPENING_BALANCE', 'RECEIPT', 'FOUND_STOCK') AND delta > 0)
        OR (reason_code IN ('DAMAGE', 'LOSS') AND delta < 0)
        OR reason_code = 'COUNT_CORRECTION'
    ),
    CONSTRAINT ck_stock_opening_previous_zero CHECK (
        reason_code <> 'OPENING_BALANCE' OR previous_quantity = 0
    )
);

CREATE UNIQUE INDEX uq_stock_adjustment_opening_product
    ON inventory.stock_adjustment(product_id)
    WHERE reason_code = 'OPENING_BALANCE';

CREATE INDEX ix_stock_adjustment_product_time
    ON inventory.stock_adjustment(product_id, occurred_at DESC);

CREATE FUNCTION inventory.reject_stock_adjustment_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Inventory stock adjustments are append-only';
END;
$$;

CREATE TRIGGER trg_stock_adjustment_append_only
BEFORE UPDATE OR DELETE ON inventory.stock_adjustment
FOR EACH ROW EXECUTE FUNCTION inventory.reject_stock_adjustment_mutation();

CREATE TABLE inventory.stock_reservation (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL UNIQUE,
    status VARCHAR(12) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_stock_reservation_status CHECK (status IN ('RESERVED', 'CONSUMED', 'RELEASED'))
);

CREATE TABLE inventory.stock_reservation_line (
    reservation_id UUID NOT NULL REFERENCES inventory.stock_reservation(id),
    product_id UUID NOT NULL REFERENCES catalog.product(id),
    quantity BIGINT NOT NULL,
    PRIMARY KEY (reservation_id, product_id),
    CONSTRAINT ck_stock_reservation_line_quantity_positive CHECK (quantity > 0)
);

CREATE INDEX ix_stock_reservation_line_product
    ON inventory.stock_reservation_line(product_id);
