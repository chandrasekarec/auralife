# Lead Practitioner Dashboard

The operational dashboard is served by `GET /api/v1/lead/dashboard`. It reads
existing customer, case, healer, appointment, therapy-session, availability,
and program records; it does not create dashboard-specific records.

## Filters and response

- `date` is optional and defaults to the current date in `Asia/Kolkata`.
- `search` filters active cases by customer name, E.164 phone number, or
  customer ID.
- The response includes operational summary counts, active healer workload and
  availability, selected-day and seven-day session schedules, active case
  progress, unassigned requests, and a six-month activity trend.
- A case is marked delayed when it started more than 30 days ago, has no
  completed session in the last 30 days, and has no future confirmed or
  rescheduled session. Cases without a healer also require attention.
- Case progress compares completed sessions with the greater of the associated
  program session count and the number of non-cancelled appointments recorded
  for the case.
  Cases at 80% or more and below 100% are marked as approaching completion.
- Availability uses a date-specific availability record when present;
  otherwise it checks recurring availability and date exceptions. Capacity is
  shown when a date-specific capacity has been configured.

## Access and actions

`/api/v1/lead/**` is restricted to the `LEAD_PRACTITIONER` role by
`SecurityConfiguration`; `LeadPractitionerController` also enforces that role.
Case assignment and session reassignment use the existing operational
services. Dashboard responses and Lead Practitioner report catalogues exclude
financial reports and payment analytics; those remain Admin-only.
