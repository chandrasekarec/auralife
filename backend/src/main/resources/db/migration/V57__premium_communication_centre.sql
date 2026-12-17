ALTER TABLE auralife.notification_deliveries
    ADD COLUMN IF NOT EXISTS session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS category varchar(40),
    ADD COLUMN IF NOT EXISTS source varchar(40),
    ADD COLUMN IF NOT EXISTS template_code varchar(80),
    ADD COLUMN IF NOT EXISTS response_text text,
    ADD COLUMN IF NOT EXISTS response_received_at timestamptz,
    ADD COLUMN IF NOT EXISTS consent_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE auralife.notification_deliveries
    DROP CONSTRAINT IF EXISTS notification_deliveries_channel_check,
    ADD CONSTRAINT notification_deliveries_channel_check
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP'));

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_customer_created
    ON auralife.notification_deliveries(customer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_notification_deliveries_session_created
    ON auralife.notification_deliveries(session_id, created_at DESC);

CREATE TABLE IF NOT EXISTS auralife.communication_templates (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(80) NOT NULL,
    name varchar(160) NOT NULL,
    category varchar(40) NOT NULL,
    channel varchar(16) NOT NULL
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP')),
    language varchar(8) NOT NULL
        CHECK (language IN ('EN','TA','HI')),
    subject varchar(255),
    body text NOT NULL,
    provider_template_name varchar(160),
    placeholders jsonb NOT NULL DEFAULT '[]'::jsonb,
    version integer NOT NULL DEFAULT 1,
    active boolean NOT NULL DEFAULT true,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_communication_template_code_channel_language
        UNIQUE (code, channel, language)
);

CREATE INDEX IF NOT EXISTS ix_communication_templates_active
    ON auralife.communication_templates(category, channel, language, active);

CREATE TABLE IF NOT EXISTS auralife.communication_automation_rules (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(80) NOT NULL,
    name varchar(160) NOT NULL,
    event_type varchar(80) NOT NULL,
    channel varchar(16) NOT NULL
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP')),
    template_code varchar(80) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    schedule_offset_minutes integer,
    quiet_hours_start time,
    quiet_hours_end time,
    consent_required boolean NOT NULL DEFAULT true,
    config jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_communication_automation_rule UNIQUE (code, channel)
);

CREATE INDEX IF NOT EXISTS ix_communication_automation_event
    ON auralife.communication_automation_rules(event_type, enabled);

CREATE TABLE IF NOT EXISTS auralife.communication_preferences (
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    channel varchar(16) NOT NULL
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP')),
    enabled boolean NOT NULL DEFAULT true,
    preferred_language varchar(8) NOT NULL DEFAULT 'EN'
        CHECK (preferred_language IN ('EN','TA','HI')),
    quiet_hours_start time,
    quiet_hours_end time,
    opted_out_at timestamptz,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (customer_id, channel)
);

CREATE TABLE IF NOT EXISTS auralife.communication_channel_configs (
    channel varchar(16) PRIMARY KEY
        CHECK (channel IN ('EMAIL','WHATSAPP','SMS','IN_APP')),
    enabled boolean NOT NULL DEFAULT false,
    provider varchar(80) NOT NULL,
    config jsonb NOT NULL DEFAULT '{}'::jsonb,
    secret_configured boolean NOT NULL DEFAULT false,
    updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS auralife.communication_audit_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    delivery_id uuid REFERENCES auralife.notification_deliveries(id) ON DELETE SET NULL,
    actor_user_id uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
    action varchar(80) NOT NULL,
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_communication_audit_delivery
    ON auralife.communication_audit_logs(delivery_id, created_at DESC);

CREATE TABLE IF NOT EXISTS auralife.communication_follow_up_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
    case_episode_id uuid REFERENCES auralife.case_episodes(id) ON DELETE SET NULL,
    session_id uuid REFERENCES auralife.therapy_sessions(id) ON DELETE SET NULL,
    requested_by uuid NOT NULL REFERENCES auralife.users(id) ON DELETE RESTRICT,
    reason text NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','IN_PROGRESS','COMPLETED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ix_communication_follow_up_status
    ON auralife.communication_follow_up_requests(status, created_at DESC);

INSERT INTO auralife.communication_channel_configs(channel, enabled, provider, config, secret_configured)
VALUES
    ('EMAIL', true, 'SMTP', '{}'::jsonb, true),
    ('WHATSAPP', true, 'META_CLOUD_API', '{}'::jsonb, false),
    ('SMS', false, 'TWILIO', '{}'::jsonb, false),
    ('IN_APP', true, 'AURALIFE', '{}'::jsonb, true)
ON CONFLICT (channel) DO NOTHING;

INSERT INTO auralife.communication_templates(
    code, name, category, channel, language, subject, body, provider_template_name, placeholders
)
VALUES
    ('BOOKING_CONFIRMATION','Booking confirmation','BOOKING_CONFIRMATION','EMAIL','EN',
     'AuraLife booking confirmed — {bookingId}',
     'Dear {customerName}, your AuraLife booking {bookingId} is confirmed for {sessionDate} at {sessionTime}. Session type: {sessionType}.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime","sessionType"]'::jsonb),
    ('BOOKING_CONFIRMATION','Booking confirmation','BOOKING_CONFIRMATION','SMS','EN',
     NULL,
     'AuraLife: Dear {customerName}, booking {bookingId} is confirmed for {sessionDate} at {sessionTime}.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('RESCHEDULING','Rescheduling','RESCHEDULING','SMS','EN',
     NULL,
     'AuraLife: Dear {customerName}, booking {bookingId} moved to {sessionDate} at {sessionTime}.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('CANCELLATION','Cancellation','CANCELLATION','SMS','EN',
     NULL,
     'AuraLife: Dear {customerName}, booking {bookingId} has been cancelled.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('BOOKING_CONFIRMATION','Booking confirmation','BOOKING_CONFIRMATION','WHATSAPP','EN',
     NULL,
     'Booking confirmed for {customerName}. Booking: {bookingId}. Date: {sessionDate}. Time: {sessionTime}.',
     'auralife_booking_confirmed','["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('SESSION_REMINDER','Session reminder','SESSION_REMINDER','EMAIL','EN',
     'Session reminder — {sessionDate}',
     'Dear {customerName}, this is a reminder for your {sessionType} session on {sessionDate} at {sessionTime}. Healer: {healerName}. Contact {rescheduleContact} to reschedule.',
     NULL,'["customerName","sessionDate","sessionTime","sessionType","healerName","rescheduleContact"]'::jsonb),
    ('SESSION_REMINDER','Session reminder','SESSION_REMINDER','SMS','EN',
     NULL,
     'AuraLife reminder for {customerName}: {sessionDate} at {sessionTime}, {sessionType}. Contact {rescheduleContact}.',
     NULL,'["customerName","sessionDate","sessionTime","sessionType","rescheduleContact"]'::jsonb),
    ('SESSION_REMINDER','Session reminder','SESSION_REMINDER','WHATSAPP','EN',
     NULL,
     'Session reminder for {customerName}: {sessionDate} at {sessionTime}. Type: {sessionType}.',
     'auralife_booking_reminder','["customerName","sessionDate","sessionTime","sessionType"]'::jsonb),
    ('RESCHEDULING','Rescheduling','RESCHEDULING','EMAIL','EN',
     'Your AuraLife session has been rescheduled',
     'Dear {customerName}, booking {bookingId} has moved to {sessionDate} at {sessionTime}.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('CANCELLATION','Cancellation','CANCELLATION','EMAIL','EN',
     'Your AuraLife booking has been cancelled',
     'Dear {customerName}, booking {bookingId} has been cancelled. Contact {rescheduleContact} if you need assistance.',
     NULL,'["customerName","bookingId","rescheduleContact"]'::jsonb),
    ('PAYMENT_ACKNOWLEDGEMENT','Payment acknowledgement','PAYMENT_ACKNOWLEDGEMENT','EMAIL','EN',
     'Payment acknowledgement',
     'Dear {customerName}, we have received your payment for booking {bookingId}. Thank you.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALING_SESSION_COMPLETION','Healing session completion','HEALING_SESSION_COMPLETION','EMAIL','EN',
     'Your AuraLife session is complete',
     'Dear {customerName}, your session on {sessionDate} is complete. We appreciate your feedback.',
     NULL,'["customerName","sessionDate"]'::jsonb),
    ('CUSTOMER_FEEDBACK_REQUEST','Customer feedback request','CUSTOMER_FEEDBACK_REQUEST','EMAIL','EN',
     'Share your AuraLife feedback',
     'Dear {customerName}, please share your feedback: {feedbackLink}.',
     NULL,'["customerName","feedbackLink"]'::jsonb),
    ('HEALING_PROGRESS_FOLLOW_UP','Healing progress follow-up','HEALING_PROGRESS_FOLLOW_UP','EMAIL','EN',
     'Your healing progress check-in',
     'Dear {customerName}, how are you progressing since your session? Please reply or use {feedbackLink}.',
     NULL,'["customerName","feedbackLink"]'::jsonb),
    ('PACKAGE_COMPLETION','Package completion','PACKAGE_COMPLETION','EMAIL','EN',
     'Your AuraLife package is complete',
     'Dear {customerName}, your healing package is complete. Contact {rescheduleContact} for your next steps.',
     NULL,'["customerName","rescheduleContact"]'::jsonb),
    ('MAINTENANCE_SESSION_REMINDER','Maintenance session reminder','MAINTENANCE_SESSION_REMINDER','EMAIL','EN',
     'Maintenance session reminder',
     'Dear {customerName}, your maintenance session is scheduled for {sessionDate} at {sessionTime}.',
     NULL,'["customerName","sessionDate","sessionTime"]'::jsonb),
    ('GENERAL_ANNOUNCEMENT','General announcement','GENERAL_ANNOUNCEMENT','EMAIL','EN',
     'AuraLife update',
     'Dear {customerName}, {announcementText}',
     NULL,'["customerName","announcementText"]'::jsonb),
    ('HEALING_PACKAGE_ACTIVATION','Healing package activation','HEALING_PACKAGE_ACTIVATION','EMAIL','EN',
     'Your AuraLife healing package is active',
     'Dear {customerName}, your healing package {bookingId} has been activated.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('NEW_CASE_REGISTRATION','New case registration','NEW_CASE_REGISTRATION','EMAIL','EN',
     'Your AuraLife case has been registered',
     'Dear {customerName}, your AuraLife case {bookingId} has been registered.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALER_ASSIGNMENT','Healer assignment','HEALER_ASSIGNMENT','EMAIL','EN',
     'Your AuraLife healer has been assigned',
     'Dear {customerName}, healer {healerName} has been assigned to your case {bookingId}.',
     NULL,'["customerName","healerName","bookingId"]'::jsonb),
    ('BOOKING_CONFIRMATION','புத்தக உறுதிப்படுத்தல்','BOOKING_CONFIRMATION','EMAIL','TA',
     'AuraLife புத்தகம் உறுதிப்படுத்தப்பட்டது — {bookingId}',
     'அன்புடைய {customerName}, உங்கள் புத்தகம் {bookingId} {sessionDate} அன்று {sessionTime} மணிக்கு உறுதிப்படுத்தப்பட்டது.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('SESSION_REMINDER','அமர்வு நினைவூட்டல்','SESSION_REMINDER','EMAIL','TA',
     'அமர்வு நினைவூட்டல் — {sessionDate}',
     'அன்புடைய {customerName}, உங்கள் {sessionType} அமர்வு {sessionDate} அன்று {sessionTime} மணிக்கு உள்ளது.',
     NULL,'["customerName","sessionDate","sessionTime","sessionType"]'::jsonb),
    ('RESCHEDULING','மீண்டும் திட்டமிடல்','RESCHEDULING','EMAIL','TA',
     'உங்கள் AuraLife அமர்வு மாற்றப்பட்டது',
     'அன்புடைய {customerName}, புத்தகம் {bookingId} {sessionDate} அன்று {sessionTime} மணிக்கு மாற்றப்பட்டது.',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('CANCELLATION','ரத்து','CANCELLATION','EMAIL','TA',
     'உங்கள் AuraLife புத்தகம் ரத்து செய்யப்பட்டது',
     'அன்புடைய {customerName}, புத்தகம் {bookingId} ரத்து செய்யப்பட்டது.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('CUSTOMER_FEEDBACK_REQUEST','வாடிக்கையாளர் கருத்து','CUSTOMER_FEEDBACK_REQUEST','EMAIL','TA',
     'உங்கள் கருத்தைப் பகிருங்கள்',
     'அன்புடைய {customerName}, உங்கள் கருத்தைப் பகிருங்கள்: {feedbackLink}',
     NULL,'["customerName","feedbackLink"]'::jsonb),
    ('PAYMENT_ACKNOWLEDGEMENT','கட்டணம் ஒப்புதல்','PAYMENT_ACKNOWLEDGEMENT','EMAIL','TA',
     'கட்டணம் பெறப்பட்டது',
     'அன்புடைய {customerName}, புத்தகம் {bookingId}க்கான உங்கள் கட்டணம் பெறப்பட்டது.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALING_SESSION_COMPLETION','அமர்வு முடிவு','HEALING_SESSION_COMPLETION','EMAIL','TA',
     'உங்கள் AuraLife அமர்வு முடிந்தது',
     'அன்புடைய {customerName}, {sessionDate} அன்று உங்கள் அமர்வு முடிந்தது.',
     NULL,'["customerName","sessionDate"]'::jsonb),
    ('HEALING_PROGRESS_FOLLOW_UP','குணமடைவு தொடர்ச்சி','HEALING_PROGRESS_FOLLOW_UP','EMAIL','TA',
     'உங்கள் முன்னேற்றத்தைச் சரிபார்க்கவும்',
     'அன்புடைய {customerName}, உங்கள் முன்னேற்றம் எப்படி உள்ளது? {feedbackLink}',
     NULL,'["customerName","feedbackLink"]'::jsonb),
    ('PACKAGE_COMPLETION','பேக்கேஜ் முடிவு','PACKAGE_COMPLETION','EMAIL','TA',
     'உங்கள் AuraLife பேக்கேஜ் முடிந்தது',
     'அன்புடைய {customerName}, உங்கள் பேக்கேஜ் முடிந்தது. அடுத்த படிகளுக்கு {rescheduleContact} தொடர்பு கொள்ளவும்.',
     NULL,'["customerName","rescheduleContact"]'::jsonb),
    ('MAINTENANCE_SESSION_REMINDER','பராமரிப்பு அமர்வு நினைவூட்டல்','MAINTENANCE_SESSION_REMINDER','EMAIL','TA',
     'பராமரிப்பு அமர்வு நினைவூட்டல்',
     'அன்புடைய {customerName}, உங்கள் பராமரிப்பு அமர்வு {sessionDate} அன்று {sessionTime} மணிக்கு உள்ளது.',
     NULL,'["customerName","sessionDate","sessionTime"]'::jsonb),
    ('GENERAL_ANNOUNCEMENT','பொது அறிவிப்பு','GENERAL_ANNOUNCEMENT','EMAIL','TA',
     'AuraLife அறிவிப்பு',
     'அன்புடைய {customerName}, {announcementText}',
     NULL,'["customerName","announcementText"]'::jsonb),
    ('HEALING_PACKAGE_ACTIVATION','குணமடைதல் பேக்கேஜ் செயல்பாடு','HEALING_PACKAGE_ACTIVATION','EMAIL','TA',
     'உங்கள் AuraLife பேக்கேஜ் செயல்படுத்தப்பட்டது',
     'அன்புடைய {customerName}, உங்கள் பேக்கேஜ் {bookingId} செயல்படுத்தப்பட்டது.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('NEW_CASE_REGISTRATION','புதிய வழக்கு பதிவு','NEW_CASE_REGISTRATION','EMAIL','TA',
     'உங்கள் AuraLife வழக்கு பதிவு செய்யப்பட்டது',
     'அன்புடைய {customerName}, உங்கள் வழக்கு {bookingId} பதிவு செய்யப்பட்டது.',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALER_ASSIGNMENT','குணமடைதல் நிபுணர் நியமனம்','HEALER_ASSIGNMENT','EMAIL','TA',
     'உங்கள் நிபுணர் நியமிக்கப்பட்டார்',
     'அன்புடைய {customerName}, நிபுணர் {healerName} உங்கள் வழக்குக்கு நியமிக்கப்பட்டார்.',
     NULL,'["customerName","healerName"]'::jsonb),
    ('BOOKING_CONFIRMATION','बुकिंग पुष्टि','BOOKING_CONFIRMATION','EMAIL','HI',
     'AuraLife बुकिंग पुष्टि — {bookingId}',
     'प्रिय {customerName}, आपकी बुकिंग {bookingId} {sessionDate} को {sessionTime} बजे पुष्टि हुई है।',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('SESSION_REMINDER','सेशन अनुस्मारक','SESSION_REMINDER','EMAIL','HI',
     'सेशन अनुस्मारक — {sessionDate}',
     'प्रिय {customerName}, आपका {sessionType} सेशन {sessionDate} को {sessionTime} बजे है।',
     NULL,'["customerName","sessionDate","sessionTime","sessionType"]'::jsonb),
    ('RESCHEDULING','पुनर्निर्धारण','RESCHEDULING','EMAIL','HI',
     'आपका AuraLife सेशन पुनर्निर्धारित है',
     'प्रिय {customerName}, बुकिंग {bookingId} {sessionDate} को {sessionTime} बजे स्थानांतरित हुई है।',
     NULL,'["customerName","bookingId","sessionDate","sessionTime"]'::jsonb),
    ('CANCELLATION','रद्द','CANCELLATION','EMAIL','HI',
     'आपकी AuraLife बुकिंग रद्द हुई',
     'प्रिय {customerName}, बुकिंग {bookingId} रद्द कर दी गई है।',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('CUSTOMER_FEEDBACK_REQUEST','ग्राहक प्रतिक्रिया','CUSTOMER_FEEDBACK_REQUEST','EMAIL','HI',
     'अपनी प्रतिक्रिया साझा करें',
     'प्रिय {customerName}, कृपया अपनी प्रतिक्रिया साझा करें: {feedbackLink}',
     NULL,'["customerName","feedbackLink"]'::jsonb)
    ,
    ('PAYMENT_ACKNOWLEDGEMENT','भुगतान स्वीकृति','PAYMENT_ACKNOWLEDGEMENT','EMAIL','HI',
     'भुगतान प्राप्त हुआ',
     'प्रिय {customerName}, बुकिंग {bookingId} के लिए आपका भुगतान प्राप्त हुआ है।',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALING_SESSION_COMPLETION','सेशन पूर्ण','HEALING_SESSION_COMPLETION','EMAIL','HI',
     'आपका AuraLife सेशन पूर्ण हुआ',
     'प्रिय {customerName}, {sessionDate} का आपका सेशन पूर्ण हुआ।',
     NULL,'["customerName","sessionDate"]'::jsonb),
    ('HEALING_PROGRESS_FOLLOW_UP','उपचार प्रगति फॉलो-अप','HEALING_PROGRESS_FOLLOW_UP','EMAIL','HI',
     'अपनी प्रगति की जाँच करें',
     'प्रिय {customerName}, आपकी प्रगति कैसी है? {feedbackLink}',
     NULL,'["customerName","feedbackLink"]'::jsonb),
    ('PACKAGE_COMPLETION','पैकेज पूर्ण','PACKAGE_COMPLETION','EMAIL','HI',
     'आपका AuraLife पैकेज पूर्ण हुआ',
     'प्रिय {customerName}, आपका पैकेज पूर्ण हुआ। अगले चरणों के लिए {rescheduleContact} से संपर्क करें।',
     NULL,'["customerName","rescheduleContact"]'::jsonb),
    ('MAINTENANCE_SESSION_REMINDER','मेंटेनेंस सेशन अनुस्मारक','MAINTENANCE_SESSION_REMINDER','EMAIL','HI',
     'मेंटेनेंस सेशन अनुस्मारक',
     'प्रिय {customerName}, आपका मेंटेनेंस सेशन {sessionDate} को {sessionTime} बजे है।',
     NULL,'["customerName","sessionDate","sessionTime"]'::jsonb),
    ('GENERAL_ANNOUNCEMENT','सामान्य घोषणा','GENERAL_ANNOUNCEMENT','EMAIL','HI',
     'AuraLife घोषणा',
     'प्रिय {customerName}, {announcementText}',
     NULL,'["customerName","announcementText"]'::jsonb)
    ,
    ('HEALING_PACKAGE_ACTIVATION','हीलिंग पैकेज सक्रिय','HEALING_PACKAGE_ACTIVATION','EMAIL','HI',
     'आपका AuraLife हीलिंग पैकेज सक्रिय है',
     'प्रिय {customerName}, आपका पैकेज {bookingId} सक्रिय हो गया है।',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('NEW_CASE_REGISTRATION','नया केस पंजीकरण','NEW_CASE_REGISTRATION','EMAIL','HI',
     'आपका AuraLife केस पंजीकृत हुआ',
     'प्रिय {customerName}, आपका केस {bookingId} पंजीकृत हुआ है।',
     NULL,'["customerName","bookingId"]'::jsonb),
    ('HEALER_ASSIGNMENT','हीलर नियुक्ति','HEALER_ASSIGNMENT','EMAIL','HI',
     'आपके लिए हीलर नियुक्त हुआ',
     'प्रिय {customerName}, हीलर {healerName} आपके केस के लिए नियुक्त हुआ है।',
     NULL,'["customerName","healerName"]'::jsonb)
ON CONFLICT (code, channel, language) DO NOTHING;

INSERT INTO auralife.communication_automation_rules(
    code, name, event_type, channel, template_code, enabled, schedule_offset_minutes,
    quiet_hours_start, quiet_hours_end, consent_required, config
)
VALUES
    ('BOOKING_RECEIVED_EMAIL','Booking received email','BOOKING_RECEIVED','EMAIL','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('BOOKING_RECEIVED_WHATSAPP','Booking received WhatsApp','BOOKING_RECEIVED','WHATSAPP','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('BOOKING_RECEIVED_SMS','Booking received SMS','BOOKING_RECEIVED','SMS','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CONFIRMATION_EMAIL','Booking confirmation email','CONFIRMATION','EMAIL','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CONFIRMATION_WHATSAPP','Booking confirmation WhatsApp','CONFIRMATION','WHATSAPP','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CONFIRMATION_SMS','Booking confirmation SMS','CONFIRMATION','SMS','BOOKING_CONFIRMATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('RESCHEDULED_EMAIL','Rescheduling email','RESCHEDULED','EMAIL','RESCHEDULING',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('RESCHEDULED_SMS','Rescheduling SMS','RESCHEDULED','SMS','RESCHEDULING',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CANCELLATION_EMAIL','Cancellation email','CANCELLATION','EMAIL','CANCELLATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CANCELLATION_SMS','Cancellation SMS','CANCELLATION','SMS','CANCELLATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_24H_EMAIL','24-hour reminder email','REMINDER','EMAIL','SESSION_REMINDER',true,-1440,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_24H_WHATSAPP','24-hour reminder WhatsApp','REMINDER','WHATSAPP','SESSION_REMINDER',true,-1440,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_24H_SMS','24-hour reminder SMS','REMINDER','SMS','SESSION_REMINDER',true,-1440,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_2H_EMAIL','2-hour reminder email','REMINDER_2_HOURS','EMAIL','SESSION_REMINDER',true,-120,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_2H_WHATSAPP','2-hour reminder WhatsApp','REMINDER_2_HOURS','WHATSAPP','SESSION_REMINDER',true,-120,'21:00','08:00',true,'{}'::jsonb),
    ('REMINDER_2H_SMS','2-hour reminder SMS','REMINDER_2_HOURS','SMS','SESSION_REMINDER',true,-120,'21:00','08:00',true,'{}'::jsonb),
    ('FEEDBACK_REQUEST_EMAIL','Feedback request email','SESSION_COMPLETED','EMAIL','CUSTOMER_FEEDBACK_REQUEST',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('FEEDBACK_REQUEST_WHATSAPP','Feedback request WhatsApp','SESSION_COMPLETED','WHATSAPP','CUSTOMER_FEEDBACK_REQUEST',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('FEEDBACK_REQUEST_SMS','Feedback request SMS','SESSION_COMPLETED','SMS','CUSTOMER_FEEDBACK_REQUEST',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('FEEDBACK_FOLLOW_UP_EMAIL','Feedback follow-up email','FEEDBACK_PENDING','EMAIL','HEALING_PROGRESS_FOLLOW_UP',true,1440,'21:00','08:00',true,'{}'::jsonb),
    ('PACKAGE_NEARING_COMPLETION_EMAIL','Package nearing completion','PACKAGE_NEARING_COMPLETION','EMAIL','PACKAGE_COMPLETION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('CUSTOMER_INACTIVE_EMAIL','Customer inactive follow-up','CUSTOMER_INACTIVE','EMAIL','HEALING_PROGRESS_FOLLOW_UP',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALING_PACKAGE_ACTIVATED_EMAIL','Healing package activated email','HEALING_PACKAGE_ACTIVATED','EMAIL','HEALING_PACKAGE_ACTIVATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALING_PACKAGE_ACTIVATED_WHATSAPP','Healing package activated WhatsApp','HEALING_PACKAGE_ACTIVATED','WHATSAPP','HEALING_PACKAGE_ACTIVATION',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALING_PACKAGE_ACTIVATED_SMS','Healing package activated SMS','HEALING_PACKAGE_ACTIVATED','SMS','HEALING_PACKAGE_ACTIVATION',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('NEW_CASE_REGISTERED_EMAIL','New case registered email','NEW_CASE_REGISTERED','EMAIL','NEW_CASE_REGISTRATION',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('NEW_CASE_REGISTERED_WHATSAPP','New case registered WhatsApp','NEW_CASE_REGISTERED','WHATSAPP','NEW_CASE_REGISTRATION',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('NEW_CASE_REGISTERED_SMS','New case registered SMS','NEW_CASE_REGISTERED','SMS','NEW_CASE_REGISTRATION',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALER_ASSIGNED_EMAIL','Healer assigned email','HEALER_ASSIGNED','EMAIL','HEALER_ASSIGNMENT',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALER_ASSIGNED_WHATSAPP','Healer assigned WhatsApp','HEALER_ASSIGNED','WHATSAPP','HEALER_ASSIGNMENT',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('HEALER_ASSIGNED_SMS','Healer assigned SMS','HEALER_ASSIGNED','SMS','HEALER_ASSIGNMENT',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('PAYMENT_ACKNOWLEDGED_EMAIL','Payment acknowledged email','PAYMENT_ACKNOWLEDGED','EMAIL','PAYMENT_ACKNOWLEDGEMENT',true,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('PAYMENT_ACKNOWLEDGED_WHATSAPP','Payment acknowledged WhatsApp','PAYMENT_ACKNOWLEDGED','WHATSAPP','PAYMENT_ACKNOWLEDGEMENT',false,NULL,'21:00','08:00',true,'{}'::jsonb),
    ('PAYMENT_ACKNOWLEDGED_SMS','Payment acknowledged SMS','PAYMENT_ACKNOWLEDGED','SMS','PAYMENT_ACKNOWLEDGEMENT',false,NULL,'21:00','08:00',true,'{}'::jsonb)
ON CONFLICT (code, channel) DO NOTHING;
