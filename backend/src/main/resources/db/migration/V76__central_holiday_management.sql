CREATE TABLE auralife.holiday_records (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    holiday_name varchar(160) NOT NULL,
    holiday_type varchar(32) NOT NULL
        CHECK (holiday_type IN (
            'PRACTICE_HOLIDAY', 'PUBLIC_HOLIDAY', 'HEALER_LEAVE', 'WEEKLY_OFF',
            'SPECIAL_HOLIDAY', 'EMERGENCY_CLOSURE', 'HALF_DAY_HOLIDAY'
        )),
    scope varchar(24) NOT NULL CHECK (scope IN ('PRACTICE', 'SELECTED_HEALERS')),
    approval_status varchar(24) NOT NULL
        CHECK (approval_status IN ('PENDING', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED')),
    start_date date NOT NULL,
    end_date date,
    start_time time,
    end_time time,
    recurrence_weekday smallint CHECK (recurrence_weekday BETWEEN 0 AND 6),
    description text,
    internal_remarks text,
    notification_required boolean NOT NULL DEFAULT false,
    created_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    updated_at timestamptz NOT NULL DEFAULT now(),
    decided_by uuid REFERENCES auralife.users(id) ON DELETE RESTRICT,
    decided_at timestamptz,
    decision_reason text,
    CHECK (end_date IS NULL OR end_date >= start_date),
    CHECK ((start_time IS NULL AND end_time IS NULL) OR
           (start_time IS NOT NULL AND end_time IS NOT NULL AND end_time > start_time)),
    CHECK ((holiday_type = 'WEEKLY_OFF' AND recurrence_weekday IS NOT NULL) OR
           (holiday_type <> 'WEEKLY_OFF' AND recurrence_weekday IS NULL)),
    CHECK (scope = 'SELECTED_HEALERS' OR holiday_type <> 'HEALER_LEAVE')
);

CREATE TABLE auralife.holiday_record_healers (
    holiday_id uuid NOT NULL REFERENCES auralife.holiday_records(id) ON DELETE CASCADE,
    healer_id uuid NOT NULL REFERENCES auralife.healers(id) ON DELETE RESTRICT,
    PRIMARY KEY (holiday_id, healer_id)
);

CREATE TABLE auralife.holiday_record_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    holiday_id uuid NOT NULL REFERENCES auralife.holiday_records(id) ON DELETE RESTRICT,
    actor_user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    action varchar(32) NOT NULL,
    reason text,
    snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_holiday_records_active_dates
    ON auralife.holiday_records(start_date, end_date, approval_status);
CREATE INDEX ix_holiday_record_healers_healer
    ON auralife.holiday_record_healers(healer_id, holiday_id);
CREATE INDEX ix_holiday_record_history_record
    ON auralife.holiday_record_history(holiday_id, created_at DESC);

INSERT INTO auralife.holiday_records (
    holiday_name, holiday_type, scope, approval_status, start_date, end_date,
    description, notification_required, created_by, updated_by
)
SELECT COALESCE(NULLIF(trim(reason), ''), 'Practice holiday'),
       'PUBLIC_HOLIDAY', 'PRACTICE', 'APPROVED', holiday_date, holiday_date,
       reason, false, u.id, u.id
FROM auralife.holiday_dates
CROSS JOIN LATERAL (
    SELECT id FROM auralife.users ORDER BY created_at, id LIMIT 1
) u
WHERE EXISTS (SELECT 1 FROM auralife.users)
ON CONFLICT DO NOTHING;
