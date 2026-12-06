ALTER TABLE auralife.appointments
    ADD COLUMN scheduled_end_at timestamptz,
    ADD COLUMN idempotency_key varchar(80),
    ADD COLUMN request_fingerprint char(64);

ALTER TABLE auralife.appointments
    ADD CONSTRAINT ck_appointments_scheduled_range
        CHECK (
            scheduled_end_at IS NULL
            OR (scheduled_start_at IS NOT NULL AND scheduled_end_at > scheduled_start_at)
        ),
    ADD CONSTRAINT ck_appointments_scheduling_complete
        CHECK (
            status NOT IN ('CONFIRMED', 'RESCHEDULED')
            OR (scheduled_start_at IS NOT NULL AND scheduled_end_at IS NOT NULL AND healer_id IS NOT NULL)
        ),
    ADD CONSTRAINT ck_appointments_idempotency_pair
        CHECK (
            (idempotency_key IS NULL AND request_fingerprint IS NULL)
            OR (idempotency_key IS NOT NULL AND request_fingerprint IS NOT NULL)
        );

CREATE UNIQUE INDEX uq_appointments_idempotency_key
    ON auralife.appointments(idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX ix_appointments_healer_schedule_range
    ON auralife.appointments(healer_id, scheduled_start_at, scheduled_end_at)
    WHERE healer_id IS NOT NULL AND scheduled_start_at IS NOT NULL AND scheduled_end_at IS NOT NULL;
