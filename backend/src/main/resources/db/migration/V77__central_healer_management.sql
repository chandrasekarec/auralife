ALTER TABLE auralife.healers
    ADD COLUMN healer_code varchar(24),
    ADD COLUMN full_name varchar(160),
    ADD COLUMN date_of_birth date,
    ADD COLUMN gender varchar(32),
    ADD COLUMN mobile_number varchar(32),
    ADD COLUMN whatsapp_number varchar(32),
    ADD COLUMN personal_email varchar(254),
    ADD COLUMN preferred_language varchar(64),
    ADD COLUMN practitioner_type varchar(120),
    ADD COLUMN certifications text,
    ADD COLUMN experience_years smallint NOT NULL DEFAULT 0
        CHECK (experience_years BETWEEN 0 AND 80),
    ADD COLUMN areas_of_practice text,
    ADD COLUMN profile_description text,
    ADD COLUMN distance_healing boolean NOT NULL DEFAULT true,
    ADD COLUMN in_person_healing boolean NOT NULL DEFAULT false,
    ADD COLUMN supported_session_types text NOT NULL DEFAULT 'DISTANCE',
    ADD COLUMN default_session_duration smallint NOT NULL DEFAULT 60
        CHECK (default_session_duration BETWEEN 15 AND 240),
    ADD COLUMN max_daily_sessions smallint NOT NULL DEFAULT 6
        CHECK (max_daily_sessions BETWEEN 1 AND 100);

UPDATE auralife.healers
SET healer_code = COALESCE(healer_code,
        'ALH-' || upper(substr(replace(id::text, '-', ''), 1, 12))),
    full_name = COALESCE(full_name, display_name);

ALTER TABLE auralife.healers
    ALTER COLUMN healer_code SET NOT NULL;

CREATE UNIQUE INDEX uq_healers_healer_code ON auralife.healers(healer_code);
ALTER TABLE auralife.healers ALTER COLUMN full_name SET NOT NULL;
CREATE INDEX ix_healers_experience ON auralife.healers(experience_years);
CREATE INDEX ix_healers_preferred_language ON auralife.healers(preferred_language);

CREATE TABLE auralife.healer_documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    document_name varchar(255) NOT NULL,
    category varchar(32) NOT NULL CHECK (category IN (
        'IDENTITY', 'QUALIFICATION', 'CERTIFICATION', 'TRAINING', 'AGREEMENT', 'OTHER'
    )),
    file_name varchar(255) NOT NULL,
    content_type varchar(160) NOT NULL,
    file_size bigint NOT NULL CHECK (file_size BETWEEN 1 AND 10485760),
    file_data bytea NOT NULL,
    expires_on date,
    verification_status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'EXPIRED')),
    verified_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    uploaded_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    uploaded_at timestamptz NOT NULL DEFAULT now(),
    verified_at timestamptz
);

CREATE INDEX ix_healer_documents_healer_uploaded
    ON auralife.healer_documents(healer_id, uploaded_at DESC);
