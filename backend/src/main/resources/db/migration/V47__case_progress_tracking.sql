ALTER TABLE auralife.case_notes
    ADD COLUMN IF NOT EXISTS entry_type varchar(32) NOT NULL DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS recorded_at timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS progress_payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS version_group_id uuid NOT NULL DEFAULT gen_random_uuid(),
    ADD COLUMN IF NOT EXISTS version_number integer NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS previous_version_id uuid REFERENCES auralife.case_notes(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS is_current boolean NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS correction_reason varchar(500),
    ADD COLUMN IF NOT EXISTS approval_status varchar(32) NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN IF NOT EXISTS approval_submission_id uuid REFERENCES auralife.approval_submissions(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS approval_version integer,
    ADD COLUMN IF NOT EXISTS approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at timestamptz;

UPDATE auralife.case_notes
SET entry_type = CASE
        WHEN note_type = 'CUSTOMER_FEEDBACK' THEN 'CUSTOMER_FEEDBACK'
        WHEN note_type = 'OBSERVATION' THEN 'OBSERVATION'
        ELSE 'GENERAL'
    END,
    recorded_at = created_at,
    version_number = 1,
    is_current = true,
    approval_status = 'DRAFT'
WHERE entry_type = 'GENERAL'
  AND version_number = 1;

ALTER TABLE auralife.case_notes
    ADD CONSTRAINT ck_case_notes_entry_type CHECK (
        entry_type IN ('BASELINE','SESSION_UPDATE','OBSERVATION','CUSTOMER_FEEDBACK','GENERAL')
    ),
    ADD CONSTRAINT ck_case_notes_version_number CHECK (version_number > 0),
    ADD CONSTRAINT ck_case_notes_approval_status CHECK (
        approval_status IN ('DRAFT','PENDING_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED',
            'APPROVED','REJECTED','WITHDRAWN','CANCELLED')
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_case_notes_version
    ON auralife.case_notes(version_group_id, version_number);

CREATE UNIQUE INDEX IF NOT EXISTS uq_case_notes_current_baseline
    ON auralife.case_notes(case_episode_id)
    WHERE entry_type = 'BASELINE' AND is_current = true;

CREATE UNIQUE INDEX IF NOT EXISTS uq_case_notes_current_session
    ON auralife.case_notes(case_episode_id, therapy_session_id)
    WHERE entry_type = 'SESSION_UPDATE' AND is_current = true
      AND therapy_session_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_case_notes_progress_current
    ON auralife.case_notes(case_episode_id, entry_type, recorded_at DESC)
    WHERE is_current = true;

CREATE INDEX IF NOT EXISTS ix_case_notes_progress_approval
    ON auralife.case_notes(case_episode_id, approval_status, recorded_at DESC)
    WHERE is_current = true;

CREATE OR REPLACE FUNCTION auralife.validate_case_note_session()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.therapy_session_id IS NOT NULL AND NOT EXISTS (
        SELECT 1
        FROM auralife.therapy_sessions ts
        WHERE ts.id = NEW.therapy_session_id
          AND ts.case_episode_id = NEW.case_episode_id
    ) THEN
        RAISE EXCEPTION 'Session % does not belong to case %',
            NEW.therapy_session_id, NEW.case_episode_id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_validate_case_note_session ON auralife.case_notes;
CREATE TRIGGER trg_validate_case_note_session
BEFORE INSERT OR UPDATE OF case_episode_id, therapy_session_id
ON auralife.case_notes
FOR EACH ROW
EXECUTE FUNCTION auralife.validate_case_note_session();

INSERT INTO auralife.case_notes(
    case_episode_id, author_id, note_type, content, entry_type, recorded_at,
    progress_payload, version_group_id, version_number, is_current, approval_status,
    shared_with_customer, session_observation
)
SELECT ce.id, ce.created_by, 'PROGRESS',
       'Initial baseline assessment created from existing case information.',
       'BASELINE', ce.created_at,
       jsonb_build_object(
           'primaryConcern', COALESCE(ce.primary_wellness_concern, ce.primary_ailment, ''),
           'assessmentMethodology', 'Existing case information',
           'assessedBy', ce.created_by,
           'measurements', '[]'::jsonb
       ),
       ce.id, 1, true, 'DRAFT', false, false
FROM auralife.case_episodes ce
WHERE NOT EXISTS (
    SELECT 1
    FROM auralife.case_notes cn
    WHERE cn.case_episode_id = ce.id
      AND cn.entry_type = 'BASELINE'
);

UPDATE auralife.approval_policies
SET downstream_action = 'MARK_CASE_NOTE_APPROVED',
    updated_at = now()
WHERE record_type = 'CASE_NOTE'
  AND action IN (
      'PROGRESS_CHART_UPDATE',
      'PRACTITIONER_OBSERVATION',
      'CUSTOMER_WELLNESS_REPORT'
  );
