CREATE TABLE IF NOT EXISTS auralife.pricing_configurations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    configuration_type varchar(24) NOT NULL
        CHECK (configuration_type IN ('SERVICE','HEALING_PACKAGE','MAINTENANCE_PACKAGE','DISCOUNT')),
    code varchar(80) NOT NULL UNIQUE,
    name varchar(160) NOT NULL,
    description varchar(1000),
    session_type varchar(20)
        CHECK (session_type IS NULL OR session_type IN ('ONLINE','DISTANCE','IN_PERSON')),
    session_duration_minutes integer
        CHECK (session_duration_minutes IS NULL OR session_duration_minutes BETWEEN 1 AND 1440),
    standard_price numeric(12,2) NOT NULL DEFAULT 0 CHECK (standard_price >= 0),
    discounted_price numeric(12,2) CHECK (discounted_price IS NULL OR discounted_price >= 0),
    tax_applicable boolean NOT NULL DEFAULT false,
    active boolean NOT NULL DEFAULT true,
    effective_from date NOT NULL,
    session_count integer
        CHECK (session_count IS NULL OR session_count BETWEEN 1 AND 365),
    validity_days integer
        CHECK (validity_days IS NULL OR validity_days BETWEEN 1 AND 3650),
    discount_type varchar(24)
        CHECK (discount_type IS NULL OR discount_type IN ('PERCENTAGE','FIXED_AMOUNT')),
    discount_value numeric(12,2)
        CHECK (discount_value IS NULL OR discount_value >= 0),
    max_discount_amount numeric(12,2)
        CHECK (max_discount_amount IS NULL OR max_discount_amount >= 0),
    coupon_code varchar(80),
    offer_start_at timestamptz,
    offer_end_at timestamptz,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK (discounted_price IS NULL OR discounted_price <= standard_price),
    CHECK (offer_start_at IS NULL OR offer_end_at IS NULL OR offer_end_at >= offer_start_at),
    CHECK (coupon_code IS NULL OR btrim(coupon_code) <> '')
);

CREATE TABLE IF NOT EXISTS auralife.pricing_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    configuration_id uuid NOT NULL REFERENCES auralife.pricing_configurations(id) ON DELETE RESTRICT,
    change_type varchar(24) NOT NULL
        CHECK (change_type IN ('CREATED','UPDATED','DEACTIVATED')),
    previous_snapshot jsonb,
    new_snapshot jsonb,
    reason varchar(1000) NOT NULL,
    changed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.pricing_authorizations (
    lead_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    authorized_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    authorized_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz,
    revoked_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    revocation_reason varchar(1000),
    PRIMARY KEY (lead_user_id)
);

CREATE TABLE IF NOT EXISTS auralife.pricing_snapshots (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_type varchar(24) NOT NULL
        CHECK (source_type IN ('APPOINTMENT','HEALING_PLAN','INVOICE')),
    source_id uuid NOT NULL,
    configuration_id uuid REFERENCES auralife.pricing_configurations(id) ON DELETE RESTRICT,
    snapshot jsonb NOT NULL,
    confirmed_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (source_type, source_id)
);

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS pricing_snapshot_id uuid REFERENCES auralife.pricing_snapshots(id) ON DELETE RESTRICT;
ALTER TABLE auralife.healing_plans
    ADD COLUMN IF NOT EXISTS pricing_snapshot_id uuid REFERENCES auralife.pricing_snapshots(id) ON DELETE RESTRICT;
ALTER TABLE auralife.invoices
    ADD COLUMN IF NOT EXISTS pricing_snapshot_id uuid REFERENCES auralife.pricing_snapshots(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS ix_pricing_configurations_lookup
    ON auralife.pricing_configurations(configuration_type, active, effective_from, session_type, session_count);
CREATE INDEX IF NOT EXISTS ix_pricing_history_configuration
    ON auralife.pricing_history(configuration_id, changed_at DESC);
CREATE INDEX IF NOT EXISTS ix_pricing_authorizations_active
    ON auralife.pricing_authorizations(lead_user_id)
    WHERE revoked_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_pricing_snapshots_source
    ON auralife.pricing_snapshots(source_type, source_id);

INSERT INTO auralife.pricing_configurations(
    configuration_type, code, name, description, session_type,
    session_duration_minutes, standard_price, discounted_price, tax_applicable,
    active, effective_from, session_count, validity_days
)
SELECT 'SERVICE', 'DISTANCE_HEALING', 'Distance Healing', 'Configurable distance healing session price.',
       'DISTANCE', 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='active_session_rate'), 300), NULL::numeric,
       false, true, current_date, NULL::integer, NULL::integer
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='DISTANCE_HEALING')
UNION ALL
SELECT 'SERVICE', 'IN_PERSON_HEALING', 'In-Person Healing', 'Configurable in-person healing session price.',
       'IN_PERSON', 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='active_session_rate'), 300), NULL::numeric,
       false, true, current_date, NULL::integer, NULL::integer
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='IN_PERSON_HEALING')
UNION ALL
SELECT 'SERVICE', 'ONLINE_HEALING', 'Online Healing', 'Configurable online healing session price.',
       'ONLINE', 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='active_session_rate'), 300), NULL::numeric,
       false, true, current_date, NULL::integer, NULL::integer
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='ONLINE_HEALING')
UNION ALL
SELECT 'SERVICE', 'FREE_TRIAL_SESSION', 'Free Trial Session', 'Free trial session configured without a charge.',
       NULL, 60, 0, NULL::numeric, false, true, current_date, NULL::integer, NULL::integer
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='FREE_TRIAL_SESSION')
UNION ALL
SELECT 'HEALING_PACKAGE', 'HEALING_PACKAGE_18', '18 Sessions – Standard Healing Package',
       'Standard healing package with 18 sessions.',
       NULL, 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='active_session_rate'), 300) * 18,
       NULL::numeric, false, true, current_date, 18, 365
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='HEALING_PACKAGE_18')
UNION ALL
SELECT 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_4', '4 Sessions Maintenance Package',
       'Configurable four-session maintenance package.',
       NULL, 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='maintenance_session_rate'), 250) * 4,
       NULL::numeric, false, true, current_date, 4, 120
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='MAINTENANCE_PACKAGE_4')
UNION ALL
SELECT 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_3', '3 Sessions Maintenance Package',
       'Configurable three-session maintenance package.',
       NULL, 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='maintenance_session_rate'), 250) * 3,
       NULL::numeric, false, true, current_date, 3, 90
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='MAINTENANCE_PACKAGE_3')
UNION ALL
SELECT 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_2', '2 Sessions Maintenance Package',
       'Configurable two-session maintenance package.',
       NULL, 60, COALESCE((SELECT value::numeric FROM auralife.practice_settings WHERE key='maintenance_session_rate'), 250) * 2,
       NULL::numeric, false, true, current_date, 2, 60
WHERE NOT EXISTS (SELECT 1 FROM auralife.pricing_configurations WHERE code='MAINTENANCE_PACKAGE_2');

CREATE OR REPLACE FUNCTION auralife.reject_pricing_snapshot_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'pricing snapshots are immutable';
END;
$$;

DROP TRIGGER IF EXISTS trg_pricing_snapshots_append_only ON auralife.pricing_snapshots;
CREATE TRIGGER trg_pricing_snapshots_append_only
    BEFORE UPDATE OR DELETE ON auralife.pricing_snapshots
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_pricing_snapshot_mutation();
