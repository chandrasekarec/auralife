ALTER TABLE auralife.translation_resources
    ADD COLUMN IF NOT EXISTS reviewer_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewer_name varchar(160),
    ADD COLUMN IF NOT EXISTS correction_comment text,
    ADD COLUMN IF NOT EXISTS last_updated_at timestamptz NOT NULL DEFAULT now();

CREATE INDEX IF NOT EXISTS ix_translation_resources_reviewer_status
    ON auralife.translation_resources(reviewer_id, verification_status, last_updated_at DESC);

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
