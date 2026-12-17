ALTER TABLE auralife.voice_feedback
    ADD COLUMN IF NOT EXISTS written_feedback text,
    ADD COLUMN IF NOT EXISTS answers jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS attention_required boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS transcription_consent boolean NOT NULL DEFAULT false;

CREATE TABLE IF NOT EXISTS auralife.voice_feedback_links (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash varchar(64) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE CASCADE,
    therapy_session_id uuid NOT NULL REFERENCES auralife.therapy_sessions(id) ON DELETE CASCADE,
    preferred_language varchar(8) NOT NULL DEFAULT 'EN'
        CHECK (preferred_language IN ('EN','TA','HI')),
    expires_at timestamptz NOT NULL,
    submitted_at timestamptz,
    cancelled_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_voice_feedback_links_customer_session
    ON auralife.voice_feedback_links(customer_id, therapy_session_id, expires_at);

CREATE TABLE IF NOT EXISTS auralife.self_care_recommendations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE CASCADE,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE SET NULL,
    healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    created_by_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    title varchar(160) NOT NULL,
    description text,
    instructions text NOT NULL,
    frequency varchar(40) NOT NULL
        CHECK (frequency IN ('DAILY','WEEKLY','SPECIFIC_WEEKDAYS','CUSTOM')),
    weekdays smallint[] NOT NULL DEFAULT '{}'::smallint[],
    reminder_time time,
    timezone varchar(64) NOT NULL DEFAULT 'Asia/Kolkata',
    start_date date NOT NULL,
    end_date date,
    language varchar(8) NOT NULL DEFAULT 'EN'
        CHECK (language IN ('EN','TA','HI')),
    approval_status varchar(24) NOT NULL DEFAULT 'DRAFT'
        CHECK (approval_status IN ('DRAFT','PENDING','APPROVED','REJECTED','PAUSED')),
    active_status varchar(24) NOT NULL DEFAULT 'ACTIVE'
        CHECK (active_status IN ('ACTIVE','PAUSED','COMPLETED','CANCELLED')),
    approval_comment text,
    approved_by_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_self_care_customer_status
    ON auralife.self_care_recommendations(customer_id, active_status, approval_status);
CREATE INDEX IF NOT EXISTS ix_self_care_schedule
    ON auralife.self_care_recommendations(active_status, approval_status, start_date, end_date);

CREATE TABLE IF NOT EXISTS auralife.self_care_reminder_occurrences (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recommendation_id uuid NOT NULL REFERENCES auralife.self_care_recommendations(id) ON DELETE CASCADE,
    scheduled_at timestamptz NOT NULL,
    idempotency_key varchar(180) NOT NULL UNIQUE,
    notification_id uuid REFERENCES auralife.notification_deliveries(id) ON DELETE SET NULL,
    status varchar(24) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED','SENT','SKIPPED','FAILED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.self_care_completions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recommendation_id uuid NOT NULL REFERENCES auralife.self_care_recommendations(id) ON DELETE CASCADE,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    occurrence_id uuid REFERENCES auralife.self_care_reminder_occurrences(id) ON DELETE SET NULL,
    activity_date date NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'COMPLETED'
        CHECK (status IN ('COMPLETED','SKIPPED','UNABLE')),
    optional_feedback text,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_self_care_completion UNIQUE (recommendation_id, customer_id, activity_date)
);

CREATE INDEX IF NOT EXISTS ix_self_care_completions_customer_date
    ON auralife.self_care_completions(customer_id, activity_date DESC);
