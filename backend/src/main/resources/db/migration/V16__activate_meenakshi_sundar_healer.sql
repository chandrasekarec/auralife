UPDATE auralife.healers
SET active = true,
    updated_at = now()
WHERE lower(trim(display_name)) IN ('meenakshi sundar', 'meenakshi sundaram')
  AND active = false;
