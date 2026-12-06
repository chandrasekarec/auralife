CREATE TABLE auralife.customers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid UNIQUE REFERENCES auralife.users(id) ON DELETE SET NULL,
    full_name varchar(160) NOT NULL,
    phone_e164 varchar(20) NOT NULL,
    guest_email varchar(254),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (user_id IS NOT NULL OR phone_e164 <> '')
);

CREATE TABLE auralife.customer_addresses (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    city varchar(120),
    country varchar(120),
    timezone varchar(64),
    is_primary boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_customer_primary_address
    ON auralife.customer_addresses(customer_id)
    WHERE is_primary;
