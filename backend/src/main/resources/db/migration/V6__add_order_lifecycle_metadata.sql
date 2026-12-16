ALTER TABLE orders.order_header
    ADD COLUMN processing_started_at TIMESTAMPTZ,
    ADD COLUMN processing_started_by_issuer VARCHAR(512),
    ADD COLUMN processing_started_by_subject VARCHAR(255),
    ADD COLUMN cancelled_at TIMESTAMPTZ,
    ADD COLUMN cancelled_by_issuer VARCHAR(512),
    ADD COLUMN cancelled_by_subject VARCHAR(255),
    ADD COLUMN cancellation_reason VARCHAR(40),
    ADD COLUMN cancellation_note VARCHAR(500),
    ADD COLUMN updated_at TIMESTAMPTZ;

UPDATE orders.order_header
SET updated_at = created_at;

ALTER TABLE orders.order_header
    ALTER COLUMN updated_at SET NOT NULL;

ALTER TABLE orders.order_header
    ADD CONSTRAINT ck_order_processing_actor
        CHECK (
            (processing_started_at IS NULL AND processing_started_by_issuer IS NULL
                AND processing_started_by_subject IS NULL)
            OR
            (processing_started_at IS NOT NULL
                AND NULLIF(BTRIM(processing_started_by_issuer), '') IS NOT NULL
                AND NULLIF(BTRIM(processing_started_by_subject), '') IS NOT NULL)
        ),
    ADD CONSTRAINT ck_order_processing_state_metadata
        CHECK (status NOT IN ('PROCESSING', 'COMPLETED') OR processing_started_at IS NOT NULL),
    ADD CONSTRAINT ck_order_cancellation_metadata
        CHECK (
            (status = 'CANCELLED'
                AND cancelled_at IS NOT NULL
                AND NULLIF(BTRIM(cancelled_by_issuer), '') IS NOT NULL
                AND NULLIF(BTRIM(cancelled_by_subject), '') IS NOT NULL
                AND cancellation_reason IS NOT NULL
                AND cancellation_reason IN ('CUSTOMER_REQUEST', 'DUPLICATE_ORDER',
                    'OPERATIONAL_ISSUE', 'ADMINISTRATIVE_CORRECTION'))
            OR
            (status <> 'CANCELLED'
                AND cancelled_at IS NULL
                AND cancelled_by_issuer IS NULL
                AND cancelled_by_subject IS NULL
                AND cancellation_reason IS NULL
                AND cancellation_note IS NULL)
        ),
    ADD CONSTRAINT ck_order_cancellation_note_length
        CHECK (cancellation_note IS NULL OR length(cancellation_note) <= 500);
