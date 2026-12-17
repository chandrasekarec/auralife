CREATE TABLE auralife.appointment_schedule_change_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    previous_start_at timestamptz NOT NULL,
    previous_end_at timestamptz NOT NULL,
    previous_healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    new_start_at timestamptz NOT NULL,
    new_end_at timestamptz NOT NULL,
    new_healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    reason varchar(1000) NOT NULL,
    changed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_appointment_schedule_history_appointment
    ON auralife.appointment_schedule_change_history(appointment_id, changed_at DESC);
