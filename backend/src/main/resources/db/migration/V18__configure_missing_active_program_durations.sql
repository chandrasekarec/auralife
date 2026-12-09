UPDATE auralife.programs
SET session_duration_minutes = 30,
    updated_at = now()
WHERE active = true
  AND session_duration_minutes IS NULL;

UPDATE auralife.faq_translations
SET answer = 'Session length depends on the selected program. Confirm timing when arranging your session.'
WHERE question = 'How long is a session?'
  AND answer = 'A standard session duration has not been configured. Confirm timing when arranging a session.';
