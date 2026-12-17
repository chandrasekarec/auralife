ALTER TABLE auralife.notification_deliveries
    ADD COLUMN IF NOT EXISTS scheduled_at timestamptz,
    ADD COLUMN IF NOT EXISTS delivered_at timestamptz,
    ADD COLUMN IF NOT EXISTS read_at timestamptz,
    ADD COLUMN IF NOT EXISTS cancelled_at timestamptz,
    ADD COLUMN IF NOT EXISTS failure_category varchar(40),
    ADD COLUMN IF NOT EXISTS provider varchar(80),
    ADD COLUMN IF NOT EXISTS provider_response_status varchar(80),
    ADD COLUMN IF NOT EXISTS provider_response_category varchar(40),
    ADD COLUMN IF NOT EXISTS provider_error_code varchar(80),
    ADD COLUMN IF NOT EXISTS provider_response text,
    ADD COLUMN IF NOT EXISTS provider_received_at timestamptz,
    ADD COLUMN IF NOT EXISTS delivery_receipt jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS retry_status varchar(24),
    ADD COLUMN IF NOT EXISTS automation_rule_id uuid,
    ADD COLUMN IF NOT EXISTS template_version integer,
    ADD COLUMN IF NOT EXISTS trigger_source varchar(80),
    ADD COLUMN IF NOT EXISTS eligibility_result varchar(40),
    ADD COLUMN IF NOT EXISTS consent_result varchar(40),
    ADD COLUMN IF NOT EXISTS scheduled_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS last_attempt_at timestamptz,
    ADD COLUMN IF NOT EXISTS next_retry_at timestamptz;

ALTER TABLE auralife.notification_deliveries
    DROP CONSTRAINT IF EXISTS notification_deliveries_status_check;

ALTER TABLE auralife.notification_deliveries
    ADD CONSTRAINT notification_deliveries_status_check
        CHECK (status IN (
            'DRAFT','SCHEDULED','QUEUED','PROCESSING','SENT','DELIVERED','READ',
            'RETRY_PENDING','FAILED','CANCELLED','SKIPPED','EXPIRED'
        ));

ALTER TABLE auralife.notification_deliveries
    ADD CONSTRAINT notification_deliveries_automation_rule_fk
        FOREIGN KEY (automation_rule_id)
        REFERENCES auralife.communication_automation_rules(id)
        ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_status_created
    ON auralife.notification_deliveries(status, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_channel_status_created
    ON auralife.notification_deliveries(channel, status, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_provider_message
    ON auralife.notification_deliveries(provider_message_id);

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_customer_status_created
    ON auralife.notification_deliveries(customer_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS auralife.notification_delivery_attempts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    delivery_id uuid NOT NULL REFERENCES auralife.notification_deliveries(id) ON DELETE CASCADE,
    attempt_number integer NOT NULL,
    started_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    status varchar(24) NOT NULL
        CHECK (status IN ('PROCESSING','SENT','DELIVERED','FAILED','SKIPPED','CANCELLED')),
    provider_response_status varchar(80),
    provider_response_category varchar(40),
    provider_error_code varchar(80),
    error_message text,
    response_body text,
    duration_ms bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (delivery_id, attempt_number)
);

CREATE INDEX IF NOT EXISTS ix_notification_delivery_attempts_delivery
    ON auralife.notification_delivery_attempts(delivery_id, attempt_number DESC);

CREATE TABLE IF NOT EXISTS auralife.notification_automation_executions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_id uuid REFERENCES auralife.communication_automation_rules(id) ON DELETE SET NULL,
    external_execution_id varchar(120) NOT NULL UNIQUE,
    trigger_event varchar(80) NOT NULL,
    customer_id uuid REFERENCES auralife.customers(id) ON DELETE SET NULL,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE SET NULL,
    appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE SET NULL,
    session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE SET NULL,
    entity_type varchar(80),
    entity_id uuid,
    started_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    duration_ms bigint,
    status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','RUNNING','COMPLETED','PARTIALLY_COMPLETED','FAILED','SKIPPED','CANCELLED')),
    result varchar(40),
    error_details text,
    eligibility_result varchar(40),
    consent_result varchar(40),
    notification_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_notification_automation_executions_rule
    ON auralife.notification_automation_executions(rule_id, started_at DESC);

CREATE INDEX IF NOT EXISTS ix_notification_automation_executions_customer
    ON auralife.notification_automation_executions(customer_id, started_at DESC);

CREATE TABLE IF NOT EXISTS auralife.notification_provider_health (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider varchar(80) NOT NULL,
    channel varchar(16) NOT NULL
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP')),
    checked_at timestamptz NOT NULL DEFAULT now(),
    health_status varchar(24) NOT NULL
        CHECK (health_status IN ('HEALTHY','DEGRADED','UNAVAILABLE','AUTHENTICATION_ERROR','UNKNOWN')),
    last_success_at timestamptz,
    last_failure_at timestamptz,
    success_count bigint NOT NULL DEFAULT 0,
    failure_count bigint NOT NULL DEFAULT 0,
    average_response_ms bigint,
    rate_limit_info jsonb NOT NULL DEFAULT '{}'::jsonb,
    details jsonb NOT NULL DEFAULT '{}'::jsonb
);

CREATE INDEX IF NOT EXISTS ix_notification_provider_health_lookup
    ON auralife.notification_provider_health(provider, channel, checked_at DESC);

CREATE TABLE IF NOT EXISTS auralife.notification_webhook_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider varchar(80) NOT NULL,
    event_id varchar(255) NOT NULL,
    provider_message_id varchar(255),
    event_type varchar(80),
    received_at timestamptz NOT NULL DEFAULT now(),
    processing_status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (processing_status IN ('PENDING','PROCESSING','PROCESSED','FAILED','DUPLICATE')),
    processing_attempts integer NOT NULL DEFAULT 0,
    error_details text,
    payload_hash varchar(64) NOT NULL,
    signature_valid boolean NOT NULL DEFAULT false,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (provider, event_id)
);

CREATE INDEX IF NOT EXISTS ix_notification_webhook_events_message
    ON auralife.notification_webhook_events(provider_message_id, received_at DESC);

CREATE TABLE IF NOT EXISTS auralife.notification_incidents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_type varchar(80) NOT NULL,
    severity varchar(16) NOT NULL
        CHECK (severity IN ('LOW','MEDIUM','HIGH','CRITICAL')),
    provider varchar(80),
    rule_id uuid REFERENCES auralife.communication_automation_rules(id) ON DELETE SET NULL,
    status varchar(24) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN','ACKNOWLEDGED','RESOLVED')),
    first_detected_at timestamptz NOT NULL DEFAULT now(),
    last_detected_at timestamptz NOT NULL DEFAULT now(),
    related_count bigint NOT NULL DEFAULT 0,
    resolution_notes text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_notification_incidents_open
    ON auralife.notification_incidents(status, last_detected_at DESC);
