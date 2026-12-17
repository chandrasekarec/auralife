ALTER TABLE auralife.appointments
    ADD COLUMN IF NOT EXISTS trial_primary_concern text,
    ADD COLUMN IF NOT EXISTS trial_special_instructions text,
    ADD COLUMN IF NOT EXISTS trial_duration_minutes smallint,
    ADD COLUMN IF NOT EXISTS trial_override_reason varchar(500),
    ADD COLUMN IF NOT EXISTS trial_language varchar(32);

ALTER TABLE auralife.appointments DROP CONSTRAINT IF EXISTS appointments_booking_type_check;
ALTER TABLE auralife.appointments ADD CONSTRAINT appointments_booking_type_check
    CHECK (booking_type IN ('FREE_SAMPLE', 'PAID', 'THURSDAY_CAMP', 'FREE_TRIAL'));

INSERT INTO auralife.practice_settings(key, value)
VALUES ('free_trial_duration_minutes', '30')
ON CONFLICT (key) DO NOTHING;

CREATE TABLE IF NOT EXISTS auralife.free_trial_eligibility_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    appointment_id uuid NOT NULL UNIQUE REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    eligibility_override boolean NOT NULL DEFAULT false,
    override_reason varchar(500),
    recorded_at timestamptz NOT NULL DEFAULT now(),
    CHECK (NOT eligibility_override OR length(trim(override_reason)) > 0)
);

CREATE INDEX IF NOT EXISTS ix_trial_eligibility_customer
    ON auralife.free_trial_eligibility_history(customer_id, recorded_at DESC);

CREATE INDEX IF NOT EXISTS ix_appointments_free_trial_customer
    ON auralife.appointments(customer_id, created_at DESC)
    WHERE booking_type = 'FREE_TRIAL';

CREATE INDEX IF NOT EXISTS ix_appointments_free_trial_status_schedule
    ON auralife.appointments(status, scheduled_start_at)
    WHERE booking_type = 'FREE_TRIAL';

CREATE OR REPLACE FUNCTION auralife.reject_free_trial_financial_document()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    appointment_type varchar(20);
BEGIN
    IF TG_TABLE_NAME = 'invoices' THEN
        SELECT booking_type INTO appointment_type
        FROM auralife.appointments
        WHERE id = NEW.source_appointment_id;
    ELSE
        SELECT a.booking_type INTO appointment_type
        FROM auralife.appointments a
        LEFT JOIN auralife.invoices i ON i.id = NEW.invoice_id
        WHERE a.id = COALESCE(NEW.appointment_id, i.source_appointment_id);
    END IF;

    IF appointment_type = 'FREE_TRIAL' THEN
        RAISE EXCEPTION 'free trial bookings cannot have invoices or payments'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_invoices_no_free_trial ON auralife.invoices;
CREATE TRIGGER trg_invoices_no_free_trial
    BEFORE INSERT OR UPDATE OF source_appointment_id ON auralife.invoices
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_free_trial_financial_document();

DROP TRIGGER IF EXISTS trg_payments_no_free_trial ON auralife.payments;
CREATE TRIGGER trg_payments_no_free_trial
    BEFORE INSERT OR UPDATE OF appointment_id, invoice_id ON auralife.payments
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_free_trial_financial_document();
