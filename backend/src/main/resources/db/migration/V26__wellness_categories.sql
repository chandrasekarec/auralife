CREATE TABLE IF NOT EXISTS auralife.wellness_categories (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(160) NOT NULL,
    slug varchar(100) NOT NULL,
    description varchar(500) NOT NULL DEFAULT '',
    display_order integer NOT NULL DEFAULT 0,
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_wellness_category_name UNIQUE (name),
    CONSTRAINT uq_wellness_category_slug UNIQUE (slug)
);

CREATE TABLE IF NOT EXISTS auralife.wellness_subcategories (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    category_id uuid NOT NULL REFERENCES auralife.wellness_categories(id),
    name varchar(160) NOT NULL,
    slug varchar(100) NOT NULL,
    description varchar(500) NOT NULL DEFAULT '',
    display_order integer NOT NULL DEFAULT 0,
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_wellness_subcategory_category_name UNIQUE (category_id, name),
    CONSTRAINT uq_wellness_subcategory_slug UNIQUE (slug)
);

CREATE INDEX IF NOT EXISTS ix_wellness_categories_active_order
    ON auralife.wellness_categories(is_active, display_order);
CREATE INDEX IF NOT EXISTS ix_wellness_subcategories_category_order
    ON auralife.wellness_subcategories(category_id, is_active, display_order);

ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS wellness_category_id uuid,
    ADD COLUMN IF NOT EXISTS wellness_subcategory_id uuid;

ALTER TABLE auralife.appointments
    ADD CONSTRAINT fk_appointments_wellness_category
        FOREIGN KEY (wellness_category_id) REFERENCES auralife.wellness_categories(id),
    ADD CONSTRAINT fk_appointments_wellness_subcategory
        FOREIGN KEY (wellness_subcategory_id) REFERENCES auralife.wellness_subcategories(id);

INSERT INTO auralife.wellness_categories(name, slug, description, display_order, is_active)
VALUES
 ('Focus & Mental Clarity','focus-mental-clarity','Complementary wellness support for stress, focus and emotional balance.',1,true),
 ('Heart & Circulatory Wellness','heart-circulatory-wellness','Gentle complementary wellness support for relaxation and vitality.',2,true),
 ('Diabetes Wellness Support','diabetes-wellness-support','Lifestyle and relaxation-focused complementary wellness support.',3,true),
 ('Personal Growth & Life Alignment','personal-growth-life-alignment','Supportive sessions for confidence, goals and life direction.',4,true),
 ('Introduction to Wellness','introduction-to-wellness','Discover AuraLife wellness sessions and first-time support.',5,true),
 ('Joint & Mobility Wellness','joint-mobility-wellness','Complementary relaxation and mobility-support sessions.',6,true),
 ('Distance Wellness for Family','distance-wellness-family','Remote complementary wellness support for family members.',7,true)
ON CONFLICT (slug) DO NOTHING;

WITH data(category_slug, name, slug, description, display_order) AS (VALUES
 ('focus-mental-clarity','Stress Relief & Relaxation','stress-relief-relaxation','Relaxation-focused complementary wellness support.',1),
 ('focus-mental-clarity','Mental Clarity & Focus','mental-clarity-focus','Wellness support for calm attention and mental clarity.',2),
 ('focus-mental-clarity','Emotional Balance','emotional-balance','Supportive wellbeing sessions for emotional steadiness.',3),
 ('focus-mental-clarity','Sleep & Relaxation Support','sleep-relaxation-support','Relaxation-oriented support for healthier routines.',4),
 ('heart-circulatory-wellness','Heart Wellness Support','heart-wellness-support','General complementary wellness support for heart wellbeing.',1),
 ('heart-circulatory-wellness','Circulation & Vitality','circulation-vitality','Gentle wellbeing support for everyday vitality.',2),
 ('heart-circulatory-wellness','Relaxation & Stress Management','heart-relaxation-stress','Relaxation-focused support for stress balance.',3),
 ('diabetes-wellness-support','General Diabetes Wellness Support','general-diabetes-wellness','Lifestyle support only; not a replacement for medical care.',1),
 ('diabetes-wellness-support','Relaxation & Emotional Wellbeing','diabetes-relaxation-emotional','Relaxation-focused emotional wellbeing support.',2),
 ('diabetes-wellness-support','Healthy Lifestyle Support','healthy-lifestyle-support','Complementary routine and wellbeing guidance.',3),
 ('personal-growth-life-alignment','Personal Development','personal-development','Support for personal reflection and growth.',1),
 ('personal-growth-life-alignment','Confidence & Motivation','confidence-motivation','Wellness support for confidence and motivation.',2),
 ('personal-growth-life-alignment','Goal Setting & Life Direction','goal-setting-life-direction','Support for clarifying priorities and goals.',3),
 ('personal-growth-life-alignment','Career & Work-Life Balance','career-work-life-balance','Complementary wellbeing support for work-life balance.',4),
 ('introduction-to-wellness','First-Time Wellness Session','first-time-wellness-session','A welcoming introduction to AuraLife wellness support.',1),
 ('introduction-to-wellness','Understanding Energy Wellness','understanding-energy-wellness','Learn about complementary energy wellness practices.',2),
 ('introduction-to-wellness','Personalized Wellness Consultation','personalized-wellness-consultation','Discuss suitable complementary wellness options.',3),
 ('joint-mobility-wellness','Joint Comfort Support','joint-comfort-support','Complementary comfort and relaxation-focused support.',1),
 ('joint-mobility-wellness','Muscle Relaxation','muscle-relaxation','Relaxation-focused muscle wellbeing support.',2),
 ('joint-mobility-wellness','Mobility & Flexibility Support','mobility-flexibility-support','Gentle complementary mobility and flexibility support.',3),
 ('distance-wellness-family','Individual Family Member Session','individual-family-member-session','Remote complementary wellness support for one family member.',1),
 ('distance-wellness-family','Family Wellness Support','family-wellness-support','Remote wellness support for family wellbeing.',2),
 ('distance-wellness-family','Remote Wellness Session','remote-wellness-session','Book a remote complementary wellness session.',3))
INSERT INTO auralife.wellness_subcategories(category_id,name,slug,description,display_order,is_active)
SELECT c.id,d.name,d.slug,d.description,d.display_order,true
FROM data d JOIN auralife.wellness_categories c ON c.slug=d.category_slug
ON CONFLICT (slug) DO NOTHING;
