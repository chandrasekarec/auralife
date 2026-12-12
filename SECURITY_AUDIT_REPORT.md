# AuraLife Security Audit Report

## Executive Summary

The complete repository audit found no confirmed Critical vulnerabilities or exposed production secrets.

The original high-risk areas were missing API throttling and browser-persistent refresh tokens. Database TLS also had an unsafe disabled-TLS fallback.

The confirmed issues have now been addressed in source code:

- Added an application-level POST request limiter.
- Moved refresh tokens to HttpOnly, Secure, SameSite=None cookies.
- Removed refresh-token persistence from browser localStorage.
- Added refresh-token rotation lineage and family reuse revocation.
- Changed database TLS defaults to `require`.
- Disabled Swagger/OpenAPI by default and in the production profile.
- Added Next.js and Netlify security headers.
- Added cookie-origin validation for refresh and logout requests.
- Added MIME-signature checks for Whisper uploads.
- Removed verbose availability debug logging.

## Overall Security Assessment

**Assessment: Moderate risk, with material improvements applied.**

Remaining operational items depend on platform configuration and external Supabase settings and cannot be verified solely from source.

## Vulnerability Summary by Severity

| Severity | Original Count | Status |
|----------|----------------|--------|
| Critical | 0 | No findings |
| High | 2 | Fixed |
| Medium | 5 | Fixed or mitigated |
| Low | 2 | Fixed |

## Detailed Findings

### 1. Missing API Rate Limiting

**Severity:** High  
**OWASP:** A07:2021 - Identification and Authentication Failures  
**Status:** Fixed

Added `ApiRateLimitFilter` for authentication, registration, refresh, logout, booking, contact, testimonial, and voice POST endpoints.

Rate-limited operations return HTTP 429 with `Retry-After`.

Fix location: [ApiRateLimitFilter.java](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/java/com/auralife/api/config/ApiRateLimitFilter.java)

### 2. Long-Lived Refresh Token in localStorage

**Severity:** High  
**OWASP:** A02:2021 - Cryptographic Failures; A07:2021 - Authentication Failures  
**Status:** Fixed

The frontend no longer stores refresh tokens. The backend now issues an HttpOnly cookie, and login, refresh, and logout use credentialed cross-origin requests.

Fix locations:

- [AuthController.java](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/java/com/auralife/api/controller/AuthController.java)
- [api.ts](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/lib/api.ts)

### 3. Database TLS Disabled by Default

**Severity:** Medium  
**OWASP:** A02:2021 - Cryptographic Failures  
**Status:** Fixed

Main and local datasource defaults now use `sslmode=require`.

Fix locations:

- [application.yml](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/resources/application.yml)
- [application-local.yml](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/resources/application-local.yml)

### 4. Missing Browser Security Headers

**Severity:** Medium  
**OWASP:** A05:2021 - Security Misconfiguration  
**Status:** Fixed

Added CSP, HSTS, frame denial, MIME-sniffing protection, referrer policy, permissions policy, and cross-origin opener policy.

Fix locations:

- [next.config.ts](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/next.config.ts)
- [netlify.toml](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/netlify.toml)

### 5. Swagger/OpenAPI Enabled by Default

**Severity:** Medium  
**OWASP:** A05:2021 - Security Misconfiguration  
**Status:** Fixed

OpenAPI and Swagger UI now default to disabled in the main and production configurations.

### 6. Refresh-Token Replay Detection

**Severity:** Medium  
**OWASP:** A07:2021 - Authentication Failures  
**Status:** Fixed

Refresh now records replacement lineage and revokes replacement-chain tokens if a revoked token is reused.

Fix location: [AuthService.java](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/java/com/auralife/api/service/AuthService.java)

### 7. Public Expensive Voice Processing

**Severity:** Medium  
**OWASP:** A04:2021 - Insecure Design  
**Status:** Mitigated

Added public voice throttling and media signature validation.

Fix location: [LocalWhisperTranscriptionService.java](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/java/com/auralife/api/service/LocalWhisperTranscriptionService.java)

### 8. Excessive Availability Debug Logging

**Severity:** Low  
**OWASP:** A09:2021 - Security Logging and Monitoring Failures  
**Status:** Fixed

Removed verbose availability window debug output.

Fix location: [AppointmentService.java](/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/java/com/auralife/api/service/AppointmentService.java)

### 9. Replacement-Token Relationship

**Severity:** Low  
**OWASP:** A09:2021 - Security Logging and Monitoring Failures  
**Status:** Fixed

Refresh lineage is now persisted using `replacedBy`.

## OWASP Top 10 Assessment

| OWASP Category | Assessment |
|----------------|------------|
| A01 Broken Access Control | No confirmed customer IDOR; backend role checks retained |
| A02 Cryptographic Failures | Database TLS and refresh-token storage improved |
| A03 Injection | No confirmed SQL injection or stored/reflected XSS |
| A04 Insecure Design | Voice abuse controls and API throttling added |
| A05 Security Misconfiguration | Security headers and Swagger defaults improved |
| A06 Vulnerable Components | npm production audit reported no vulnerabilities; Maven dependency-check did not complete |
| A07 Authentication Failures | Rate limiting, cookie refresh, and replay revocation improved |
| A08 Software/Data Integrity | No confirmed supply-chain vulnerability |
| A09 Logging and Monitoring | Noisy debug logging removed; external alerting remains operational work |
| A10 SSRF | Local AI endpoints remain restricted to loopback addresses |

## Authentication and Authorization

Password storage uses BCrypt with cost 12.

Confirmed positive controls:

- JWT access token lifetime defaults to 15 minutes.
- JWT secret must decode to at least 32 bytes.
- Refresh tokens are stored as SHA-256 hashes.
- Refresh-token replacement and reuse revocation are implemented.
- Customer identity is derived from JWT subject.
- Admin routes require `ADMIN` role.
- CSRF exposure is reduced by bearer access tokens, HttpOnly refresh cookies, and refresh/logout origin validation.

## SQL Injection, XSS, CSRF, and IDOR

- SQL injection: No confirmed vulnerability.
- XSS: No confirmed application-data sink.
- CSRF: Refresh/logout origin validation and HttpOnly cookies mitigate cross-origin misuse.
- IDOR: No confirmed customer IDOR in existing `/mine` APIs.

## API and Input Validation

DTO validation remains active for email, password, phone, text size, consent, and UUID values.

Additional controls added:

- Per-IP POST throttling.
- Retry-After responses.
- Upload size/MIME/signature validation.
- Refresh/logout origin validation.

## Password Storage and Sensitive Data

No production passwords or secrets were found in tracked source.

Operational requirements:

- Remove bootstrap-admin environment variables after provisioning.
- Store database, JWT, SMTP, storage, and WhatsApp secrets only in platform secret managers.
- Never place backend secrets in `NEXT_PUBLIC_*` variables.

## CORS, Security Headers, HTTPS, and Deployment

- CORS remains exact-origin.
- Credentials are now enabled for the secure refresh-cookie flow.
- Security headers are configured in Next.js and Netlify.
- Database TLS defaults to `require`.
- Production must use HTTPS and set `OPENAPI_ENABLED=false`.

## Dependency Audit Results

### npm

`npm audit --omit=dev --json` reported zero vulnerabilities.

### Maven

Backend source and test compilation pass.

OWASP Dependency-Check did not complete within the initial audit window, so final Maven CVE results require a separate warmed-cache run:

```powershell
Set-Location backend
.\mvnw.cmd org.owasp:dependency-check-maven:check -DfailBuildOnCVSS=7
```

## Production Deployment Risks

### Netlify

- Configure the exact Render API origin.
- Do not store backend secrets in frontend environment variables.
- Verify the deployed security headers.
- Keep source maps disabled if deployment configuration exposes them.

### Render

- Set HTTPS and exact Netlify CORS origins.
- Set `SPRING_PROFILES_ACTIVE=prod`.
- Set `OPENAPI_ENABLED=false`.
- Set a random 32-byte-or-longer JWT secret.
- Set `SUPABASE_DB_SSLMODE=require` or `verify-full`.
- Remove bootstrap-admin environment variables after administrator creation.

### Supabase

- Confirm TLS and network restrictions.
- Apply least-privilege database roles.
- Verify RLS/storage policies if direct browser access is enabled.
- Repository migrations do not prove externally configured RLS settings.

## Remediation Checklist

### Completed

- [x] Database TLS default changed.
- [x] API request throttling added.
- [x] Refresh token moved to HttpOnly cookie.
- [x] Browser refresh-token localStorage removed.
- [x] Refresh-token lineage and replay revocation added.
- [x] Production Swagger default disabled.
- [x] Security headers configured.
- [x] Voice upload signature validation added.
- [x] Verbose availability logging removed.

### Operational Follow-Up

- [ ] Run the Maven vulnerability scanner to completion with a warmed CVE cache.
- [ ] Confirm the Render environment has HTTPS and exact CORS origins.
- [ ] Confirm Supabase TLS, database roles, RLS, and Storage policies.
- [ ] Add centralized alerting for repeated 429, 401, and admin mutations.
- [ ] Rotate any platform secrets used outside the intended environment.
- [ ] Remove bootstrap-admin variables after administrator provisioning.
