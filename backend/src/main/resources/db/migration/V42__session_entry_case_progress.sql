ALTER TABLE auralife.therapy_sessions
    ADD COLUMN IF NOT EXISTS case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS session_number smallint;

UPDATE auralife.appointments a
SET case_episode_id=hp.case_episode_id
FROM auralife.healing_plan_sessions hps
JOIN auralife.healing_plans hp ON hp.id=hps.plan_id
JOIN auralife.case_episodes ce ON ce.id=hp.case_episode_id AND ce.customer_id=hp.customer_id
WHERE hps.appointment_id=a.id AND a.customer_id=hp.customer_id
  AND hp.case_episode_id IS NOT NULL AND a.case_episode_id IS NULL;

WITH numbered_sessions AS (
    SELECT ts.id, a.case_episode_id,
           row_number() OVER (
               PARTITION BY a.case_episode_id
               ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at), ts.created_at, ts.id
           ) AS number
    FROM auralife.therapy_sessions ts
    JOIN auralife.appointments a ON a.id = ts.appointment_id
    JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id AND ce.customer_id = a.customer_id
    WHERE a.case_episode_id IS NOT NULL
)
UPDATE auralife.therapy_sessions ts
SET case_episode_id = numbered_sessions.case_episode_id,
    session_number = CASE WHEN numbered_sessions.number <= 18
        THEN numbered_sessions.number::smallint ELSE NULL END
FROM numbered_sessions
WHERE numbered_sessions.id = ts.id;

ALTER TABLE auralife.therapy_sessions
    DROP CONSTRAINT IF EXISTS therapy_sessions_session_number_check,
    ADD CONSTRAINT therapy_sessions_session_number_check
        CHECK (session_number IS NULL OR session_number BETWEEN 1 AND 18),
    DROP CONSTRAINT IF EXISTS therapy_sessions_status_check,
    ADD CONSTRAINT therapy_sessions_status_check
        CHECK (status IN ('SCHEDULED', 'RESCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'MISSED', 'CANCELLED'));

CREATE UNIQUE INDEX IF NOT EXISTS uq_therapy_sessions_case_number
    ON auralife.therapy_sessions(case_episode_id, session_number)
    WHERE case_episode_id IS NOT NULL AND session_number IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_therapy_sessions_case_status
    ON auralife.therapy_sessions(case_episode_id, status);
