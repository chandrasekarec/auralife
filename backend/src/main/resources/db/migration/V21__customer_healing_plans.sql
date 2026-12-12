CREATE TABLE auralife.healing_plans (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    program_id uuid NOT NULL REFERENCES auralife.programs(id) ON DELETE RESTRICT,
    monthly_frequency integer NOT NULL DEFAULT 7
        CHECK (monthly_frequency > 0),
    session_type varchar(20) NOT NULL
        CHECK (session_type IN ('ONLINE', 'DISTANCE', 'IN_PERSON')),
    status varchar(20) NOT NULL DEFAULT 'PENDING_PAYMENT'
        CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAUSED', 'CANCELLED')),
    starts_on date NOT NULL,
    ends_on date,
    payment_verified_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK (ends_on IS NULL OR ends_on >= starts_on)
);

CREATE UNIQUE INDEX uq_healing_plan_customer
    ON auralife.healing_plans(customer_id);

CREATE TABLE auralife.healing_plan_sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id uuid NOT NULL REFERENCES auralife.healing_plans(id) ON DELETE CASCADE,
    appointment_id uuid UNIQUE REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    period_month date NOT NULL,
    slot_index integer NOT NULL CHECK (slot_index > 0),
    scheduled_start_at timestamptz,
    scheduled_end_at timestamptz,
    status varchar(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SCHEDULED', 'COMPLETED', 'CANCELLED', 'RESCHEDULED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (plan_id, period_month, slot_index),
    UNIQUE (plan_id, scheduled_start_at),
    CHECK (
        (status = 'PENDING' AND scheduled_start_at IS NULL AND scheduled_end_at IS NULL AND appointment_id IS NULL)
        OR
        (status <> 'PENDING' AND scheduled_start_at IS NOT NULL
            AND scheduled_end_at > scheduled_start_at AND appointment_id IS NOT NULL)
    )
);

CREATE INDEX ix_healing_plan_sessions_plan_month
    ON auralife.healing_plan_sessions(plan_id, period_month, slot_index);

ALTER TABLE auralife.payments
    ADD COLUMN healing_plan_id uuid REFERENCES auralife.healing_plans(id) ON DELETE RESTRICT,
    ADD COLUMN payment_reference varchar(160);

CREATE UNIQUE INDEX uq_payments_payment_reference
    ON auralife.payments(payment_reference)
    WHERE payment_reference IS NOT NULL;

CREATE INDEX ix_payments_healing_plan
    ON auralife.payments(healing_plan_id, status, created_at DESC);
