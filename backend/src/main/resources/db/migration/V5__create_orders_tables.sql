CREATE TABLE orders.order_header (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    customer_commercial_name VARCHAR(255) NOT NULL,
    customer_tax_identifier VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    fulfillment_method VARCHAR(24) NOT NULL,
    delivery_postal_code VARCHAR(16),
    delivery_street VARCHAR(255),
    delivery_number VARCHAR(40),
    delivery_district VARCHAR(120),
    delivery_city VARCHAR(120),
    delivery_state CHAR(2),
    delivery_country CHAR(2),
    delivery_complement VARCHAR(120),
    delivery_recipient VARCHAR(160),
    currency CHAR(3) NOT NULL,
    total NUMERIC(19,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_order_status CHECK (status IN ('CONFIRMED', 'PROCESSING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_order_fulfillment CHECK (fulfillment_method IN ('CUSTOMER_COLLECTION', 'DIRECT_DELIVERY')),
    CONSTRAINT ck_order_currency CHECK (currency = 'BRL'),
    CONSTRAINT ck_order_total_nonnegative CHECK (total >= 0),
    CONSTRAINT ck_order_delivery_address CHECK (
        (fulfillment_method = 'CUSTOMER_COLLECTION'
            AND delivery_postal_code IS NULL AND delivery_street IS NULL
            AND delivery_number IS NULL AND delivery_district IS NULL
            AND delivery_city IS NULL AND delivery_state IS NULL AND delivery_country IS NULL)
        OR
        (fulfillment_method = 'DIRECT_DELIVERY'
            AND NULLIF(BTRIM(delivery_postal_code), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_street), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_number), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_district), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_city), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_state), '') IS NOT NULL
            AND NULLIF(BTRIM(delivery_country), '') IS NOT NULL)
    )
);

CREATE TABLE orders.order_line (
    order_id UUID NOT NULL REFERENCES orders.order_header(id),
    line_number INTEGER NOT NULL,
    product_id UUID NOT NULL,
    sku_snapshot VARCHAR(64) NOT NULL,
    description_snapshot VARCHAR(1000) NOT NULL,
    quantity BIGINT NOT NULL,
    unit_price NUMERIC(19,2) NOT NULL,
    line_total NUMERIC(19,2) NOT NULL,
    currency CHAR(3) NOT NULL,
    PRIMARY KEY (order_id, line_number),
    CONSTRAINT uq_order_line_product UNIQUE (order_id, product_id),
    CONSTRAINT ck_order_line_number_positive CHECK (line_number > 0),
    CONSTRAINT ck_order_line_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_order_line_unit_price_nonnegative CHECK (unit_price >= 0),
    CONSTRAINT ck_order_line_total_nonnegative CHECK (line_total >= 0),
    CONSTRAINT ck_order_line_currency CHECK (currency = 'BRL'),
    CONSTRAINT ck_order_line_total_math CHECK (line_total = unit_price * quantity)
);

CREATE TABLE orders.idempotency_record (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    canonicalization_version SMALLINT NOT NULL,
    request_hash BYTEA NOT NULL,
    order_id UUID NOT NULL,
    response_status SMALLINT,
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_order_idempotency_scope UNIQUE (customer_id, operation, idempotency_key),
    CONSTRAINT ck_order_idempotency_version CHECK (canonicalization_version = 1),
    CONSTRAINT ck_order_idempotency_hash CHECK (octet_length(request_hash) = 32),
    CONSTRAINT ck_order_idempotency_key CHECK (length(idempotency_key) BETWEEN 1 AND 128)
);

CREATE INDEX ix_order_customer_created ON orders.order_header(customer_id, created_at DESC);
CREATE INDEX ix_order_status_created ON orders.order_header(status, created_at DESC);
CREATE INDEX ix_order_line_product ON orders.order_line(product_id);
CREATE INDEX ix_order_idempotency_order ON orders.idempotency_record(order_id);
