ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS healing_purpose varchar(500),
    ADD COLUMN IF NOT EXISTS preferred_time_slot varchar(80),
    ADD COLUMN IF NOT EXISTS client_photo_url text,
    ADD COLUMN IF NOT EXISTS case_episode_id uuid;

ALTER TABLE auralife.healing_plans
    ADD COLUMN IF NOT EXISTS case_episode_id uuid,
    ADD COLUMN IF NOT EXISTS lifecycle_stage varchar(24) NOT NULL DEFAULT 'INITIAL',
    ADD COLUMN IF NOT EXISTS active_session_count smallint NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS maintenance_plan varchar(8);

CREATE TABLE IF NOT EXISTS auralife.practice_settings (
    key varchar(80) PRIMARY KEY,
    value text NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO auralife.practice_settings (key, value)
VALUES ('active_session_rate', '300'), ('maintenance_session_rate', '250')
ON CONFLICT (key) DO NOTHING;

CREATE TABLE IF NOT EXISTS auralife.holiday_dates (
    holiday_date date PRIMARY KEY,
    reason varchar(160),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.case_episodes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_ref varchar(40) NOT NULL UNIQUE,
    healer_id uuid REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    reviewer_name varchar(160),
    complexity_tag varchar(32) NOT NULL DEFAULT 'SIMPLE_PHYSICAL',
    primary_ailment varchar(160),
    diagnosed_condition varchar(160),
    condition_duration varchar(160),
    safety_flags jsonb NOT NULL DEFAULT '{}'::jsonb,
    consent_accepted boolean NOT NULL DEFAULT false,
    consent_accepted_at timestamptz,
    consent_signature text,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'COMPLETED', 'MAINTENANCE', 'ARCHIVED')),
    start_date date NOT NULL DEFAULT current_date,
    completion_date date,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_case_episodes_customer
    ON auralife.case_episodes(customer_id, status, start_date DESC);

CREATE TABLE IF NOT EXISTS auralife.clinical_session_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    logged_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    session_number smallint NOT NULL CHECK (session_number > 0 AND session_number <= 18),
    energy_conditions jsonb NOT NULL DEFAULT '{}'::jsonb,
    before_scanning jsonb NOT NULL DEFAULT '{}'::jsonb,
    after_scanning jsonb NOT NULL DEFAULT '{}'::jsonb,
    protocol jsonb NOT NULL DEFAULT '{}'::jsonb,
    crystal_tools jsonb NOT NULL DEFAULT '{}'::jsonb,
    shielding_notes text,
    client_homework text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (case_episode_id, session_number)
);

CREATE TABLE IF NOT EXISTS auralife.voice_feedback (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    checkpoint_session integer,
    language varchar(8) NOT NULL CHECK (language IN ('EN', 'TA', 'HI')),
    transcript_original text,
    transcript_english text,
    transcript_tamil text,
    discomfort_scores jsonb NOT NULL DEFAULT '{}'::jsonb,
    discomfort_average numeric(4, 1),
    submitted_at timestamptz NOT NULL DEFAULT now()
);
