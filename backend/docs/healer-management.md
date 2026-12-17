# Healer management

The admin healer directory is backed by the existing `healers`, `users`,
`case_assignment_history`, `appointments`, `therapy_sessions`, and availability
records. The profile and dashboard APIs do not create a second booking or
availability engine.

All endpoints below require the `ADMIN` role:

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/admin/healer-management/dashboard` | Live healer, availability, case, and daily booking counts |
| `GET` | `/api/v1/admin/healer-management` | Directory with search and profile filters |
| `POST` | `/api/v1/admin/healer-management` | Create a pending healer account and profile |
| `GET` | `/api/v1/admin/healer-management/{healerId}` | Admin profile, assignment history, bookings, and performance |
| `PUT` | `/api/v1/admin/healer-management/{healerId}` | Update profile and login email |
| `PATCH` | `/api/v1/admin/healer-management/{healerId}/status` | Activate or deactivate the account without deleting history |
| `POST` | `/api/v1/admin/healer-management/{healerId}/password-reset` | Set a new password and revoke refresh tokens |
| `GET` | `/api/v1/admin/healer-management/{healerId}/documents` | List private document metadata |
| `POST` | `/api/v1/admin/healer-management/{healerId}/documents` | Upload a PDF, JPEG, or PNG (maximum 10 MB) |
| `GET` | `/api/v1/admin/healer-management/{healerId}/documents/{documentId}` | Download a private document |
| `PATCH` | `/api/v1/admin/healer-management/{healerId}/documents/{documentId}/verification` | Verify or reject a document |

Directory filters include `search`, `status`, `sessionFormat`, `language`,
`minExperience`, `qualification`, `available`, and `minAssignedCases`.
Availability results use `BookingAvailabilityService`, including its capacity,
booking-conflict, reservation, and holiday checks. Admin edits to daily
availability are audited by the existing availability endpoints.

Case assignments continue to use
`PATCH /api/v1/admin/cases/{caseId}/healers`; this preserves case assignment
history, supports primary and supporting roles, and validates healer
eligibility and availability. The admin assignment dashboard is backed by the
same `case_assignment_history` records:

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/admin/healer-assignments` | Filter assignments and view database-backed summary counts and unassigned cases |
| `GET` | `/api/v1/admin/healer-assignments/candidates?caseId={id}&startDate={date}` | Compare eligible healers for a case and effective date |
| `PATCH` | `/api/v1/admin/case-assignments/{assignmentId}/status` | Record a reasoned status change and status-history audit |

Primary reassignment ends the previous assignment and creates a linked history
record; supporting assignments do not replace the primary healer. A healer
reassignment request remains attached to the current assignment until an admin
reviews it. The admin can replace that assignment with a selected eligible
healer or reject the request with a reason. Status changes are written to
`case_assignment_status_history` and the audit log.

The Customer Profile → Healers view displays assignments per case, including
previous records. The assignment form requires an explicit case selection and
does not carry a healer from another case. Booking requests are checked against
an active or pending assignment for the selected case and booking date. An
admin booking with a different healer requires an explicit override
confirmation and still uses the shared availability and overlap checks.
Historical bookings and completed sessions are not rewritten when a case
assignment changes. Holiday and leave actions remain in the central Holiday
Management workflow.

Personal details and uploaded documents are available only through the
admin-protected API. New healer accounts are created as `PENDING_ACTIVATION`;
activation is an explicit admin action. Migration
`V77__central_healer_management.sql` adds the healer profile fields and
document metadata/storage table.

## Healer workspace dashboard

The authenticated healer workspace uses `/api/v1/healer/dashboard` and
`/api/v1/healer/schedule` for live dashboard data. These routes require the
`HEALER` role and scope appointment, case, note, document, and attendance
queries to the current healer's active case assignments. Customer phone
numbers are masked in schedule and customer-list responses.

`GET /api/v1/healer/availability?from={date}&to={date}` returns the current
healer's effective weekly hours, open appointment slots from the centralized
availability engine, and date-specific blocked intervals. The response is
restricted to the authenticated active healer and does not include exception
notes or other healers' availability.

Healers can submit date-specific or recurring weekly schedule changes through
`POST /api/v1/healer/availability/change-requests`; their history is available
from the corresponding `GET` route. Requests enter the shared approval workflow
as `OTHER / HEALER_AVAILABILITY_CHANGE`, with an active one-level `ADMIN`
approval policy. Approved changes are applied to the existing daily or weekly
availability records only after checking for conflicting bookings and active
reservations. Weekly hours are enforced as a boundary by booking validation;
date-specific slots remain the source of actual appointment times. Until
approval, current availability is unchanged.

An assigned healer can submit a reasoned reassignment request through
`POST /api/v1/healer/cases/{caseId}/reassignment-requests`. The route verifies
that the authenticated healer owns an active case assignment, records a
`REASSIGNMENT_REQUESTED` status and audit entry, and notifies administrators
in-app. The current assignment remains in place until an administrator
reassigns it or rejects the request.

Dashboard metrics are calculated from current database records:

- Today's sessions use the Asia/Kolkata calendar day.
- Upcoming sessions count future scheduled, rescheduled, or in-progress
  bookings.
- Completed and pending sessions count completed and not-yet-started assigned
  bookings, respectively.
- New case assignments count active assignments created in the last seven
  days.
- Pending case updates count current case notes awaiting review.
- Completion rate is completed sessions divided by completed plus missed
  sessions; cancelled bookings are excluded.
- Rescheduled sessions use current rescheduled bookings and schedule-change
  history. Customer no-shows use the latest attendance record per appointment.

`POST /api/v1/healer/sessions/{appointmentId}/no-show` accepts the existing
attendance request format but only permits `CUSTOMER_NO_SHOW`. It verifies
current healer and case assignment, rejects sessions that have started, and
records attendance through the central missed-appointment workflow. Session
completion remains an explicit healer action and is never inferred from
elapsed time.

The case assignment role is derived from the existing case model: the healer
stored as `case_episodes.healer_id` is primary; other current case assignees
are supporting healers. Case cards include assignment date and session
progress, while case documents remain accessible only through the assigned
document endpoints.
