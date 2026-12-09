# Database schema notes

The canonical schema is the ordered Flyway history in `src/main/resources/db/migration`; this page describes the relational boundaries and operational intent. PostgreSQL schema name is `auralife`. UUID primary keys and `created_at`/`updated_at` timestamps are used where appropriate. Foreign keys, uniqueness constraints, check constraints, and indexes are defined by the migrations. Hibernate runs with `ddl-auto=validate` and must not be used to mutate production schema.

All appointment inputs, API timestamp responses, and user-facing date/time displays use `Asia/Kolkata` (IST, `+05:30`). Database timestamps remain timezone-aware instants; JDBC uses UTC for storage and retrieval.

## Main relationships

- **Identity and authorization:** `users` holds account identity and password hashes; roles are assigned through the user-role relationship. Refresh tokens are stored as hashes and can be revoked. Administrative actions are captured in audit records. Never return hashes or credential fields in API DTOs.
- **Customers:** customer records may be associated with an account or created as guest-booking records. A customer can have multiple appointments. The current admin API lists customers but does not support editing or deletion.
- **Healers and scheduling:** each healer is associated with a user account. Availability rules and dated availability exceptions are separate rows. Appointments refer to healers only after an administrator approves and schedules a request. No healer records or practitioner credentials are seeded.
- **Programs and conditions:** a program has localized translation rows, supported session types, and links to support-area/condition records. Conditions and programs can be published independently. Public endpoints return published content only.
- **Appointments and sessions:** an appointment belongs to a customer and program and has a unique booking reference, request idempotency key, timezone, requested time, status, and (after approval) scheduled interval and healer. Status history records changes. Therapy-session records are separate and have their own workflow status and actual start/end times.
- **Payments:** payment-related schema is present, but no payment provider or processing API is configured. A payment row does not imply a successful charge.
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

Seeded sample rows intentionally exclude testimonials and practitioner credentials. The program and wellness-copy seeds were derived from the existing site and are not evidence of clinical efficacy, a clinician relationship, availability, or a confirmed service price. Have the practice review and approve any published copy before launch.

## Data minimization

The current workflows require customer name, phone, optional email, requested program/session type, requested schedule, consent version, and contact-message content. Avoid adding health histories, medical files, or sensitive notes unless there is a documented legal and operational requirement plus an appropriate access, encryption, retention, and audit design.
