CREATE TABLE IF NOT EXISTS auralife.record_lifecycles (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    record_type varchar(64) NOT NULL,
    record_id uuid NOT NULL,
    status varchar(16) NOT NULL CHECK (status IN ('DRAFT','SUBMITTED','LOCKED')),
    version integer NOT NULL DEFAULT 1 CHECK (version > 0),
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    submitted_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    submitted_at timestamptz,
    reviewed_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    reviewed_at timestamptz,
    locked_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    locked_at timestamptz,
    return_reason varchar(1000),
    approval_comments varchar(10000),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (record_type, record_id),
    CHECK ((status <> 'LOCKED') OR (locked_by IS NOT NULL AND locked_at IS NOT NULL)),
    CHECK ((status <> 'SUBMITTED') OR (submitted_by IS NOT NULL AND submitted_at IS NOT NULL))
);

CREATE INDEX IF NOT EXISTS ix_record_lifecycles_status
    ON auralife.record_lifecycles(status, updated_at DESC);

ALTER TABLE auralife.maintenance_recommendations
    ADD COLUMN IF NOT EXISTS created_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT;

CREATE TABLE IF NOT EXISTS auralife.record_lifecycle_versions (
    lifecycle_id uuid NOT NULL REFERENCES auralife.record_lifecycles(id) ON DELETE RESTRICT,
    version integer NOT NULL CHECK (version > 0),
    payload jsonb NOT NULL,
    captured_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    captured_at timestamptz NOT NULL DEFAULT now(),
    reason varchar(1000),
    PRIMARY KEY (lifecycle_id, version)
);

CREATE TABLE IF NOT EXISTS auralife.record_lifecycle_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    lifecycle_id uuid NOT NULL REFERENCES auralife.record_lifecycles(id) ON DELETE RESTRICT,
    record_type varchar(64) NOT NULL,
    related_entity_id uuid NOT NULL,
    old_status varchar(16) CHECK (old_status IS NULL OR old_status IN ('DRAFT','SUBMITTED','LOCKED')),
    new_status varchar(16) NOT NULL CHECK (new_status IN ('DRAFT','SUBMITTED','LOCKED')),
    action_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    comments varchar(10000),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_record_lifecycle_history_entity
    ON auralife.record_lifecycle_history(record_type, related_entity_id, created_at, id);

ALTER TABLE auralife.approval_history
    DROP CONSTRAINT IF EXISTS approval_history_action_check;
ALTER TABLE auralife.approval_history
    ADD CONSTRAINT approval_history_action_check CHECK (action IN (
        'DRAFT_CREATED','DRAFT_UPDATED','SUBMITTED','RESUBMITTED','STARTED_REVIEW',
        'APPROVED','REJECTED','CHANGES_REQUESTED','REASSIGNED','WITHDRAWN',
        'CANCELLED','SUPERSEDED'
    ));

WITH latest AS (
    SELECT DISTINCT ON (record_type, record_id)
        record_type,record_id,status,submitted_by,submitted_at,approved_at,
        payload,version,id
    FROM auralife.approval_submissions
    WHERE record_type IN (
        'SESSION_REPORT','CASE_DOCUMENT','CASE_NOTE','HEALER_PERFORMANCE_REPORT',
        'HEALER_PAYOUT','CHECKPOINT_REVIEW','MAINTENANCE_RECOMMENDATION',
        'FINANCIAL_ADJUSTMENT','EXPENSE','OTHER'
    )
    ORDER BY record_type,record_id,version DESC
), final_review AS (
    SELECT DISTINCT ON (submission_id)
        submission_id,reviewer_id
    FROM auralife.approval_levels
    WHERE status='APPROVED' AND reviewer_id IS NOT NULL
    ORDER BY submission_id,decided_at DESC NULLS LAST
)
INSERT INTO auralife.record_lifecycles(
    record_type,record_id,status,version,payload,created_by,created_at,
    submitted_by,submitted_at,reviewed_by,reviewed_at,locked_by,locked_at,
    return_reason,approval_comments)
SELECT l.record_type,l.record_id,
    CASE
        WHEN l.status='APPROVED' THEN 'LOCKED'
        WHEN l.status IN ('DRAFT','CHANGES_REQUESTED','REJECTED') THEN 'DRAFT'
        ELSE 'SUBMITTED'
    END,
    GREATEST(l.version,1),COALESCE(l.payload,'{}'::jsonb),l.submitted_by,
    COALESCE(l.submitted_at,now()),
    CASE WHEN l.status IN ('DRAFT','CHANGES_REQUESTED','REJECTED') THEN NULL
         ELSE l.submitted_by END,
    CASE WHEN l.status IN ('DRAFT','CHANGES_REQUESTED','REJECTED') THEN NULL
         ELSE l.submitted_at END,
    fr.reviewer_id,
    CASE WHEN l.status IN ('APPROVED','CHANGES_REQUESTED','REJECTED') THEN l.approved_at END,
    CASE WHEN l.status='APPROVED' THEN fr.reviewer_id END,
    CASE WHEN l.status='APPROVED' THEN COALESCE(l.approved_at,now()) END,
    CASE WHEN l.status IN ('CHANGES_REQUESTED','REJECTED') THEN 'Returned during migration.' END,
    NULL
FROM latest l
LEFT JOIN final_review fr ON fr.submission_id=l.id
WHERE l.submitted_by IS NOT NULL
ON CONFLICT (record_type,record_id) DO NOTHING;

INSERT INTO auralife.record_lifecycle_versions(
    lifecycle_id,version,payload,captured_by,reason)
SELECT l.id,l.version,l.payload,l.created_by,'Lifecycle history migrated from approval submissions.'
FROM auralife.record_lifecycles l
ON CONFLICT (lifecycle_id,version) DO NOTHING;

CREATE OR REPLACE FUNCTION auralife.reject_locked_record_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    lifecycle_type varchar(64);
    lifecycle_record_id uuid;
    lifecycle_status varchar(16);
BEGIN
    lifecycle_type := CASE TG_TABLE_NAME
        WHEN 'session_reports' THEN 'SESSION_REPORT'
        WHEN 'case_documents' THEN 'CASE_DOCUMENT'
        WHEN 'case_notes' THEN 'CASE_NOTE'
        WHEN 'healing_checkpoints' THEN 'CHECKPOINT_REVIEW'
        WHEN 'maintenance_recommendations' THEN 'MAINTENANCE_RECOMMENDATION'
        WHEN 'healer_payouts' THEN 'HEALER_PAYOUT'
        WHEN 'expenses' THEN 'EXPENSE'
        WHEN 'financial_adjustments' THEN 'FINANCIAL_ADJUSTMENT'
        ELSE NULL
    END;
    lifecycle_record_id := CASE WHEN TG_TABLE_NAME = 'session_reports'
        THEN OLD.therapy_session_id ELSE OLD.id END;

    SELECT status INTO lifecycle_status
    FROM auralife.record_lifecycles
    WHERE record_type = lifecycle_type AND record_id = lifecycle_record_id;

    IF lifecycle_status = 'LOCKED' THEN
        IF TG_TABLE_NAME = 'healer_payouts' AND TG_OP = 'UPDATE'
            AND (to_jsonb(NEW) - ARRAY['status','payment_date','payment_reference','updated_at'])
                = (to_jsonb(OLD) - ARRAY['status','payment_date','payment_reference','updated_at']) THEN
            RETURN NEW;
        END IF;
        RAISE EXCEPTION 'Record % (%) is locked and cannot be changed.',
            lifecycle_type, lifecycle_record_id USING ERRCODE = '55000';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'session_reports','case_documents','case_notes','healing_checkpoints',
        'maintenance_recommendations','healer_payouts','expenses','financial_adjustments'
    ] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_reject_locked_%I ON auralife.%I',
            table_name, table_name);
        EXECUTE format(
            'CREATE TRIGGER trg_reject_locked_%I BEFORE UPDATE OR DELETE ON auralife.%I '
            'FOR EACH ROW EXECUTE FUNCTION auralife.reject_locked_record_mutation()',
            table_name, table_name);
    END LOOP;
END;
$$;
