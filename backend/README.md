# AuraLife Backend

Spring Boot REST API using Java 21, Spring Data JPA, PostgreSQL, Flyway, and JWT bearer authentication.

## Run locally (PowerShell)

Run these commands from `backend\`. Supply the database values from your Supabase project; never commit them.

```powershell
$env:SUPABASE_DB_HOST = "db.<project-ref>.supabase.co"
$env:SUPABASE_DB_PORT = "5432"
$env:SUPABASE_DB_NAME = "postgres"
$env:SUPABASE_DB_USERNAME = "postgres"
$env:SUPABASE_DB_PASSWORD = "<database-password>"
$env:SUPABASE_DB_SSLMODE = "verify-full"

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 48
$rng.GetBytes($bytes)
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String($bytes)
$rng.Dispose()

$env:CORS_ALLOWED_ORIGINS = "http://localhost:3000"
$env:PRIVACY_POLICY_VERSION = "<approved-privacy-policy-version>"
$env:WELLNESS_DISCLAIMER_VERSION = "<approved-wellness-disclaimer-version>"
.\mvnw.cmd spring-boot:run
```

Flyway applies versioned migrations on startup. Hibernate validates the entity mappings; it does not create or alter production tables.

To create the initial administrator, set `BOOTSTRAP_ADMIN_EMAIL` and a unique `BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters, at most 72 UTF-8 bytes) before the first run. The bootstrap only creates the account if the email is unused; remove both environment variables after the account is created. Do not put an administrator password in source control or use it as an ongoing seed credential.

## Useful commands

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

The test profile uses H2. `PostgresMigrationTests` runs Flyway and Hibernate validation against PostgreSQL when Docker is available; it is skipped otherwise.

## Implemented API

All routes are prefixed with `/api/v1`.

| Route | Access | Purpose |
|---|---|---|
| `POST /auth/register` | Public | Create a customer account in `PENDING_ACTIVATION` state |
| `POST /auth/login` | Public | Issue short-lived access JWT and opaque refresh token |
| `POST /auth/refresh` | Public | Rotate a refresh token; only its SHA-256 hash is stored |
| `POST /auth/logout` | Public | Revoke a refresh token |
| `GET /programs?locale=en` | Public | List active, published programs; falls back to English |
| `GET /programs/{slug}?locale=ta` | Public | Read one active, published program |
| `POST /appointments` | Public | Submit a guest appointment request, always `PENDING` |
| `GET /appointments/mine` | Customer | Read the authenticated customer's appointment requests |
| `PATCH /admin/users/{id}/status` | Admin | Activate, suspend, or disable an account |
| `GET /admin/programs` | Admin | List program drafts and published programs |
| `POST /admin/programs` | Admin | Create a program and translations |
| `PUT /admin/programs/{id}` | Admin | Replace program configuration and translations |
| `GET /admin/appointments?page=0&size=20` | Admin | Page through appointment requests |
| `PATCH /admin/appointments/{id}/status` | Admin | Confirm, reschedule, reject, cancel, or complete an appointment |
| `GET /actuator/health` | Public | Liveness/readiness health information |

Guest booking requests require an `Idempotency-Key` header containing a UUID. The API persists privacy and wellness consent versions; configure both versions before accepting requests. Confirmation requires an active healer, configured program duration, valid healer availability, a future time, and no overlapping appointment. The response to a guest request explicitly states that it is pending and not confirmed.

OpenAPI documentation is available at `/swagger-ui.html` and `/v3/api-docs`.

## Security and deployment notes

- Never store database passwords, JWT secrets, Supabase service keys, or administrator passwords in the repository or frontend.
- Keep access tokens short-lived. The API returns refresh tokens only at authentication endpoints; browser clients should keep them out of `localStorage` and `sessionStorage`.
- Set `CORS_ALLOWED_ORIGINS` to exact trusted origins. Configure rate limiting and request-size limits at the production gateway/WAF before exposing public registration or booking routes.
- The database stores consent records but does not store medical reports or free-text health history.
- Payment processing, email delivery, media upload, and frontend integration are not enabled.

## Current scope

This backend foundation currently implements authentication/token rotation, guest appointment requests and Admin status handling, program read/write APIs, and database migrations. Supporting schema for other planned modules exists, but APIs for password-reset email delivery, full healer/client management, session-note encryption and access, payments, notifications, contact forms, testimonials, support-area/FAQ/content management, reports, and settings remain to be implemented. Public program data is intentionally not seeded; Admins must add and approve content before it is returned publicly.
