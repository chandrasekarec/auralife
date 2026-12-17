INSERT INTO auralife.roles (code, display_name)
VALUES ('LEAD_PRACTITIONER', 'Lead Practitioner')
ON CONFLICT (code) DO NOTHING;
