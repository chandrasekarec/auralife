CREATE TABLE IF NOT EXISTS auralife.signature_consent_templates (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(64) NOT NULL,
    locale varchar(8) NOT NULL CHECK (locale IN ('EN', 'TA', 'HI')),
    title varchar(240) NOT NULL,
    version varchar(32) NOT NULL,
    description text NOT NULL,
    body text NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (code, locale, version)
);

CREATE TABLE IF NOT EXISTS auralife.signature_policies (
    document_type varchar(48) PRIMARY KEY,
    required_signer_role varchar(32) NOT NULL,
    allowed_capture_methods jsonb NOT NULL DEFAULT '["DRAWN","TYPED"]'::jsonb,
    require_consent boolean NOT NULL DEFAULT true,
    expiry_hours integer NOT NULL DEFAULT 168 CHECK (expiry_hours > 0),
    enabled boolean NOT NULL DEFAULT true,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.signature_documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_type varchar(48) NOT NULL,
    document_title varchar(240) NOT NULL,
    document_version varchar(32) NOT NULL,
    customer_id uuid REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    therapy_session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    source_document_type varchar(48),
    source_document_id uuid,
    source_document_version integer,
    document_payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    document_hash char(64) NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'AWAITING_SIGNATURE'
        CHECK (status IN ('AWAITING_SIGNATURE', 'SIGNED', 'REJECTED', 'EXPIRED', 'CANCELLED')),
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.signature_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    signature_document_id uuid NOT NULL REFERENCES auralife.signature_documents(id) ON DELETE RESTRICT,
    signature_type varchar(48) NOT NULL,
    signer_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    signer_full_name varchar(160) NOT NULL,
    signer_role varchar(32) NOT NULL,
    consent_template_id uuid REFERENCES auralife.signature_consent_templates(id) ON DELETE RESTRICT,
    consent_version varchar(32),
    status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SIGNED', 'REJECTED', 'EXPIRED', 'CANCELLED')),
    requested_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    signed_at timestamptz,
    rejected_at timestamptz,
    rejection_reason text,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.signature_records (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    signature_request_id uuid NOT NULL UNIQUE REFERENCES auralife.signature_requests(id) ON DELETE RESTRICT,
    signer_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    customer_id uuid REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    practitioner_id uuid REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    signer_full_name varchar(160) NOT NULL,
    signer_role varchar(32) NOT NULL,
    authentication_method varchar(32) NOT NULL,
    capture_method varchar(16) NOT NULL CHECK (capture_method IN ('DRAWN', 'TYPED')),
    signature_data_encrypted bytea NOT NULL,
    signature_data_hash char(64) NOT NULL,
    document_hash char(64) NOT NULL,
    document_version varchar(32) NOT NULL,
    consent_version varchar(32),
    signed_at timestamptz NOT NULL,
    timezone varchar(32) NOT NULL DEFAULT 'Asia/Kolkata',
    ip_address inet,
    user_agent varchar(512),
    verification_reference varchar(48) NOT NULL UNIQUE,
    verification_status varchar(24) NOT NULL DEFAULT 'VERIFIED'
        CHECK (verification_status IN ('VERIFIED', 'INTEGRITY_FAILED', 'REVOKED')),
    retention_until timestamptz NOT NULL DEFAULT (now() + interval '7 years'),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.signature_verifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    signature_record_id uuid NOT NULL REFERENCES auralife.signature_records(id) ON DELETE RESTRICT,
    verification_reference varchar(48) NOT NULL,
    result varchar(24) NOT NULL CHECK (result IN ('VERIFIED', 'INTEGRITY_FAILED', 'NOT_FOUND')),
    ip_address inet,
    user_agent varchar(512),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_signature_requests_signer_status
    ON auralife.signature_requests(signer_user_id, status, requested_at DESC);
CREATE INDEX IF NOT EXISTS ix_signature_documents_customer
    ON auralife.signature_documents(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_signature_documents_case
    ON auralife.signature_documents(case_episode_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_signature_records_reference
    ON auralife.signature_records(verification_reference);

INSERT INTO auralife.signature_policies(
    document_type, required_signer_role, allowed_capture_methods,
    require_consent, expiry_hours, enabled, updated_by
)
SELECT document_type, required_signer_role, allowed_capture_methods,
       require_consent, expiry_hours, true, NULL
FROM (VALUES
    ('CUSTOMER_CONSENT', 'CUSTOMER', '["DRAWN","TYPED"]'::jsonb, true, 168),
    ('CUSTOMER_REPORT_ACKNOWLEDGEMENT', 'CUSTOMER', '["DRAWN","TYPED"]'::jsonb, true, 168),
    ('HEALER_SIGNATURE', 'HEALER', '["DRAWN","TYPED"]'::jsonb, true, 168),
    ('LEAD_PRACTITIONER_APPROVAL', 'LEAD_PRACTITIONER', '["DRAWN","TYPED"]'::jsonb, true, 168),
    ('ADMIN_AUTHORIZATION', 'ADMIN', '["DRAWN","TYPED"]'::jsonb, true, 168)
) AS seed(document_type, required_signer_role, allowed_capture_methods, require_consent, expiry_hours)
ON CONFLICT (document_type) DO NOTHING;

CREATE OR REPLACE FUNCTION auralife.prevent_signed_signature_document_changes()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'SIGNED' THEN
        RAISE EXCEPTION 'A finalized signed document is immutable';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_signature_document_immutable ON auralife.signature_documents;
CREATE TRIGGER trg_signature_document_immutable
BEFORE UPDATE ON auralife.signature_documents
FOR EACH ROW EXECUTE FUNCTION auralife.prevent_signed_signature_document_changes();

CREATE OR REPLACE FUNCTION auralife.prevent_signature_record_changes()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Signature records are append-only';
    END IF;
    IF OLD.id IS DISTINCT FROM NEW.id
       OR OLD.signature_request_id IS DISTINCT FROM NEW.signature_request_id
       OR OLD.signer_user_id IS DISTINCT FROM NEW.signer_user_id
       OR OLD.customer_id IS DISTINCT FROM NEW.customer_id
       OR OLD.practitioner_id IS DISTINCT FROM NEW.practitioner_id
       OR OLD.signer_full_name IS DISTINCT FROM NEW.signer_full_name
       OR OLD.signer_role IS DISTINCT FROM NEW.signer_role
       OR OLD.authentication_method IS DISTINCT FROM NEW.authentication_method
       OR OLD.capture_method IS DISTINCT FROM NEW.capture_method
       OR OLD.signature_data_encrypted IS DISTINCT FROM NEW.signature_data_encrypted
       OR OLD.signature_data_hash IS DISTINCT FROM NEW.signature_data_hash
       OR OLD.document_hash IS DISTINCT FROM NEW.document_hash
       OR OLD.document_version IS DISTINCT FROM NEW.document_version
       OR OLD.consent_version IS DISTINCT FROM NEW.consent_version
       OR OLD.signed_at IS DISTINCT FROM NEW.signed_at
       OR OLD.timezone IS DISTINCT FROM NEW.timezone
       OR OLD.ip_address IS DISTINCT FROM NEW.ip_address
       OR OLD.user_agent IS DISTINCT FROM NEW.user_agent
       OR OLD.verification_reference IS DISTINCT FROM NEW.verification_reference
       OR OLD.retention_until IS DISTINCT FROM NEW.retention_until
       OR OLD.created_at IS DISTINCT FROM NEW.created_at THEN
        RAISE EXCEPTION 'Signature records are append-only';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_signature_record_append_only ON auralife.signature_records;
CREATE TRIGGER trg_signature_record_append_only
BEFORE UPDATE OR DELETE ON auralife.signature_records
FOR EACH ROW EXECUTE FUNCTION auralife.prevent_signature_record_changes();

CREATE OR REPLACE FUNCTION auralife.prevent_signature_verification_changes()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Signature verification records are append-only';
    END IF;
    IF OLD.id IS DISTINCT FROM NEW.id
       OR OLD.signature_record_id IS DISTINCT FROM NEW.signature_record_id
       OR OLD.verification_reference IS DISTINCT FROM NEW.verification_reference
       OR OLD.result IS DISTINCT FROM NEW.result
       OR OLD.ip_address IS DISTINCT FROM NEW.ip_address
       OR OLD.user_agent IS DISTINCT FROM NEW.user_agent
       OR OLD.created_at IS DISTINCT FROM NEW.created_at THEN
        RAISE EXCEPTION 'Signature verification records are append-only';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_signature_verification_append_only ON auralife.signature_verifications;
CREATE TRIGGER trg_signature_verification_append_only
BEFORE UPDATE OR DELETE ON auralife.signature_verifications
FOR EACH ROW EXECUTE FUNCTION auralife.prevent_signature_verification_changes();

CREATE OR REPLACE FUNCTION auralife.prevent_dual_pdf_source_changes()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.pdf_data IS DISTINCT FROM NEW.pdf_data
       OR OLD.pdf_sha256 IS DISTINCT FROM NEW.pdf_sha256 THEN
        RAISE EXCEPTION 'A finalized dual PDF source is immutable';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_dual_pdf_source_immutable ON auralife.dual_pdf_reports;
CREATE TRIGGER trg_dual_pdf_source_immutable
BEFORE UPDATE ON auralife.dual_pdf_reports
FOR EACH ROW EXECUTE FUNCTION auralife.prevent_dual_pdf_source_changes();
