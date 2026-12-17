CREATE TABLE IF NOT EXISTS auralife.translation_resources (
    translation_key varchar(180) PRIMARY KEY,
    english_source text NOT NULL,
    translations jsonb NOT NULL DEFAULT '{}'::jsonb,
    module_name varchar(80) NOT NULL,
    translation_status varchar(32) NOT NULL DEFAULT 'PENDING_TRANSLATION'
        CHECK (translation_status IN (
            'PENDING_TRANSLATION','TRANSLATED','PENDING_VERIFICATION',
            'VERIFIED','REJECTED','NEEDS_CORRECTION'
        )),
    verification_status varchar(32) NOT NULL DEFAULT 'PENDING_VERIFICATION'
        CHECK (verification_status IN (
            'PENDING_VERIFICATION','VERIFIED','REJECTED','NEEDS_CORRECTION'
        )),
    reviewer_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reviewer_name varchar(160),
    correction_comment text,
    last_updated_at timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_translation_resources_module
    ON auralife.translation_resources(module_name, verification_status);

CREATE TABLE IF NOT EXISTS auralife.translation_review_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    translation_key varchar(180) NOT NULL
        REFERENCES auralife.translation_resources(translation_key) ON DELETE CASCADE,
    reviewer_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reviewer_name varchar(160),
    action varchar(32) NOT NULL,
    comment text,
    previous_status varchar(32),
    next_status varchar(32),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.translation_glossary (
    term_key varchar(180) PRIMARY KEY,
    english_term varchar(180) NOT NULL,
    tamil_term varchar(180),
    hindi_term varchar(180),
    tanglish_term varchar(180),
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    last_updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.translation_languages (
    locale varchar(16) PRIMARY KEY,
    display_name varchar(80) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    is_default boolean NOT NULL DEFAULT false,
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO auralife.translation_languages(locale, display_name, enabled, is_default)
VALUES
    ('en', 'English', true, true),
    ('ta', 'Tamil', true, false),
    ('tx', 'Tanglish', true, false),
    ('hi', 'Hindi', true, false)
ON CONFLICT (locale) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    enabled = EXCLUDED.enabled,
    is_default = EXCLUDED.is_default,
    updated_at = now();

INSERT INTO auralife.translation_glossary(term_key, english_term)
VALUES
    ('customer', 'Customer'),
    ('healing_case', 'Healing Case'),
    ('episode', 'Episode'),
    ('session', 'Session'),
    ('practitioner', 'Practitioner'),
    ('lead_practitioner', 'Lead Practitioner'),
    ('booking', 'Booking'),
    ('appointment', 'Appointment'),
    ('progress', 'Progress'),
    ('feedback', 'Feedback'),
    ('wellness_report', 'Wellness Report')
ON CONFLICT (term_key) DO NOTHING;

INSERT INTO auralife.translation_resources(
    translation_key, english_source, translations, module_name,
    translation_status, verification_status
)
VALUES
    ('login', 'Sign in', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('bookHealing', 'Request an appointment', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.customer', 'Customer', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.practitioner', 'Practitioner', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.booking', 'Booking', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.appointment', 'Appointment', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.session', 'Session', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.progress', 'Progress', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.feedback', 'Feedback', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.save', 'Save', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.cancel', 'Cancel', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.submit', 'Submit', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.confirm', 'Confirm', '{}'::jsonb, 'common', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION'),
    ('common.required', 'This field is required.', '{}'::jsonb, 'validation', 'PENDING_TRANSLATION', 'PENDING_VERIFICATION')
ON CONFLICT (translation_key) DO NOTHING;
