CREATE TABLE auralife.healer_session_entries (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    therapy_session_id uuid NOT NULL UNIQUE REFERENCES auralife.therapy_sessions(id) ON DELETE RESTRICT,
    encrypted_payload bytea NOT NULL,
    encryption_key_version varchar(40) NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','COMPLETED')),
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.healer_follow_ups (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    case_episode_id uuid NOT NULL REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    healer_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    follow_up_date date NOT NULL,
    encrypted_payload bytea NOT NULL,
    encryption_key_version varchar(40) NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','COMPLETED','CANCELLED')),
    reminder_sent_at timestamptz,
    completed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_healer_followups_healer_due ON auralife.healer_follow_ups(healer_user_id, follow_up_date, status);
CREATE INDEX ix_healer_followups_reminder ON auralife.healer_follow_ups(follow_up_date, reminder_sent_at) WHERE status='PENDING';
