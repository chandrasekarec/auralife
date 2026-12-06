CREATE TABLE auralife.refresh_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    token_hash char(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    replaced_by uuid REFERENCES auralife.refresh_tokens(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.one_time_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    token_hash char(64) NOT NULL UNIQUE,
    purpose varchar(24) NOT NULL CHECK (purpose IN ('ACTIVATION', 'PASSWORD_RESET')),
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.audit_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    action varchar(100) NOT NULL,
    resource_type varchar(100) NOT NULL,
    resource_id uuid,
    request_id varchar(80),
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_users_status ON auralife.users(status);
CREATE INDEX ix_customers_name ON auralife.customers(full_name);
CREATE INDEX ix_healers_active ON auralife.healers(active);
CREATE INDEX ix_programs_public ON auralife.programs(published, active);
CREATE INDEX ix_support_areas_public ON auralife.support_areas(published, sort_order);
CREATE INDEX ix_faqs_public ON auralife.faqs(published, active, page_key, sort_order);
CREATE INDEX ix_appointments_customer_status_time
    ON auralife.appointments(customer_id, status, requested_start_at DESC);
CREATE INDEX ix_appointments_healer_scheduled_time
    ON auralife.appointments(healer_id, scheduled_start_at)
    WHERE healer_id IS NOT NULL;
CREATE INDEX ix_appointments_status_created ON auralife.appointments(status, created_at DESC);
CREATE INDEX ix_appointment_history_appointment_time
    ON auralife.appointment_status_history(appointment_id, changed_at DESC);
CREATE INDEX ix_therapy_sessions_status ON auralife.therapy_sessions(status, created_at DESC);
CREATE INDEX ix_session_notes_session_time ON auralife.session_notes(therapy_session_id, created_at DESC);
CREATE INDEX ix_payments_customer_status ON auralife.payments(customer_id, status, created_at DESC);
CREATE INDEX ix_notifications_user_unread ON auralife.notifications(user_id, created_at DESC) WHERE read_at IS NULL;
CREATE INDEX ix_testimonials_public ON auralife.testimonials(published, approved_at);
CREATE INDEX ix_refresh_tokens_user_expiry ON auralife.refresh_tokens(user_id, expires_at);
CREATE INDEX ix_one_time_tokens_user_purpose ON auralife.one_time_tokens(user_id, purpose, expires_at);
CREATE INDEX ix_audit_logs_resource_time ON auralife.audit_logs(resource_type, resource_id, created_at DESC);
