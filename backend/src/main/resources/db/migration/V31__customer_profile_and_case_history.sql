ALTER TABLE auralife.customer_addresses
    ADD COLUMN IF NOT EXISTS address_line varchar(300),
    ADD COLUMN IF NOT EXISTS postal_code varchar(24);

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS ix_appointments_case_episode
    ON auralife.appointments(case_episode_id, requested_start_at DESC);

UPDATE auralife.appointments a
SET case_episode_id = (
    SELECT ce.id
    FROM auralife.case_episodes ce
    WHERE ce.customer_id = a.customer_id
      AND ce.start_date <= (a.requested_start_at AT TIME ZONE 'UTC')::date
    ORDER BY ce.start_date DESC, ce.created_at DESC
    LIMIT 1
)
WHERE a.case_episode_id IS NULL;

ALTER TABLE auralife.case_episodes
    DROP CONSTRAINT IF EXISTS case_episodes_status_check;

ALTER TABLE auralife.case_episodes
    ADD CONSTRAINT case_episodes_status_check
    CHECK (status IN ('DRAFT', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED', 'MAINTENANCE', 'ARCHIVED'));

CREATE TABLE IF NOT EXISTS auralife.case_notes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    author_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    note_type varchar(32) NOT NULL DEFAULT 'PROGRESS',
    content text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_case_notes_episode_created
    ON auralife.case_notes(case_episode_id, created_at DESC);

CREATE TABLE IF NOT EXISTS auralife.case_assignment_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    assigned_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    assigned_at timestamptz NOT NULL DEFAULT now(),
    unassigned_at timestamptz,
    reason varchar(500)
);

CREATE INDEX IF NOT EXISTS ix_case_assignment_history_episode
    ON auralife.case_assignment_history(case_episode_id, assigned_at DESC);

CREATE TABLE IF NOT EXISTS auralife.case_documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    uploaded_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    file_name varchar(255) NOT NULL,
    content_type varchar(160) NOT NULL,
    file_size bigint NOT NULL CHECK (file_size >= 0),
    file_data bytea NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_case_documents_customer
    ON auralife.case_documents(customer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_case_documents_episode
    ON auralife.case_documents(case_episode_id, created_at DESC);
