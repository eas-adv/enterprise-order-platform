-- Row-level UPDATE/DELETE are rejected by the V2 trigger. TRUNCATE is a
-- statement operation and requires its own trigger to preserve append-only history.
CREATE TRIGGER trg_audit_record_no_truncate
BEFORE TRUNCATE ON audit.audit_record
FOR EACH STATEMENT
EXECUTE FUNCTION audit.reject_audit_mutation();
