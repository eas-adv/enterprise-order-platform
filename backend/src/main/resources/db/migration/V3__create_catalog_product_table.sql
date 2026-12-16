CREATE TABLE catalog.product (
    id UUID PRIMARY KEY,
    sku VARCHAR(64) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    price NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'BRL',
    status VARCHAR(10) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_catalog_product_sku UNIQUE (sku),
    CONSTRAINT ck_catalog_product_sku_nonblank CHECK (length(btrim(sku)) BETWEEN 1 AND 64),
    CONSTRAINT ck_catalog_product_sku_normalized CHECK (sku = upper(btrim(sku))),
    CONSTRAINT ck_catalog_product_description_nonblank CHECK (length(btrim(description)) BETWEEN 1 AND 1000),
    CONSTRAINT ck_catalog_product_price_nonnegative CHECK (price >= 0),
    CONSTRAINT ck_catalog_product_currency_brl CHECK (currency = 'BRL'),
    CONSTRAINT ck_catalog_product_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
