ALTER TABLE auralife.voice_feedback
    ADD COLUMN submitted_by_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN submitted_by_role varchar(24) NOT NULL DEFAULT 'CUSTOMER',
    ADD COLUMN recording_duration_seconds smallint,
    ADD COLUMN transcription_attempts smallint NOT NULL DEFAULT 0,
    ADD COLUMN transcription_next_attempt_at timestamptz,
    ADD COLUMN transcription_claim_token uuid,
    ADD COLUMN audio_retention_expired_at timestamptz,
    ADD COLUMN deleted_at timestamptz,
    ADD COLUMN deleted_by_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL;

UPDATE auralife.voice_feedback vf
SET submitted_by_user_id = c.user_id
FROM auralife.customers c
WHERE c.id = vf.customer_id AND vf.submitted_by_user_id IS NULL;

ALTER TABLE auralife.voice_feedback
    ADD CONSTRAINT voice_feedback_submitter_role_check
        CHECK (submitted_by_role IN ('CUSTOMER', 'HEALER', 'LEAD_PRACTITIONER')),
    ADD CONSTRAINT voice_feedback_duration_check
        CHECK (recording_duration_seconds IS NULL OR recording_duration_seconds BETWEEN 1 AND 600),
    ADD CONSTRAINT voice_feedback_attempts_check
        CHECK (transcription_attempts BETWEEN 0 AND 3),
    ADD CONSTRAINT voice_feedback_feedback_status_check
        CHECK (feedback_status IN ('SUBMITTED', 'DELETED'));

UPDATE auralife.voice_feedback
SET transcription_next_attempt_at = now()
WHERE transcription_status = 'PENDING' AND transcription_next_attempt_at IS NULL;

CREATE INDEX ix_voice_feedback_transcription_queue
    ON auralife.voice_feedback(transcription_next_attempt_at, submitted_at)
    WHERE transcription_status = 'PENDING' AND audio_data IS NOT NULL;
CREATE INDEX ix_voice_feedback_submitter
    ON auralife.voice_feedback(submitted_by_user_id, submitted_at DESC);
CREATE INDEX ix_voice_feedback_visible
    ON auralife.voice_feedback(feedback_status, submitted_at DESC);

CREATE FUNCTION auralife.protect_voice_feedback_audio()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.audio_data IS DISTINCT FROM OLD.audio_data
       AND NOT (
           OLD.audio_data IS NOT NULL
           AND NEW.audio_data IS NULL
           AND NEW.audio_retention_expired_at IS NOT NULL
       ) THEN
        RAISE EXCEPTION 'Original voice feedback audio is immutable';
    END IF;
    IF NEW.audio_content_type IS DISTINCT FROM OLD.audio_content_type
       AND NOT (
           OLD.audio_content_type IS NOT NULL
           AND NEW.audio_content_type IS NULL
           AND NEW.audio_retention_expired_at IS NOT NULL
       ) THEN
        RAISE EXCEPTION 'Original voice feedback media type is immutable';
    END IF;
    IF NEW.audio_size_bytes IS DISTINCT FROM OLD.audio_size_bytes THEN
        RAISE EXCEPTION 'Original voice feedback size is immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_voice_feedback_audio_immutable
    BEFORE UPDATE ON auralife.voice_feedback
    FOR EACH ROW EXECUTE FUNCTION auralife.protect_voice_feedback_audio();

INSERT INTO auralife.practice_settings(key, value)
VALUES ('voice_feedback_audio_retention_days', '0')
ON CONFLICT (key) DO NOTHING;
