CREATE TABLE IF NOT EXISTS auralife.wellness_programs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    subcategory_id uuid NOT NULL REFERENCES auralife.wellness_subcategories(id),
    name varchar(160) NOT NULL,
    slug varchar(100) NOT NULL,
    description varchar(500) NOT NULL DEFAULT '',
    display_order integer NOT NULL DEFAULT 0,
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_wellness_program_subcategory_name UNIQUE (subcategory_id, name),
    CONSTRAINT uq_wellness_program_slug UNIQUE (slug)
);

CREATE INDEX IF NOT EXISTS ix_wellness_programs_subcategory_order
    ON auralife.wellness_programs(subcategory_id, is_active, display_order);

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS wellness_program_id uuid;

ALTER TABLE auralife.appointments
    ADD CONSTRAINT fk_appointments_wellness_program
        FOREIGN KEY (wellness_program_id) REFERENCES auralife.wellness_programs(id);
