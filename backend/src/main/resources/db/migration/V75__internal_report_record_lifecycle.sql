INSERT INTO auralife.record_lifecycles(
    record_type,record_id,status,version,payload,created_by,created_at,
    submitted_by,submitted_at,reviewed_by,reviewed_at,locked_by,locked_at,
    approval_comments,updated_at)
SELECT 'HEALER_PERFORMANCE_REPORT',r.id,
    CASE
        WHEN r.status='APPROVED' THEN 'LOCKED'
        WHEN r.status='DRAFT' THEN 'DRAFT'
        ELSE 'SUBMITTED'
    END,
    1,
    jsonb_build_object(
        'caseEpisodeId',r.case_episode_id,
        'reportId',r.id,
        'reportType',r.report_type,
        'version',r.version_number,
        'sourceFingerprint',r.source_fingerprint,
        'sourceDocumentIds',r.source_document_ids),
    r.generated_by,r.generated_at,
    CASE WHEN r.status='DRAFT' THEN NULL
         ELSE coalesce(r.submitted_by,r.generated_by) END,
    CASE WHEN r.status='DRAFT' THEN NULL
         ELSE coalesce(r.submitted_at,r.generated_at) END,
    r.reviewed_by,r.reviewed_at,
    CASE WHEN r.status='APPROVED'
         THEN coalesce(r.approved_by,r.reviewed_by,r.generated_by) END,
    CASE WHEN r.status='APPROVED'
         THEN coalesce(r.approved_at,r.reviewed_at,r.generated_at) END,
    r.review_comments,r.updated_at
FROM auralife.dual_pdf_reports r
WHERE r.report_type='INTERNAL'
ON CONFLICT (record_type,record_id) DO NOTHING;

INSERT INTO auralife.record_lifecycle_versions(
    lifecycle_id,version,payload,captured_by,captured_at,reason)
SELECT l.id,1,l.payload,l.created_by,l.created_at,
       'Internal report lifecycle migrated.'
FROM auralife.record_lifecycles l
WHERE l.record_type='HEALER_PERFORMANCE_REPORT'
ON CONFLICT (lifecycle_id,version) DO NOTHING;

INSERT INTO auralife.record_lifecycle_history(
    lifecycle_id,record_type,related_entity_id,old_status,new_status,
    action_by,comments,created_at)
SELECT l.id,l.record_type,l.record_id,NULL,'DRAFT',l.created_by,
       'Initial draft state migrated.',l.created_at
FROM auralife.record_lifecycles l
JOIN auralife.dual_pdf_reports r ON r.id=l.record_id
WHERE l.record_type='HEALER_PERFORMANCE_REPORT'
ON CONFLICT DO NOTHING;

INSERT INTO auralife.record_lifecycle_history(
    lifecycle_id,record_type,related_entity_id,old_status,new_status,
    action_by,comments,created_at)
SELECT l.id,l.record_type,l.record_id,'DRAFT','SUBMITTED',
       l.submitted_by,'Submission state migrated.',l.submitted_at
FROM auralife.record_lifecycles l
WHERE l.record_type='HEALER_PERFORMANCE_REPORT'
  AND l.status IN ('SUBMITTED','LOCKED')
ON CONFLICT DO NOTHING;

INSERT INTO auralife.record_lifecycle_history(
    lifecycle_id,record_type,related_entity_id,old_status,new_status,
    action_by,comments,created_at)
SELECT l.id,l.record_type,l.record_id,'SUBMITTED','LOCKED',
       l.locked_by,l.approval_comments,l.locked_at
FROM auralife.record_lifecycles l
WHERE l.record_type='HEALER_PERFORMANCE_REPORT'
  AND l.status='LOCKED'
ON CONFLICT DO NOTHING;

CREATE OR REPLACE FUNCTION auralife.reject_locked_internal_report_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    lifecycle_status varchar(16);
BEGIN
    IF OLD.report_type='INTERNAL' THEN
        SELECT status INTO lifecycle_status
        FROM auralife.record_lifecycles
        WHERE record_type='HEALER_PERFORMANCE_REPORT' AND record_id=OLD.id;

        IF lifecycle_status='LOCKED' THEN
            RAISE EXCEPTION 'Internal report % is locked and cannot be changed.',OLD.id
                USING ERRCODE='55000';
        END IF;
    END IF;

    IF TG_OP='DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_reject_locked_dual_pdf_report
    ON auralife.dual_pdf_reports;
CREATE TRIGGER trg_reject_locked_dual_pdf_report
    BEFORE UPDATE OR DELETE ON auralife.dual_pdf_reports
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_locked_internal_report_mutation();
