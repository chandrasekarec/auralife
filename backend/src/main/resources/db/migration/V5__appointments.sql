CREATE TABLE auralife.appointments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    program_id uuid NOT NULL REFERENCES auralife.programs(id) ON DELETE RESTRICT,
    healer_id uuid REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    requested_start_at timestamptz NOT NULL,
    scheduled_start_at timestamptz,
    timezone varchar(64) NOT NULL,
    session_type varchar(20) NOT NULL CHECK (session_type IN ('ONLINE', 'DISTANCE', 'IN_PERSON')),
    status varchar(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED', 'CANCELLED', 'REJECTED')),
    request_source varchar(24) NOT NULL
        CHECK (request_source IN ('GUEST', 'CUSTOMER_ACCOUNT', 'ADMIN')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (status NOT IN ('CONFIRMED', 'RESCHEDULED') OR scheduled_start_at IS NOT NULL),
    CHECK (status NOT IN ('CONFIRMED', 'RESCHEDULED') OR healer_id IS NOT NULL)
);

CREATE TABLE auralife.appointment_status_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    previous_status varchar(20),
    new_status varchar(20) NOT NULL
        CHECK (new_status IN ('PENDING', 'CONFIRMED', 'RESCHEDULED', 'COMPLETED', 'CANCELLED', 'REJECTED')),
    changed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.appointment_consents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid NOT NULL REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    consent_type varchar(32) NOT NULL CHECK (consent_type IN ('PRIVACY', 'WELLNESS_DISCLAIMER')),
    policy_version varchar(80) NOT NULL,
    accepted_at timestamptz NOT NULL,
    UNIQUE (appointment_id, consent_type)
);
