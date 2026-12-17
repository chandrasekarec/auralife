ALTER TABLE auralife.audit_logs
    DROP CONSTRAINT IF EXISTS audit_logs_action_type_check;

ALTER TABLE auralife.audit_logs
    ADD CONSTRAINT audit_logs_action_type_check
    CHECK (action_type IN (
        'CREATE', 'UPDATE', 'DELETE', 'STATUS_CHANGE', 'APPROVE', 'REJECT',
        'ASSIGN', 'UNASSIGN', 'SUBMIT', 'LOCK', 'UNLOCK', 'LOGIN', 'LOGOUT',
        'EXPORT', 'VIEW'
    ));

ALTER TABLE auralife.audit_logs
    ALTER COLUMN ip_address TYPE varchar(45) USING host(ip_address);

CREATE INDEX IF NOT EXISTS ix_audit_logs_module_created
    ON auralife.audit_logs(resource_type, created_at DESC);
