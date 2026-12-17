# AuraLife Notification Setup

This setup enables appointment email and Meta WhatsApp Cloud API notifications. Booking API calls succeed independently of provider delivery; deliveries are stored and retried.

## Database migration

Apply migrations normally through Flyway. The notification migration creates `auralife.notification_deliveries` and extends appointment consent types.

No manual SQL is required in the normal Spring Boot deployment.

## Email

Configure SMTP in Spring environment variables:

```env
NOTIFICATION_EMAIL_ENABLED=true
MAIL_HOST=smtp.example.com
MAIL_PORT=587
MAIL_USERNAME=your-smtp-user
MAIL_PASSWORD=your-smtp-password
MAIL_SMTP_AUTH=true
MAIL_STARTTLS_ENABLE=true
MAIL_STARTTLS_REQUIRED=true
MAIL_FROM=appointments@your-domain.example
NOTIFICATION_ADMIN_EMAILS=chandrasekarec@gmail.com
```

For Gmail, use a Google App Password (not your account password). Set `MAIL_PASSWORD` in the backend environment or deployment secret manager; the repository intentionally has no password fallback. Use a verified sender/domain with your SMTP provider. The default admin recipient is `chandrasekarec@gmail.com`; override it with a comma-separated list when needed.

## Meta WhatsApp Cloud API

Create and configure a Meta WhatsApp application, verify the sender number, and use the Graph API access token and phone-number ID:

```env
NOTIFICATION_WHATSAPP_ENABLED=true
META_WHATSAPP_PHONE_NUMBER_ID=123456789012345
META_WHATSAPP_ACCESS_TOKEN=secure-access-token
META_WHATSAPP_API_VERSION=v23.0
META_WHATSAPP_TEMPLATE_LANGUAGE=en
NOTIFICATION_ADMIN_WHATSAPP_NUMBERS=919944352592,919123456789
```

Create and get Meta approval for parameterless templates with these names, or override the names:

```env
META_TEMPLATE_BOOKING=auralife_booking_received
META_TEMPLATE_CONFIRMATION=auralife_booking_confirmed
META_TEMPLATE_RESCHEDULE=auralife_booking_rescheduled
META_TEMPLATE_CANCELLATION=auralife_booking_cancelled
META_TEMPLATE_REMINDER=auralife_booking_reminder
META_TEMPLATE_ADMIN_NEW=auralife_admin_new_booking
META_TEMPLATE_ADMIN_CANCEL=auralife_admin_booking_cancelled
```

The templates should describe the AuraLife appointment event and must comply with Meta opt-in and utility-template rules. Every phone number must include its international digits without `+` or punctuation.

## Customer consent

The booking form presents separate optional email and WhatsApp consent checkboxes. Consent is stored against the appointment. Notifications are only queued for the selected channels.

## Delivery behavior

- Booking, confirmation, rescheduling, cancellation, and 24-hour, 2-hour, and 30-minute session reminders are queued in PostgreSQL.
- Email and WhatsApp deliveries are processed by scheduled jobs.
- A delivery receives at most five attempts by default.
- Retries use increasing delays.
- Failures remain visible in the admin **Notifications** section.
- Administrators can manually retry failed or queued deliveries.
- Idempotency keys prevent duplicate notifications for the same event and appointment schedule. Rescheduling creates a new reminder key; reminders for the old schedule are cancelled at send time.
- Provider configuration or delivery failures do not reject an appointment.
- The reminder scanner runs each minute and reads confirmed appointments from PostgreSQL; queued deliveries survive application restarts.

## Deployment

Set secrets in the backend service environment. Do not put SMTP passwords or Meta tokens in the frontend, source control, `.env` files committed to Git, or `NEXT_PUBLIC_*` variables.

Add the migration automatically by deploying a new backend build. The backend uses `ddl-auto: validate`, while Flyway owns schema changes.

The reminder scanner targets configured offsets in `Asia/Kolkata` and executes each minute. In a multi-instance deployment, configure a single scheduler instance until distributed claiming is enabled; delivery idempotency prevents duplicate rows but is not a substitute for provider-side idempotency when two workers race.
