CREATE TABLE auralife.therapy_sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL UNIQUE REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    status varchar(20) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'MISSED', 'CANCELLED')),
    actual_start_at timestamptz,
    actual_end_at timestamptz,
    duration_minutes smallint CHECK (duration_minutes IS NULL OR duration_minutes > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (actual_end_at IS NULL OR actual_start_at IS NULL OR actual_end_at > actual_start_at)
);

CREATE TABLE auralife.session_notes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    therapy_session_id uuid NOT NULL REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    author_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    note_ciphertext bytea NOT NULL,
    encryption_key_version varchar(40) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
