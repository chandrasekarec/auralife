ALTER TABLE auralife.case_episodes
    ADD COLUMN IF NOT EXISTS affected_body_area varchar(160),
    ADD COLUMN IF NOT EXISTS concern_started_date date,
    ADD COLUMN IF NOT EXISTS previous_treatments text,
    ADD COLUMN IF NOT EXISTS preferred_days varchar(160),
    ADD COLUMN IF NOT EXISTS preferred_time varchar(160);

COMMENT ON COLUMN auralife.case_episodes.affected_body_area IS
    'Optional body area affected by this independent healing case.';
COMMENT ON COLUMN auralife.case_episodes.concern_started_date IS
    'Date the concern for this independent healing case began.';
COMMENT ON COLUMN auralife.case_episodes.previous_treatments IS
    'Prior treatments or healing history supplied for this independent healing case.';
COMMENT ON COLUMN auralife.case_episodes.preferred_days IS
    'Customer preferred days for sessions for this independent healing case.';
COMMENT ON COLUMN auralife.case_episodes.preferred_time IS
    'Customer preferred time for sessions for this independent healing case.';
