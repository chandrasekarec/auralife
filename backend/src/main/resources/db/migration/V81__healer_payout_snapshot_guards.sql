CREATE INDEX IF NOT EXISTS ix_healer_payouts_status_period
    ON auralife.healer_payouts(status, period_end DESC);

ALTER TABLE auralife.healer_payout_adjustments
    DROP CONSTRAINT IF EXISTS healer_payout_adjustments_adjustment_type_check;
ALTER TABLE auralife.healer_payout_adjustments
    ADD CONSTRAINT healer_payout_adjustments_adjustment_type_check
        CHECK (adjustment_type IN ('BONUS', 'INCENTIVE', 'ADJUSTMENT', 'DEDUCTION', 'REVERSAL', 'CORRECTION'));

CREATE OR REPLACE FUNCTION auralife.guard_healer_payout_child_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    related_payout_id uuid;
    payout_status varchar(24);
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.payout_id <> NEW.payout_id THEN
        RAISE EXCEPTION 'A payout breakdown row cannot be moved between payouts.'
            USING ERRCODE = '55000';
    END IF;

    related_payout_id := CASE
        WHEN TG_OP = 'DELETE' THEN OLD.payout_id
        ELSE NEW.payout_id
    END;

    SELECT status INTO payout_status
    FROM auralife.healer_payouts
    WHERE id = related_payout_id
    FOR UPDATE;

    IF payout_status IS NULL THEN
        RAISE EXCEPTION 'Payout % does not exist.', related_payout_id
            USING ERRCODE = '23503';
    END IF;

    IF payout_status = 'DRAFT' THEN
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        END IF;
        RETURN NEW;
    END IF;

    IF TG_TABLE_NAME = 'healer_payout_adjustments'
        AND TG_OP = 'UPDATE'
        AND payout_status = 'PENDING_APPROVAL'
        AND OLD.approved_by IS NULL
        AND NEW.approved_by IS NOT NULL
        AND (to_jsonb(NEW) - ARRAY['approved_by','approved_at'])
            = (to_jsonb(OLD) - ARRAY['approved_by','approved_at']) THEN
        RETURN NEW;
    END IF;

    RAISE EXCEPTION 'Payout breakdowns are immutable after submission.'
        USING ERRCODE = '55000';
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_healer_payout_lines ON auralife.healer_payout_lines;
CREATE TRIGGER trg_guard_healer_payout_lines
    BEFORE INSERT OR UPDATE OR DELETE ON auralife.healer_payout_lines
    FOR EACH ROW EXECUTE FUNCTION auralife.guard_healer_payout_child_mutation();

DROP TRIGGER IF EXISTS trg_guard_healer_payout_adjustments ON auralife.healer_payout_adjustments;
CREATE TRIGGER trg_guard_healer_payout_adjustments
    BEFORE INSERT OR UPDATE OR DELETE ON auralife.healer_payout_adjustments
    FOR EACH ROW EXECUTE FUNCTION auralife.guard_healer_payout_child_mutation();
