ALTER TABLE auralife.customer_addresses
    ADD COLUMN IF NOT EXISTS address_line varchar(300),
    ADD COLUMN IF NOT EXISTS postal_code varchar(24),
    ADD COLUMN IF NOT EXISTS state varchar(120),
    ADD COLUMN IF NOT EXISTS area varchar(160);

ALTER TABLE auralife.customers
    ADD COLUMN IF NOT EXISTS preferred_name varchar(160),
    ADD COLUMN IF NOT EXISTS date_of_birth date,
    ADD COLUMN IF NOT EXISTS gender varchar(32),
    ADD COLUMN IF NOT EXISTS profile_photo_url varchar(1000),
    ADD COLUMN IF NOT EXISTS alternate_mobile_e164 varchar(20),
    ADD COLUMN IF NOT EXISTS whatsapp_e164 varchar(20),
    ADD COLUMN IF NOT EXISTS preferred_contact_method varchar(24),
    ADD COLUMN IF NOT EXISTS preferred_language varchar(32),
    ADD COLUMN IF NOT EXISTS preferred_session_format varchar(24),
    ADD COLUMN IF NOT EXISTS preferred_communication_time varchar(24),
    ADD COLUMN IF NOT EXISTS preferred_communication_channel varchar(24),
    ADD COLUMN IF NOT EXISTS communication_instructions text,
    ADD COLUMN IF NOT EXISTS emergency_contact_name varchar(160),
    ADD COLUMN IF NOT EXISTS emergency_relationship varchar(80),
    ADD COLUMN IF NOT EXISTS emergency_mobile_e164 varchar(20),
    ADD COLUMN IF NOT EXISTS emergency_alternate_mobile_e164 varchar(20),
    ADD COLUMN IF NOT EXISTS registration_source varchar(24) NOT NULL DEFAULT 'WEBSITE',
    ADD COLUMN IF NOT EXISTS customer_status varchar(24) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS verification_status varchar(24) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS verified_at timestamptz,
    ADD COLUMN IF NOT EXISTS verified_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_customers_phone_e164
    ON auralife.customers(phone_e164);

CREATE TABLE IF NOT EXISTS auralife.customer_consent_records (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    consent_purpose varchar(24) NOT NULL CHECK (consent_purpose IN ('SERVICE', 'PROMOTIONAL')),
    channel varchar(24) NOT NULL CHECK (channel IN ('PRIVACY_POLICY', 'TERMS', 'WHATSAPP', 'SMS', 'EMAIL')),
    accepted boolean NOT NULL,
    consent_version varchar(40) NOT NULL,
    consented_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz,
    recorded_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS ix_customer_consent_customer
    ON auralife.customer_consent_records(customer_id, consent_purpose, consented_at DESC);

CREATE TABLE IF NOT EXISTS auralife.customer_profile_audit (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    actor_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    action varchar(100) NOT NULL,
    changes jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_customer_profile_audit_customer
    ON auralife.customer_profile_audit(customer_id, created_at DESC);
