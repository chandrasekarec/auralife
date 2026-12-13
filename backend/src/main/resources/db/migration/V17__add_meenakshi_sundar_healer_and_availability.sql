DO $$
DECLARE
    v_healer_user_id uuid;
    v_healer_id uuid;
    v_weekday integer;
BEGIN
    SELECT id
    INTO v_healer_user_id
    FROM auralife.users
    WHERE email_normalized = lower('pssundar@gmail.com')
    FOR UPDATE;

    IF v_healer_user_id IS NOT NULL THEN
        INSERT INTO auralife.healers (user_id, display_name, timezone, active)
        VALUES (v_healer_user_id, 'P. Sri Menatchisundaram', 'Asia/Kolkata', true)
        ON CONFLICT (user_id) DO UPDATE
            SET display_name = EXCLUDED.display_name,
                timezone = EXCLUDED.timezone,
                active = true,
                updated_at = now()
        RETURNING id INTO v_healer_id;

        UPDATE auralife.healer_availability
        SET active = false,
            updated_at = now()
        WHERE healer_availability.healer_id = v_healer_id;

        FOR v_weekday IN 0..6 LOOP
            INSERT INTO auralife.healer_availability (
                healer_id,
                weekday,
                start_time,
                end_time,
                timezone,
                active
            )
            VALUES (
                v_healer_id,
                v_weekday,
                TIME '08:00',
                TIME '21:00',
                'Asia/Kolkata',
                true
            );
        END LOOP;
    END IF;
END $$;
