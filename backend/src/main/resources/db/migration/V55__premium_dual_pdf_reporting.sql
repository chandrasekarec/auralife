CREATE TABLE IF NOT EXISTS auralife.dual_pdf_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    report_type varchar(16) NOT NULL CHECK (report_type IN ('CUSTOMER', 'INTERNAL')),
    version_number integer NOT NULL CHECK (version_number > 0),
    status varchar(16) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'IN_REVIEW', 'APPROVED')),
    source_fingerprint varchar(64) NOT NULL,
    source_document_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
    pdf_data bytea NOT NULL,
    pdf_sha256 varchar(64) NOT NULL,
    generated_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    submitted_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reviewed_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    review_comments text,
    generated_at timestamptz NOT NULL DEFAULT now(),
    submitted_at timestamptz,
    reviewed_at timestamptz,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (case_episode_id, report_type, version_number)
);

CREATE INDEX IF NOT EXISTS ix_dual_pdf_reports_case_type_version
    ON auralife.dual_pdf_reports(case_episode_id, report_type, version_number DESC);

CREATE INDEX IF NOT EXISTS ix_dual_pdf_reports_approval
    ON auralife.dual_pdf_reports(case_episode_id, report_type, status, approved_at DESC);
