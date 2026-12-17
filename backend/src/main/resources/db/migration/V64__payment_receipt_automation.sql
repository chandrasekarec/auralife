CREATE SEQUENCE IF NOT EXISTS auralife.receipt_number_seq START WITH 1;

ALTER TABLE auralife.payments DROP CONSTRAINT IF EXISTS payments_payment_method_check;
ALTER TABLE auralife.payments ADD CONSTRAINT payments_payment_method_check
  CHECK (payment_method IN (
    'CASH','BANK_TRANSFER','MANUAL','OTHER','UPI','CARD','PAYMENT_GATEWAY','GOOGLE_PAY','PHONEPE'
  ));

CREATE TABLE IF NOT EXISTS auralife.receipt_settings (
    id integer PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    business_name varchar(200) NOT NULL DEFAULT 'AuraLife',
    logo_url varchar(500),
    address varchar(1000),
    contact_number varchar(40),
    email varchar(254),
    gstin varchar(32),
    receipt_prefix varchar(24) NOT NULL DEFAULT 'AURA',
    footer_message varchar(1000) NOT NULL DEFAULT 'Thank you for choosing AuraLife.',
    refund_policy varchar(1000),
    currency char(3) NOT NULL DEFAULT 'INR',
    date_format varchar(32) NOT NULL DEFAULT 'dd-MM-yyyy',
    template_name varchar(64) NOT NULL DEFAULT 'PREMIUM',
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO auralife.receipt_settings(id) VALUES (1)
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS auralife.payment_receipts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id uuid NOT NULL UNIQUE REFERENCES auralife.payments(id) ON DELETE RESTRICT,
    receipt_number varchar(32) NOT NULL UNIQUE,
    receipt_status varchar(24) NOT NULL DEFAULT 'PAID'
        CHECK (receipt_status IN ('PAID','PARTIALLY_REFUNDED','REFUNDED','CANCELLED')),
    pdf_sha256 char(64),
    pdf_generated_at timestamptz,
    generated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.receipt_delivery_attempts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_id uuid NOT NULL REFERENCES auralife.payment_receipts(id) ON DELETE RESTRICT,
    channel varchar(16) NOT NULL CHECK (channel IN ('EMAIL','WHATSAPP')),
    status varchar(24) NOT NULL CHECK (status IN ('QUEUED','SENT','FAILED','SKIPPED')),
    recipient varchar(254),
    attempt_count integer NOT NULL DEFAULT 1,
    error_message varchar(1000),
    idempotency_key varchar(160) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.refund_documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    refund_id uuid NOT NULL UNIQUE REFERENCES auralife.refund_requests(id) ON DELETE RESTRICT,
    document_number varchar(32) NOT NULL UNIQUE,
    pdf_sha256 char(64),
    pdf_generated_at timestamptz,
    generated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_payment_receipts_created
    ON auralife.payment_receipts(created_at DESC);
CREATE INDEX IF NOT EXISTS ix_receipt_delivery_receipt
    ON auralife.receipt_delivery_attempts(receipt_id, created_at DESC);

-- Pending and failed/cancelled records must never have a paid receipt.
UPDATE auralife.payments SET receipt_number=NULL
WHERE status NOT IN ('PAID','REFUNDED');

-- Backfill only already-verified historical payments.
DO $$
DECLARE
  payment_row RECORD;
  prefix text;
  year_part integer;
  number_part bigint;
  receipt text;
BEGIN
  SELECT receipt_prefix INTO prefix FROM auralife.receipt_settings WHERE id=1;
  FOR payment_row IN
    SELECT p.id,p.paid_at,p.created_at
    FROM auralife.payments p
    WHERE p.status IN ('PAID','REFUNDED')
      AND NOT EXISTS (SELECT 1 FROM auralife.payment_receipts r WHERE r.payment_id=p.id)
    ORDER BY COALESCE(p.paid_at,p.created_at),p.id
  LOOP
    year_part := EXTRACT(YEAR FROM COALESCE(payment_row.paid_at,payment_row.created_at) AT TIME ZONE 'Asia/Kolkata');
    number_part := nextval('auralife.receipt_number_seq');
    receipt := prefix || '-' || year_part || '-' || lpad(number_part::text,6,'0');
    INSERT INTO auralife.payment_receipts(payment_id,receipt_number,receipt_status,pdf_generated_at)
    VALUES (payment_row.id,receipt,
      CASE WHEN EXISTS (
        SELECT 1 FROM auralife.refund_requests r
        WHERE r.payment_id=payment_row.id AND r.status='COMPLETED'
      ) THEN 'PARTIALLY_REFUNDED' ELSE 'PAID' END,
      now());
    UPDATE auralife.payments SET receipt_number=receipt WHERE id=payment_row.id;
  END LOOP;
END $$;

