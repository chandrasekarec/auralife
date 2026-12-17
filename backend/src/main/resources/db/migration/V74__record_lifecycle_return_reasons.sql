ALTER TABLE auralife.record_lifecycle_history
    ADD COLUMN IF NOT EXISTS reason varchar(1000);
