ALTER TABLE auralife.voice_feedback
    ADD COLUMN correction_version integer NOT NULL DEFAULT 0
        CHECK (correction_version >= 0);

ALTER TABLE auralife.customer_portal_feedback
    ADD COLUMN corrected_message text,
    ADD COLUMN correction_version integer NOT NULL DEFAULT 0
        CHECK (correction_version >= 0),
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();

CREATE TABLE auralife.feedback_correction_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    feedback_type varchar(8) NOT NULL CHECK (feedback_type IN ('VOICE', 'TEXT')),
    voice_feedback_id uuid REFERENCES auralife.voice_feedback(id) ON DELETE RESTRICT,
    customer_portal_feedback_id uuid REFERENCES auralife.customer_portal_feedback(id) ON DELETE RESTRICT,
    original_content text NOT NULL,
    previous_corrected_content text,
    new_corrected_content text NOT NULL,
    reason varchar(1000) NOT NULL CHECK (length(trim(reason)) > 0),
    corrected_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    corrected_at timestamptz NOT NULL DEFAULT now(),
    version integer NOT NULL CHECK (version > 0),
    CHECK (
        (feedback_type = 'VOICE' AND voice_feedback_id IS NOT NULL AND customer_portal_feedback_id IS NULL)
        OR
        (feedback_type = 'TEXT' AND customer_portal_feedback_id IS NOT NULL AND voice_feedback_id IS NULL)
    )
);

CREATE UNIQUE INDEX uq_voice_feedback_correction_version
    ON auralife.feedback_correction_history(voice_feedback_id, version)
    WHERE voice_feedback_id IS NOT NULL;
CREATE UNIQUE INDEX uq_customer_feedback_correction_version
    ON auralife.feedback_correction_history(customer_portal_feedback_id, version)
    WHERE customer_portal_feedback_id IS NOT NULL;

CREATE FUNCTION auralife.prevent_feedback_correction_history_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Feedback correction history is immutable';
END;
$$;

CREATE TRIGGER trg_feedback_correction_history_immutable
    BEFORE UPDATE OR DELETE ON auralife.feedback_correction_history
    FOR EACH ROW EXECUTE FUNCTION auralife.prevent_feedback_correction_history_mutation();
