ALTER TABLE auralife.healing_plans
    DROP CONSTRAINT IF EXISTS uq_healing_plan_customer;
DROP INDEX IF EXISTS auralife.uq_healing_plan_customer;

ALTER TABLE auralife.healers
    ADD COLUMN IF NOT EXISTS lead_practitioner boolean NOT NULL DEFAULT false;

CREATE UNIQUE INDEX IF NOT EXISTS uq_active_lead_practitioner
    ON auralife.healers(lead_practitioner)
    WHERE lead_practitioner = true;

ALTER TABLE auralife.healing_plans
    ADD COLUMN IF NOT EXISTS total_paid numeric(12,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS outstanding_balance numeric(12,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS package_total numeric(12,2);

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS reassigned_at timestamptz,
    ADD COLUMN IF NOT EXISTS reassigned_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reassignment_reason varchar(500);

CREATE INDEX IF NOT EXISTS ix_appointments_reassigned
    ON auralife.appointments(reassigned_at)
    WHERE reassigned_at IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_payments_healing_plan_status
    ON auralife.payments(healing_plan_id, status, paid_at);
