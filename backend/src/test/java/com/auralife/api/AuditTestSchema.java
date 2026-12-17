package com.auralife.api;

import org.springframework.jdbc.core.JdbcTemplate;

final class AuditTestSchema {
    private AuditTestSchema() {
    }

    static void create(JdbcTemplate jdbc) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS auralife.audit_logs (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                actor_user_id uuid,
                actor_role varchar(32),
                action varchar(100) NOT NULL,
                resource_type varchar(100) NOT NULL,
                resource_id uuid,
                previous_value jsonb,
                new_value jsonb,
                change_reason varchar(1000),
                operation_result varchar(16),
                action_type varchar(24),
                description varchar(500) DEFAULT 'Test audit event',
                request_id varchar(80),
                correlation_id varchar(80),
                ip_address varchar(45),
                user_agent varchar(512),
                metadata jsonb,
                created_at timestamp with time zone NOT NULL DEFAULT now()
            )
            """);
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS actor_role varchar(32)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS previous_value jsonb");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS new_value jsonb");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS change_reason varchar(1000)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS operation_result varchar(16)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS action_type varchar(24)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS description varchar(500) DEFAULT 'Test audit event'");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS request_id varchar(80)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS correlation_id varchar(80)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS ip_address varchar(45)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS user_agent varchar(512)");
        jdbc.execute("ALTER TABLE auralife.audit_logs ADD COLUMN IF NOT EXISTS created_at timestamp with time zone DEFAULT now()");
    }
}
