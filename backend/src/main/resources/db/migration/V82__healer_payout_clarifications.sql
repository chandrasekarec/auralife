CREATE TABLE auralife.healer_payout_clarification_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payout_id uuid NOT NULL REFERENCES auralife.healer_payouts(id) ON DELETE RESTRICT,
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    message varchar(2000) NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'CLOSED')),
    response varchar(2000),
    resolved_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    resolved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_payout_clarifications_healer_created
    ON auralife.healer_payout_clarification_requests(healer_id, created_at DESC);
CREATE INDEX ix_payout_clarifications_status_created
    ON auralife.healer_payout_clarification_requests(status, created_at DESC);

CREATE TABLE auralife.healer_payout_clarification_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    clarification_id uuid NOT NULL REFERENCES auralife.healer_payout_clarification_requests(id) ON DELETE RESTRICT,
    from_status varchar(16),
    to_status varchar(16) NOT NULL
        CHECK (to_status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'CLOSED')),
    actor_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    note varchar(2000),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_payout_clarification_history_request
    ON auralife.healer_payout_clarification_history(clarification_id, created_at, id);
