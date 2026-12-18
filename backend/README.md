# AuraLife backend

Independent REST API for the AuraLife frontend. The backend uses Java 25, Spring Boot, Spring Data JPA/Hibernate, Flyway, Spring Security, JWT bearer tokens, and Supabase PostgreSQL. All API routes are under `/api/v1`.

## Local setup

1. Install Java 25 and use the Maven wrapper included in this folder.
2. Copy `.env.example` to `.env`. Fill in the Supabase database values and generate a random `JWT_SECRET_BASE64` (at least 32 random bytes, Base64 encoded). Never commit `.env`.
3. Use your Supabase project's connection settings. For a long-running backend, use the direct database endpoint or the Supabase session pooler. Transaction-mode poolers can be unsuitable for Flyway DDL at application startup.
4. Set `CORS_ALLOWED_ORIGINS` to the exact frontend origin (for local development, `http://localhost:3000`). Set the approved privacy, wellness-disclaimer, and testimonial-consent version identifiers before accepting submissions.
5. From `backend\`, run:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

The default `local` profile reads `.env` from the backend working directory. Database host, username, and password must be supplied; the application has no embedded connection credentials. The PostgreSQL URL uses the `SUPABASE_DB_SSLMODE` environment variable and defaults to `require`. Flyway applies migrations in order and Hibernate validates, but does not create, the production schema. HikariCP defaults to a maximum of five connections; tune `DB_POOL_MAX_SIZE` and `DB_POOL_MIN_IDLE` to fit the Supabase connection limit. For Supabase poolers, TCP keepalive defaults to 1 minute, idle timeout to 4 minutes, and maximum connection lifetime to 5 minutes; override them with `DB_POOL_KEEPALIVE_MS`, `DB_POOL_IDLE_TIMEOUT_MS`, and `DB_POOL_MAX_LIFETIME_MS`.

To provision the first administrator, set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` in the environment. The password must be at least 12 characters and no more than 72 UTF-8 bytes. The bootstrap process creates an account only when the email is unused. Remove both variables once the account has been created. Admins are not seeded with a shared or fictional password.

The frontend is independently deployable from `frontend\`. Copy `frontend\.env.example` to `frontend\.env.local`, configure `NEXT_PUBLIC_API_BASE_URL` to the backend's `/api/v1` URL, and set the backend CORS origin to the deployed frontend origin.

Optional local AI-powered voice form setup is documented in [`docs/LOCAL_VOICE_AI.md`](../docs/LOCAL_VOICE_AI.md). The local stack uses Ollama and whisper.cpp on loopback and is disabled by default.

## Profiles, deployment, and credentials

- `local` is the default profile; the `prod` profile disables Swagger and OpenAPI by default. Set `SPRING_PROFILES_ACTIVE=prod` in production and explicitly set `OPENAPI_ENABLED=true` only when public API documentation is required.
- Supply database, JWT, bootstrap, consent-version, and CORS values through the hosting provider's secret/environment-variable facility. `.env.example` contains names and safe defaults only.
- Set `SESSION_ENTRY_ENCRYPTION_KEY_BASE64` to a protected Base64-encoded AES key (16, 24, or 32 random bytes) before healers use Session Entry. Keep this key stable and backed up; losing or replacing it without re-encrypting existing entries makes clinical documentation unreadable.
- Terminate HTTPS at the hosting platform or trusted reverse proxy. Forwarded headers are enabled; only trust proxy infrastructure under your control.
- Configure gateway/WAF rate limits, request-size limits, monitoring, backups, and alerting before public launch.
- Supabase Storage variables are present for future use, but this backend does not currently upload or serve media.

## Render Free deployment

The backend is a separate Docker web service; Netlify hosts only the frontend. In Render, create a Web Service from this repository with:

| Setting | Value |
|---|---|
| Language | Docker |
| Root Directory | `backend` |
| Dockerfile Path | `./Dockerfile` |
| Plan | Free |
| Health Check Path | `/actuator/health` |
| Auto-Deploy | Disabled until a deploy is explicitly approved |

Leave Docker Command unset so the image entrypoint is used. Render supplies `PORT` (normally `10000`); the application listens on it, with `SERVER_PORT` retained as a local fallback. Set these environment variables in Render's service settings, not in Git:

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `SUPABASE_DB_HOST` | Supabase direct or session-pooler host |
| `SUPABASE_DB_PORT` | Supabase connection port |
| `SUPABASE_DB_NAME` | Supabase database name, usually `postgres` |
| `SUPABASE_DB_USERNAME` | Supabase database username |
| `SUPABASE_DB_PASSWORD` | Supabase database password (secret) |
| `SUPABASE_DB_SSLMODE` | `require` |
| `JWT_SECRET_BASE64` | A randomly generated Base64 key containing at least 32 random bytes (secret) |
| `SESSION_ENTRY_ENCRYPTION_KEY_BASE64` | A protected Base64-encoded AES key containing 16, 24, or 32 random bytes (secret) |
| `CORS_ALLOWED_ORIGINS` | `https://auralife-wzog.netlify.app` |
| `OPENAPI_ENABLED` | `false` (recommended in production); set to `true` only when public API docs are explicitly required |
| `PRIVACY_POLICY_VERSION` | `001` |
| `WELLNESS_DISCLAIMER_VERSION` | `001` |

Set `TESTIMONIAL_CONSENT_VERSION` only when an approved version is ready for testimonial submissions. Do not set `BOOTSTRAP_ADMIN_EMAIL` or `BOOTSTRAP_ADMIN_PASSWORD` for the existing administrator. Do not set the Render `PORT` variable manually. Use a Supabase direct connection or session pooler; a transaction-mode pooler can be unsuitable for Flyway DDL.

Rotate any database credentials that were previously committed, then configure the new values directly in Render's environment settings before deploying. Do not put credentials in the repository or Netlify settings.

After Render assigns a service URL, the health endpoint is `https://<service-name>.onrender.com/actuator/health` and the API base URL is `https://<service-name>.onrender.com/api/v1`. Set Netlify's `NEXT_PUBLIC_API_BASE_URL` to that API base URL, then rebuild the frontend. Do not place database credentials or JWT secrets in Netlify variables.

Render Free services spin down after 15 minutes without traffic and can take about a minute to wake. Render also documents Free as unsuitable for production and may suspend services that initiate unusually high external traffic. This service stores persistent application data in Supabase, not on the container filesystem, but availability will still be intermittent on Free.

Flyway runs automatically at startup. In particular, `V13__appointment_booking_reference.sql` backfills existing appointments whose booking reference is null. Check the Supabase `auralife.flyway_schema_history` read-only before the first deployment; if V13 is pending, starting the service will update those rows. Do not deploy until that migration's status and any required data change are approved. No deployment or database migration is performed by preparing this configuration.

## API documentation

Swagger UI is available at `/swagger-ui/index.html` (or `/swagger-ui.html`), and the OpenAPI document is at `/v3/api-docs`. They are enabled by default in the local profile and disabled by default in the production profile; set `OPENAPI_ENABLED=true` only when public documentation is explicitly required. The documentation routes are public when enabled; API endpoints retain their configured authorization.

## Checkpoint and maintenance automation

The additive `V49__checkpoint_and_maintenance_automation.sql` migration creates configurable checkpoint rules, idempotent healing checkpoints, automation job history, maintenance eligibility/recommendations, package entitlement tracking, and notification entity references. Admin, Lead Practitioner, Healer and Customer APIs are exposed below `/api/v1/{admin|lead|healer|customer}/automation`. Scheduled generation and reminders run in `Asia/Kolkata`; production SMS delivery requires Twilio-compatible `TWILIO_*` variables.

The additive `V69__maintenance_package_management.sql` migration extends that workflow with Admin-managed 4/3/2/custom package rules, original-case eligibility and audited overrides, package invoices in the existing billing ledger, payment-confirmed activation, renewal and validity history, and role-scoped customer/healer views. Maintenance appointments use the existing appointment, calendar, and therapy-session records. A database trigger consumes entitlement only when a linked therapy session becomes `COMPLETED`; reopening the session reverses the consumption with an audit event. Free-trial and regular healing-plan sessions are excluded.

## Reports and data export centre

The additive `V52__report_centre_history_and_schedules.sql` migration adds report history, secure generated-file storage, scheduled-report configuration, and delivery history. `/api/v1/{admin|lead|healer|customer}/reports` exposes role-scoped catalogue, preview, generation, history, and download routes. Admin-only routes also provide custom report fields/preview/generation and scheduled report controls.

Reports read existing customer, case, appointment, session, healer, package, communication, payment, refund, expense, feedback, and documentation records. Financial report categories are restricted to `ADMIN`; Lead Practitioner, Healer, and Customer queries are backend-scoped to their authorized operational or ownership boundary. Generated files use CSV, Excel, or branded PDF output with Asia/Kolkata timestamps and embedded Noto Sans Tamil support. Background generation stores files in `report_history`; scheduled reports use `app.reports.sender` for email delivery and expire stored files after a 30-day retention period.

### Public and customer routes

| Route | Purpose |
|---|---|
| `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Registration, authentication, refresh-token rotation, and revocation |
| `GET /programs?locale=en`, `GET /programs/{slug}?locale=en` | Published healing programs |
| `POST /appointments/voice-extract` | Temporarily suggest booking fields from a transcript; the endpoint does not store it or create a booking |
| `POST /appointments/voice-transcribe` | Transcribe an audio upload using the optional local whisper.cpp service; disabled by default and does not store audio |
| `POST /appointments` | Submit an idempotent guest booking request; response remains pending until approved |
| `POST /appointments/status` | Check a guest request using its booking reference and phone number |
| `GET /appointments/mine` | Read the authenticated customer's requests |
| `GET /customer/portal` | Customer-only overview scoped to the authenticated user; includes cases, bookings, sessions, authorized documents, invoices, payments, notifications, feedback, and requests |
| `POST /customer/portal/support`, `POST /customer/portal/profile-change-requests`, `POST /customer/portal/feedback` | Create customer-owned support, profile correction, and consented multilingual feedback records |
| `GET /customer/documents`, `GET /customer/documents/{id}` | List and download only documents explicitly shared with the authenticated customer |
| `GET /customer/voice-feedback`, `POST /customer/voice-feedback` | Read or submit the customer's own consented voice feedback; uploads require a completed owned session |
| `GET /healer/voice-feedback`, `/lead/voice-feedback` and matching `/sessions`, `POST`, `/{id}/audio` routes | Practitioner recording and history scoped to currently assigned sessions and the lead's active healer team |
| `PATCH /{customer,healer,lead}/voice-feedback/{id}/transcription`, `POST /{customer,healer,lead}/voice-feedback/{id}/retry`, `DELETE /{customer,healer,lead}/voice-feedback/{id}` | Edit only the separate corrected transcript, retry failed configured transcription, and remove permitted feedback from active history |
| `GET /admin/voice-feedback`, `GET /admin/voice-feedback/{id}/audio`, `DELETE /admin/voice-feedback/{id}` | Admin history, protected audio download, and managed removal |
| `GET /public/conditions`, `/public/chakras`, `/public/faqs`, `/public/testimonials`, `/public/healer`, `/public/content` | Published website content |
| `POST /contact`, `POST /testimonials` | Persist public contact messages and consented testimonial submissions |

Access tokens are signed JWTs with the configured `JWT_ACCESS_TOKEN_TTL`. Refresh tokens are opaque random values stored only as hashes in `refresh_tokens` and delivered to the browser in an HttpOnly cookie; each successful refresh rotates the token and renews its configured `JWT_REFRESH_TOKEN_TTL`. Logout revokes the active refresh token, and reuse of a rotated token revokes its replacement chain. HTTPS deployments use `SameSite=None; Secure` for the cross-origin frontend cookie; local HTTP uses `SameSite=Lax`. Cookie max-age follows the configured refresh-token TTL.

Customer portal and document APIs require the `CUSTOMER` role. Customer IDs are resolved from the verified JWT subject; customer-supplied record IDs are ownership-checked before reads or writes. Existing email/password sign-in accepts either registered email or mobile number. OTP delivery and password recovery are not configured. Customer cancellation/reschedule actions are requests only, and online payment initiation is unavailable until a gateway is configured.

Voice feedback audio is stored in PostgreSQL and served only through authenticated, ownership-checked API routes; URLs are not public or signed bearer links. The default `VOICE_FEEDBACK_AUDIO_RETENTION_DAYS=0` retains the source recording indefinitely. A positive value enables scheduled removal of audio bytes after that many days while retaining metadata and append-only audit history. Transcription is disabled unless `VOICE_WHISPER_ENABLED=true` and a local whisper.cpp provider has been configured; unconfigured submissions retain audio and expose an explicit unavailable status. The queue sends the selected original language to the provider, does not translate, retries transient failures at most three times per run, and retains the source audio. Validate the actual provider with representative recordings before enabling it in production.

### Admin routes

Admin routes require a valid bearer access token and an administrator role.

| Route | Purpose |
|---|---|
| `GET /admin/dashboard` | Live summary counts |
| `GET /admin/appointments?page=0&size=20`, `PATCH /admin/appointments/{id}/status` | Review requests; approve only with an active healer and a valid schedule |
| `GET /admin/customers?page=0&size=20` | Paginated customer directory |
| `GET /admin/sessions?page=0&size=20`, `PATCH /admin/sessions/{id}/status` | View and update therapy-session workflow |
| `GET /admin/sessions/{id}/entry`, `PUT /admin/sessions/{id}/entry`, `POST /admin/sessions/{id}/reopen` | Review, correct, or reopen a completed session; corrections/reopens require a reason and are audited |
| `GET /admin/healers` | List active healers for scheduling |
| `GET/POST /admin/programs`, `PUT /admin/programs/{id}` | Manage program availability and translations |
| `GET/POST/PUT/DELETE /admin/conditions[/{id}]`, `/admin/chakras[/{id}]`, `/admin/faqs[/{id}]` | Manage public content |
| `GET /admin/testimonials`, `PATCH /admin/testimonials/{id}` | Moderate genuine, consented submissions |
| `GET /admin/contact-messages?page=0&size=20`, `PATCH /admin/contact-messages/{id}/status` | Review and close inbound messages |
| `GET /admin/users`, `PATCH /admin/users/{id}/status` | Review accounts and activate/suspend eligible accounts |
| `PUT /admin/site-content` | Save localized JSON website content |
| `GET /admin/customer-portal/support`, `PATCH /admin/customer-portal/support/{id}` | Review customer support requests and update their status |
| `GET /admin/customer-portal/profile-change-requests`, `PATCH /admin/customer-portal/profile-change-requests/{id}` | Review customer profile corrections; approval applies only the whitelisted requested fields |
| `GET /admin/audit-logs`, `/summary`, `/export?format=CSV|EXCEL|PDF` | Admin-only, paginated centralized audit dashboard with filters, sorting, append-only event history, and recorded exports |

The admin API currently provides customer listing, not customer editing/deactivation. Healer profile and availability CRUD, administrator role assignment, email verification/password recovery, outbound notifications, payments, and media management are not implemented. Do not treat those capabilities as available until their APIs and operational integrations are added.

### Healer session entry

| Route | Purpose |
|---|---|
| `GET /healer/schedule`, `GET /healer/schedule/range` | View sessions linked to cases currently assigned to the authenticated healer |
| `PUT /healer/sessions/{appointmentId}/case` | Link an unlinked booking to an existing active case for the same customer, only when that case is assigned to the healer |
| `POST /healer/sessions/{appointmentId}/start`, `GET/PUT /healer/sessions/{appointmentId}/entry` | Start an existing booking, read encrypted notes, and save a draft or complete the session |
| `GET /healer/sessions/history` | Review assigned session history; filters include customer, case, status, and date range |

Session numbers are allocated per case and constrained to the existing 18-session maximum. Package progress counts only `therapy_sessions.status = 'COMPLETED'`. Session documentation is encrypted with AES-GCM; healers can only access entries for currently assigned cases, and completed entries are immutable to healers. Admin corrections and reopen actions require a reason and append audit records. All session date boundaries and displayed times use Asia/Kolkata.

Booking submission and approval are separate operations. A submission receives a unique `AL-…` reference and `PENDING` status. Approval requires an active healer, a supported program session type/duration, valid availability, a future time, and no conflicting appointment. The browser presents pending status until an administrator explicitly approves and schedules the request. Public booking requires an `Idempotency-Key` UUID header and configured consent-version identifiers.

## Database and migrations

The schema is managed by versioned Flyway migrations under `src/main/resources/db/migration`. The migrations cover administrator roles/accounts, customers, healers and availability, programs/translations/support conditions, appointments and status history, sessions, payments, notifications/contact messages, testimonials/site settings/media metadata, token revocation/audit, scheduling/idempotency, chakra information, FAQ seed content, and booking references.

See [docs/database-schema.md](docs/database-schema.md) for relationships, data-handling notes, and migration history. Seeded public content is derived from existing site content and includes no testimonial stories or practitioner credentials. Review all program names, condition copy, translated chakra content, and pricing/configuration with the practice before production publishing.

## Tests

```powershell
.\mvnw.cmd test
```

The regular test profile uses H2. `PostgresMigrationTests` runs Flyway and Hibernate schema validation against PostgreSQL through Testcontainers when Docker is available; without Docker that test is skipped. A green H2 suite does not replace a PostgreSQL/Supabase migration check.

## External services and launch checklist

- Appointment email delivery uses SMTP configured through backend environment variables; set a provider app password as `MAIL_PASSWORD` and an admin recipient through `NOTIFICATION_ADMIN_EMAILS`. No SMS provider, payment gateway, CAPTCHA, rate-limiting service, or media storage integration is configured. Any required credentials and operational setup must be supplied by the deployer.
- Public content has an English seed; other translations and genuine practitioner details must be entered by authorized administrators when available.
- The database stores booking/contact details and consent records, but this implementation does not collect medical reports or free-text health history. Apply least-privilege database access, retention rules, backups, and a privacy review before production use.
- Verify Flyway migrations against a disposable PostgreSQL database before deploying to Supabase. Migrations are forward-only; review and back up the target database before applying them.
