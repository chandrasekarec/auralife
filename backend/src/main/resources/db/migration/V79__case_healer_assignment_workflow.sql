ALTER TABLE auralife.case_assignment_history
    ADD COLUMN assignment_type varchar(24) NOT NULL DEFAULT 'SUPPORTING';

UPDATE auralife.case_assignment_history cah
SET assignment_type = CASE
    WHEN cah.unassigned_at IS NULL AND ce.healer_id = cah.healer_id THEN 'PRIMARY'
    ELSE 'SUPPORTING'
END
FROM auralife.case_episodes ce
WHERE ce.id = cah.case_episode_id;

WITH duplicate_active AS (
    SELECT id, row_number() OVER (
        PARTITION BY case_episode_id, healer_id
        ORDER BY assigned_at DESC, id DESC
    ) AS assignment_rank
    FROM auralife.case_assignment_history
    WHERE unassigned_at IS NULL
)
UPDATE auralife.case_assignment_history cah
SET unassigned_at = now(),
    end_date = COALESCE(cah.end_date, current_date),
    status = 'REASSIGNED',
    updated_at = now()
FROM duplicate_active da
WHERE da.id = cah.id AND da.assignment_rank > 1;

INSERT INTO auralife.case_assignment_history(
    case_episode_id, healer_id, reason, start_date, status, assignment_type
)
SELECT ce.id, ce.healer_id, 'Existing primary assignment migrated',
       ce.start_date, 'ACTIVE', 'PRIMARY'
FROM auralife.case_episodes ce
WHERE ce.healer_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM auralife.case_assignment_history cah
    WHERE cah.case_episode_id = ce.id AND cah.healer_id = ce.healer_id
      AND cah.unassigned_at IS NULL
  );

ALTER TABLE auralife.case_assignment_history
    ADD CONSTRAINT case_assignment_history_type_check
        CHECK (assignment_type IN ('PRIMARY', 'SUPPORTING'));

ALTER TABLE auralife.case_assignment_history
    DROP CONSTRAINT IF EXISTS case_assignment_history_status_check;

ALTER TABLE auralife.case_assignment_history
    ADD CONSTRAINT case_assignment_history_status_check
        CHECK (status IN (
            'PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED',
            'REASSIGNED', 'COMPLETED', 'CANCELLED', 'REMOVED'
        ));

CREATE UNIQUE INDEX uq_case_assignment_active_healer
    ON auralife.case_assignment_history(case_episode_id, healer_id)
    WHERE unassigned_at IS NULL;

CREATE UNIQUE INDEX uq_case_assignment_active_primary
    ON auralife.case_assignment_history(case_episode_id)
    WHERE assignment_type = 'PRIMARY'
      AND unassigned_at IS NULL
      AND status IN ('PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED');

CREATE TABLE auralife.case_assignment_status_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id uuid NOT NULL REFERENCES auralife.case_assignment_history(id) ON DELETE RESTRICT,
    from_status varchar(24),
    to_status varchar(24) NOT NULL
        CHECK (to_status IN (
            'PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED',
            'REASSIGNED', 'COMPLETED', 'CANCELLED', 'REMOVED'
        )),
    changed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    changed_at timestamptz NOT NULL DEFAULT now(),
    reason varchar(500) NOT NULL
);

CREATE INDEX ix_case_assignment_status_history_assignment
    ON auralife.case_assignment_status_history(assignment_id, changed_at DESC);

INSERT INTO auralife.case_assignment_status_history(
    assignment_id, from_status, to_status, changed_by, changed_at, reason
)
SELECT id, NULL, status, assigned_by, assigned_at,
       COALESCE(NULLIF(trim(reason), ''), 'Assignment history migrated')
FROM auralife.case_assignment_history;
