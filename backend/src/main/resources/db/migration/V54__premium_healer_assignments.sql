ALTER TABLE auralife.healers
    ADD COLUMN IF NOT EXISTS profile_photo_url varchar(1000),
    ADD COLUMN IF NOT EXISTS professional_designation varchar(160),
    ADD COLUMN IF NOT EXISTS approved_qualifications text[],
    ADD COLUMN IF NOT EXISTS qualifications_verified boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS languages_supported text[],
    ADD COLUMN IF NOT EXISTS session_format varchar(24) NOT NULL DEFAULT 'DISTANCE';

ALTER TABLE auralife.case_assignment_history
    ADD COLUMN IF NOT EXISTS start_date date,
    ADD COLUMN IF NOT EXISTS end_date date,
    ADD COLUMN IF NOT EXISTS status varchar(24) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS assignment_notes text,
    ADD COLUMN IF NOT EXISTS reassigned_from_assignment_id uuid
        REFERENCES auralife.case_assignment_history(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();

UPDATE auralife.case_assignment_history
SET start_date = COALESCE(start_date, assigned_at::date),
    status = CASE
        WHEN unassigned_at IS NOT NULL THEN 'REASSIGNED'
        ELSE 'ACTIVE'
    END
WHERE start_date IS NULL OR status = 'ACTIVE';

ALTER TABLE auralife.case_assignment_history
    DROP CONSTRAINT IF EXISTS case_assignment_history_status_check;

ALTER TABLE auralife.case_assignment_history
    ADD CONSTRAINT case_assignment_history_status_check
    CHECK (status IN ('PENDING', 'ACTIVE', 'COMPLETED', 'REASSIGNED', 'REMOVED'));

CREATE INDEX IF NOT EXISTS ix_case_assignment_history_status
    ON auralife.case_assignment_history(case_episode_id, status, assigned_at DESC);

