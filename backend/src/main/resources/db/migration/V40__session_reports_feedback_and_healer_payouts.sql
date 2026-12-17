-- Session reports extend existing therapy sessions. They do not create sessions.
ALTER TABLE auralife.case_episodes DROP CONSTRAINT IF EXISTS case_episodes_status_check;
ALTER TABLE auralife.case_episodes ADD CONSTRAINT case_episodes_status_check
    CHECK (status IN ('DRAFT','PENDING_REVIEW','APPROVED','ACTIVE','ON_HOLD','COMPLETED','CLOSED','REOPENED','CANCELLED','MAINTENANCE','ARCHIVED'));

CREATE TABLE IF NOT EXISTS auralife.session_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    therapy_session_id uuid NOT NULL UNIQUE REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    objectives text,
    healer_observations text,
    activities_performed text,
    customer_feedback text,
    outcome text,
    follow_up_recommendations text,
    next_session_at timestamptz,
    submitted_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    submitted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_session_reports_submitted
    ON auralife.session_reports(submitted_at DESC);

-- Preserve the original customer voice recording separately from its transcription.
ALTER TABLE auralife.voice_feedback
    ADD COLUMN IF NOT EXISTS customer_id uuid REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS healer_id uuid REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS audio_data bytea,
    ADD COLUMN IF NOT EXISTS audio_content_type varchar(80),
    ADD COLUMN IF NOT EXISTS audio_size_bytes bigint,
    ADD COLUMN IF NOT EXISTS transcription_status varchar(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS transcription_error text,
    ADD COLUMN IF NOT EXISTS transcript_corrected text,
    ADD COLUMN IF NOT EXISTS feedback_status varchar(20) NOT NULL DEFAULT 'SUBMITTED',
    ADD COLUMN IF NOT EXISTS consent_accepted_at timestamptz,
    ADD COLUMN IF NOT EXISTS idempotency_key varchar(80),
    ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();

ALTER TABLE auralife.voice_feedback
    ADD CONSTRAINT voice_feedback_transcription_status_check
        CHECK (transcription_status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED')),
    ADD CONSTRAINT voice_feedback_size_check
        CHECK (audio_size_bytes IS NULL OR audio_size_bytes BETWEEN 1 AND 8388608);

UPDATE auralife.voice_feedback vf
SET customer_id = ce.customer_id
FROM auralife.case_episodes ce
WHERE ce.id = vf.case_episode_id AND vf.customer_id IS NULL;
UPDATE auralife.voice_feedback vf
SET appointment_id = ts.appointment_id
FROM auralife.therapy_sessions ts
WHERE ts.id = vf.therapy_session_id AND vf.appointment_id IS NULL;
UPDATE auralife.voice_feedback vf
SET healer_id = a.healer_id
FROM auralife.appointments a
WHERE a.id = vf.appointment_id AND vf.healer_id IS NULL;

CREATE INDEX IF NOT EXISTS ix_voice_feedback_customer_submitted
    ON auralife.voice_feedback(customer_id, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_voice_feedback_healer_submitted
    ON auralife.voice_feedback(healer_id, submitted_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS uq_voice_feedback_idempotency
    ON auralife.voice_feedback(idempotency_key) WHERE idempotency_key IS NOT NULL;

-- Trial details attach to the existing appointment and retain the paid-booking workflow.
ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS trial_primary_concern text,
    ADD COLUMN IF NOT EXISTS trial_special_instructions text,
    ADD COLUMN IF NOT EXISTS trial_duration_minutes smallint,
    ADD COLUMN IF NOT EXISTS trial_override_reason varchar(500),
    ADD COLUMN IF NOT EXISTS trial_language varchar(32);

ALTER TABLE auralife.appointments DROP CONSTRAINT IF EXISTS appointments_booking_type_check;
ALTER TABLE auralife.appointments ADD CONSTRAINT appointments_booking_type_check
    CHECK (booking_type IN ('FREE_SAMPLE', 'PAID', 'THURSDAY_CAMP', 'FREE_TRIAL'));
INSERT INTO auralife.practice_settings(key, value)
VALUES ('free_trial_duration_minutes', '30')
ON CONFLICT (key) DO NOTHING;

CREATE TABLE IF NOT EXISTS auralife.free_trial_eligibility_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    appointment_id uuid NOT NULL UNIQUE REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    eligibility_override boolean NOT NULL DEFAULT false,
    override_reason varchar(500),
    recorded_at timestamptz NOT NULL DEFAULT now(),
    CHECK (NOT eligibility_override OR length(trim(override_reason)) > 0)
);
CREATE INDEX IF NOT EXISTS ix_trial_eligibility_customer
    ON auralife.free_trial_eligibility_history(customer_id, recorded_at DESC);

-- Compensation history is date-effective. Payout line snapshots prevent later rate changes from
-- silently changing approved amounts.
CREATE TABLE IF NOT EXISTS auralife.healer_compensation_rates (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    compensation_model varchar(32) NOT NULL,
    session_type varchar(20),
    rate_amount numeric(12,2) NOT NULL CHECK (rate_amount >= 0),
    effective_from date NOT NULL,
    effective_to date,
    active boolean NOT NULL DEFAULT true,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CHECK (compensation_model IN ('FIXED', 'DISTANCE', 'IN_PERSON', 'PACKAGE', 'CUSTOM'))
);
CREATE INDEX IF NOT EXISTS ix_compensation_rates_healer_date
    ON auralife.healer_compensation_rates(healer_id, effective_from DESC) WHERE active;

CREATE TABLE IF NOT EXISTS auralife.healer_payouts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payout_ref varchar(32) NOT NULL UNIQUE DEFAULT ('PAY-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12))),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    period_start date NOT NULL,
    period_end date NOT NULL,
    gross_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (gross_amount >= 0),
    adjustments numeric(12,2) NOT NULL DEFAULT 0,
    deductions numeric(12,2) NOT NULL DEFAULT 0 CHECK (deductions >= 0),
    net_amount numeric(12,2) NOT NULL DEFAULT 0,
    status varchar(24) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PROCESSING', 'PAID', 'REJECTED', 'ON_HOLD')),
    payment_date date,
    payment_reference varchar(160),
    generated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (period_end >= period_start)
);
CREATE INDEX IF NOT EXISTS ix_healer_payouts_healer_period
    ON auralife.healer_payouts(healer_id, period_start DESC);

CREATE TABLE IF NOT EXISTS auralife.healer_payout_lines (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payout_id uuid NOT NULL REFERENCES auralife.healer_payouts(id) ON DELETE RESTRICT,
    therapy_session_id uuid NOT NULL REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    compensation_rate_id uuid NOT NULL REFERENCES auralife.healer_compensation_rates(id) ON DELETE RESTRICT,
    session_date date NOT NULL,
    session_type varchar(20) NOT NULL,
    rate_amount numeric(12,2) NOT NULL CHECK (rate_amount >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (therapy_session_id)
);

CREATE TABLE IF NOT EXISTS auralife.healer_payout_adjustments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payout_id uuid NOT NULL REFERENCES auralife.healer_payouts(id) ON DELETE RESTRICT,
    amount numeric(12,2) NOT NULL,
    adjustment_type varchar(24) NOT NULL CHECK (adjustment_type IN ('BONUS', 'INCENTIVE', 'ADJUSTMENT', 'REVERSAL', 'CORRECTION')),
    reason varchar(500) NOT NULL,
    notes text,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.healer_payout_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payout_id uuid NOT NULL REFERENCES auralife.healer_payouts(id) ON DELETE RESTRICT,
    from_status varchar(24),
    to_status varchar(24) NOT NULL,
    actor_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reason varchar(500),
    created_at timestamptz NOT NULL DEFAULT now()
);
