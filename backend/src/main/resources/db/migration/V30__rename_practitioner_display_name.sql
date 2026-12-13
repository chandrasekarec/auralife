UPDATE auralife.healers
SET display_name = 'P. Sri Menatchisundaram',
    updated_at = now()
WHERE user_id IN (
    SELECT id
    FROM auralife.users
    WHERE email_normalized = lower('pssundar@gmail.com')
);
