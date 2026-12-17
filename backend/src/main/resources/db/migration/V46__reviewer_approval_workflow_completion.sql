ALTER TABLE auralife.approval_submissions
    ADD COLUMN IF NOT EXISTS previous_submission_id uuid
        REFERENCES auralife.approval_submissions(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS superseded_by_submission_id uuid
        REFERENCES auralife.approval_submissions(id) ON DELETE RESTRICT;

ALTER TABLE auralife.approval_submissions
    ALTER COLUMN submitted_at DROP NOT NULL;

DROP INDEX IF EXISTS auralife.uq_approval_active_record;
CREATE UNIQUE INDEX uq_approval_active_record
    ON auralife.approval_submissions(record_type, action, record_id)
    WHERE status IN (
        'DRAFT','SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED'
    );

CREATE INDEX IF NOT EXISTS ix_approval_submissions_record_type_status
    ON auralife.approval_submissions(record_type, status, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_approval_submissions_case_status
    ON auralife.approval_submissions(case_episode_id, status, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_approval_submissions_reviewer_status
    ON auralife.approval_submissions(current_assigned_reviewer, status, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_approval_submissions_version_link
    ON auralife.approval_submissions(previous_submission_id, superseded_by_submission_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_approval_level_reviewer
    ON auralife.approval_levels(submission_id, level_number, reviewer_id)
    WHERE reviewer_id IS NOT NULL;

ALTER TABLE auralife.approval_history
    DROP CONSTRAINT IF EXISTS approval_history_action_check;
ALTER TABLE auralife.approval_history
    ADD CONSTRAINT approval_history_action_check CHECK (action IN (
        'DRAFT_CREATED','SUBMITTED','RESUBMITTED','STARTED_REVIEW','APPROVED','REJECTED',
        'CHANGES_REQUESTED','REASSIGNED','WITHDRAWN','CANCELLED','SUPERSEDED'
    ));

INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES
    ('CASE_EPISODE', 'INITIAL_CASE_ASSESSMENT', 1, true, 48, false, NULL, true),
    ('CASE_EPISODE', 'CASE_HISTORY_UPDATE', 1, true, 48, false, NULL, true),
    ('CASE_EPISODE', 'CASE_CLOSURE_RECOMMENDATION', 1, true, 48, false, NULL, true),
    ('CASE_NOTE', 'PROGRESS_CHART_UPDATE', 1, true, 48, false, NULL, true),
    ('CASE_NOTE', 'PRACTITIONER_OBSERVATION', 1, true, 48, false, NULL, true),
    ('CASE_NOTE', 'CUSTOMER_WELLNESS_REPORT', 1, true, 48, false, NULL, true),
    ('CASE_DOCUMENT', 'BEFORE_AFTER_DOCUMENTATION', 1, true, 48, false,
        'MARK_CASE_DOCUMENT_APPROVED', true),
    ('OTHER', 'CONFIGURABLE_SUBMISSION', 1, true, 48, false, NULL, true)
ON CONFLICT (record_type, action) DO NOTHING;

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals, sequential
)
SELECT p.id, 1, 'LEAD_PRACTITIONER', 1, 1, true
FROM auralife.approval_policies p
WHERE (p.record_type, p.action) IN (
    ('CASE_EPISODE', 'INITIAL_CASE_ASSESSMENT'),
    ('CASE_EPISODE', 'CASE_HISTORY_UPDATE'),
    ('CASE_EPISODE', 'CASE_CLOSURE_RECOMMENDATION'),
    ('CASE_NOTE', 'PROGRESS_CHART_UPDATE'),
    ('CASE_NOTE', 'PRACTITIONER_OBSERVATION'),
    ('CASE_NOTE', 'CUSTOMER_WELLNESS_REPORT'),
    ('CASE_DOCUMENT', 'BEFORE_AFTER_DOCUMENTATION'),
    ('OTHER', 'CONFIGURABLE_SUBMISSION')
)
ON CONFLICT (policy_id, level_number) DO NOTHING;
