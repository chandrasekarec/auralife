CREATE TABLE auralife.testimonials (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid REFERENCES auralife.customers(id) ON DELETE SET NULL,
    locale varchar(16) NOT NULL,
    display_name varchar(120),
    content text NOT NULL,
    rating smallint CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    consent_version varchar(80) NOT NULL,
    consented_at timestamptz NOT NULL,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_at timestamptz,
    published boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.application_settings (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    setting_key varchar(120) NOT NULL UNIQUE,
    value jsonb NOT NULL,
    public boolean NOT NULL DEFAULT false,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.media_assets (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    bucket_name varchar(120) NOT NULL,
    object_key varchar(500) NOT NULL,
    content_type varchar(120) NOT NULL,
    size_bytes bigint NOT NULL CHECK (size_bytes > 0),
    private boolean NOT NULL DEFAULT true,
    owner_user_id uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (bucket_name, object_key)
);
