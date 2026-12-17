ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS duration_minutes smallint,
    ADD COLUMN IF NOT EXISTS preferred_language varchar(32),
    ADD COLUMN IF NOT EXISTS special_instructions text,
    ADD COLUMN IF NOT EXISTS supporting_document_names jsonb NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE auralife.appointments
    DROP CONSTRAINT IF EXISTS appointments_status_check;
ALTER TABLE auralife.appointments
    ADD CONSTRAINT appointments_status_check
    CHECK (status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED',
                      'CANCELLED', 'REJECTED', 'NO_SHOW'));

ALTER TABLE auralife.appointment_status_history
    DROP CONSTRAINT IF EXISTS appointment_status_history_new_status_check;
ALTER TABLE auralife.appointment_status_history
    ADD CONSTRAINT appointment_status_history_new_status_check
    CHECK (new_status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED',
                          'CANCELLED', 'REJECTED', 'NO_SHOW'));

CREATE TABLE IF NOT EXISTS auralife.appointment_slot_reservations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    requested_start_at timestamptz NOT NULL,
    requested_end_at timestamptz NOT NULL,
    reservation_token uuid NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz,
    appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (requested_end_at > requested_start_at),
    CHECK (consumed_at IS NULL OR appointment_id IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS ix_appointment_slot_reservations_active
    ON auralife.appointment_slot_reservations(healer_id, requested_start_at, requested_end_at)
    WHERE consumed_at IS NULL;

CREATE TABLE IF NOT EXISTS auralife.appointment_assignment_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    previous_healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    new_healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    assignment_type varchar(24) NOT NULL
        CHECK (assignment_type IN ('INITIAL', 'REASSIGNED', 'REMOVED')),
    reason varchar(1000),
    assigned_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    assigned_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_appointment_assignment_history_appointment
    ON auralife.appointment_assignment_history(appointment_id, assigned_at DESC);
