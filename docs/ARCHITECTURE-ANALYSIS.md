# AuraLife Architecture Analysis

## Repository map

- `frontend/` is a Next.js App Router application using React, TypeScript, Tailwind CSS 4 and page-level client components. The Admin workspace and Customer Profile are composed in `frontend/src/app/admin/page.tsx`; healer schedule is under `/healer`; public booking is under `/book`.
- `frontend/src/lib/api.ts` centralizes frontend API access and typed response shapes. Authenticated access tokens are held in memory and `sessionStorage`; the API helper refreshes the session before authenticated requests.
- `backend/` is a Spring Boot REST application. Controllers, services, JPA entities, repositories, DTOs, security and exception handling are separated under `src/main/java/com/auralife/api`.
- `backend/src/main/resources/db/migration/` contains Flyway PostgreSQL migrations V1–V33. Tables live in the `auralife` schema. Hibernate is configured to validate the schema rather than create production tables.
- `database/requirement/MASTER.txt` is the compiled functional specification. `requirements/02-analysis/REQUIREMENT-INVENTORY.md` contains requirement IDs and evidence classifications; `DEPENDENCY-MATRIX.md` maps the major areas to the existing schema, APIs, screens and roles.
- Existing deployment files include `netlify.toml`, the backend Dockerfile and Spring profile configuration. Backend runtime configuration references Supabase PostgreSQL and storage through environment variables.

## Existing foundation

- Role claims in JWTs are converted to Spring authorities. `/api/v1/admin/**` requires `ADMIN`; `/api/v1/healer/**` requires `HEALER`; remaining non-public endpoints require authentication. Customer ownership and assignment checks are performed in service queries for customer-facing endpoints.
- Auth uses BCrypt, short-lived access tokens, hashed rotating refresh tokens, and refresh-token revocation. Public registration creates a customer account pending activation.
- PostgreSQL migrations define the customer, case, booking, session, payment, notification, and audit structures. Audit coverage is currently distributed across selected service operations rather than a centralized audit service.
- Notification delivery is persisted and processed by scheduled backend jobs. Existing channels are email and WhatsApp; SMS is not present in the current dependency map.
- The application theme catalog includes Modern Luxury and sets it as `DEFAULT_THEME`. No theme change was needed for the foundation phase.
- Backend tests use JUnit/Spring Boot; the PostgreSQL migration integration test uses Testcontainers and is skipped when Docker is unavailable. Frontend scripts provide lint, build and (added in this phase) type checking; no frontend test runner is configured.

## Foundation change in this phase

The startup configuration previously repaired Flyway history automatically and disabled validation by default. Automatic repair can rewrite recorded migration checksums on application startup, hiding edits to historical migrations. Startup now migrates without repair and validates migration history by default. No existing migration file or production row was changed.

## Architectural constraints for later phases

- Keep the existing Customer Profile tabs and workflows; attach new capabilities to the matching existing tab.
- Reuse current customer, episode, appointment, therapy-session, payment, notification and audit entities where their semantics match the requirement. The dependency matrix marks several areas as only partial or specification-only; these need requirement-by-requirement review before relying on existing coverage.
- Use the authenticated principal for actor identity and enforce role/ownership restrictions on the backend.
- Keep timestamps UTC in persistence and display/schedule customer-facing times in `Asia/Kolkata` as required by the specifications.
- Do not deploy, access production data, or apply migrations to a live database during implementation validation.

## Premium Dual PDF Reporting

- `V55__premium_dual_pdf_reporting.sql` adds immutable report versions with persisted PDF bytes,
  source fingerprints, approval state and actor timestamps. Existing clinical documentation records
  remain the source of truth.
- `/api/v1/{role}/dual-reports/**` exposes role-specific report actions. Backend authorization checks
  actor role, healer assignment, and customer ownership in addition to Spring Security path rules.
- Customer-facing reports are only released when a Lead Practitioner approves the report version.
  A source fingerprint change creates a new report version instead of overwriting an approved PDF.
- `DualPdfReportRenderer` uses embedded Noto Sans Tamil font resources and reusable paginated layouts
  for customer and confidential internal reports. The existing Customer Profile layout is unchanged;
  the dual report panel is attached to the existing Reports workspace.
