ALTER TABLE auralife.case_notes
    DROP CONSTRAINT IF EXISTS ck_case_notes_entry_type;

ALTER TABLE auralife.case_notes
    ADD CONSTRAINT ck_case_notes_entry_type CHECK (
        entry_type IN (
            'BASELINE','SESSION_UPDATE','OBSERVATION','CUSTOMER_FEEDBACK',
            'FINAL_ASSESSMENT','GENERAL'
        )
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_case_notes_current_final_assessment
    ON auralife.case_notes(case_episode_id)
    WHERE entry_type = 'FINAL_ASSESSMENT' AND is_current = true;

CREATE OR REPLACE FUNCTION auralife.protect_submitted_progress_baseline()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.entry_type = 'BASELINE' AND OLD.approval_status <> 'DRAFT' THEN
        IF TG_OP = 'DELETE' THEN
            RAISE EXCEPTION 'Submitted baseline assessments are immutable';
        END IF;
        IF NEW.case_episode_id IS DISTINCT FROM OLD.case_episode_id
            OR NEW.author_id IS DISTINCT FROM OLD.author_id
            OR NEW.note_type IS DISTINCT FROM OLD.note_type
            OR NEW.content IS DISTINCT FROM OLD.content
            OR NEW.entry_type IS DISTINCT FROM OLD.entry_type
            OR NEW.therapy_session_id IS DISTINCT FROM OLD.therapy_session_id
            OR NEW.recorded_at IS DISTINCT FROM OLD.recorded_at
            OR NEW.progress_payload IS DISTINCT FROM OLD.progress_payload
            OR NEW.version_group_id IS DISTINCT FROM OLD.version_group_id
            OR NEW.version_number IS DISTINCT FROM OLD.version_number
            OR NEW.previous_version_id IS DISTINCT FROM OLD.previous_version_id
            OR NEW.is_current IS DISTINCT FROM OLD.is_current
            OR NEW.shared_with_customer IS DISTINCT FROM OLD.shared_with_customer
            OR NEW.session_observation IS DISTINCT FROM OLD.session_observation THEN
            RAISE EXCEPTION 'Submitted baseline assessments are immutable';
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_submitted_progress_baseline
    ON auralife.case_notes;

CREATE TRIGGER trg_protect_submitted_progress_baseline
BEFORE UPDATE OR DELETE ON auralife.case_notes
FOR EACH ROW
EXECUTE FUNCTION auralife.protect_submitted_progress_baseline();

CREATE OR REPLACE FUNCTION auralife.create_session_progress_entry()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    progress_id uuid;
BEGIN
    IF NEW.status <> 'COMPLETED' OR NEW.case_episode_id IS NULL THEN
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF OLD.status = 'COMPLETED'
            AND OLD.case_episode_id IS NOT DISTINCT FROM NEW.case_episode_id THEN
            RETURN NEW;
        END IF;
    END IF;

    INSERT INTO auralife.case_notes(
        case_episode_id, author_id, note_type, content, entry_type,
        therapy_session_id, recorded_at, progress_payload, version_group_id,
        version_number, is_current, approval_status, shared_with_customer,
        session_observation
    )
    SELECT NEW.case_episode_id, h.user_id, 'PROGRESS',
        'Session ' || COALESCE(NEW.session_number::text, '') ||
            ' progress assessment is pending.',
        'SESSION_UPDATE', NEW.id, COALESCE(NEW.actual_end_at, now()),
        jsonb_build_object(
            'progressPending', true,
            'sessionType', a.session_type,
            'healerName', h.display_name,
            'measurements', '[]'::jsonb,
            'customerVisibleMetrics', '[]'::jsonb
        ),
        gen_random_uuid(), 1, true, 'DRAFT', false, false
    FROM auralife.appointments a
    LEFT JOIN auralife.healers h ON h.id = a.healer_id
    WHERE a.id = NEW.appointment_id
    ON CONFLICT DO NOTHING
    RETURNING id INTO progress_id;

    IF progress_id IS NOT NULL THEN
        INSERT INTO auralife.case_timeline(
            case_episode_id, event_type, title, description, actor_user_id,
            event_reference, source_type, source_id
        )
        VALUES (
            NEW.case_episode_id, 'PROGRESS_UPDATE', 'Session progress entry pending',
            'Progress assessment details are pending for this completed session.',
            NULL, 'session:' || NEW.id || ':progress-pending',
            'CASE_NOTE', progress_id
        )
        ON CONFLICT DO NOTHING;

        INSERT INTO auralife.audit_logs(
            actor_user_id, actor_role, action, resource_type, resource_id,
            previous_value, new_value, operation_result, metadata
        )
        VALUES (
            NULL, 'SYSTEM', 'SESSION_PROGRESS_ENTRY_AUTO_CREATED', 'CASE_NOTE',
            progress_id, '{}'::jsonb,
            jsonb_build_object(
                'caseEpisodeId', NEW.case_episode_id,
                'therapySessionId', NEW.id,
                'entryType', 'SESSION_UPDATE',
                'progressPending', true
            ),
            'SUCCESS',
            jsonb_build_object('therapySessionId', NEW.id)
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_create_session_progress_entry
    ON auralife.therapy_sessions;

CREATE TRIGGER trg_create_session_progress_entry
AFTER INSERT OR UPDATE OF status, case_episode_id
ON auralife.therapy_sessions
FOR EACH ROW
WHEN (NEW.status = 'COMPLETED' AND NEW.case_episode_id IS NOT NULL)
EXECUTE FUNCTION auralife.create_session_progress_entry();

INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES ('CASE_NOTE', 'FINAL_CASE_ASSESSMENT', 1, true, 48, false, NULL, true)
ON CONFLICT (record_type, action) DO NOTHING;

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals,
    sequential
)
SELECT id, 1, 'LEAD_PRACTITIONER', 1, 1, true
FROM auralife.approval_policies
WHERE record_type = 'CASE_NOTE' AND action = 'FINAL_CASE_ASSESSMENT'
ON CONFLICT (policy_id, level_number) DO NOTHING;
