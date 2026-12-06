CREATE TABLE auralife.healers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL UNIQUE REFERENCES auralife.users(id) ON DELETE RESTRICT,
    display_name varchar(160) NOT NULL,
    biography text,
    timezone varchar(64),
    active boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.healer_availability (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE CASCADE,
    weekday smallint NOT NULL CHECK (weekday BETWEEN 0 AND 6),
    start_time time NOT NULL,
    end_time time NOT NULL,
    timezone varchar(64) NOT NULL,
    effective_from date,
    effective_to date,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (end_time > start_time),
    CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from)
);

CREATE TABLE auralife.healer_availability_exceptions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE CASCADE,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    available boolean NOT NULL DEFAULT false,
    note varchar(240),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);
