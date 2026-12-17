ALTER TABLE auralife.report_history
    ADD COLUMN IF NOT EXISTS record_count bigint NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS auralife.export_configs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    name varchar(120) NOT NULL,
    category varchar(80) NOT NULL,
    columns text[] NOT NULL,
    filters jsonb NOT NULL DEFAULT '{}'::jsonb,
    group_by varchar(80),
    sort_by varchar(80),
    export_format varchar(10) NOT NULL
        CHECK (export_format IN ('CSV', 'EXCEL', 'PDF')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (created_by, name),
    CHECK (cardinality(columns) BETWEEN 1 AND 100)
);

CREATE INDEX IF NOT EXISTS ix_export_configs_created_by
    ON auralife.export_configs(created_by, updated_at DESC);
