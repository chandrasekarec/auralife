# Database schema notes

The canonical schema is the ordered Flyway history in `src/main/resources/db/migration`; this page describes the relational boundaries and operational intent. PostgreSQL schema name is `auralife`. UUID primary keys and `created_at`/`updated_at` timestamps are used where appropriate. Foreign keys, uniqueness constraints, check constraints, and indexes are defined by the migrations. Hibernate runs with `ddl-auto=validate` and must not be used to mutate production schema.

All appointment inputs, API timestamp responses, and user-facing date/time displays use `Asia/Kolkata` (IST, `+05:30`). Database timestamps remain timezone-aware instants; JDBC uses UTC for storage and retrieval.

## Main relationships

- **Identity and authorization:** `users` holds account identity and password hashes; roles are assigned through the user-role relationship. Refresh tokens are stored as hashes and can be revoked. Administrative actions are captured in audit records. Never return hashes or credential fields in API DTOs.
- **Customers:** customer records may be associated with an account or created as guest-booking records. A customer can have multiple appointments and retains account/history data without subscription expiry. `free_sample_used_at` is a durable one-time marker; booking type is recorded on each appointment. The current admin API lists customers and booking counts but does not support editing or deletion.
- **Healers and scheduling:** each healer is associated with a user account. Availability rules and dated availability exceptions are separate rows. Appointments refer to healers only after an administrator approves and schedules a request. No healer records or practitioner credentials are seeded.
- **Holidays and leave:** `holiday_records` is the canonical source for practice closures, public/special/emergency/partial holidays, recurring weekly offs, and healer leave. `holiday_record_healers` scopes a record to selected healers; `holiday_record_history` keeps immutable actor, action, reason, and timestamp snapshots. Pending records do not affect availability; approved records are checked by the shared booking availability service and included in the Admin calendar. New closures with existing bookings stay pending review until conflicts are resolved. Legacy `holiday_dates` rows are backfilled during V76.
- **Programs and conditions:** a program has localized translation rows, supported session types, and links to support-area/condition records. Conditions and programs can be published independently. Public endpoints return published content only.
- **Appointments and sessions:** an appointment belongs to a customer and program and has a unique booking reference, request idempotency key, timezone, requested time, status, and (after approval) scheduled interval and healer. Status history records changes. Therapy-session records are separate and have their own workflow status and actual start/end times.
- **Thursday Free Healing Camp:** one backend settings row stores the camp enablement, booking availability, timings, complete center address, Google Maps destination, coordinates, and participant limit. Camp appointments use the existing appointment approval workflow and a dedicated booking type with a camp date. A database uniqueness rule prevents one customer from booking the same camp date twice.
- **Long-term healing plans:** each customer has one healing plan with a positive, customer-specific monthly frequency. The default is 7, and the plan can have no end date. Payment verification activates a plan. Monthly pending session rows are generated without duplicates, and individual dates/times are assigned from healer availability. Existing plan sessions remain when frequency changes.
- **Healing plan sessions:** plan sessions have their own pending, scheduled, completed, cancelled, and rescheduled states and link to the existing appointment and therapy-session records. Plan status changes do not delete existing appointments or completed sessions.
- **Payments:** payment records can belong to a healing plan. A payment row is pending until an administrator verifies a transaction reference, after which the plan becomes active. A payment row alone does not imply a successful charge.
- **Healer performance and payouts:** compensation rates are date-effective and separate from customer package prices. Payout lines snapshot the effective rate and completed-session amount; each therapy session can appear in at most one payout. Draft breakdowns are editable only before submission, and migration V81 prevents child-line or adjustment mutation after submission except for approval attribution. Approval locks the financial snapshot; payment is recorded separately with an authorized actor and reference. Migration V82 stores healer clarification requests with status history. No funds are transferred by payout generation.
- **Maintenance packages:** packages are attached to a customer and original case, use centrally configurable 4/3/2/custom entitlements and validity, and keep renewal, extension, payment, refund, and audit history. Package invoices reuse the billing ledger. A confirmed booking can link to one maintenance package; a database trigger consumes one session only on therapy-session completion and reverses the consumption if an administrator reopens that session. Free-trial and regular healing-plan sessions cannot consume maintenance entitlement. Customer and healer reads are scoped to ownership and assigned cases; financial analytics remain Admin-only.
- **Form drafts:** autosave drafts are stored separately from confirmed business records and keyed by owner, form, and optional record scope. Writes use optimistic version checks; draft payloads are size-limited, reject credential/payment secrets, and are never exposed to another account. The initial customer-portal integration covers profile corrections, text feedback, and support requests; submission remains explicit. Deleting a draft does not alter its related customer, booking, or session.
- **Progress tracking:** case notes store versioned baseline, session, feedback, observation, and final-assessment records. A submitted baseline is immutable; each session has at most one current progress record. Completing a case-linked session creates a pending progress entry in the same database transaction. Customer access requires an approved, explicitly shared record.
- **Customer notes:** premium customer, case, and session notes reuse `case_notes` and remain linked to the owning customer. Notes include configurable categories, priority, optional booking references, soft archival, and immutable revision snapshots in `customer_note_history`. Customer visibility requires explicit Admin approval; healer access is limited to currently assigned cases and hides administrative notes.
- **Administrative record lifecycle:** approval-based artifacts use `record_lifecycles` for Draft, Submitted, and Locked state, `record_lifecycle_versions` for immutable payload snapshots, and `record_lifecycle_history` for actor, timestamps, status changes, return reasons, and approval comments. Entity mutation triggers reject changes to locked artifacts; corrections are made through a returned draft or a separate financial adjustment.
- **Public content and communications:** translated chakra, support-area, FAQ, and program content is separate from the canonical entities. Contact messages and testimonial submissions are stored independently. A testimonial is public only after moderation and consent.
- **Website configuration and media:** localized site-content/settings and media metadata are available in the schema. Object upload/serving is not implemented; do not put media credentials in browser code.

## Migration history

| Version | Scope |
|---|---|
| V1 | Users, roles, and account-role assignments |
| V2 | Customer profiles |
| V3 | Healer profiles, weekly availability, and dated exceptions |
| V4 | Healing programs, localized descriptions, support areas, and relationships |
| V5 | Appointment requests and appointment status history |
| V6 | Therapy sessions |
| V7 | Payment records and payment status |
| V8 | Notifications and contact messages |
| V9 | Testimonials, website settings, and media metadata |
| V10 | Authentication tokens, audit records, and supporting indexes |
| V11 | Appointment idempotency and scheduling constraints |
| V12 | Chakra information, condition/FAQ/program content, and English seed rows |
| V13 | Unique human-readable appointment references and existing-row backfill |
| V19 | Long-term customer free-sample state, booking type, healer monthly frequency, and individual-date daily availability/capacity |
| V20 | Backfill 90 days of individual-date availability from existing weekly healer availability |
| V21 | Customer-specific healing plans, plan sessions, payment-plan links, and payment references |
| V22 | Thursday Free Healing Camp settings, camp-date appointment data, and duplicate booking protection |
| V66 | Authenticated, versioned form drafts with per-user ownership and scoped lookup |
| V67 | Automated session progress entries and lead-reviewed final assessments |
| V68 | Missed-appointment attendance and follow-up history |
| V69 | Configurable maintenance package management, billing linkage, renewal/audit history, and completion-driven session consumption |
| V70 | Configured 30-minute session reminder rules for email, WhatsApp, and SMS |
| V72 | Customer-level notes, note categories, explicit sharing approval, and note revision history |
| V73 | Central record lifecycle state, version snapshots, transition audit, and locked-record guards |
| V74 | Separate return reasons in the central record lifecycle history |
| V75 | Internal practitioner PDF report lifecycle backfill and locked-record guard |
| V76 | Central holiday, healer leave, recurring weekly-off records, audit history, and legacy holiday backfill |
| V84 | Expanded centralized audit action classifications and module/time index |

Seeded sample rows intentionally exclude testimonials and practitioner credentials. The program and wellness-copy seeds were derived from the existing site and are not evidence of clinical efficacy, a clinician relationship, availability, or a confirmed service price. Have the practice review and approve any published copy before launch.

## Data minimization

The current workflows require customer name, phone, optional email, requested program/session type, requested schedule, consent version, and contact-message content. Progress records are limited to the specified customer-reported wellness scores, feedback, and practitioner observations with role-based access and audit history. Avoid unrelated health histories or medical files unless there is a documented legal and operational requirement plus an appropriate access, encryption, retention, and audit design.

## Central audit history

Migrations `V35__central_audit_trail.sql` and `V84__expand_audit_action_types.sql` extend the existing `auralife.audit_logs` table with structured JSONB before/after values, actor role, result, request and correlation identifiers, IP/user-agent fields, and customer/case/session/booking references. The allowed action types include create/update/delete, status changes, approvals/rejections, assignment, submit/lock/unlock, login/logout, export, and view. Sensitive JSON keys and personal identifiers are redacted or masked on insert. Database triggers reject audit-row updates, deletes, and truncation, and actor references use `ON DELETE RESTRICT` so deleting a user cannot silently rewrite historical attribution. Authenticated actor IDs are resolved from the backend security context. Business mutations are recorded in their transaction; generic request completion records are limited to authentication events to prevent duplicate business events.

Administrators use `GET /api/v1/admin/audit-logs` and `/summary`; the paginated list supports date, module, action, role, result, user, and record filters, stable sorting, and `/export?format=CSV|EXCEL|PDF` for filtered exports. List, summary, and export access is audited. Lead practitioners have an operational-only `/api/v1/lead/audit-logs` view. Healer history at `/api/v1/healer/audit-logs` is limited to operational records for customers linked to the authenticated healer's current or prior case/appointment assignments. These APIs are read-only; customers have no audit-history endpoint. Audit timestamps are stored consistently in the database and presented in Asia/Kolkata.

Audit records are not automatically purged. Retention and restricted archival must follow the practice's approved legal/privacy schedule; backups and archives must retain encryption, least-privilege access, and append-only controls. Do not edit records after restore; corrections are new events. Production database backups and recovery testing remain an operational responsibility.
