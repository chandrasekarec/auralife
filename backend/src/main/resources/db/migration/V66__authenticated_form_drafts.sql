CREATE TABLE auralife.form_drafts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    form_key varchar(100) NOT NULL
        CHECK (form_key ~ '^[a-z0-9][a-z0-9._-]{0,99}$'),
    entity_id uuid,
    payload jsonb NOT NULL
        CHECK (jsonb_typeof(payload) = 'object'),
    version integer NOT NULL DEFAULT 1
        CHECK (version > 0),
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    updated_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (
        entity_id IS NULL
        OR entity_id <> '00000000-0000-0000-0000-000000000000'::uuid
    )
);

CREATE UNIQUE INDEX uq_form_drafts_owner_form_entity
    ON auralife.form_drafts (
        owner_user_id,
        form_key,
        (COALESCE(entity_id, '00000000-0000-0000-0000-000000000000'::uuid))
    );
