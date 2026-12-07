ALTER TABLE auralife.appointments
    ADD COLUMN booking_reference varchar(20);

UPDATE auralife.appointments
SET booking_reference = 'AL-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12))
WHERE booking_reference IS NULL;

ALTER TABLE auralife.appointments
    ALTER COLUMN booking_reference SET NOT NULL,
    ADD CONSTRAINT uq_appointments_booking_reference UNIQUE (booking_reference);
