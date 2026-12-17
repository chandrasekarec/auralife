CREATE SEQUENCE IF NOT EXISTS auralife.invoice_number_seq START WITH 1;

CREATE TABLE auralife.invoices (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number varchar(32) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE RESTRICT,
    source_appointment_id uuid REFERENCES auralife.appointments(id) ON DELETE RESTRICT,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE RESTRICT,
    healing_plan_id uuid REFERENCES auralife.healing_plans(id) ON DELETE RESTRICT,
    invoice_date date NOT NULL,
    due_date date,
    description varchar(1000) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'INR',
    subtotal numeric(12,2) NOT NULL CHECK (subtotal >= 0),
    discount_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    tax_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
    total_amount numeric(12,2) NOT NULL CHECK (total_amount >= 0),
    status varchar(20) NOT NULL DEFAULT 'UNPAID'
        CHECK (status IN ('UNPAID','PARTIALLY_PAID','PAID','OVERDUE','CANCELLED')),
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (total_amount = subtotal - discount_amount + tax_amount)
);

CREATE TABLE auralife.invoice_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id uuid NOT NULL REFERENCES auralife.invoices(id) ON DELETE RESTRICT,
    description varchar(300) NOT NULL,
    quantity numeric(10,2) NOT NULL CHECK (quantity > 0),
    unit_price numeric(12,2) NOT NULL CHECK (unit_price >= 0),
    discount_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    tax_amount numeric(12,2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
    line_total numeric(12,2) NOT NULL CHECK (line_total >= 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE auralife.payments
    ADD COLUMN invoice_id uuid REFERENCES auralife.invoices(id) ON DELETE RESTRICT,
    ADD COLUMN idempotency_key varchar(100),
    ADD COLUMN remarks varchar(1000);
CREATE UNIQUE INDEX uq_payments_idempotency_key ON auralife.payments(idempotency_key)
    WHERE idempotency_key IS NOT NULL;
ALTER TABLE auralife.payments DROP CONSTRAINT IF EXISTS payments_payment_method_check;
ALTER TABLE auralife.payments ADD CONSTRAINT payments_payment_method_check
    CHECK (payment_method IN ('CASH','BANK_TRANSFER','MANUAL','OTHER','UPI','CARD','PAYMENT_GATEWAY'));

CREATE TABLE auralife.refund_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id uuid NOT NULL REFERENCES auralife.payments(id) ON DELETE RESTRICT,
    invoice_id uuid REFERENCES auralife.invoices(id) ON DELETE RESTRICT,
    amount numeric(12,2) NOT NULL CHECK (amount > 0),
    reason varchar(1000) NOT NULL,
    refund_method varchar(32) NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'PENDING_APPROVAL'
        CHECK (status IN ('PENDING_APPROVAL','PROCESSING','COMPLETED','REJECTED')),
    requested_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    approved_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    refund_reference varchar(160),
    requested_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_invoice_customer_date ON auralife.invoices(customer_id, invoice_date DESC);
CREATE UNIQUE INDEX uq_invoice_source_appointment ON auralife.invoices(source_appointment_id)
    WHERE source_appointment_id IS NOT NULL;
CREATE INDEX ix_invoice_status_due ON auralife.invoices(status, due_date);
CREATE INDEX ix_refund_payment_status ON auralife.refund_requests(payment_id, status);
CREATE INDEX ix_payments_invoice ON auralife.payments(invoice_id, created_at DESC);
CREATE UNIQUE INDEX uq_payment_verified_transaction_reference
    ON auralife.payment_transactions(lower(transaction_reference))
    WHERE transaction_reference IS NOT NULL
      AND status='VERIFIED'
      -- Legacy rows use this generic marker instead of a real processor/bank reference.
      AND lower(btrim(transaction_reference)) NOT IN ('', 'received', 'manual', 'n/a', 'na', 'none', 'unknown');

CREATE OR REPLACE FUNCTION auralife.reject_financial_history_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'financial history is immutable; record a reversal or adjustment';
END;
$$;
DROP TRIGGER IF EXISTS trg_payment_transactions_append_only ON auralife.payment_transactions;
CREATE TRIGGER trg_payment_transactions_append_only
    BEFORE UPDATE OR DELETE ON auralife.payment_transactions
    FOR EACH ROW EXECUTE FUNCTION auralife.reject_financial_history_mutation();
DROP TRIGGER IF EXISTS trg_payment_transactions_no_truncate ON auralife.payment_transactions;
CREATE TRIGGER trg_payment_transactions_no_truncate
    BEFORE TRUNCATE ON auralife.payment_transactions
    FOR EACH STATEMENT EXECUTE FUNCTION auralife.reject_financial_history_mutation();
