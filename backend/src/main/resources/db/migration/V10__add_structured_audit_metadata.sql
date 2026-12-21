-- Preserve existing audit details while adding a typed JSONB payload for new events.
ALTER TABLE audit.audit_record
    ADD COLUMN metadata JSONB NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE audit.audit_record
    ADD CONSTRAINT ck_audit_record_metadata_object
    CHECK (jsonb_typeof(metadata) = 'object');
