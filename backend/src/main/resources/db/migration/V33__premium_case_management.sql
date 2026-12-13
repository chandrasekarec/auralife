ALTER TABLE auralife.case_episodes
    ADD COLUMN IF NOT EXISTS title varchar(200),
    ADD COLUMN IF NOT EXISTS wellness_category_id uuid REFERENCES auralife.wellness_categories(id),
    ADD COLUMN IF NOT EXISTS wellness_subcategory_id uuid REFERENCES auralife.wellness_subcategories(id),
    ADD COLUMN IF NOT EXISTS program_id uuid REFERENCES auralife.programs(id),
    ADD COLUMN IF NOT EXISTS description text,
    ADD COLUMN IF NOT EXISTS primary_wellness_concern text,
    ADD COLUMN IF NOT EXISTS customer_goals text,
    ADD COLUMN IF NOT EXISTS background_information text,
    ADD COLUMN IF NOT EXISTS preferred_session_format varchar(24),
    ADD COLUMN IF NOT EXISTS preferred_language varchar(32),
    ADD COLUMN IF NOT EXISTS special_instructions text,
    ADD COLUMN IF NOT EXISTS additional_notes text,
    ADD COLUMN IF NOT EXISTS priority varchar(16) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN IF NOT EXISTS created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL;

UPDATE auralife.case_episodes
SET title = COALESCE(title, 'Healing Case ' || case_ref)
WHERE title IS NULL;

ALTER TABLE auralife.case_episodes
    ALTER COLUMN title SET NOT NULL,
    ALTER COLUMN preferred_session_format SET DEFAULT 'DISTANCE',
    ALTER COLUMN preferred_language SET DEFAULT 'English';

ALTER TABLE auralife.case_episodes DROP CONSTRAINT IF EXISTS case_episodes_status_check;
ALTER TABLE auralife.case_episodes
    ADD CONSTRAINT case_episodes_status_check
    CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED', 'MAINTENANCE', 'ARCHIVED'));

ALTER TABLE auralife.case_episodes DROP CONSTRAINT IF EXISTS case_episodes_priority_check;
ALTER TABLE auralife.case_episodes
    ADD CONSTRAINT case_episodes_priority_check
    CHECK (priority IN ('NORMAL', 'HIGH', 'URGENT'));

ALTER TABLE auralife.case_assignment_history
    ADD COLUMN IF NOT EXISTS assigned_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL;

CREATE TABLE IF NOT EXISTS auralife.case_status_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    from_status varchar(20),
    to_status varchar(20) NOT NULL,
    changed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reason varchar(500),
    changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_case_status_history_episode
    ON auralife.case_status_history(case_episode_id, changed_at DESC);

CREATE TABLE IF NOT EXISTS auralife.case_timeline (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    event_type varchar(40) NOT NULL,
    title varchar(160) NOT NULL,
    description text,
    actor_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    event_at timestamptz NOT NULL DEFAULT now(),
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb
);

CREATE INDEX IF NOT EXISTS ix_case_timeline_episode
    ON auralife.case_timeline(case_episode_id, event_at DESC);

ALTER TABLE auralife.case_notes
    ADD COLUMN IF NOT EXISTS shared_with_customer boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS session_observation boolean NOT NULL DEFAULT false;

ALTER TABLE auralife.case_documents
    ADD COLUMN IF NOT EXISTS shared_with_customer boolean NOT NULL DEFAULT true;

ALTER TABLE auralife.payments
    ADD COLUMN IF NOT EXISTS case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS ix_payments_case_episode
    ON auralife.payments(case_episode_id, created_at DESC);

UPDATE auralife.payments py
SET case_episode_id = hp.case_episode_id
FROM auralife.healing_plans hp
WHERE py.healing_plan_id = hp.id
  AND py.case_episode_id IS NULL
  AND hp.case_episode_id IS NOT NULL;

INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description, event_at)
SELECT id, 'CASE_CREATED', 'Case created', 'Healing case record created.', created_at
FROM auralife.case_episodes ce
WHERE NOT EXISTS (
    SELECT 1 FROM auralife.case_timeline ct
    WHERE ct.case_episode_id = ce.id AND ct.event_type = 'CASE_CREATED'
);
