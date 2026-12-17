CREATE TABLE IF NOT EXISTS auralife.report_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_key varchar(80) NOT NULL,
    category varchar(40) NOT NULL,
    title varchar(255) NOT NULL,
    generated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    actor_role varchar(32) NOT NULL,
    filters jsonb NOT NULL DEFAULT '{}'::jsonb,
    export_format varchar(10) NOT NULL
        CHECK (export_format IN ('CSV', 'EXCEL', 'PDF')),
    status varchar(20) NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('QUEUED', 'RUNNING', 'READY', 'FAILED', 'EXPIRED')),
    file_name varchar(255),
    media_type varchar(120),
    file_data bytea,
    file_size_bytes bigint,
    error_message text,
    created_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '30 days'),
    CHECK (status <> 'READY' OR (file_data IS NOT NULL AND file_name IS NOT NULL)),
    CHECK (status <> 'FAILED' OR error_message IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS ix_report_history_actor_created
    ON auralife.report_history(generated_by, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_report_history_status_expires
    ON auralife.report_history(status, expires_at);

CREATE TABLE IF NOT EXISTS auralife.report_schedules (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    report_key varchar(80) NOT NULL,
    category varchar(40) NOT NULL,
    title varchar(255) NOT NULL,
    frequency varchar(20) NOT NULL
        CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY', 'QUARTERLY', 'ANNUAL')),
    enabled boolean NOT NULL DEFAULT true,
    filters jsonb NOT NULL DEFAULT '{}'::jsonb,
    export_format varchar(10) NOT NULL
        CHECK (export_format IN ('CSV', 'EXCEL', 'PDF')),
    recipient_emails text[] NOT NULL,
    next_run_at timestamptz NOT NULL,
    last_run_at timestamptz,
    last_status varchar(20)
        CHECK (last_status IS NULL OR last_status IN ('SUCCESS', 'FAILED')),
    last_error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (cardinality(recipient_emails) BETWEEN 1 AND 20)
);

CREATE INDEX IF NOT EXISTS ix_report_schedules_due
    ON auralife.report_schedules(enabled, next_run_at);

CREATE TABLE IF NOT EXISTS auralife.report_schedule_deliveries (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    schedule_id uuid NOT NULL REFERENCES auralife.report_schedules(id) ON DELETE CASCADE,
    history_id uuid REFERENCES auralife.report_history(id) ON DELETE SET NULL,
    recipient_email varchar(254) NOT NULL,
    status varchar(20) NOT NULL
        CHECK (status IN ('QUEUED', 'SENT', 'FAILED')),
    sent_at timestamptz,
    error_message text,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_report_schedule_deliveries_schedule_created
    ON auralife.report_schedule_deliveries(schedule_id, created_at DESC);
