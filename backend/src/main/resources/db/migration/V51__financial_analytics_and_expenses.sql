CREATE TABLE IF NOT EXISTS auralife.expenses (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    category varchar(40) NOT NULL
        CHECK (category IN (
            'OPERATING','SOFTWARE_SUBSCRIPTION','MARKETING','COMMUNICATION',
            'HEALER_PAYOUT','OTHER'
        )),
    description varchar(1000) NOT NULL,
    amount numeric(12,2) NOT NULL CHECK (amount > 0),
    currency char(3) NOT NULL DEFAULT 'INR',
    expense_date date NOT NULL,
    payment_method varchar(32) NOT NULL
        CHECK (payment_method IN (
            'CASH','BANK_TRANSFER','UPI','CARD','PAYMENT_GATEWAY','MANUAL','OTHER'
        )),
    payment_status varchar(20) NOT NULL DEFAULT 'PENDING'
        CHECK (payment_status IN ('PENDING','PAID','CANCELLED')),
    paid_at timestamptz,
    document_reference varchar(1000),
    approval_status varchar(24) NOT NULL DEFAULT 'PENDING_APPROVAL'
        CHECK (approval_status IN ('PENDING_APPROVAL','APPROVED','REJECTED')),
    requested_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    approved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (
        (payment_status = 'PAID' AND paid_at IS NOT NULL)
        OR (payment_status <> 'PAID' AND paid_at IS NULL)
    )
);

CREATE TABLE IF NOT EXISTS auralife.expense_approval_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    expense_id uuid NOT NULL REFERENCES auralife.expenses(id) ON DELETE RESTRICT,
    from_status varchar(24),
    to_status varchar(24) NOT NULL,
    actor_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    reason varchar(1000),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.receivable_followups (
    invoice_id uuid PRIMARY KEY REFERENCES auralife.invoices(id) ON DELETE CASCADE,
    follow_up_status varchar(24) NOT NULL DEFAULT 'NOT_CONTACTED'
        CHECK (follow_up_status IN (
            'NOT_CONTACTED','CONTACTED','PROMISE_TO_PAY','DISPUTED','RESOLVED'
        )),
    next_follow_up_at timestamptz,
    notes varchar(1000),
    updated_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.financial_adjustments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    adjustment_type varchar(32) NOT NULL
        CHECK (adjustment_type IN ('PAYMENT','REFUND','EXPENSE','RECEIVABLE','REVERSAL')),
    source_record_id uuid NOT NULL,
    amount numeric(12,2) NOT NULL,
    reason varchar(1000) NOT NULL,
    actor_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_expenses_date_status
    ON auralife.expenses(expense_date DESC, approval_status, payment_status);
CREATE INDEX IF NOT EXISTS ix_expenses_category_date
    ON auralife.expenses(category, expense_date DESC);
CREATE INDEX IF NOT EXISTS ix_financial_adjustments_source
    ON auralife.financial_adjustments(source_record_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_receivable_followups_next
    ON auralife.receivable_followups(next_follow_up_at)
    WHERE follow_up_status <> 'RESOLVED';

CREATE OR REPLACE FUNCTION auralife.reject_financial_adjustment_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'financial_adjustments is append-only';
END;
$$;

DROP TRIGGER IF EXISTS trg_financial_adjustments_append_only
    ON auralife.financial_adjustments;
CREATE TRIGGER trg_financial_adjustments_append_only
    BEFORE UPDATE OR DELETE ON auralife.financial_adjustments
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_financial_adjustment_mutation();

DROP TRIGGER IF EXISTS trg_financial_adjustments_no_truncate
    ON auralife.financial_adjustments;
CREATE TRIGGER trg_financial_adjustments_no_truncate
    BEFORE TRUNCATE ON auralife.financial_adjustments
    FOR EACH STATEMENT EXECUTE FUNCTION auralife.reject_financial_adjustment_mutation();
