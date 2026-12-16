CREATE TABLE customers.customer_profile (
 id UUID PRIMARY KEY, customer_type VARCHAR(20) NOT NULL, full_name VARCHAR(200),
 legal_name VARCHAR(200), trade_name VARCHAR(200), tax_identifier VARCHAR(14) NOT NULL,
 email VARCHAR(254) NOT NULL, phone VARCHAR(30) NOT NULL, status VARCHAR(10) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 CONSTRAINT uq_customer_tax_identifier UNIQUE (tax_identifier),
 CONSTRAINT ck_customer_type CHECK (customer_type IN ('INDIVIDUAL','LEGAL_ENTITY')),
 CONSTRAINT ck_customer_status CHECK (status IN ('ACTIVE','INACTIVE')),
 CONSTRAINT ck_customer_profile_shape CHECK (
  (customer_type='INDIVIDUAL' AND full_name IS NOT NULL AND legal_name IS NULL AND trade_name IS NULL)
  OR (customer_type='LEGAL_ENTITY' AND full_name IS NULL AND legal_name IS NOT NULL)
 )
);
CREATE TABLE identity.customer_identity_link (
 issuer VARCHAR(512) NOT NULL, subject VARCHAR(255) NOT NULL, customer_id UUID NOT NULL,
 created_at TIMESTAMPTZ NOT NULL,
 CONSTRAINT pk_customer_identity_link PRIMARY KEY (issuer,subject),
 CONSTRAINT uq_customer_identity_link_customer UNIQUE (customer_id),
 CONSTRAINT fk_customer_identity_link_customer FOREIGN KEY (customer_id)
  REFERENCES customers.customer_profile(id)
);
CREATE INDEX ix_customer_identity_link_customer ON identity.customer_identity_link(customer_id);
CREATE TABLE audit.audit_record (
 id UUID PRIMARY KEY, actor_issuer VARCHAR(512) NOT NULL, actor_subject VARCHAR(255) NOT NULL,
 action VARCHAR(80) NOT NULL, aggregate_type VARCHAR(80) NOT NULL, aggregate_id UUID NOT NULL,
 occurred_at TIMESTAMPTZ NOT NULL, details VARCHAR(1000) NOT NULL
);
CREATE INDEX ix_audit_record_aggregate ON audit.audit_record(aggregate_type,aggregate_id,occurred_at);
CREATE FUNCTION audit.reject_audit_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Audit records are append-only';
END;
$$;
CREATE TRIGGER trg_audit_record_append_only
BEFORE UPDATE OR DELETE ON audit.audit_record
FOR EACH ROW EXECUTE FUNCTION audit.reject_audit_mutation();
