ALTER TABLE auralife.payments
    ADD COLUMN IF NOT EXISTS received_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS receipt_number varchar(64);

UPDATE auralife.payments
SET receipt_number = 'AL-RCP-' || upper(substr(replace(id::text, '-', ''), 1, 12))
WHERE receipt_number IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_receipt_number
    ON auralife.payments(receipt_number)
    WHERE receipt_number IS NOT NULL;

ALTER TABLE auralife.invoices DROP CONSTRAINT IF EXISTS invoices_status_check;
ALTER TABLE auralife.invoices ADD CONSTRAINT invoices_status_check
    CHECK (status IN (
        'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE', 'CANCELLED',
        'REFUND_PENDING', 'PARTIALLY_REFUNDED', 'REFUNDED'
    ));
