CREATE TABLE auralife.thursday_healing_camp_settings (
    id smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    enabled boolean NOT NULL DEFAULT true,
    booking_available boolean NOT NULL DEFAULT true,
    start_time time NOT NULL DEFAULT '10:00',
    end_time time NOT NULL DEFAULT '13:00',
    address varchar(500) NOT NULL,
    maps_destination_url varchar(1000) NOT NULL,
    latitude numeric(9,6) NOT NULL,
    longitude numeric(9,6) NOT NULL,
    max_participants smallint NOT NULL DEFAULT 20
        CHECK (max_participants BETWEEN 1 AND 100),
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO auralife.thursday_healing_camp_settings (
    id, enabled, booking_available, start_time, end_time, address,
    maps_destination_url, latitude, longitude, max_participants
) VALUES (
    1, true, true, '10:00', '13:00',
    '18/7, Lourdu Nagar, 9th Street, K. Pudur, Madurai - 625007',
    'https://www.google.com/maps/dir/?api=1&destination=18%2F7%2C%20Lourdu%20Nagar%2C%209th%20Street%2C%20K.%20Pudur%2C%20Madurai%20-%20625007',
    9.925200, 78.119800, 20
);

ALTER TABLE auralife.appointments
    ADD COLUMN camp_date date;

ALTER TABLE auralife.appointments
    DROP CONSTRAINT IF EXISTS appointments_booking_type_check;

ALTER TABLE auralife.appointments
    ADD CONSTRAINT appointments_booking_type_check
        CHECK (booking_type IN ('FREE_SAMPLE', 'PAID', 'THURSDAY_CAMP'));

ALTER TABLE auralife.appointments
    ADD CONSTRAINT ck_appointments_camp_date
        CHECK (
            (booking_type = 'THURSDAY_CAMP' AND camp_date IS NOT NULL)
            OR
            (booking_type <> 'THURSDAY_CAMP' AND camp_date IS NULL)
        );

CREATE UNIQUE INDEX uq_appointments_camp_customer_date
    ON auralife.appointments(customer_id, camp_date)
    WHERE booking_type = 'THURSDAY_CAMP';

CREATE INDEX ix_appointments_camp_date
    ON auralife.appointments(camp_date, status)
    WHERE booking_type = 'THURSDAY_CAMP';
