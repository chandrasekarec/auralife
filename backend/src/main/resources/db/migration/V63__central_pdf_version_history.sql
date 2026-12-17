CREATE TABLE IF NOT EXISTS auralife.pdf_document_versions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_key varchar(240) NOT NULL,
    document_id uuid NOT NULL,
    source_type varchar(40) NOT NULL
        CHECK (source_type IN ('CASE_DOCUMENT', 'DUAL_PDF_REPORT')),
    source_document_id uuid NOT NULL,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    category varchar(48) NOT NULL,
    version_number integer NOT NULL CHECK (version_number > 0),
    file_name varchar(255) NOT NULL,
    storage_reference varchar(500) NOT NULL,
    file_size bigint NOT NULL CHECK (file_size >= 0),
    pdf_data bytea NOT NULL,
    pdf_sha256 char(64) NOT NULL CHECK (length(pdf_sha256) = 64),
    generated_at timestamptz NOT NULL,
    generated_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    change_reason text NOT NULL,
    source_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    generation_reference varchar(255) NOT NULL,
    restored_from_version_id uuid REFERENCES auralife.pdf_document_versions(id)
        ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (document_key, version_number),
    UNIQUE (document_key, id),
    UNIQUE (document_key, id, version_number)
);

CREATE TABLE IF NOT EXISTS auralife.pdf_document_current (
    document_key varchar(240) PRIMARY KEY,
    current_version_id uuid NOT NULL,
    current_version_number integer NOT NULL CHECK (current_version_number > 0),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_pdf_document_current_version
        FOREIGN KEY (document_key, current_version_id, current_version_number)
        REFERENCES auralife.pdf_document_versions(document_key, id, version_number)
        ON DELETE RESTRICT
);

CREATE TABLE IF NOT EXISTS auralife.pdf_document_access (
    document_key varchar(240) PRIMARY KEY,
    source_type varchar(40) NOT NULL
        CHECK (source_type IN ('CASE_DOCUMENT', 'DUAL_PDF_REPORT')),
    document_id uuid NOT NULL,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    category varchar(48) NOT NULL,
    customer_visible boolean NOT NULL DEFAULT false,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_pdf_document_versions_document
    ON auralife.pdf_document_versions(document_key, version_number DESC);
CREATE INDEX IF NOT EXISTS ix_pdf_document_versions_customer
    ON auralife.pdf_document_versions(customer_id, generated_at DESC);
CREATE INDEX IF NOT EXISTS ix_pdf_document_versions_case
    ON auralife.pdf_document_versions(case_episode_id, generated_at DESC);
CREATE INDEX IF NOT EXISTS ix_pdf_document_versions_source
    ON auralife.pdf_document_versions(source_type, source_document_id);

CREATE OR REPLACE FUNCTION auralife.prevent_pdf_document_version_changes()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'PDF document versions are immutable';
END;
$$;

DROP TRIGGER IF EXISTS trg_pdf_document_version_immutable
    ON auralife.pdf_document_versions;
CREATE TRIGGER trg_pdf_document_version_immutable
BEFORE UPDATE OR DELETE ON auralife.pdf_document_versions
FOR EACH ROW EXECUTE FUNCTION auralife.prevent_pdf_document_version_changes();
