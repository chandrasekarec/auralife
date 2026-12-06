CREATE TABLE auralife.payments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    amount numeric(12, 2) NOT NULL CHECK (amount >= 0),
    currency char(3) NOT NULL,
    payment_method varchar(32) NOT NULL
        CHECK (payment_method IN ('CASH', 'BANK_TRANSFER', 'MANUAL', 'OTHER')),
    status varchar(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED', 'CANCELLED')),
    paid_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.payment_transactions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id uuid NOT NULL REFERENCES auralife.payments(id) ON DELETE RESTRICT,
    amount numeric(12, 2) NOT NULL CHECK (amount >= 0),
    currency char(3) NOT NULL,
    transaction_reference varchar(160),
    status varchar(24) NOT NULL,
    recorded_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    recorded_at timestamptz NOT NULL DEFAULT now()
);
