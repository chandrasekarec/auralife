UPDATE auralife.program_translations pt
SET title = seed.title,
    description = seed.description
FROM auralife.programs p
JOIN (VALUES
    ('diabetes', 'Diabetes Wellbeing', 'Complementary wellbeing support alongside your usual diabetes care.'),
    ('cardiac-bypass-support', 'Heart & Circulation Wellness', 'A calm, complementary wellbeing experience alongside professional care.'),
    ('knee-joint-pain', 'Joint & Mobility Wellness', 'Support for people seeking greater joint comfort and mobility awareness.'),
    ('parental-couple', 'Family Care from Afar', 'A caring distance-support option for one or both family members.'),
    ('financial-healing', 'Personal Growth & Career Alignment', 'Reflective wellness support for personal growth and career goals.'),
    ('adhd-addiction', 'Focus & Recovery Wellness', 'Confidential complementary wellbeing support for focus and recovery journeys.'),
    ('free-sample', 'Introductory Wellness Session', 'An introductory complementary wellness session for first-time clients.')
) AS seed(slug, title, description) ON p.slug = seed.slug
WHERE pt.program_id = p.id
  AND pt.locale = 'en';

UPDATE auralife.support_area_translations
SET description = 'Complementary wellness information only; this is not medical advice or treatment.'
WHERE locale = 'en';

UPDATE auralife.faq_translations ft
SET question = seed.question,
    answer = seed.answer
FROM auralife.faqs faq
JOIN (VALUES
    (3, 'How long is a session?', 'The practice confirms the session length when arranging your appointment.'),
    (4, 'Are prices listed?', 'Please contact the practice for current fees and payment options.')
) AS seed(sort_order, question, answer) ON faq.sort_order = seed.sort_order
WHERE ft.faq_id = faq.id
  AND faq.page_key = 'home'
  AND ft.locale = 'en';
