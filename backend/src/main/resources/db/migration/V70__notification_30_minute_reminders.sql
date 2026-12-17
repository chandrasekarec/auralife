INSERT INTO auralife.communication_automation_rules(
    code, name, event_type, channel, template_code, enabled,
    schedule_offset_minutes, quiet_hours_start, quiet_hours_end,
    consent_required, config
)
VALUES
    ('REMINDER_30M_EMAIL','30-minute session reminder email',
     'REMINDER_CUSTOM_-30','EMAIL','SESSION_REMINDER',true,-30,
     '21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_30M_WHATSAPP','30-minute session reminder WhatsApp',
     'REMINDER_CUSTOM_-30','WHATSAPP','SESSION_REMINDER',true,-30,
     '21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_30M_SMS','30-minute session reminder SMS',
     'REMINDER_CUSTOM_-30','SMS','SESSION_REMINDER',true,-30,
     '21:00','08:00',true,'{}'::jsonb)
ON CONFLICT (code, channel) DO NOTHING;
