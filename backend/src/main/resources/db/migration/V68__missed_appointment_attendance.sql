ALTER TABLE auralife.appointments
    DROP CONSTRAINT IF EXISTS appointments_status_check;

ALTER TABLE auralife.appointments
    ADD CONSTRAINT appointments_status_check
    CHECK (status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED', 'CANCELLED', 'REJECTED', 'NO_SHOW'));

ALTER TABLE auralife.appointment_status_history
    DROP CONSTRAINT IF EXISTS appointment_status_history_new_status_check;

ALTER TABLE auralife.appointment_status_history
    ADD CONSTRAINT appointment_status_history_new_status_check
    CHECK (new_status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED', 'CANCELLED', 'REJECTED', 'NO_SHOW'));

CREATE TABLE auralife.appointment_attendance_records (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    attendance_status varchar(32) NOT NULL CHECK (
        attendance_status IN (
            'ATTENDED',
            'CUSTOMER_NO_SHOW',
            'HEALER_UNAVAILABLE',
            'CUSTOMER_CANCELLED',
            'HEALER_CANCELLED'
        )
    ),
    appointment_start_at timestamptz NOT NULL,
    healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    reason varchar(100) NOT NULL,
    remarks varchar(2000),
    reported_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    recorded_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_appointment_attendance_recorded
    ON auralife.appointment_attendance_records(appointment_start_at DESC, recorded_at DESC);

CREATE INDEX ix_appointment_attendance_appointment
    ON auralife.appointment_attendance_records(appointment_id, recorded_at DESC);

CREATE TABLE auralife.appointment_reschedule_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    requested_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    requested_by_role varchar(16) NOT NULL CHECK (requested_by_role IN ('CUSTOMER', 'HEALER')),
    reason varchar(100) NOT NULL,
    remarks varchar(2000),
    requested_start_at timestamptz,
    requested_healer_id uuid REFERENCES auralife.healers(id) ON DELETE SET NULL,
    status varchar(16) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    rejected_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    decided_at timestamptz,
    decision_notes varchar(1000),
    requested_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_appointment_reschedule_requests_status_date
    ON auralife.appointment_reschedule_requests(status, requested_at DESC);

CREATE INDEX ix_appointment_reschedule_requests_appointment
    ON auralife.appointment_reschedule_requests(appointment_id, requested_at DESC);

CREATE UNIQUE INDEX ux_appointment_reschedule_request_pending
    ON auralife.appointment_reschedule_requests(appointment_id)
    WHERE status = 'PENDING';

ALTER TABLE auralife.appointment_schedule_change_history
    ADD COLUMN reschedule_request_id uuid
        REFERENCES auralife.appointment_reschedule_requests(id) ON DELETE SET NULL,
    ADD COLUMN requested_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL;
