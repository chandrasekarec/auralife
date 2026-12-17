CREATE TABLE IF NOT EXISTS auralife.customer_note_categories (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(80) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_customer_note_categories_name UNIQUE (name)
);

INSERT INTO auralife.customer_note_categories(name)
VALUES
    ('General Information'),
    ('Customer Interaction'),
    ('Initial Consultation'),
    ('Healer Observation'),
    ('Session Progress'),
    ('Customer Feedback'),
    ('Follow-Up'),
    ('Administrative Notes'),
    ('Special Instructions'),
    ('Other')
ON CONFLICT (name) DO NOTHING;

ALTER TABLE auralife.case_notes
    ALTER COLUMN case_episode_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS customer_id uuid REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS note_scope varchar(16) NOT NULL DEFAULT 'CASE',
    ADD COLUMN IF NOT EXISTS title varchar(200),
    ADD COLUMN IF NOT EXISTS category_id uuid REFERENCES auralife.customer_note_categories(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS priority varchar(16) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN IF NOT EXISTS related_booking_id uuid REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS archived_at timestamptz,
    ADD COLUMN IF NOT EXISTS modified_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS note_revision integer NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS customer_visibility_approved boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS customer_visibility_approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS customer_visibility_approved_at timestamptz;

UPDATE auralife.case_notes cn
SET customer_id = ce.customer_id,
    note_scope = CASE WHEN cn.therapy_session_id IS NOT NULL THEN 'SESSION' ELSE 'CASE' END,
    title = COALESCE(NULLIF(BTRIM(cn.title), ''), INITCAP(REPLACE(LOWER(cn.note_type), '_', ' '))),
    category_id = COALESCE(cn.category_id, (
        SELECT id FROM auralife.customer_note_categories WHERE name = 'General Information'
    )),
    customer_visibility_approved = cn.shared_with_customer
        AND NOT cn.session_observation
        AND cn.entry_type NOT IN ('OBSERVATION', 'BASELINE'),
    customer_visibility_approved_at = CASE
        WHEN cn.shared_with_customer AND NOT cn.session_observation
            AND cn.entry_type NOT IN ('OBSERVATION', 'BASELINE')
        THEN cn.updated_at ELSE NULL END
FROM auralife.case_episodes ce
WHERE ce.id = cn.case_episode_id;

ALTER TABLE auralife.case_notes
    ALTER COLUMN customer_id SET NOT NULL,
    ALTER COLUMN title SET NOT NULL,
    ALTER COLUMN category_id SET NOT NULL,
    ADD CONSTRAINT ck_case_notes_note_scope CHECK (note_scope IN ('CUSTOMER', 'CASE', 'SESSION')),
    ADD CONSTRAINT ck_case_notes_note_scope_links CHECK (
        (note_scope = 'CUSTOMER' AND case_episode_id IS NULL AND therapy_session_id IS NULL)
        OR (note_scope = 'CASE' AND case_episode_id IS NOT NULL AND therapy_session_id IS NULL)
        OR (note_scope = 'SESSION' AND case_episode_id IS NOT NULL AND therapy_session_id IS NOT NULL)
    ),
    ADD CONSTRAINT ck_case_notes_priority CHECK (priority IN ('NORMAL', 'IMPORTANT', 'URGENT')),
    ADD CONSTRAINT ck_case_notes_revision CHECK (note_revision > 0);

CREATE INDEX IF NOT EXISTS ix_case_notes_customer_timeline
    ON auralife.case_notes(customer_id, created_at DESC)
    WHERE is_current = true AND archived_at IS NULL;

CREATE INDEX IF NOT EXISTS ix_case_notes_customer_visibility
    ON auralife.case_notes(customer_id, shared_with_customer, created_at DESC)
    WHERE is_current = true AND archived_at IS NULL;

CREATE TABLE IF NOT EXISTS auralife.customer_note_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    note_id uuid NOT NULL REFERENCES auralife.case_notes(id) ON DELETE RESTRICT,
    revision integer NOT NULL CHECK (revision > 0),
    action varchar(16) NOT NULL CHECK (action IN ('CREATED', 'UPDATED', 'ARCHIVED')),
    actor_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    snapshot jsonb NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_customer_note_history_revision UNIQUE (note_id, revision)
);

CREATE INDEX IF NOT EXISTS ix_customer_note_history_note
    ON auralife.customer_note_history(note_id, revision DESC);

INSERT INTO auralife.customer_note_history(note_id, revision, action, actor_id, snapshot, recorded_at)
SELECT cn.id,
       cn.note_revision,
       'CREATED',
       cn.author_id,
       jsonb_build_object(
           'title', cn.title,
           'categoryId', cn.category_id,
           'content', cn.content,
           'scope', cn.note_scope,
           'caseEpisodeId', cn.case_episode_id,
           'therapySessionId', cn.therapy_session_id,
           'relatedBookingId', cn.related_booking_id,
           'visibility', CASE WHEN cn.shared_with_customer THEN 'SHARED' ELSE 'INTERNAL' END,
           'priority', cn.priority
       ),
       cn.created_at
FROM auralife.case_notes cn
ON CONFLICT (note_id, revision) DO NOTHING;

CREATE OR REPLACE FUNCTION auralife.validate_customer_note_links()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    linked_customer uuid;
    session_case uuid;
    booking_customer uuid;
    booking_case uuid;
BEGIN
    IF NEW.case_episode_id IS NOT NULL THEN
        SELECT customer_id INTO linked_customer
        FROM auralife.case_episodes
        WHERE id = NEW.case_episode_id;
        IF linked_customer IS NULL THEN
            RAISE EXCEPTION 'Case % was not found', NEW.case_episode_id;
        END IF;
        IF NEW.customer_id IS NULL THEN
            NEW.customer_id := linked_customer;
        ELSIF NEW.customer_id <> linked_customer THEN
            RAISE EXCEPTION 'Note customer does not own case %', NEW.case_episode_id;
        END IF;
    END IF;

    IF NEW.therapy_session_id IS NOT NULL THEN
        SELECT case_episode_id INTO session_case
        FROM auralife.therapy_sessions
        WHERE id = NEW.therapy_session_id;
        IF session_case IS NULL OR session_case <> NEW.case_episode_id THEN
            RAISE EXCEPTION 'Session % does not belong to case %',
                NEW.therapy_session_id, NEW.case_episode_id;
        END IF;
        NEW.note_scope := 'SESSION';
    END IF;

    IF NEW.customer_id IS NULL THEN
        RAISE EXCEPTION 'A customer is required for every note';
    END IF;

    IF NEW.case_episode_id IS NULL AND NEW.note_scope <> 'CUSTOMER' THEN
        RAISE EXCEPTION 'A case is required for case and session notes';
    END IF;
    IF NEW.note_scope = 'CUSTOMER' AND NEW.therapy_session_id IS NOT NULL THEN
        RAISE EXCEPTION 'Customer-level notes cannot reference a session';
    END IF;

    IF NEW.related_booking_id IS NOT NULL THEN
        SELECT customer_id, case_episode_id INTO booking_customer, booking_case
        FROM auralife.appointments
        WHERE id = NEW.related_booking_id;
        IF booking_customer IS NULL OR booking_customer <> NEW.customer_id THEN
            RAISE EXCEPTION 'Related booking does not belong to note customer';
        END IF;
        IF booking_case IS NOT NULL AND NEW.case_episode_id IS NOT NULL
            AND booking_case <> NEW.case_episode_id THEN
            RAISE EXCEPTION 'Related booking does not belong to note case';
        END IF;
    END IF;

    IF NEW.category_id IS NULL THEN
        SELECT id INTO NEW.category_id
        FROM auralife.customer_note_categories
        WHERE name = 'General Information';
    END IF;
    IF NEW.title IS NULL OR BTRIM(NEW.title) = '' THEN
        NEW.title := INITCAP(REPLACE(LOWER(NEW.note_type), '_', ' '));
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_case_notes_customer_scope ON auralife.case_notes;
CREATE TRIGGER trg_case_notes_customer_scope
BEFORE INSERT OR UPDATE OF customer_id, case_episode_id, therapy_session_id,
    note_scope, category_id, title, related_booking_id
ON auralife.case_notes
FOR EACH ROW
EXECUTE FUNCTION auralife.validate_customer_note_links();
