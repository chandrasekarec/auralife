CREATE TABLE auralife.program_categories (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug varchar(80) NOT NULL UNIQUE,
    sort_order integer NOT NULL DEFAULT 0,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.programs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    category_id uuid REFERENCES auralife.program_categories(id) ON DELETE SET NULL,
    slug varchar(100) NOT NULL UNIQUE,
    price_amount numeric(12, 2) CHECK (price_amount IS NULL OR price_amount >= 0),
    currency char(3),
    session_count smallint CHECK (session_count IS NULL OR session_count > 0),
    session_duration_minutes smallint CHECK (session_duration_minutes IS NULL OR session_duration_minutes > 0),
    active boolean NOT NULL DEFAULT false,
    published boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((price_amount IS NULL) = (currency IS NULL))
);

CREATE TABLE auralife.program_translations (
    program_id uuid NOT NULL REFERENCES auralife.programs(id) ON DELETE CASCADE,
    locale varchar(16) NOT NULL,
    title varchar(180) NOT NULL,
    description text NOT NULL,
    intended_audience text,
    objectives jsonb NOT NULL DEFAULT '[]'::jsonb,
    session_process jsonb NOT NULL DEFAULT '[]'::jsonb,
    PRIMARY KEY (program_id, locale)
);

CREATE TABLE auralife.program_session_types (
    program_id uuid NOT NULL REFERENCES auralife.programs(id) ON DELETE CASCADE,
    session_type varchar(20) NOT NULL CHECK (session_type IN ('ONLINE', 'DISTANCE', 'IN_PERSON')),
    PRIMARY KEY (program_id, session_type)
);

CREATE TABLE auralife.support_areas (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug varchar(100) NOT NULL UNIQUE,
    category varchar(80) NOT NULL,
    published boolean NOT NULL DEFAULT false,
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.support_area_translations (
    support_area_id uuid NOT NULL REFERENCES auralife.support_areas(id) ON DELETE CASCADE,
    locale varchar(16) NOT NULL,
    name varchar(180) NOT NULL,
    description text,
    PRIMARY KEY (support_area_id, locale)
);

CREATE TABLE auralife.program_support_areas (
    program_id uuid NOT NULL REFERENCES auralife.programs(id) ON DELETE CASCADE,
    support_area_id uuid NOT NULL REFERENCES auralife.support_areas(id) ON DELETE CASCADE,
    PRIMARY KEY (program_id, support_area_id)
);

CREATE TABLE auralife.faqs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    page_key varchar(80) NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    active boolean NOT NULL DEFAULT false,
    published boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.faq_translations (
    faq_id uuid NOT NULL REFERENCES auralife.faqs(id) ON DELETE CASCADE,
    locale varchar(16) NOT NULL,
    question varchar(500) NOT NULL,
    answer text NOT NULL,
    PRIMARY KEY (faq_id, locale)
);

CREATE TABLE auralife.site_content (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    content_key varchar(100) NOT NULL,
    locale varchar(16) NOT NULL,
    content jsonb NOT NULL,
    published boolean NOT NULL DEFAULT false,
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (content_key, locale)
);
