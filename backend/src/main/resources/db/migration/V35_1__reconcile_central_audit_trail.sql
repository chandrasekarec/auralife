DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON auralife.audit_logs;
DROP TRIGGER IF EXISTS trg_audit_logs_no_truncate ON auralife.audit_logs;

ALTER TABLE auralife.audit_logs
    ADD COLUMN IF NOT EXISTS actor_role varchar(32),
    ADD COLUMN IF NOT EXISTS previous_value jsonb,
    ADD COLUMN IF NOT EXISTS new_value jsonb,
    ADD COLUMN IF NOT EXISTS change_reason varchar(1000),
    ADD COLUMN IF NOT EXISTS operation_result varchar(16) NOT NULL DEFAULT 'SUCCESS',
    ADD COLUMN IF NOT EXISTS ip_address inet,
    ADD COLUMN IF NOT EXISTS user_agent varchar(512),
    ADD COLUMN IF NOT EXISTS correlation_id varchar(80),
    ADD COLUMN IF NOT EXISTS action_type varchar(16),
    ADD COLUMN IF NOT EXISTS description varchar(500),
    ADD COLUMN IF NOT EXISTS customer_id uuid,
    ADD COLUMN IF NOT EXISTS case_episode_id uuid,
    ADD COLUMN IF NOT EXISTS session_id uuid,
    ADD COLUMN IF NOT EXISTS booking_id uuid;

UPDATE auralife.audit_logs a
SET actor_role = roles.code
FROM (
    SELECT ur.user_id, min(r.code) AS code
    FROM auralife.user_roles ur JOIN auralife.roles r ON r.id = ur.role_id
    GROUP BY ur.user_id
) roles
WHERE roles.user_id = a.actor_user_id AND a.actor_role IS NULL;

ALTER TABLE auralife.audit_logs DROP CONSTRAINT IF EXISTS audit_logs_operation_result_check;
ALTER TABLE auralife.audit_logs ADD CONSTRAINT audit_logs_operation_result_check
    CHECK (operation_result IN ('SUCCESS','FAILURE'));
ALTER TABLE auralife.audit_logs DROP CONSTRAINT IF EXISTS audit_logs_action_type_check;
ALTER TABLE auralife.audit_logs ADD CONSTRAINT audit_logs_action_type_check
    CHECK (action_type IN (
        'CREATE', 'UPDATE', 'DELETE', 'STATUS_CHANGE', 'APPROVE', 'REJECT',
        'ASSIGN', 'UNASSIGN', 'SUBMIT', 'LOCK', 'UNLOCK', 'LOGIN', 'LOGOUT',
        'EXPORT', 'VIEW'
    ));

ALTER TABLE auralife.audit_logs
    DROP CONSTRAINT IF EXISTS audit_logs_actor_user_id_fkey;
ALTER TABLE auralife.audit_logs
    DROP CONSTRAINT IF EXISTS fk_audit_logs_actor_user;
ALTER TABLE auralife.audit_logs
    ADD CONSTRAINT fk_audit_logs_actor_user
    FOREIGN KEY (actor_user_id) REFERENCES auralife.users(id) ON DELETE RESTRICT;

UPDATE auralife.audit_logs
SET action_type = CASE
        WHEN action ILIKE '%LOGIN%' OR action ILIKE '%LOGOUT%' THEN 'LOGIN'
        WHEN action ILIKE '%CREAT%' OR action ILIKE '%REGISTER%' OR action ILIKE '%SUBMITTED%'
            OR action ILIKE '%PURCHASED%' THEN 'CREATE'
        WHEN action ILIKE '%DELET%' OR action ILIKE '%REMOVED%' OR action ILIKE '%CANCELLED%'
            THEN 'DELETE'
        WHEN action ILIKE '%VIEW%' OR action ILIKE '%ACCESSED%' OR action ILIKE '%DOWNLOADED%'
            OR action ILIKE '%EXPORTED%' OR action ILIKE '%GENERATED%'
            OR action ILIKE '%DENIED%' THEN 'VIEW'
        ELSE 'UPDATE'
    END,
    description = COALESCE(description, initcap(replace(action, '_', ' ')));

UPDATE auralife.audit_logs a
SET customer_id = CASE
        WHEN a.resource_type IN ('CUSTOMER','CUSTOMER_PROFILE') THEN a.resource_id
        WHEN a.resource_type IN ('CASE_EPISODE','CASE') THEN
            (SELECT ce.customer_id FROM auralife.case_episodes ce WHERE ce.id = a.resource_id)
        WHEN a.resource_type IN ('APPOINTMENT','BOOKING') THEN
            (SELECT ap.customer_id FROM auralife.appointments ap WHERE ap.id = a.resource_id)
        WHEN a.resource_type IN ('SESSION','THERAPY_SESSION') THEN
            (SELECT ap.customer_id FROM auralife.therapy_sessions ts
             JOIN auralife.appointments ap ON ap.id = ts.appointment_id WHERE ts.id = a.resource_id)
        ELSE a.customer_id
    END,
    case_episode_id = CASE
        WHEN a.resource_type IN ('CASE_EPISODE','CASE') THEN a.resource_id
        WHEN a.resource_type IN ('APPOINTMENT','BOOKING') THEN
            (SELECT ap.case_episode_id FROM auralife.appointments ap WHERE ap.id = a.resource_id)
        WHEN a.resource_type IN ('SESSION','THERAPY_SESSION') THEN
            (SELECT ap.case_episode_id FROM auralife.therapy_sessions ts
             JOIN auralife.appointments ap ON ap.id = ts.appointment_id WHERE ts.id = a.resource_id)
        ELSE a.case_episode_id
    END,
    session_id = CASE
        WHEN a.resource_type IN ('SESSION','THERAPY_SESSION') THEN a.resource_id
        WHEN a.resource_type IN ('APPOINTMENT','BOOKING') THEN
            (SELECT ts.id FROM auralife.therapy_sessions ts WHERE ts.appointment_id = a.resource_id)
        ELSE a.session_id
    END,
    booking_id = CASE
        WHEN a.resource_type IN ('APPOINTMENT','BOOKING') THEN a.resource_id
        WHEN a.resource_type IN ('SESSION','THERAPY_SESSION') THEN
            (SELECT ts.appointment_id FROM auralife.therapy_sessions ts WHERE ts.id = a.resource_id)
        ELSE a.booking_id
    END;

CREATE INDEX IF NOT EXISTS ix_audit_logs_created ON auralife.audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_action_created ON auralife.audit_logs(action, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_actor_created ON auralife.audit_logs(actor_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_result_created ON auralife.audit_logs(operation_result, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_action_type_created ON auralife.audit_logs(action_type, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_customer_created ON auralife.audit_logs(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_case_created ON auralife.audit_logs(case_episode_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_session_created ON auralife.audit_logs(session_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_audit_logs_booking_created ON auralife.audit_logs(booking_id, created_at DESC);

CREATE OR REPLACE FUNCTION auralife.redact_audit_json(input_value jsonb, field_name text DEFAULT NULL)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
    result jsonb;
    entry record;
    text_value text;
    normalized_name text := lower(COALESCE(field_name, ''));
BEGIN
    IF input_value IS NULL THEN
        RETURN NULL;
    END IF;
    IF normalized_name ~ '(password|token|secret|authorization|transcript|clinical.?note|notes|content|signature|birth.?date|date.?of.?birth|address|postal.?code|credential|api.?key|account.?number|card.?number|ssn)' THEN
        RETURN to_jsonb('[REDACTED]'::text);
    END IF;
    IF jsonb_typeof(input_value) = 'object' THEN
        result := '{}'::jsonb;
        FOR entry IN SELECT key, val FROM jsonb_each(input_value) AS fields(key, val) LOOP
            result := result || jsonb_build_object(
                entry.key, auralife.redact_audit_json(entry.val, entry.key));
        END LOOP;
        RETURN result;
    END IF;
    IF jsonb_typeof(input_value) = 'array' THEN
        SELECT COALESCE(jsonb_agg(auralife.redact_audit_json(item, field_name) ORDER BY ordinal),
            '[]'::jsonb)
        INTO result
        FROM jsonb_array_elements(input_value) WITH ORDINALITY AS array_items(item, ordinal);
        RETURN result;
    END IF;
    IF jsonb_typeof(input_value) = 'string' AND normalized_name ~ '(phone|mobile)' THEN
        text_value := input_value #>> '{}';
        RETURN to_jsonb(CASE WHEN length(text_value) <= 4 THEN '****'
            ELSE '****' || right(text_value, 4) END);
    END IF;
    IF jsonb_typeof(input_value) = 'string' AND normalized_name ~ 'email' THEN
        text_value := input_value #>> '{}';
        IF position('@' IN text_value) < 2 THEN
            RETURN to_jsonb('[REDACTED]'::text);
        END IF;
        RETURN to_jsonb(left(text_value, 1) || '***' || substring(text_value FROM position('@' IN text_value)));
    END IF;
    RETURN input_value;
END;
$$;

UPDATE auralife.audit_logs
SET previous_value = auralife.redact_audit_json(previous_value),
    new_value = auralife.redact_audit_json(new_value),
    metadata = auralife.redact_audit_json(metadata);

ALTER TABLE auralife.audit_logs
    ALTER COLUMN action_type SET NOT NULL,
    ALTER COLUMN description SET NOT NULL;

CREATE OR REPLACE FUNCTION auralife.enrich_audit_log_references()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.previous_value := auralife.redact_audit_json(NEW.previous_value);
    NEW.new_value := auralife.redact_audit_json(NEW.new_value);
    NEW.metadata := auralife.redact_audit_json(NEW.metadata);
    IF NEW.description IS NULL THEN
        NEW.description := initcap(replace(NEW.action, '_', ' '));
    END IF;
    IF NEW.action_type IS NULL THEN
        NEW.action_type := CASE
            WHEN NEW.action ILIKE '%LOGIN%' OR NEW.action ILIKE '%LOGOUT%' THEN 'LOGIN'
            WHEN NEW.action ILIKE '%CREAT%' OR NEW.action ILIKE '%REGISTER%'
                OR NEW.action ILIKE '%SUBMITTED%' OR NEW.action ILIKE '%PURCHASED%' THEN 'CREATE'
            WHEN NEW.action ILIKE '%DELET%' OR NEW.action ILIKE '%REMOVED%'
                OR NEW.action ILIKE '%CANCELLED%' THEN 'DELETE'
            WHEN NEW.action ILIKE '%VIEW%' OR NEW.action ILIKE '%ACCESSED%'
                OR NEW.action ILIKE '%DOWNLOADED%' OR NEW.action ILIKE '%EXPORTED%'
                OR NEW.action ILIKE '%GENERATED%' OR NEW.action ILIKE '%DENIED%' THEN 'VIEW'
            ELSE 'UPDATE'
        END;
    END IF;

    IF NEW.resource_type IN ('CUSTOMER','CUSTOMER_PROFILE') THEN
        NEW.customer_id := COALESCE(NEW.customer_id, NEW.resource_id);
    ELSIF NEW.resource_type IN ('CASE_EPISODE','CASE') THEN
        NEW.case_episode_id := COALESCE(NEW.case_episode_id, NEW.resource_id);
        SELECT ce.customer_id INTO NEW.customer_id
        FROM auralife.case_episodes ce WHERE ce.id = NEW.resource_id;
    ELSIF NEW.resource_type IN ('APPOINTMENT','BOOKING') THEN
        NEW.booking_id := COALESCE(NEW.booking_id, NEW.resource_id);
        SELECT ap.customer_id, ap.case_episode_id INTO NEW.customer_id, NEW.case_episode_id
        FROM auralife.appointments ap WHERE ap.id = NEW.resource_id;
        SELECT ts.id INTO NEW.session_id
        FROM auralife.therapy_sessions ts WHERE ts.appointment_id = NEW.resource_id;
    ELSIF NEW.resource_type IN ('SESSION','THERAPY_SESSION') THEN
        NEW.session_id := COALESCE(NEW.session_id, NEW.resource_id);
        SELECT ts.appointment_id, ap.customer_id, ap.case_episode_id
        INTO NEW.booking_id, NEW.customer_id, NEW.case_episode_id
        FROM auralife.therapy_sessions ts
        JOIN auralife.appointments ap ON ap.id = ts.appointment_id
        WHERE ts.id = NEW.resource_id;
    ELSIF NEW.resource_type IN ('CUSTOMER_DOCUMENT','CASE_DOCUMENT') THEN
        SELECT cd.customer_id, cd.case_episode_id
        INTO NEW.customer_id, NEW.case_episode_id
        FROM auralife.case_documents cd WHERE cd.id = NEW.resource_id;
    ELSIF NEW.resource_type = 'VOICE_FEEDBACK' THEN
        SELECT vf.case_episode_id, vf.therapy_session_id, ce.customer_id
        INTO NEW.case_episode_id, NEW.session_id, NEW.customer_id
        FROM auralife.voice_feedback vf
        JOIN auralife.case_episodes ce ON ce.id = vf.case_episode_id
        WHERE vf.id = NEW.resource_id;
        IF NEW.session_id IS NOT NULL THEN
            SELECT ts.appointment_id INTO NEW.booking_id
            FROM auralife.therapy_sessions ts WHERE ts.id = NEW.session_id;
        END IF;
    ELSIF NEW.resource_type = 'SESSION_REPORT' THEN
        SELECT ts.id, ts.appointment_id, ap.customer_id, ap.case_episode_id
        INTO NEW.session_id, NEW.booking_id, NEW.customer_id, NEW.case_episode_id
        FROM auralife.session_reports sr
        JOIN auralife.therapy_sessions ts ON ts.id = sr.therapy_session_id
        JOIN auralife.appointments ap ON ap.id = ts.appointment_id
        WHERE sr.id = NEW.resource_id;
    ELSIF NEW.resource_type = 'CASE_NOTE' THEN
        SELECT cn.case_episode_id, cn.therapy_session_id,
            COALESCE(cn.customer_id, ce.customer_id), cn.related_booking_id
        INTO NEW.case_episode_id, NEW.session_id, NEW.customer_id, NEW.booking_id
        FROM auralife.case_notes cn
        LEFT JOIN auralife.case_episodes ce ON ce.id = cn.case_episode_id
        WHERE cn.id = NEW.resource_id;
    ELSIF NEW.resource_type = 'HEALING_PLAN' THEN
        SELECT hp.customer_id, hp.case_episode_id
        INTO NEW.customer_id, NEW.case_episode_id
        FROM auralife.healing_plans hp WHERE hp.id = NEW.resource_id;
    ELSIF NEW.resource_type = 'HEALING_CHECKPOINT' THEN
        SELECT hc.customer_id, hc.case_episode_id
        INTO NEW.customer_id, NEW.case_episode_id
        FROM auralife.healing_checkpoints hc WHERE hc.id = NEW.resource_id;
    ELSIF NEW.resource_type IN ('HEALER_ASSIGNMENT','CASE_ASSIGNMENT') THEN
        SELECT ce.customer_id, ce.id
        INTO NEW.customer_id, NEW.case_episode_id
        FROM auralife.case_assignment_history cah
        JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
        WHERE cah.id = NEW.resource_id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_audit_logs_enrich_references ON auralife.audit_logs;
CREATE TRIGGER trg_audit_logs_enrich_references
    BEFORE INSERT ON auralife.audit_logs
    FOR EACH ROW EXECUTE FUNCTION auralife.enrich_audit_log_references();

CREATE OR REPLACE FUNCTION auralife.reject_audit_log_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only';
END;
$$;

DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON auralife.audit_logs;
CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON auralife.audit_logs
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_audit_log_mutation();
DROP TRIGGER IF EXISTS trg_audit_logs_no_truncate ON auralife.audit_logs;
CREATE TRIGGER trg_audit_logs_no_truncate
    BEFORE TRUNCATE ON auralife.audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION auralife.reject_audit_log_mutation();
