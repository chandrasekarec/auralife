INSERT INTO auralife.healer_daily_availability (
    healer_id,
    available_date,
    daily_capacity,
    time_slots,
    active
)
SELECT DISTINCT
    availability.healer_id,
    dates.available_date,
    7,
    jsonb_build_array(
        '09:00',
        '10:00',
        '11:00',
        '13:00',
        '14:30',
        '16:00',
        '17:00'
    ),
    true
FROM (
    SELECT CURRENT_DATE + offsets.day_offset AS available_date
    FROM generate_series(0, 89) AS offsets(day_offset)
) dates
JOIN auralife.healer_availability availability
    ON availability.weekday = EXTRACT(DOW FROM dates.available_date)::smallint
    AND availability.active = true
    AND (availability.effective_from IS NULL OR dates.available_date >= availability.effective_from)
    AND (availability.effective_to IS NULL OR dates.available_date <= availability.effective_to)
WHERE NOT EXISTS (
    SELECT 1
    FROM auralife.healer_daily_availability existing
    WHERE existing.healer_id = availability.healer_id
      AND existing.available_date = dates.available_date
);
