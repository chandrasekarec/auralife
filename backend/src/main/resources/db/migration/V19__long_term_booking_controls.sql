ALTER TABLE auralife.customers
    ADD COLUMN free_sample_used_at timestamptz;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
UPDATE auralife.appointments appointment
SET customer_id = duplicate_guest.canonical_id
FROM duplicate_guest
WHERE appointment.customer_id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
UPDATE auralife.payments payment
SET customer_id = duplicate_guest.canonical_id
FROM duplicate_guest
WHERE payment.customer_id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
UPDATE auralife.customer_addresses address
SET is_primary = false
FROM duplicate_guest
WHERE address.customer_id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id
  AND address.is_primary = true;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
UPDATE auralife.customer_addresses address
SET customer_id = duplicate_guest.canonical_id
FROM duplicate_guest
WHERE address.customer_id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
UPDATE auralife.testimonials testimonial
SET customer_id = NULL
FROM duplicate_guest
WHERE testimonial.customer_id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id;

WITH duplicate_guest AS (
    SELECT id,
           first_value(id) OVER (
               PARTITION BY phone_e164
               ORDER BY created_at, id
           ) AS canonical_id
    FROM auralife.customers
    WHERE user_id IS NULL
)
DELETE FROM auralife.customers customer
USING duplicate_guest
WHERE customer.id = duplicate_guest.id
  AND duplicate_guest.id <> duplicate_guest.canonical_id;

UPDATE auralife.customers c
SET free_sample_used_at = (
    SELECT MIN(a.created_at)
    FROM auralife.appointments a
    WHERE a.customer_id = c.id
)
WHERE EXISTS (
    SELECT 1
    FROM auralife.appointments a
    WHERE a.customer_id = c.id
);

ALTER TABLE auralife.appointments
    ADD COLUMN booking_type varchar(20) NOT NULL DEFAULT 'PAID'
        CHECK (booking_type IN ('FREE_SAMPLE', 'PAID'));

CREATE TABLE auralife.healer_booking_settings (
    healer_id uuid PRIMARY KEY REFERENCES auralife.healers(id) ON DELETE CASCADE,
    monthly_booking_frequency smallint NOT NULL DEFAULT 7
        CHECK (monthly_booking_frequency BETWEEN 1 AND 31),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO auralife.healer_booking_settings (healer_id)
SELECT id FROM auralife.healers;

CREATE TABLE auralife.healer_daily_availability (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE CASCADE,
    available_date date NOT NULL,
    daily_capacity smallint NOT NULL CHECK (daily_capacity BETWEEN 1 AND 100),
    time_slots jsonb NOT NULL DEFAULT '[]'::jsonb,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (healer_id, available_date),
    CHECK (
        jsonb_typeof(time_slots) = 'array'
        AND jsonb_array_length(time_slots) > 0
    )
);

CREATE INDEX ix_healer_daily_availability_date
    ON auralife.healer_daily_availability(available_date, active);

CREATE UNIQUE INDEX uq_customers_phone_e164
    ON auralife.customers(phone_e164)
    WHERE user_id IS NULL;
