ALTER TABLE auralife.appointment_consents
    DROP CONSTRAINT IF EXISTS appointment_consents_consent_type_check;

ALTER TABLE auralife.appointment_consents
    ADD CONSTRAINT appointment_consents_consent_type_check
    CHECK (consent_type IN (
        'PRIVACY',
        'WELLNESS_DISCLAIMER',
        'EMAIL_NOTIFICATIONS',
        'WHATSAPP_NOTIFICATIONS'
    ));

CREATE TABLE auralife.notification_deliveries (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE SET NULL,
    channel varchar(16) NOT NULL CHECK (channel IN ('EMAIL', 'WHATSAPP')),
    event_type varchar(32) NOT NULL,
    recipient varchar(254) NOT NULL,
    subject varchar(255),
    text_body text,
    html_body text,
    status varchar(20) NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('QUEUED', 'SENT', 'FAILED', 'SKIPPED')),
    provider_message_id varchar(255),
    attempts integer NOT NULL DEFAULT 0,
    max_attempts integer NOT NULL DEFAULT 5,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    last_error text,
    idempotency_key varchar(160) NOT NULL UNIQUE,
    sent_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX notification_deliveries_due_idx
    ON auralife.notification_deliveries(status, next_attempt_at);

CREATE INDEX notification_deliveries_appointment_idx
    ON auralife.notification_deliveries(appointment_id, created_at DESC);
