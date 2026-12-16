CREATE TABLE processing.fulfillment_completion (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL UNIQUE REFERENCES orders.order_header(id),
    fulfillment_method VARCHAR(32) NOT NULL
        CHECK (fulfillment_method IN ('CUSTOMER_COLLECTION', 'DIRECT_DELIVERY')),
    completed_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor_issuer VARCHAR(512) NOT NULL CHECK (length(btrim(actor_issuer)) > 0),
    actor_subject VARCHAR(255) NOT NULL CHECK (length(btrim(actor_subject)) > 0),
    proof_reference VARCHAR(512),
    CONSTRAINT ck_fulfillment_proof_reference
        CHECK (proof_reference IS NULL OR length(btrim(proof_reference)) > 0)
);

CREATE FUNCTION processing.reject_fulfillment_completion_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Fulfillment completion records are immutable';
END;
$$;

CREATE TRIGGER trg_fulfillment_completion_immutable
BEFORE UPDATE OR DELETE ON processing.fulfillment_completion
FOR EACH ROW EXECUTE FUNCTION processing.reject_fulfillment_completion_mutation();
