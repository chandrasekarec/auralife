CREATE INDEX IF NOT EXISTS ix_case_episodes_healer_status_start
    ON auralife.case_episodes(healer_id,status,start_date DESC);

CREATE INDEX IF NOT EXISTS ix_case_episodes_created_status
    ON auralife.case_episodes(created_at,status);

CREATE INDEX IF NOT EXISTS ix_appointments_case_healer_status
    ON auralife.appointments(case_episode_id,healer_id,status,scheduled_start_at DESC);

CREATE INDEX IF NOT EXISTS ix_therapy_sessions_completed_time
    ON auralife.therapy_sessions(actual_end_at,appointment_id) WHERE status='COMPLETED';

CREATE INDEX IF NOT EXISTS ix_clinical_session_logs_session
    ON auralife.clinical_session_logs(therapy_session_id);

CREATE INDEX IF NOT EXISTS ix_voice_feedback_episode_submitted
    ON auralife.voice_feedback(case_episode_id,submitted_at DESC);

CREATE INDEX IF NOT EXISTS ix_voice_feedback_session_submitted
    ON auralife.voice_feedback(therapy_session_id,submitted_at DESC);

CREATE INDEX IF NOT EXISTS ix_healing_plans_case_updated
    ON auralife.healing_plans(case_episode_id,updated_at DESC);

CREATE INDEX IF NOT EXISTS ix_case_documents_customer_shared
    ON auralife.case_documents(customer_id,created_at DESC)
    WHERE shared_with_customer=true AND archived_at IS NULL;

-- Existing values inherited the earlier permissive default, so require explicit re-approval.
UPDATE auralife.case_documents SET shared_with_customer=false WHERE shared_with_customer=true;
ALTER TABLE auralife.case_documents ALTER COLUMN shared_with_customer SET DEFAULT false;
