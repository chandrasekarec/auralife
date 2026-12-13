ALTER TABLE auralife.healing_plan_sessions DROP CONSTRAINT IF EXISTS healing_plan_sessions_status_check;
ALTER TABLE auralife.healing_plan_sessions
    ADD CONSTRAINT healing_plan_sessions_status_check
    CHECK (status IN ('PENDING', 'SCHEDULED', 'COMPLETED', 'MISSED', 'CANCELLED', 'RESCHEDULED'));

ALTER TABLE auralife.practice_settings
    ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT now();

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS missed_at timestamptz;

CREATE INDEX IF NOT EXISTS ix_case_episodes_active_customer
    ON auralife.case_episodes(customer_id, status)
    WHERE status = 'ACTIVE';
