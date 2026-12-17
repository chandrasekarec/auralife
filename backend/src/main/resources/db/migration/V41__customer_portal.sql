CREATE TABLE auralife.customer_support_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    category varchar(24) NOT NULL
        CHECK (category IN ('GENERAL', 'BOOKING', 'PAYMENT', 'PROFILE', 'DOCUMENT')),
    subject varchar(180) NOT NULL,
    message varchar(4000) NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_customer_support_customer_created
    ON auralife.customer_support_requests(customer_id, created_at DESC);
CREATE INDEX ix_customer_support_status_created
    ON auralife.customer_support_requests(status, created_at DESC);

CREATE TABLE auralife.customer_profile_change_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    proposed_changes jsonb NOT NULL,
    reason varchar(1000),
    status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reviewed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reviewed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (jsonb_typeof(proposed_changes) = 'object' AND proposed_changes <> '{}'::jsonb)
);

CREATE INDEX ix_customer_profile_change_customer_created
    ON auralife.customer_profile_change_requests(customer_id, created_at DESC);
CREATE INDEX ix_customer_profile_change_status_created
    ON auralife.customer_profile_change_requests(status, created_at DESC);

CREATE TABLE auralife.customer_portal_feedback (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    language varchar(2) NOT NULL CHECK (language IN ('EN', 'TA', 'HI')),
    message varchar(4000) NOT NULL,
    consent_accepted_at timestamptz NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    CHECK (therapy_session_id IS NULL OR case_episode_id IS NOT NULL)
);

CREATE INDEX ix_customer_portal_feedback_customer_submitted
    ON auralife.customer_portal_feedback(customer_id, submitted_at DESC);
