INSERT INTO auralife.roles (code, display_name)
VALUES ('REVIEWER', 'Reviewer')
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS auralife.approval_policies (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    record_type varchar(64) NOT NULL,
    action varchar(64) NOT NULL,
    required_level_count smallint NOT NULL DEFAULT 1 CHECK (required_level_count > 0),
    all_required boolean NOT NULL DEFAULT true,
    due_hours integer NOT NULL DEFAULT 48 CHECK (due_hours > 0),
    allow_self_approval boolean NOT NULL DEFAULT false,
    downstream_action varchar(64),
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (record_type, action)
);

CREATE TABLE IF NOT EXISTS auralife.approval_policy_levels (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id uuid NOT NULL REFERENCES auralife.approval_policies(id) ON DELETE CASCADE,
    level_number smallint NOT NULL CHECK (level_number > 0),
    required_role varchar(32) NOT NULL,
    required_count smallint NOT NULL DEFAULT 1 CHECK (required_count > 0),
    minimum_approvals smallint NOT NULL DEFAULT 1 CHECK (minimum_approvals > 0),
    sequential boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (policy_id, level_number),
    CHECK (minimum_approvals <= required_count)
);

CREATE TABLE IF NOT EXISTS auralife.approval_submissions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id uuid NOT NULL REFERENCES auralife.approval_policies(id) ON DELETE RESTRICT,
    record_type varchar(64) NOT NULL,
    action varchar(64) NOT NULL,
    record_id uuid NOT NULL,
    customer_id uuid REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    submitted_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    version integer NOT NULL CHECK (version > 0),
    status varchar(32) NOT NULL DEFAULT 'SUBMITTED_FOR_REVIEW'
        CHECK (status IN ('DRAFT','SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED',
            'RESUBMITTED','APPROVED','REJECTED','WITHDRAWN','CANCELLED','SUPERSEDED')),
    priority varchar(16) NOT NULL DEFAULT 'NORMAL'
        CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT')),
    current_level smallint NOT NULL DEFAULT 1 CHECK (current_level > 0),
    current_assigned_reviewer uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    original_payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    due_at timestamptz,
    approved_at timestamptz,
    rejected_at timestamptz,
    withdrawn_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (record_type, action, record_id, version)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_approval_active_record
    ON auralife.approval_submissions(record_type, action, record_id)
    WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED');

CREATE INDEX IF NOT EXISTS ix_approval_submissions_queue
    ON auralife.approval_submissions(status, due_at, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_approval_submissions_submitter
    ON auralife.approval_submissions(submitted_by, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_approval_submissions_customer
    ON auralife.approval_submissions(customer_id, submitted_at DESC);

CREATE TABLE IF NOT EXISTS auralife.approval_levels (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id uuid NOT NULL REFERENCES auralife.approval_submissions(id) ON DELETE CASCADE,
    level_number smallint NOT NULL CHECK (level_number > 0),
    reviewer_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    status varchar(32) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','UNDER_REVIEW','APPROVED','REJECTED','CHANGES_REQUESTED','SKIPPED')),
    comments text,
    fields_requested jsonb NOT NULL DEFAULT '[]'::jsonb,
    review_started_at timestamptz,
    decided_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_approval_levels_submission
    ON auralife.approval_levels(submission_id, level_number, status);
CREATE INDEX IF NOT EXISTS ix_approval_levels_reviewer
    ON auralife.approval_levels(reviewer_id, status, updated_at DESC);

CREATE TABLE IF NOT EXISTS auralife.approval_assignments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id uuid NOT NULL REFERENCES auralife.approval_submissions(id) ON DELETE CASCADE,
    reviewer_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    assigned_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    reason varchar(500),
    assigned_at timestamptz NOT NULL DEFAULT now(),
    unassigned_at timestamptz
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_approval_active_assignment
    ON auralife.approval_assignments(submission_id, reviewer_id)
    WHERE unassigned_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_approval_assignments_reviewer
    ON auralife.approval_assignments(reviewer_id, assigned_at DESC);

CREATE TABLE IF NOT EXISTS auralife.approval_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id uuid NOT NULL REFERENCES auralife.approval_submissions(id) ON DELETE CASCADE,
    actor_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    action varchar(32) NOT NULL
        CHECK (action IN ('SUBMITTED','RESUBMITTED','STARTED_REVIEW','APPROVED','REJECTED',
            'CHANGES_REQUESTED','REASSIGNED','WITHDRAWN','CANCELLED','SUPERSEDED')),
    previous_status varchar(32),
    new_status varchar(32),
    submission_version integer NOT NULL CHECK (submission_version > 0),
    comments text,
    fields_requested jsonb NOT NULL DEFAULT '[]'::jsonb,
    reason varchar(500),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_approval_history_submission
    ON auralife.approval_history(submission_id, created_at DESC);

ALTER TABLE auralife.session_reports
    ADD COLUMN IF NOT EXISTS approval_status varchar(32) NOT NULL DEFAULT 'DRAFT'
        CHECK (approval_status IN ('DRAFT','PENDING_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED',
            'APPROVED','REJECTED','WITHDRAWN','CANCELLED')),
    ADD COLUMN IF NOT EXISTS approval_submission_id uuid,
    ADD COLUMN IF NOT EXISTS approval_version integer,
    ADD COLUMN IF NOT EXISTS approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at timestamptz;

ALTER TABLE auralife.case_documents
    ADD COLUMN IF NOT EXISTS approval_status varchar(32) NOT NULL DEFAULT 'DRAFT'
        CHECK (approval_status IN ('DRAFT','PENDING_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED',
            'APPROVED','REJECTED','WITHDRAWN','CANCELLED')),
    ADD COLUMN IF NOT EXISTS approval_submission_id uuid,
    ADD COLUMN IF NOT EXISTS approval_version integer,
    ADD COLUMN IF NOT EXISTS approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at timestamptz;

ALTER TABLE auralife.notifications
    ADD COLUMN IF NOT EXISTS dedupe_key varchar(160);

CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_dedupe
    ON auralife.notifications(user_id, dedupe_key)
    WHERE dedupe_key IS NOT NULL;

INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES (
    'SESSION_REPORT', 'SUBMIT_FOR_REVIEW', 1, true, 48, false,
    'MARK_SESSION_REPORT_APPROVED', true
) ON CONFLICT (record_type, action) DO NOTHING;

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals, sequential
)
SELECT id, 1, 'LEAD_PRACTITIONER', 1, 1, true
FROM auralife.approval_policies
WHERE record_type='SESSION_REPORT' AND action='SUBMIT_FOR_REVIEW'
ON CONFLICT (policy_id, level_number) DO NOTHING;

INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES (
    'CASE_EPISODE', 'CASE_STATUS_CHANGE', 1, true, 48, false,
    'MARK_CASE_STATUS_APPROVED', true
) ON CONFLICT (record_type, action) DO NOTHING;

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals, sequential
)
SELECT id, 1, 'LEAD_PRACTITIONER', 1, 1, true
FROM auralife.approval_policies
WHERE record_type='CASE_EPISODE' AND action='CASE_STATUS_CHANGE'
ON CONFLICT (policy_id, level_number) DO NOTHING;

INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES (
    'CASE_DOCUMENT', 'UPLOAD_FOR_REVIEW', 1, true, 48, false,
    'MARK_CASE_DOCUMENT_APPROVED', true
) ON CONFLICT (record_type, action) DO NOTHING;

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals, sequential
)
SELECT id, 1, 'LEAD_PRACTITIONER', 1, 1, true
FROM auralife.approval_policies
WHERE record_type='CASE_DOCUMENT' AND action='UPLOAD_FOR_REVIEW'
ON CONFLICT (policy_id, level_number) DO NOTHING;
