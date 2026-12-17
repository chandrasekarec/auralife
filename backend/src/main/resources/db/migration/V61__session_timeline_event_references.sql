ALTER TABLE auralife.case_timeline
    ADD COLUMN IF NOT EXISTS event_reference varchar(120),
    ADD COLUMN IF NOT EXISTS source_type varchar(40),
    ADD COLUMN IF NOT EXISTS source_id uuid;

CREATE UNIQUE INDEX IF NOT EXISTS uq_case_timeline_event_reference
    ON auralife.case_timeline(case_episode_id, event_reference)
    WHERE event_reference IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_case_timeline_source
    ON auralife.case_timeline(source_type, source_id);
