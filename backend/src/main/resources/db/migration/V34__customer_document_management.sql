ALTER TABLE auralife.case_documents
    ADD COLUMN title varchar(200),
    ADD COLUMN category varchar(60) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN description varchar(1000),
    ADD COLUMN document_date date,
    ADD COLUMN therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    ADD COLUMN version_group_id uuid,
    ADD COLUMN version_number integer NOT NULL DEFAULT 1 CHECK (version_number > 0),
    ADD COLUMN archived_at timestamptz,
    ADD COLUMN archived_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();

UPDATE auralife.case_documents
SET title = file_name,
    category = CASE WHEN case_episode_id IS NULL THEN 'OTHER' ELSE 'CASE_RELATED' END,
    version_group_id = id;

ALTER TABLE auralife.case_documents
    ALTER COLUMN title SET NOT NULL,
    ALTER COLUMN version_group_id SET NOT NULL,
    ADD CONSTRAINT fk_case_documents_version_group
        FOREIGN KEY (version_group_id) REFERENCES auralife.case_documents(id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_case_documents_category CHECK (category IN (
        'IDENTITY', 'CONSENT', 'MEDICAL_WELLNESS', 'CASE_RELATED', 'SESSION_REPORT',
        'BEFORE_AFTER_PHOTO', 'PRESCRIPTION_SUPPORTING', 'INVOICE_RECEIPT',
        'FEEDBACK_RECORDING', 'OTHER'
    ));

CREATE INDEX ix_case_documents_version_group
    ON auralife.case_documents(version_group_id, version_number DESC);
CREATE INDEX ix_case_documents_session
    ON auralife.case_documents(therapy_session_id, created_at DESC);
CREATE INDEX ix_case_documents_active_customer
    ON auralife.case_documents(customer_id, created_at DESC) WHERE archived_at IS NULL;
CREATE UNIQUE INDEX ux_case_documents_version_number
    ON auralife.case_documents(version_group_id, version_number);
