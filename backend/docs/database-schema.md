# Database schema notes

The canonical schema is the ordered Flyway history in `src/main/resources/db/migration`; this page describes the relational boundaries and operational intent. PostgreSQL schema name is `auralife`. UUID primary keys and `created_at`/`updated_at` timestamps are used where appropriate. Foreign keys, uniqueness constraints, check constraints, and indexes are defined by the migrations. Hibernate runs with `ddl-auto=validate` and must not be used to mutate production schema.

All appointment inputs, API timestamp responses, and user-facing date/time displays use `Asia/Kolkata` (IST, `+05:30`). Database timestamps remain timezone-aware instants; JDBC uses UTC for storage and retrieval.

## Main relationships

- **Identity and authorization:** `users` holds account identity and password hashes; roles are assigned through the user-role relationship. Refresh tokens are stored as hashes and can be revoked. Administrative actions are captured in audit records. Never return hashes or credential fields in API DTOs.
- **Customers:** customer records may be associated with an account or created as guest-booking records. A customer can have multiple appointments and retains account/history data without subscription expiry. `free_sample_used_at` is a durable one-time marker; booking type is recorded on each appointment. The current admin API lists customers and booking counts but does not support editing or deletion.
- **Healers and scheduling:** each healer is associated with a user account. Availability rules and dated availability exceptions are separate rows. Appointments refer to healers only after an administrator approves and schedules a request. No healer records or practitioner credentials are seeded.
- **Programs and conditions:** a program has localized translation rows, supported session types, and links to support-area/condition records. Conditions and programs can be published independently. Public endpoints return published content only.
- **Appointments and sessions:** an appointment belongs to a customer and program and has a unique booking reference, request idempotency key, timezone, requested time, status, and (after approval) scheduled interval and healer. Status history records changes. Therapy-session records are separate and have their own workflow status and actual start/end times.
- **Thursday Free Healing Camp:** one backend settings row stores the camp enablement, booking availability, timings, complete center address, Google Maps destination, coordinates, and participant limit. Camp appointments use the existing appointment approval workflow and a dedicated booking type with a camp date. A database uniqueness rule prevents one customer from booking the same camp date twice.
- **Long-term healing plans:** each customer has one healing plan with a positive, customer-specific monthly frequency. The default is 7, and the plan can have no end date. Payment verification activates a plan. Monthly pending session rows are generated without duplicates, and individual dates/times are assigned from healer availability. Existing plan sessions remain when frequency changes.
- **Healing plan sessions:** plan sessions have their own pending, scheduled, completed, cancelled, and rescheduled states and link to the existing appointment and therapy-session records. Plan status changes do not delete existing appointments or completed sessions.
- **Payments:** payment records can belong to a healing plan. A payment row is pending until an administrator verifies a transaction reference, after which the plan becomes active. A payment row alone does not imply a successful charge.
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

Seeded sample rows intentionally exclude testimonials and practitioner credentials. The program and wellness-copy seeds were derived from the existing site and are not evidence of clinical efficacy, a clinician relationship, availability, or a confirmed service price. Have the practice review and approve any published copy before launch.

## Data minimization

The current workflows require customer name, phone, optional email, requested program/session type, requested schedule, consent version, and contact-message content. Avoid adding health histories, medical files, or sensitive notes unless there is a documented legal and operational requirement plus an appropriate access, encryption, retention, and audit design.
