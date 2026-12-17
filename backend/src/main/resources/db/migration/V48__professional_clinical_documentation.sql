CREATE TABLE IF NOT EXISTS auralife.clinical_documentation_records (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    entry_type varchar(32) NOT NULL CHECK (
        entry_type IN ('INITIAL_ASSESSMENT', 'SESSION_NOTE', 'PROGRESS_SUMMARY')
    ),
    status varchar(32) NOT NULL DEFAULT 'DRAFT' CHECK (
        status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED')
    ),
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    version_group_id uuid NOT NULL DEFAULT gen_random_uuid(),
    version_number integer NOT NULL DEFAULT 1 CHECK (version_number > 0),
    previous_version_id uuid REFERENCES auralife.clinical_documentation_records(id) ON DELETE RESTRICT,
    is_current boolean NOT NULL DEFAULT true,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_clinical_documentation_case_current
    ON auralife.clinical_documentation_records(case_episode_id, entry_type)
    WHERE is_current = true AND entry_type IN ('INITIAL_ASSESSMENT', 'PROGRESS_SUMMARY');

CREATE UNIQUE INDEX IF NOT EXISTS uq_clinical_documentation_session_current
    ON auralife.clinical_documentation_records(case_episode_id, therapy_session_id)
    WHERE is_current = true AND entry_type = 'SESSION_NOTE'
      AND therapy_session_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_clinical_documentation_case
    ON auralife.clinical_documentation_records(case_episode_id, entry_type, created_at DESC);

CREATE OR REPLACE FUNCTION auralife.validate_clinical_documentation_session()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.entry_type = 'SESSION_NOTE' THEN
        IF NEW.therapy_session_id IS NULL OR NOT EXISTS (
            SELECT 1
            FROM auralife.therapy_sessions ts
            WHERE ts.id = NEW.therapy_session_id
              AND ts.case_episode_id = NEW.case_episode_id
        ) THEN
            RAISE EXCEPTION 'Session note session does not belong to the case';
        END IF;
    ELSIF NEW.therapy_session_id IS NOT NULL THEN
        RAISE EXCEPTION 'Only session notes may reference a therapy session';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_validate_clinical_documentation_session
    ON auralife.clinical_documentation_records;
CREATE TRIGGER trg_validate_clinical_documentation_session
BEFORE INSERT OR UPDATE OF case_episode_id, therapy_session_id, entry_type
ON auralife.clinical_documentation_records
FOR EACH ROW
EXECUTE FUNCTION auralife.validate_clinical_documentation_session();

CREATE TABLE IF NOT EXISTS auralife.clinical_voice_recordings (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    recorded_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    language varchar(8) NOT NULL CHECK (language IN ('EN', 'TA', 'HI')),
    audio_data bytea NOT NULL,
    audio_content_type varchar(80) NOT NULL,
    consent_accepted boolean NOT NULL DEFAULT true,
    retention_until timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_clinical_voice_retention
    ON auralife.clinical_voice_recordings(retention_until);

INSERT INTO auralife.practice_settings(key, value)
VALUES ('clinical_voice_retention_days', '30')
ON CONFLICT (key) DO NOTHING;
