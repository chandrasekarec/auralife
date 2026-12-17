# API Implementation Tracker

This is an initial architecture inventory. Requirement-level API implementation and authorization statuses remain open until each phase is inspected and validated. Admin endpoints inherit the `/api/v1/admin/**` backend role restriction; healer endpoints inherit `/api/v1/healer/**`.

| Area | Existing route/controller | Existing capability | Status |
|---|---|---|---|
| Authentication | `/api/v1/auth/**` — `AuthController` | Register, login, refresh and logout | Existing foundation; requirement review pending |
| Admin workspace | `/api/v1/admin/**` — `AdminWorkspaceController` | Dashboard, customer/profile, cases, sessions, analytics and settings | Partial; role-protected |
| Customer profile documents | `/api/v1/admin/customers/{customerId}/documents`, `/api/v1/admin/documents/{documentId}` — `AdminWorkspaceController` | Validated metadata/file upload, secure preview/download, metadata edits, versioned upload, archive; all routes require ADMIN | Implemented for admin profile workflow; healer/customer scoped access pending |
| Bookings | `/api/v1/appointments/**` — `AppointmentController`, `AdminAppointmentController` | Public/customer appointments and admin status/reassignment | Partial; role/ownership review pending |
| Availability | `/api/v1/appointments/availability`, `/api/v1/admin/healers/{id}/availability` | Public availability and admin calendar settings | Partial |
| Healing plans | `/api/v1/admin/healing-plans/**` — `AdminHealingPlanController` | Plans, payment verification, sessions and maintenance transition | Partial; package requirement review pending |
| Healer workspace | `/api/v1/healer/**` — `HealerWorkspaceController` | Assigned schedule, cases, summaries and progress | Partial; assignment/privacy review pending |
| Notifications | `/api/v1/admin/notifications/**` — `AdminNotificationController` | Delivery log and retry | Partial; channel/status coverage pending |
| Programs and content | `/api/v1/admin/programs/**`, `/api/v1/admin/**` — admin content/category controllers; public content controllers | Configurable programs and published public content | Existing; requirement coverage pending |
| Healing camp | `/api/v1/public/healing-camp/**`, `/api/v1/admin/healing-camp/**` | Camp availability and configuration | Partial |
| Voice booking | `/api/v1/appointments/voice-*` — `VoiceBookingController` | Local/configured voice extraction and transcription | Partial; consent/storage requirements pending |

The complete controller route inventory can be regenerated with `rg` against `backend/src/main/java/com/auralife/api/controller`; this table is intentionally area-level and does not claim acceptance of uncovered requirements.
