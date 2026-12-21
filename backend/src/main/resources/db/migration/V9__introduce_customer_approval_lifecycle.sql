-- Expand the customer lifecycle without rewriting customer or identity identifiers.
ALTER TABLE customers.customer_profile
    DROP CONSTRAINT ck_customer_status;

UPDATE customers.customer_profile
SET status = 'SUSPENDED'
WHERE status = 'INACTIVE';

ALTER TABLE customers.customer_profile
    ALTER COLUMN status TYPE VARCHAR(20);

ALTER TABLE customers.customer_profile
    ADD CONSTRAINT ck_customer_status
    CHECK (status IN ('PENDING_APPROVAL', 'ACTIVE', 'REJECTED', 'SUSPENDED'));

CREATE INDEX ix_customer_review_queue
    ON customers.customer_profile (status, created_at, id);
