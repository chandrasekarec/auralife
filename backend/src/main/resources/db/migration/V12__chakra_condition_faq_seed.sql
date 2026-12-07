CREATE TABLE auralife.chakras (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug varchar(80) NOT NULL UNIQUE,
    color char(7) NOT NULL CHECK (color ~ '^#[0-9A-Fa-f]{6}$'),
    sort_order smallint NOT NULL UNIQUE CHECK (sort_order BETWEEN 1 AND 11),
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.chakra_translations (
    chakra_id uuid NOT NULL REFERENCES auralife.chakras(id) ON DELETE CASCADE,
    locale varchar(16) NOT NULL,
    name varchar(120) NOT NULL,
    location varchar(240),
    description text NOT NULL,
    PRIMARY KEY (chakra_id, locale)
);

INSERT INTO auralife.chakras (slug, color, sort_order) VALUES
    ('basic', '#A66F55', 1),
    ('sex', '#B58A62', 2),
    ('meng-mein', '#B56D79', 3),
    ('navel', '#D3A05D', 4),
    ('spleen', '#83A17A', 5),
    ('solar-plexus', '#C8AE68', 6),
    ('heart-front', '#72A786', 7),
    ('heart-back', '#649079', 8),
    ('throat', '#64AAB5', 9),
    ('ajna', '#789AC3', 10),
    ('crown', '#8E7DC1', 11)
ON CONFLICT (slug) DO NOTHING;

INSERT INTO auralife.chakra_translations (chakra_id, locale, name, location, description)
SELECT id, 'en', name, location, description
FROM auralife.chakras
JOIN (VALUES
    ('basic', 'Basic', 'Base of the torso', 'Shown at the base of the torso in this model.'),
    ('sex', 'Sex', 'Lower torso', 'Shown in the lower torso in this model.'),
    ('meng-mein', 'Meng Mein', 'Lower back', 'Shown at the lower back in this model.'),
    ('navel', 'Navel', 'Navel', 'Shown near the navel in this model.'),
    ('spleen', 'Spleen', 'Spleen region', 'Shown near the spleen region in this model.'),
    ('solar-plexus', 'Solar Plexus', 'Upper abdomen', 'Shown in the upper abdomen in this model.'),
    ('heart-front', 'Heart Front', 'Front of the chest', 'Shown at the front of the chest in this model.'),
    ('heart-back', 'Heart Back', 'Back of the chest', 'Shown at the back of the chest in this model.'),
    ('throat', 'Throat', 'Throat', 'Shown around the throat in this model.'),
    ('ajna', 'Ajna', 'Forehead', 'Shown around the forehead in this model.'),
    ('crown', 'Crown', 'Top of the head', 'Shown at the top of the head in this model.')
) AS seed(slug, name, location, description) USING (slug)
ON CONFLICT (chakra_id, locale) DO NOTHING;

INSERT INTO auralife.support_areas (slug, category, published, sort_order) VALUES
    ('diabetes', 'health', true, 1),
    ('heart-support', 'health', true, 2),
    ('knee-joint-pain', 'body', true, 3),
    ('migraine', 'health', true, 4),
    ('stress-anxiety', 'life', true, 5),
    ('insomnia', 'health', true, 6),
    ('hypertension', 'health', true, 7),
    ('thyroid', 'health', true, 8),
    ('pcod-pcos', 'health', true, 9),
    ('cancer-support', 'health', true, 10),
    ('addiction-recovery', 'life', true, 11),
    ('financial-wellbeing', 'life', true, 12)
ON CONFLICT (slug) DO NOTHING;

INSERT INTO auralife.support_area_translations (support_area_id, locale, name, description)
SELECT id, 'en', name, 'Complementary wellness information only; this is not medical advice or treatment.'
FROM auralife.support_areas
JOIN (VALUES
    ('diabetes', 'Diabetes'),
    ('heart-support', 'Heart Support'),
    ('knee-joint-pain', 'Knee & Joint Pain'),
    ('migraine', 'Migraine'),
    ('stress-anxiety', 'Stress & Anxiety'),
    ('insomnia', 'Insomnia'),
    ('hypertension', 'Hypertension'),
    ('thyroid', 'Thyroid'),
    ('pcod-pcos', 'PCOD / PCOS'),
    ('cancer-support', 'Cancer Support'),
    ('addiction-recovery', 'Addiction Recovery'),
    ('financial-wellbeing', 'Financial Wellbeing')
) AS seed(slug, name) USING (slug)
ON CONFLICT (support_area_id, locale) DO NOTHING;

INSERT INTO auralife.programs (slug, session_count, active, published, price_amount, currency)
VALUES
    ('diabetes', 7, true, true, null, null),
    ('cardiac-bypass-support', 7, true, true, null, null),
    ('knee-joint-pain', 7, true, true, null, null),
    ('parental-couple', 7, true, true, null, null),
    ('financial-healing', 7, true, true, null, null),
    ('adhd-addiction', 7, true, true, null, null),
    ('free-sample', 1, true, true, 0, 'INR')
ON CONFLICT (slug) DO NOTHING;

INSERT INTO auralife.program_translations
    (program_id, locale, title, description, intended_audience, objectives, session_process)
SELECT p.id, 'en', seed.title, seed.description,
       'People seeking complementary wellness support.',
       '["Create space for a personal wellness intention.","Offer complementary energy-based wellbeing support.","Encourage reflection without promising a specific result."]'::jsonb,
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
) AS seed(slug, title, description) USING (slug)
ON CONFLICT (program_id, locale) DO NOTHING;

INSERT INTO auralife.program_session_types (program_id, session_type)
SELECT p.id, types.session_type
FROM auralife.programs p
CROSS JOIN (VALUES ('ONLINE'), ('DISTANCE'), ('IN_PERSON')) AS types(session_type)
WHERE p.slug IN (
    'diabetes', 'cardiac-bypass-support', 'knee-joint-pain',
    'parental-couple', 'financial-healing', 'adhd-addiction', 'free-sample'
)
ON CONFLICT (program_id, session_type) DO NOTHING;

INSERT INTO auralife.program_support_areas (program_id, support_area_id)
SELECT p.id, s.id
FROM (VALUES
    ('diabetes', 'diabetes'),
    ('cardiac-bypass-support', 'heart-support'),
    ('knee-joint-pain', 'knee-joint-pain'),
    ('adhd-addiction', 'addiction-recovery'),
    ('financial-healing', 'financial-wellbeing')
) AS links(program_slug, condition_slug)
JOIN auralife.programs p ON p.slug = links.program_slug
JOIN auralife.support_areas s ON s.slug = links.condition_slug
ON CONFLICT (program_id, support_area_id) DO NOTHING;

INSERT INTO auralife.faqs (page_key, sort_order, active, published)
SELECT 'home', sort_order, true, true
FROM generate_series(1, 5) AS series(sort_order)
WHERE NOT EXISTS (SELECT 1 FROM auralife.faqs WHERE page_key = 'home');

INSERT INTO auralife.faq_translations (faq_id, locale, question, answer)
SELECT faq.id, 'en', seed.question, seed.answer
FROM auralife.faqs faq
JOIN (VALUES
    (1, 'Does energy healing replace medical care?', 'No. It is complementary wellness support and does not replace medical diagnosis, treatment, or advice from a qualified healthcare professional.'),
    (2, 'Can I request distance support?', 'Some programs include distance-support options. Availability and arrangements need to be confirmed with the practice.'),
    (3, 'How long is a session?', 'A standard session duration has not been configured. Confirm timing when arranging a session.'),
    (4, 'Are prices listed?', 'Public prices have not been configured. Confirm any applicable fee directly with the practice.'),
    (5, 'What happens to information I enter?', 'Booking requests are stored so the practice can respond. Only provide information needed to arrange your request.')
) AS seed(sort_order, question, answer) ON seed.sort_order = faq.sort_order
WHERE faq.page_key = 'home'
ON CONFLICT (faq_id, locale) DO NOTHING;

CREATE INDEX ix_chakras_public ON auralife.chakras(active, sort_order);
CREATE INDEX ix_support_area_translations_locale ON auralife.support_area_translations(locale);
