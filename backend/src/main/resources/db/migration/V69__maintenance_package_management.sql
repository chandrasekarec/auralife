ALTER TABLE auralife.maintenance_package_sequence
    DROP CONSTRAINT IF EXISTS maintenance_package_sequence_package_type_check;

ALTER TABLE auralife.maintenance_package_sequence
    ADD CONSTRAINT maintenance_package_sequence_package_type_check
        CHECK (package_type IN ('4_SESSION', '3_SESSION', '2_SESSION', 'CUSTOM'));

ALTER TABLE auralife.maintenance_package_sequence
    ADD COLUMN package_name varchar(160);

UPDATE auralife.maintenance_package_sequence
SET package_name = CASE package_type
    WHEN '4_SESSION' THEN '4-Session Maintenance Package'
    WHEN '3_SESSION' THEN '3-Session Maintenance Package'
    WHEN '2_SESSION' THEN '2-Session Maintenance Package'
    ELSE 'Custom Maintenance Package'
END
WHERE package_name IS NULL;

ALTER TABLE auralife.maintenance_package_sequence
    ALTER COLUMN package_name SET NOT NULL;

INSERT INTO auralife.maintenance_package_sequence(
    package_type, sequence_position, entitlement_sessions, validity_days, active, package_name
) VALUES ('CUSTOM', 4, 1, 90, true, 'Custom Maintenance Package')
ON CONFLICT (package_type) DO NOTHING;

ALTER TABLE auralife.maintenance_packages
    DROP CONSTRAINT IF EXISTS maintenance_packages_package_type_check,
    DROP CONSTRAINT IF EXISTS maintenance_packages_status_check,
    DROP CONSTRAINT IF EXISTS maintenance_packages_case_episode_id_package_type_key;

ALTER TABLE auralife.maintenance_packages
    ADD CONSTRAINT maintenance_packages_package_type_check
        CHECK (package_type IN ('4_SESSION', '3_SESSION', '2_SESSION', 'CUSTOM')),
    ADD CONSTRAINT maintenance_packages_status_check
        CHECK (status IN (
            'PENDING_PAYMENT', 'ACTIVE', 'ON_HOLD', 'FULLY_UTILIZED',
            'EXPIRED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'
        )),
    ADD COLUMN package_reference varchar(40) UNIQUE,
    ADD COLUMN package_name varchar(160),
    ADD COLUMN list_price numeric(12,2) NOT NULL DEFAULT 0 CHECK (list_price >= 0),
    ADD COLUMN discount_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    ADD COLUMN final_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (final_amount >= 0),
    ADD COLUMN invoice_id uuid REFERENCES auralife.invoices(id) ON DELETE RESTRICT,
    ADD COLUMN validity_days integer CHECK (validity_days IS NULL OR validity_days > 0),
    ADD COLUMN activation_date date,
    ADD COLUMN expiry_date date,
    ADD COLUMN special_instructions text,
    ADD COLUMN eligibility_override_reason varchar(1000),
    ADD COLUMN duplicate_override_reason varchar(1000),
    ADD COLUMN renewed_from_package_id uuid REFERENCES auralife.maintenance_packages(id) ON DELETE RESTRICT,
    ADD COLUMN renewal_reason varchar(1000),
    ADD CONSTRAINT maintenance_packages_amounts_check
        CHECK (discount_amount <= list_price AND final_amount = list_price - discount_amount);

UPDATE auralife.maintenance_packages
SET package_reference = 'MP-' || upper(substr(replace(id::text, '-', ''), 1, 12)),
    package_name = initcap(replace(package_type, '_', ' ')),
    validity_days = COALESCE(validity_days, 90)
WHERE package_reference IS NULL OR package_name IS NULL;

ALTER TABLE auralife.maintenance_packages
    ALTER COLUMN package_reference SET NOT NULL,
    ALTER COLUMN package_name SET NOT NULL,
    ALTER COLUMN validity_days SET NOT NULL;

CREATE INDEX IF NOT EXISTS ix_maintenance_packages_customer_created
    ON auralife.maintenance_packages(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_maintenance_packages_expiry
    ON auralife.maintenance_packages(status, expiry_date);
CREATE UNIQUE INDEX IF NOT EXISTS uq_maintenance_package_invoice
    ON auralife.maintenance_packages(invoice_id) WHERE invoice_id IS NOT NULL;

ALTER TABLE auralife.invoices
    ADD COLUMN maintenance_package_id uuid UNIQUE
        REFERENCES auralife.maintenance_packages(id) ON DELETE RESTRICT;

ALTER TABLE auralife.appointments
    ADD COLUMN maintenance_package_id uuid
        REFERENCES auralife.maintenance_packages(id) ON DELETE RESTRICT,
    ADD COLUMN maintenance_session_number smallint CHECK (
        maintenance_session_number IS NULL OR maintenance_session_number BETWEEN 1 AND 18
    );

CREATE INDEX IF NOT EXISTS ix_appointments_maintenance_package
    ON auralife.appointments(maintenance_package_id, scheduled_start_at)
    WHERE maintenance_package_id IS NOT NULL;

ALTER TABLE auralife.maintenance_package_sessions
    ADD COLUMN reversed_at timestamptz;

CREATE TABLE auralife.maintenance_package_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    package_id uuid NOT NULL REFERENCES auralife.maintenance_packages(id) ON DELETE RESTRICT,
    event_type varchar(40) NOT NULL,
    actor_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    reason varchar(1000),
    previous_value jsonb NOT NULL DEFAULT '{}'::jsonb,
    new_value jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_maintenance_package_events_history
    ON auralife.maintenance_package_events(package_id, created_at DESC);

CREATE OR REPLACE FUNCTION auralife.apply_maintenance_session_consumption()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    package_row auralife.maintenance_packages%ROWTYPE;
    appointment_row auralife.appointments%ROWTYPE;
    prior_row auralife.maintenance_package_sessions%ROWTYPE;
    affected integer;
BEGIN
    IF NEW.status = 'COMPLETED' AND OLD.status IS DISTINCT FROM NEW.status THEN
        SELECT * INTO appointment_row
        FROM auralife.appointments WHERE id = NEW.appointment_id FOR UPDATE;

        IF appointment_row.maintenance_package_id IS NULL THEN
            RETURN NEW;
        END IF;
        IF appointment_row.booking_type IN ('FREE_SAMPLE', 'FREE_TRIAL', 'THURSDAY_CAMP') THEN
            RAISE EXCEPTION 'Free trial and camp sessions cannot consume maintenance packages';
        END IF;
        IF EXISTS (
            SELECT 1 FROM auralife.healing_plan_sessions
            WHERE appointment_id = NEW.appointment_id AND status <> 'CANCELLED'
        ) THEN
            RAISE EXCEPTION 'A regular package session cannot also consume maintenance entitlement';
        END IF;

        SELECT * INTO package_row
        FROM auralife.maintenance_packages
        WHERE id = appointment_row.maintenance_package_id
        FOR UPDATE;

        IF package_row.customer_id <> appointment_row.customer_id
            OR package_row.case_episode_id IS DISTINCT FROM appointment_row.case_episode_id THEN
            RAISE EXCEPTION 'Maintenance package does not match appointment customer and case';
        END IF;
        IF package_row.status <> 'ACTIVE'
            OR (package_row.activation_date IS NOT NULL AND package_row.activation_date > current_date)
            OR (package_row.expiry_date IS NOT NULL AND package_row.expiry_date < current_date)
            OR package_row.used_sessions >= package_row.entitlement_sessions THEN
            RAISE EXCEPTION 'Maintenance package is not active or has no remaining sessions';
        END IF;

        INSERT INTO auralife.maintenance_package_sessions(
            package_id, therapy_session_id, session_number, recorded_by
        ) VALUES (
            package_row.id, NEW.id, appointment_row.maintenance_session_number, NULL
        )
        ON CONFLICT (therapy_session_id) DO UPDATE
            SET package_id = EXCLUDED.package_id,
                session_number = EXCLUDED.session_number,
                used_at = now(),
                reversed_at = NULL
            WHERE auralife.maintenance_package_sessions.reversed_at IS NOT NULL
              AND auralife.maintenance_package_sessions.package_id = EXCLUDED.package_id;
        GET DIAGNOSTICS affected = ROW_COUNT;
        IF affected <> 1 THEN
            RAISE EXCEPTION 'Completed session was already consumed by a package';
        END IF;

        UPDATE auralife.maintenance_packages
        SET used_sessions = used_sessions + 1,
            status = CASE WHEN used_sessions + 1 >= entitlement_sessions
                THEN 'FULLY_UTILIZED' ELSE status END,
            updated_at = now()
        WHERE id = package_row.id;
        INSERT INTO auralife.maintenance_package_events(
            package_id, event_type, reason, previous_value, new_value
        ) VALUES (
            package_row.id, 'SESSION_CONSUMED', 'Therapy session completed',
            jsonb_build_object('usedSessions', package_row.used_sessions),
            jsonb_build_object('usedSessions', package_row.used_sessions + 1,
                'therapySessionId', NEW.id,
                'sessionNumber', appointment_row.maintenance_session_number)
        );
    ELSIF OLD.status = 'COMPLETED' AND NEW.status <> 'COMPLETED' THEN
        SELECT * INTO prior_row
        FROM auralife.maintenance_package_sessions
        WHERE therapy_session_id = NEW.id AND reversed_at IS NULL
        FOR UPDATE;

        IF FOUND THEN
            UPDATE auralife.maintenance_package_sessions
            SET reversed_at = now()
            WHERE therapy_session_id = NEW.id AND reversed_at IS NULL;

            UPDATE auralife.maintenance_packages
            SET used_sessions = GREATEST(used_sessions - 1, 0),
                status = CASE WHEN status = 'FULLY_UTILIZED' THEN 'ACTIVE' ELSE status END,
                updated_at = now()
            WHERE id = prior_row.package_id;

            INSERT INTO auralife.maintenance_package_events(
                package_id, event_type, reason, previous_value, new_value
            ) VALUES (
                prior_row.package_id, 'SESSION_REVERSED', 'Completed therapy session reopened',
                jsonb_build_object('therapySessionId', NEW.id),
                jsonb_build_object('therapySessionId', NEW.id, 'status', NEW.status)
            );
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_maintenance_session_consumption ON auralife.therapy_sessions;
CREATE TRIGGER trg_maintenance_session_consumption
    AFTER UPDATE OF status ON auralife.therapy_sessions
    FOR EACH ROW EXECUTE FUNCTION auralife.apply_maintenance_session_consumption();
