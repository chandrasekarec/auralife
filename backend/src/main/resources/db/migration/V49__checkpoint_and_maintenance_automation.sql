CREATE TABLE IF NOT EXISTS auralife.checkpoint_rules (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(160) NOT NULL UNIQUE,
    checkpoint_type varchar(32) NOT NULL CHECK (
        checkpoint_type IN ('INITIAL_ASSESSMENT','PROGRESS_REVIEW','MIDWAY_REVIEW',
            'FINAL_REVIEW','FOLLOW_UP_REVIEW')
    ),
    trigger_condition varchar(32) NOT NULL CHECK (
        trigger_condition IN ('SESSION_MILESTONE','PERCENTAGE','BEFORE_CLOSURE',
            'DAYS_AFTER_COMPLETION')
    ),
    session_milestone integer CHECK (session_milestone IS NULL OR session_milestone BETWEEN 1 AND 18),
    session_milestones jsonb NOT NULL DEFAULT '[]'::jsonb,
    completion_percentage integer CHECK (
        completion_percentage IS NULL OR completion_percentage BETWEEN 1 AND 100
    ),
    day_offset integer CHECK (day_offset IS NULL OR day_offset >= 0),
    notification_schedule jsonb NOT NULL DEFAULT '{}'::jsonb,
    mandatory boolean NOT NULL DEFAULT false,
    active boolean NOT NULL DEFAULT true,
    sequence_order integer NOT NULL DEFAULT 0,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.healing_checkpoints (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    rule_id uuid NOT NULL REFERENCES auralife.checkpoint_rules(id) ON DELETE RESTRICT,
    checkpoint_type varchar(32) NOT NULL,
    related_session_number integer CHECK (
        related_session_number IS NULL OR related_session_number BETWEEN 1 AND 18
    ),
    scheduled_date date NOT NULL,
    actual_review_date date,
    customer_feedback text,
    healer_observations text,
    progress_summary text,
    review_status varchar(32) NOT NULL DEFAULT 'SCHEDULED' CHECK (
        review_status IN ('SCHEDULED','PENDING','COMPLETED','OVERDUE','CANCELLED')
    ),
    next_recommended_action text,
    idempotency_key varchar(180) NOT NULL UNIQUE,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_healing_checkpoints_case_rule_session
    ON auralife.healing_checkpoints(case_episode_id, rule_id,
        COALESCE(related_session_number, 0));

CREATE INDEX IF NOT EXISTS ix_healing_checkpoints_due
    ON auralife.healing_checkpoints(review_status, scheduled_date, case_episode_id);

CREATE INDEX IF NOT EXISTS ix_healing_checkpoints_customer
    ON auralife.healing_checkpoints(customer_id, scheduled_date DESC);

CREATE TABLE IF NOT EXISTS auralife.automation_controls (
    key varchar(80) PRIMARY KEY,
    enabled boolean NOT NULL DEFAULT true,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.automation_job_runs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    job_type varchar(80) NOT NULL,
    idempotency_key varchar(180) NOT NULL UNIQUE,
    entity_type varchar(80),
    entity_id uuid,
    status varchar(20) NOT NULL DEFAULT 'RUNNING' CHECK (
        status IN ('RUNNING','SUCCEEDED','FAILED','RETRYING')
    ),
    attempt_count integer NOT NULL DEFAULT 1 CHECK (attempt_count > 0),
    error_message text,
    started_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_automation_job_runs_status
    ON auralife.automation_job_runs(status, started_at DESC);

CREATE TABLE IF NOT EXISTS auralife.maintenance_eligibility_rules (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(160) NOT NULL UNIQUE,
    minimum_completed_sessions integer NOT NULL DEFAULT 7 CHECK (
        minimum_completed_sessions BETWEEN 1 AND 18
    ),
    require_final_review boolean NOT NULL DEFAULT true,
    require_no_outstanding_payment boolean NOT NULL DEFAULT true,
    require_customer_consent boolean NOT NULL DEFAULT true,
    active boolean NOT NULL DEFAULT true,
    sequence_order integer NOT NULL DEFAULT 0,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.maintenance_package_sequence (
    package_type varchar(24) PRIMARY KEY CHECK (
        package_type IN ('4_SESSION','3_SESSION','2_SESSION')
    ),
    sequence_position integer NOT NULL UNIQUE CHECK (sequence_position > 0),
    entitlement_sessions integer NOT NULL CHECK (entitlement_sessions BETWEEN 1 AND 18),
    validity_days integer NOT NULL DEFAULT 90 CHECK (validity_days > 0),
    active boolean NOT NULL DEFAULT true
);

CREATE TABLE IF NOT EXISTS auralife.maintenance_recommendations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    rule_id uuid NOT NULL REFERENCES auralife.maintenance_eligibility_rules(id) ON DELETE RESTRICT,
    eligibility_status varchar(24) NOT NULL CHECK (
        eligibility_status IN ('ELIGIBLE','PENDING_REVIEW','NOT_ELIGIBLE','ALREADY_ACTIVE')
    ),
    recommendation_status varchar(24) NOT NULL DEFAULT 'PENDING' CHECK (
        recommendation_status IN ('PENDING','APPROVED','REJECTED','EXPIRED')
    ),
    reason text,
    reviewed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reviewed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (case_episode_id, rule_id)
);

CREATE TABLE IF NOT EXISTS auralife.maintenance_packages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    recommendation_id uuid REFERENCES auralife.maintenance_recommendations(id) ON DELETE RESTRICT,
    healing_plan_id uuid REFERENCES auralife.healing_plans(id) ON DELETE RESTRICT,
    payment_id uuid REFERENCES auralife.payments(id) ON DELETE RESTRICT,
    package_type varchar(24) NOT NULL CHECK (
        package_type IN ('4_SESSION','3_SESSION','2_SESSION')
    ),
    entitlement_sessions integer NOT NULL CHECK (entitlement_sessions BETWEEN 1 AND 18),
    used_sessions integer NOT NULL DEFAULT 0 CHECK (used_sessions >= 0),
    status varchar(24) NOT NULL DEFAULT 'PENDING_PAYMENT' CHECK (
        status IN ('PENDING_PAYMENT','ACTIVE','EXPIRED','CANCELLED')
    ),
    valid_from timestamptz,
    expires_at timestamptz,
    payment_confirmed_at timestamptz,
    activated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    activated_at timestamptz,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (case_episode_id, package_type)
);

CREATE TABLE IF NOT EXISTS auralife.maintenance_package_sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    package_id uuid NOT NULL REFERENCES auralife.maintenance_packages(id) ON DELETE RESTRICT,
    therapy_session_id uuid NOT NULL REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    session_number integer CHECK (session_number IS NULL OR session_number BETWEEN 1 AND 18),
    used_at timestamptz NOT NULL DEFAULT now(),
    recorded_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    UNIQUE (therapy_session_id)
);

CREATE INDEX IF NOT EXISTS ix_maintenance_packages_case_status
    ON auralife.maintenance_packages(case_episode_id, status, expires_at);

CREATE INDEX IF NOT EXISTS ix_maintenance_recommendations_status
    ON auralife.maintenance_recommendations(recommendation_status, eligibility_status, created_at DESC);

ALTER TABLE auralife.notification_deliveries
    DROP CONSTRAINT IF EXISTS notification_deliveries_channel_check;

ALTER TABLE auralife.notification_deliveries
    ADD CONSTRAINT notification_deliveries_channel_check
    CHECK (channel IN ('EMAIL','WHATSAPP','SMS'));

ALTER TABLE auralife.notification_deliveries
    ADD COLUMN IF NOT EXISTS customer_id uuid REFERENCES auralife.customers(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS entity_type varchar(80),
    ADD COLUMN IF NOT EXISTS entity_id uuid;

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_automation_entity
    ON auralife.notification_deliveries(entity_type, entity_id, created_at DESC);

INSERT INTO auralife.automation_controls(key, enabled)
VALUES ('CHECKPOINT_AUTOMATION', true), ('MAINTENANCE_AUTOMATION', true)
ON CONFLICT (key) DO NOTHING;

INSERT INTO auralife.checkpoint_rules(
    name, checkpoint_type, trigger_condition, session_milestone, session_milestones,
    completion_percentage, day_offset, notification_schedule, mandatory,
    active, sequence_order
) VALUES
    ('Day-1 Initial Assessment','INITIAL_ASSESSMENT','SESSION_MILESTONE',1,'[1]'::jsonb,
     NULL,NULL,'{"upcomingDays":[1,3],"overdueDays":[1,3]}'::jsonb,true,true,10),
    ('Periodic Progress Review','PROGRESS_REVIEW','SESSION_MILESTONE',5,'[5,10,15]'::jsonb,
     NULL,NULL,'{"upcomingDays":[1,3],"overdueDays":[1,3]}'::jsonb,false,true,20),
    ('Midway Progress Review','MIDWAY_REVIEW','PERCENTAGE',NULL,'[]'::jsonb,
     50,NULL,'{"upcomingDays":[1,3],"overdueDays":[1,3]}'::jsonb,true,true,30),
    ('Final Session Review','FINAL_REVIEW','BEFORE_CLOSURE',NULL,'[]'::jsonb,
     NULL,NULL,'{"upcomingDays":[1,3],"overdueDays":[1,3]}'::jsonb,true,true,40),
    ('Episode Completion Review','FOLLOW_UP_REVIEW','DAYS_AFTER_COMPLETION',NULL,'[]'::jsonb,
     NULL,30,'{"upcomingDays":[1,3],"overdueDays":[1,3]}'::jsonb,false,true,50)
ON CONFLICT (name) DO NOTHING;

INSERT INTO auralife.maintenance_eligibility_rules(
    name, minimum_completed_sessions, require_final_review,
    require_no_outstanding_payment, require_customer_consent, active, sequence_order
) VALUES (
    'Default Maintenance Eligibility', 7, true, true, true, true, 10
) ON CONFLICT (name) DO NOTHING;

INSERT INTO auralife.maintenance_package_sequence(
    package_type, sequence_position, entitlement_sessions, validity_days, active
) VALUES
    ('4_SESSION',1,4,90,true),
    ('3_SESSION',2,3,90,true),
    ('2_SESSION',3,2,90,true)
ON CONFLICT (package_type) DO NOTHING;
