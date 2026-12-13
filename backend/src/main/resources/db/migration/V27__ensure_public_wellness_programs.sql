INSERT INTO auralife.programs
    (slug, session_count, session_duration_minutes, active, published, price_amount, currency)
VALUES
    ('diabetes', 7, 30, true, true, NULL, NULL),
    ('cardiac-bypass-support', 7, 30, true, true, NULL, NULL),
    ('knee-joint-pain', 7, 30, true, true, NULL, NULL),
    ('parental-couple', 7, 30, true, true, NULL, NULL),
    ('financial-healing', 7, 30, true, true, NULL, NULL),
    ('adhd-addiction', 7, 30, true, true, NULL, NULL),
    ('free-sample', 1, 30, true, true, 0, 'INR')
ON CONFLICT (slug) DO UPDATE
SET active = EXCLUDED.active,
    published = EXCLUDED.published,
    session_count = COALESCE(auralife.programs.session_count, EXCLUDED.session_count),
    session_duration_minutes = COALESCE(auralife.programs.session_duration_minutes, EXCLUDED.session_duration_minutes),
    updated_at = now();

INSERT INTO auralife.program_translations
    (program_id, locale, title, description, intended_audience, objectives, session_process)
SELECT p.id,
       'en',
       seed.title,
       seed.description,
       'People seeking complementary wellness support.',
       '["Discuss a personal wellness intention.","Receive complementary wellbeing support.","Use the session alongside appropriate professional care."]'::jsonb,
       '[]'::jsonb
FROM auralife.programs p
JOIN (VALUES
    ('diabetes', 'Diabetes Management', 'Complementary wellbeing support alongside your usual diabetes care.'),
    ('cardiac-bypass-support', 'Cardiac & Heart Support', 'A calm, complementary wellbeing experience alongside professional care.'),
    ('knee-joint-pain', 'Arthritis & Joint Relief', 'Complementary support for people seeking joint and mobility wellbeing.'),
    ('parental-couple', 'Parental Care from Afar', 'A caring distance-support option for one or both parents.'),
    ('financial-healing', 'Financial & Career Prosperity', 'Reflective wellness support for personal work and financial goals.'),
    ('adhd-addiction', 'ADHD & Addiction Recovery', 'Confidential complementary wellbeing support for focus and recovery journeys.'),
    ('free-sample', 'Free Sample Healing', 'An introductory sample session for first-time clients.')
) AS seed(slug, title, description) ON seed.slug = p.slug
ON CONFLICT (program_id, locale) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    intended_audience = EXCLUDED.intended_audience;

INSERT INTO auralife.program_session_types (program_id, session_type)
SELECT p.id, types.session_type
FROM auralife.programs p
CROSS JOIN (VALUES ('ONLINE'), ('DISTANCE'), ('IN_PERSON')) AS types(session_type)
WHERE p.slug IN (
    'diabetes',
    'cardiac-bypass-support',
    'knee-joint-pain',
    'parental-couple',
    'financial-healing',
    'adhd-addiction',
    'free-sample'
)
ON CONFLICT (program_id, session_type) DO NOTHING;
