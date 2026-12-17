"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import { CalendarClock, CalendarDays, CheckCircle2, Clock3, Search, X } from "lucide-react";
import { adminRequest, type AdminHealer } from "../../lib/api";
import { dateTimeLocalToIndiaIso, formatDateTimeInIndia, todayInIndia } from "../../lib/time";
import styles from "./missed-reschedule.module.css";

type Summary = {
  totalMissedSessions: number;
  customerNoShows: number;
  healerNoShows: number;
  rescheduleRequests: number;
  pendingRescheduling: number;
  rescheduledAppointments: number;
  cancelledAppointments: number;
};

type AttendanceRecord = {
  id: string;
  appointmentId: string;
  bookingReference: string;
  customerId: string;
  customerName: string;
  caseId: string | null;
  caseReference: string | null;
  caseName: string | null;
  originalAppointmentAt: string;
  healerId: string | null;
  healerName: string | null;
  sessionFormat: string;
  bookingType: string;
  bookingStatus: string;
  sessionStatus: string | null;
  attendanceStatus: string;
  reason: string | null;
  remarks: string | null;
  reportedBy: string | null;
  recordedAt: string | null;
};

type Dashboard = {
  summary: Summary;
  records: AttendanceRecord[];
  analytics: {
    customerNoShowRate: number;
    healerUnavailabilityRate: number;
    reschedulingRate: number;
    cancellationRate: number;
    freeTrialMissedAppointments: number;
    missedTrends: Array<{ month: string; missedAppointments: number }>;
    healerPerformance: Array<{
      healerId: string | null;
      healerName: string | null;
      reconciledAppointments: number;
      attendedAppointments: number;
      missedAppointments: number;
      cancelledAppointments: number;
    }>;
  };
};
type RescheduleRequest = {
  id: string;
  appointmentId: string;
  bookingReference: string;
  customerId: string;
  customerName: string;
  caseId: string | null;
  caseReference: string | null;
  originalAppointmentAt: string;
  healerId: string | null;
  healerName: string | null;
  sessionFormat: string;
  bookingType: string;
  requestedBy: string;
  requestedByRole: string;
  reason: string;
  remarks: string | null;
  status: string;
  requestedAt: string;
};
type ScheduleTarget = Pick<AttendanceRecord,
  "appointmentId" | "bookingReference" | "customerName" | "originalAppointmentAt"
  | "healerId" | "healerName" | "sessionFormat"
> & { requestId?: string; requestReason?: string; requestRemarks?: string | null };
type AttendanceValue =
  | "ATTENDED"
  | "CUSTOMER_NO_SHOW"
  | "HEALER_UNAVAILABLE"
  | "CUSTOMER_CANCELLED"
  | "HEALER_CANCELLED";

const REASONS = [
  "Customer Unavailable",
  "Customer Requested Change",
  "Healer Unavailable",
  "Healer Emergency",
  "Technical / Connectivity Issue",
  "Weather / Travel Issue",
  "Practice Schedule Change",
  "Other",
];
const ATTENDANCE_STATUSES = [
  "SCHEDULED",
  "ATTENDED",
  "CUSTOMER_NO_SHOW",
  "HEALER_UNAVAILABLE",
  "CUSTOMER_CANCELLED",
  "HEALER_CANCELLED",
  "RESCHEDULED",
  "CANCELLED",
];
const BOOKING_TYPES = ["FREE_SAMPLE", "FREE_TRIAL", "PAID", "THURSDAY_CAMP"];

function daysFromToday(days: number) {
  const date = new Date(`${todayInIndia()}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function statusLabel(status: string) {
  return status.replaceAll("_", " ").toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function summaryCards(summary: Summary) {
  return [
    { label: "Total missed sessions", value: summary.totalMissedSessions, tone: "rose", icon: CalendarClock },
    { label: "Customer no-shows", value: summary.customerNoShows, tone: "amber", icon: Clock3 },
    { label: "Healer no-shows", value: summary.healerNoShows, tone: "rose", icon: Clock3 },
    { label: "Reschedule requests", value: summary.rescheduleRequests, tone: "blue", icon: CalendarDays },
    { label: "Pending rescheduling", value: summary.pendingRescheduling, tone: "amber", icon: Clock3 },
    { label: "Rescheduled appointments", value: summary.rescheduledAppointments, tone: "green", icon: CheckCircle2 },
    { label: "Cancelled appointments", value: summary.cancelledAppointments, tone: "neutral", icon: X },
  ] as const;
}

export function MissedRescheduleWorkspace({
  healers,
  refreshCounter,
  mutate,
  onRefresh,
}: {
  healers: AdminHealer[];
  refreshCounter: number;
  mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean>;
  onRefresh: () => void;
}) {
  const [from, setFrom] = useState(() => daysFromToday(-30));
  const [to, setTo] = useState(() => daysFromToday(90));
  const [search, setSearch] = useState("");
  const [searchInput, setSearchInput] = useState("");
  const [attendanceStatus, setAttendanceStatus] = useState("");
  const [bookingType, setBookingType] = useState("");
  const [bookingStatus, setBookingStatus] = useState("");
  const [reasonFilter, setReasonFilter] = useState("");
  const [healerId, setHealerId] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [caseId, setCaseId] = useState("");
  const [dashboard, setDashboard] = useState<Dashboard | null>(null);
  const [requests, setRequests] = useState<RescheduleRequest[]>([]);
  const [requestStatus, setRequestStatus] = useState("PENDING");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [page, setPage] = useState(0);
  const [attendanceTarget, setAttendanceTarget] = useState<AttendanceRecord | null>(null);
  const [attendanceValue, setAttendanceValue] = useState<AttendanceValue | "">("");
  const [attendanceReason, setAttendanceReason] = useState("");
  const [attendanceRemarks, setAttendanceRemarks] = useState("");
  const [rescheduleTarget, setRescheduleTarget] = useState<ScheduleTarget | null>(null);
  const [rescheduleHealer, setRescheduleHealer] = useState("");
  const [rescheduleDate, setRescheduleDate] = useState("");
  const [rescheduleSlot, setRescheduleSlot] = useState("");
  const [rescheduleReason, setRescheduleReason] = useState(REASONS[0]);
  const [rescheduleRemarks, setRescheduleRemarks] = useState("");
  const [availableSlots, setAvailableSlots] = useState<string[]>([]);
  const [slotKeyLoaded, setSlotKeyLoaded] = useState("");
  const [slotError, setSlotError] = useState("");

  const query = useMemo(() => {
    const params = new URLSearchParams({ from, to });
    if (search) params.set("search", search);
    if (attendanceStatus) params.set("attendanceStatus", attendanceStatus);
    if (bookingType) params.set("bookingType", bookingType);
    if (healerId) params.set("healerId", healerId);
    if (customerId) params.set("customerId", customerId);
    if (caseId) params.set("caseId", caseId);
    return params.toString();
  }, [from, to, search, attendanceStatus, bookingType, healerId, customerId, caseId]);
  const slotKey = rescheduleTarget && rescheduleHealer && rescheduleDate
    ? `${rescheduleTarget.appointmentId}:${rescheduleHealer}:${rescheduleDate}`
    : "";
  const slotLoading = Boolean(slotKey && slotKeyLoaded !== slotKey);

  useEffect(() => {
    const timer = window.setTimeout(() => setSearch(searchInput.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    let active = true;
    Promise.resolve().then(() => {
      if (active) setLoading(true);
      return Promise.all([
        adminRequest<Dashboard>(`/admin/missed-appointments?${query}`),
        adminRequest<RescheduleRequest[]>(
          `/admin/missed-appointments/reschedule-requests${requestStatus ? `?status=${requestStatus}` : ""}`,
        ),
      ]);
    })
      .then(([response, pendingRequests]) => {
        if (active) {
          setDashboard(response);
          setRequests(pendingRequests);
          setError("");
          setPage(0);
        }
      })
      .catch((loadError: unknown) => {
        if (active) setError(loadError instanceof Error ? loadError.message : "Missed appointments could not be loaded.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [query, refreshCounter, requestStatus]);

  useEffect(() => {
    if (!slotKey || !rescheduleTarget) return;
    let active = true;
    adminRequest<string[]>(
      `/admin/calendar/slots?appointmentId=${rescheduleTarget.appointmentId}&healerId=${rescheduleHealer}&date=${rescheduleDate}`,
    )
      .then((slots) => {
        if (!active) return;
        setAvailableSlots(slots);
        setRescheduleSlot((current) => slots.includes(current) ? current : slots[0] ?? "");
        setSlotKeyLoaded(slotKey);
        setSlotError("");
        if (!slots.length) setSlotError("No available time slots exist for this healer on that date.");
      })
      .catch((loadError: unknown) => {
        if (!active) return;
        setSlotError(loadError instanceof Error ? loadError.message : "Availability could not be loaded.");
        setSlotKeyLoaded(slotKey);
      });
    return () => { active = false; };
  }, [slotKey, rescheduleTarget, rescheduleHealer, rescheduleDate]);

  const filteredRecords = useMemo(() => (dashboard?.records ?? []).filter((record) =>
    (!bookingStatus || record.bookingStatus === bookingStatus)
    && (!reasonFilter || record.reason === reasonFilter)
  ), [dashboard, bookingStatus, reasonFilter]);
  const pageSize = 12;
  const pageCount = Math.max(1, Math.ceil(filteredRecords.length / pageSize));
  const visibleRecords = filteredRecords.slice(page * pageSize, (page + 1) * pageSize);
  const customerOptions = useMemo(() => {
    const options = new Map<string, string>();
    (dashboard?.records ?? []).forEach((item) => options.set(item.customerId, item.customerName));
    return [...options.entries()].sort((a, b) => a[1].localeCompare(b[1]));
  }, [dashboard]);
  const caseOptions = useMemo(() => {
    const options = new Map<string, string>();
    (dashboard?.records ?? []).forEach((item) => {
      if (item.caseId) options.set(item.caseId, `${item.caseReference ?? "Case"}${item.caseName ? ` · ${item.caseName}` : ""}`);
    });
    return [...options.entries()];
  }, [dashboard]);
  const bookingStatuses = useMemo(() => [...new Set((dashboard?.records ?? []).map((item) => item.bookingStatus))].sort(), [dashboard]);

  async function saveAttendance(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!attendanceTarget || !attendanceValue || !attendanceReason) return;
    if (!window.confirm(`Confirm ${statusLabel(attendanceValue)} for booking ${attendanceTarget.bookingReference}?`)) return;
    const saved = await mutate(`/admin/missed-appointments/${attendanceTarget.appointmentId}/attendance`, "POST", {
      status: attendanceValue,
      reason: attendanceReason,
      remarks: attendanceRemarks.trim() || null,
    }, "Attendance reconciliation recorded.");
    if (saved) {
      setAttendanceTarget(null);
      onRefresh();
    }
  }

  async function saveReschedule(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!rescheduleTarget || !rescheduleHealer || !rescheduleDate || !rescheduleSlot) {
      setSlotError("Choose a healer and an available time slot.");
      return;
    }
    if (!window.confirm(`Reschedule ${rescheduleTarget.bookingReference} from ${formatDateTimeInIndia(rescheduleTarget.originalAppointmentAt)}?`)) return;
    const scheduledStartAt = dateTimeLocalToIndiaIso(`${rescheduleDate}T${rescheduleSlot.slice(0, 5)}`);
    const saved = rescheduleTarget.requestId
      ? await mutate(`/admin/missed-appointments/reschedule-requests/${rescheduleTarget.requestId}/decision`, "POST", {
        decision: "APPROVED",
        healerId: rescheduleHealer,
        scheduledStartAt,
        decisionNotes: rescheduleRemarks.trim() || undefined,
      }, "Reschedule request approved and appointment confirmed.")
      : await mutate(`/admin/appointments/${rescheduleTarget.appointmentId}/status`, "PATCH", {
        status: "RESCHEDULED",
        healerId: rescheduleHealer,
        scheduledStartAt,
        reason: `${rescheduleReason}${rescheduleRemarks.trim() ? ` — ${rescheduleRemarks.trim()}` : ""}`,
      }, "Appointment rescheduled. Customer and healer notifications were queued.");
    if (saved) {
      setRescheduleTarget(null);
      onRefresh();
    }
  }

  function openReschedule(record: ScheduleTarget) {
    if (!record.healerId) {
      setError("This booking has no assigned healer. Assign a healer from the calendar before rescheduling.");
      return;
    }
    setRescheduleTarget(record);
    setRescheduleHealer(record.healerId);
    setRescheduleDate(daysFromToday(1));
    setRescheduleSlot("");
    setRescheduleRemarks("");
    setSlotKeyLoaded("");
    setSlotError("");
  }

  const summary = dashboard?.summary ?? {
    totalMissedSessions: 0,
    customerNoShows: 0,
    healerNoShows: 0,
    rescheduleRequests: 0,
    pendingRescheduling: 0,
    rescheduledAppointments: 0,
    cancelledAppointments: 0,
  };

  async function rejectRequest(request: RescheduleRequest) {
    if (!window.confirm(`Reject the reschedule request for ${request.bookingReference}?`)) return;
    await mutate(`/admin/missed-appointments/reschedule-requests/${request.id}/decision`, "POST", {
      decision: "REJECTED",
      decisionNotes: "Request rejected by an administrator.",
    }, "Reschedule request rejected.");
    onRefresh();
  }

  return (
    <div className={styles.workspace}>
      <div className={styles.intro}>
        <div>
          <span className="admin-eyebrow">ATTENDANCE & BOOKING RECOVERY</span>
          <h2>Missed / Reschedule Management</h2>
          <p>Past appointments remain scheduled until an authorized user records attendance. No-shows are never inferred from elapsed time.</p>
        </div>
        <button className="admin-button secondary" type="button" onClick={onRefresh}>Refresh records</button>
      </div>

      <div className={styles.metrics}>
        {summaryCards(summary).map(({ label, value, tone, icon: Icon }) => (
          <article className={`${styles.metric} ${styles[tone]}`} key={label}>
            <div><span>{label}</span><Icon size={16}/></div>
            <strong>{value.toLocaleString()}</strong>
          </article>
        ))}
      </div>

      {dashboard && <section className={`admin-panel ${styles.panel}`}>
        <div className={styles.tableHeading}><div><h3>Attendance & scheduling analytics</h3><span>Calculated from records in the selected date range</span></div></div>
        <div className={styles.metrics}>
          {[
            { label: "Customer no-show rate", value: dashboard.analytics.customerNoShowRate },
            { label: "Healer unavailability rate", value: dashboard.analytics.healerUnavailabilityRate },
            { label: "Rescheduling rate", value: dashboard.analytics.reschedulingRate },
            { label: "Cancellation rate", value: dashboard.analytics.cancellationRate },
          ].map(({ label, value }) => (
            <article className={`${styles.metric} ${styles.neutral}`} key={label}>
              <div><span>{label}</span></div><strong>{Number(value).toFixed(1)}%</strong>
            </article>
          ))}
          <article className={`${styles.metric} ${styles.amber}`}>
            <div><span>Free-trial missed appointments</span></div><strong>{dashboard.analytics.freeTrialMissedAppointments.toLocaleString()}</strong>
          </article>
        </div>
        <p className="admin-muted">No-show, unavailability and cancellation rates use the latest explicitly recorded attendance per appointment as the denominator. Rescheduling rate is bookings with schedule history divided by non-pending bookings scheduled in the selected range.</p>
        <div className={styles.tableHeading}><div><h3>Missed appointment trends</h3><span>Customer no-shows and healer unavailability by month</span></div></div>
        {dashboard.analytics.missedTrends.length > 0
          ? <div className={styles.requestList}>{dashboard.analytics.missedTrends.map((trend) => <div className={styles.requestCard} key={trend.month}><strong>{trend.month}</strong><span>{trend.missedAppointments} missed appointments</span></div>)}</div>
          : <p className="admin-muted">No reconciled missed appointments in this date range.</p>}
        <div className={styles.tableHeading}><div><h3>Healer-wise scheduling performance</h3><span>Attendance outcomes for appointments reconciled in this date range</span></div></div>
        <div className="admin-table-wrap"><table className="admin-table">
          <thead><tr><th>HEALER</th><th>RECONCILED</th><th>ATTENDED</th><th>MISSED</th><th>CANCELLED</th></tr></thead>
          <tbody>{dashboard.analytics.healerPerformance.map((item) => <tr key={item.healerId ?? "unassigned"}>
            <td>{item.healerName ?? "Unassigned"}</td><td>{item.reconciledAppointments}</td><td>{item.attendedAppointments}</td><td>{item.missedAppointments}</td><td>{item.cancelledAppointments}</td>
          </tr>)}</tbody>
        </table></div>
      </section>}

      <section className={`admin-panel ${styles.panel}`}>
        <div className={styles.tableHeading}>
          <div><h3>Reschedule requests</h3><span>{requests.length} {requestStatus === "PENDING" ? "awaiting administrator review" : "matching requests"}</span></div>
          <label>Request status<select value={requestStatus} onChange={(event) => setRequestStatus(event.target.value)}><option value="PENDING">Pending</option><option value="APPROVED">Approved</option><option value="REJECTED">Rejected</option><option value="">All statuses</option></select></label>
          <CalendarClock size={16}/>
        </div>
        {requests.length > 0 ? <div className={styles.requestList}>
          {requests.map((request) => <article className={styles.requestCard} key={request.id}>
            <div><strong>{request.customerName} · {request.bookingReference}</strong><small>{request.requestedByRole === "HEALER" ? "Healer" : "Customer"} request · {formatDateTimeInIndia(request.requestedAt)}</small><p>{request.reason}{request.remarks ? ` — ${request.remarks}` : ""}</p><small>Original: {request.originalAppointmentAt ? formatDateTimeInIndia(request.originalAppointmentAt) : "Not scheduled"} · {request.healerName ?? "Healer unavailable"}</small></div>
            <div className={styles.actions}>
              {request.status === "PENDING" && <button className="admin-button primary tiny" type="button" onClick={() => openReschedule({
                requestId: request.id,
                appointmentId: request.appointmentId,
                bookingReference: request.bookingReference,
                customerName: request.customerName,
                originalAppointmentAt: request.originalAppointmentAt,
                healerId: request.healerId,
                healerName: request.healerName,
                sessionFormat: request.sessionFormat,
                requestReason: request.reason,
                requestRemarks: request.remarks,
              })}>Review & schedule</button>}
              {request.status === "PENDING" && <button className="admin-button secondary tiny" type="button" onClick={() => void rejectRequest(request)}>Reject</button>}
              {request.status !== "PENDING" && <span className={`admin-pill ${request.status === "APPROVED" ? "green" : "neutral"}`}>{statusLabel(request.status)}</span>}
            </div>
          </article>)}
        </div> : <p className="admin-muted">No reschedule requests match this status.</p>}

        <div className={styles.filterGrid}>
          <label>From<input type="date" value={from} max={to} onChange={(event) => setFrom(event.target.value)}/></label>
          <label>To<input type="date" value={to} min={from} onChange={(event) => setTo(event.target.value)}/></label>
          <label className={styles.searchField}>Search<input value={searchInput} onChange={(event) => setSearchInput(event.target.value)} placeholder="Customer name, ID, booking reference"/></label>
          <label>Customer<select value={customerId} onChange={(event) => setCustomerId(event.target.value)}><option value="">All customers</option>{customerOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select></label>
          <label>Case<select value={caseId} onChange={(event) => setCaseId(event.target.value)}><option value="">All cases</option>{caseOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select></label>
          <label>Healer<select value={healerId} onChange={(event) => setHealerId(event.target.value)}><option value="">All healers</option>{healers.map((item) => <option key={item.id} value={item.id}>{item.displayName}</option>)}</select></label>
          <label>Attendance<select value={attendanceStatus} onChange={(event) => setAttendanceStatus(event.target.value)}><option value="">All attendance statuses</option>{ATTENDANCE_STATUSES.map((status) => <option key={status} value={status}>{statusLabel(status)}</option>)}</select></label>
          <label>Booking type<select value={bookingType} onChange={(event) => setBookingType(event.target.value)}><option value="">All booking types</option>{BOOKING_TYPES.map((type) => <option key={type} value={type}>{statusLabel(type)}</option>)}</select></label>
          <label>Booking status<select value={bookingStatus} onChange={(event) => setBookingStatus(event.target.value)}><option value="">All booking statuses</option>{bookingStatuses.map((status) => <option key={status} value={status}>{statusLabel(status)}</option>)}</select></label>
          <label>Missed reason<select value={reasonFilter} onChange={(event) => setReasonFilter(event.target.value)}><option value="">All reasons</option>{REASONS.map((reason) => <option key={reason}>{reason}</option>)}</select></label>
        </div>
        {error && <p className="admin-error" role="alert">{error}</p>}
        {loading && <p className="admin-muted" role="status">Loading attendance and schedule records…</p>}
        {!loading && dashboard && (
          <>
            <div className={styles.tableHeading}>
              <div><h3>Appointment activity</h3><span>{filteredRecords.length} matching records</span></div>
              <Search size={16}/>
            </div>
            <div className="admin-table-wrap">
              <table className="admin-table">
                <thead><tr><th>APPOINTMENT</th><th>CUSTOMER / CASE</th><th>ORIGINAL TIME</th><th>HEALER</th><th>FORMAT / TYPE</th><th>ATTENDANCE</th><th>BOOKING STATUS</th><th>REASON / REPORT</th><th>ACTIONS</th></tr></thead>
                <tbody>
                  {visibleRecords.map((record) => (
                    <tr key={record.id}>
                      <td><strong className="mono">{record.bookingReference}</strong><small>{record.appointmentId}</small></td>
                      <td><strong>{record.customerName}</strong><small className="mono">{record.customerId}</small><small>{record.caseReference ?? "No case linked"}</small></td>
                      <td>{formatDateTimeInIndia(record.originalAppointmentAt)}</td>
                      <td>{record.healerName ?? "Unassigned"}</td>
                      <td>{statusLabel(record.sessionFormat)}<small>{statusLabel(record.bookingType)}</small></td>
                      <td><span className={`admin-pill ${record.attendanceStatus === "ATTENDED" ? "green" : record.attendanceStatus === "SCHEDULED" ? "amber" : record.attendanceStatus.includes("NO_SHOW") || record.attendanceStatus === "HEALER_UNAVAILABLE" ? "rose" : "neutral"}`}>{statusLabel(record.attendanceStatus)}</span></td>
                      <td><span className={`admin-pill ${record.bookingStatus === "CANCELLED" ? "rose" : record.bookingStatus === "RESCHEDULED" ? "green" : "neutral"}`}>{statusLabel(record.bookingStatus)}</span>{record.sessionStatus && <small>{statusLabel(record.sessionStatus)}</small>}</td>
                      <td>{record.reason ?? "—"}<small>{record.recordedAt ? `Recorded ${formatDateTimeInIndia(record.recordedAt)}` : "Awaiting authorized reconciliation"}</small>{record.remarks && <small>{record.remarks}</small>}</td>
                      <td>
                        <div className={styles.actions}>
                          {record.attendanceStatus === "SCHEDULED" && <button className="admin-button secondary tiny" type="button" onClick={() => { setAttendanceTarget(record); setAttendanceValue(""); setAttendanceReason(""); setAttendanceRemarks(""); }}>Record attendance</button>}
                          {["CONFIRMED", "RESCHEDULED", "NO_SHOW"].includes(record.bookingStatus) && <button className="admin-button primary tiny" type="button" onClick={() => openReschedule(record)}>Reschedule</button>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!filteredRecords.length && <p className="admin-muted">No appointment records match the selected filters and date range.</p>}
            <div className={styles.pagination}>
              <span>Page {page + 1} of {pageCount}</span>
              <div><button className="admin-button secondary tiny" type="button" disabled={page === 0} onClick={() => setPage((value) => Math.max(0, value - 1))}>Previous</button><button className="admin-button secondary tiny" type="button" disabled={page + 1 >= pageCount} onClick={() => setPage((value) => Math.min(pageCount - 1, value + 1))}>Next</button></div>
            </div>
          </>
        )}
      </section>

      {attendanceTarget && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setAttendanceTarget(null); }}>
        <form className={`admin-modal ${styles.modal}`} onSubmit={(event) => void saveAttendance(event)}>
          <header><div><h2>Reconcile appointment attendance</h2><p>{attendanceTarget.customerName} · {attendanceTarget.bookingReference}</p></div><button className="admin-icon-btn" type="button" onClick={() => setAttendanceTarget(null)} aria-label="Close"><X size={18}/></button></header>
          <div className={styles.comparison}><span>Scheduled appointment</span><strong>{formatDateTimeInIndia(attendanceTarget.originalAppointmentAt)}</strong><small>{attendanceTarget.healerName ?? "Healer unassigned"} · {statusLabel(attendanceTarget.sessionFormat)}</small></div>
          <label>Attendance outcome<select required value={attendanceValue} onChange={(event) => setAttendanceValue(event.target.value as AttendanceValue | "")}><option value="">Choose an outcome</option><option value="ATTENDED">Attended</option><option value="CUSTOMER_NO_SHOW">Customer no-show</option><option value="HEALER_UNAVAILABLE">Healer unavailable / no-show</option><option value="CUSTOMER_CANCELLED">Customer cancelled</option><option value="HEALER_CANCELLED">Healer cancelled</option></select></label>
          <label>Reason<select required value={attendanceReason} onChange={(event) => setAttendanceReason(event.target.value)}><option value="">Choose a reason</option>{REASONS.map((reason) => <option key={reason}>{reason}</option>)}</select></label>
          <label>Additional remarks<textarea maxLength={2000} rows={3} value={attendanceRemarks} onChange={(event) => setAttendanceRemarks(event.target.value)} placeholder="Optional context for the audit record"/></label>
          <p className={styles.notice}>This action updates the authoritative booking status and appends an attendance audit record. No-show outcomes do not complete or deduct a package session.</p>
          <footer><button className="admin-button secondary" type="button" onClick={() => setAttendanceTarget(null)}>Cancel</button><button className="admin-button primary" type="submit" disabled={!attendanceValue || !attendanceReason}>Confirm outcome</button></footer>
        </form>
      </div>}

      {rescheduleTarget && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setRescheduleTarget(null); }}>
        <form className={`admin-modal ${styles.modal}`} onSubmit={(event) => void saveReschedule(event)}>
          <header><div><h2>Reschedule appointment</h2><p>{rescheduleTarget.customerName} · {rescheduleTarget.bookingReference}</p></div><button className="admin-icon-btn" type="button" onClick={() => setRescheduleTarget(null)} aria-label="Close"><X size={18}/></button></header>
          <div className={styles.comparison}><span>Original appointment</span><strong>{formatDateTimeInIndia(rescheduleTarget.originalAppointmentAt)}</strong><small>{rescheduleTarget.healerName ?? "Unassigned healer"} · {statusLabel(rescheduleTarget.sessionFormat)}</small></div>
          <div className={styles.scheduleFields}>
            <label>Assigned healer<select required value={rescheduleHealer} onChange={(event) => { setRescheduleHealer(event.target.value); setSlotKeyLoaded(""); }}><option value="">Select healer</option>{healers.filter((item) => item.active).map((item) => <option key={item.id} value={item.id}>{item.displayName}</option>)}</select></label>
            <label>New date<input required type="date" min={daysFromToday(1)} value={rescheduleDate} onChange={(event) => { setRescheduleDate(event.target.value); setSlotKeyLoaded(""); }}/></label>
          </div>
          <label>Available time<select required value={rescheduleSlot} onChange={(event) => setRescheduleSlot(event.target.value)} disabled={slotLoading || !availableSlots.length}><option value="">{slotLoading ? "Checking availability…" : "Select an available slot"}</option>{availableSlots.map((slot) => <option key={slot} value={slot}>{slot}</option>)}</select></label>
          {slotError && <p className="admin-error" role="alert">{slotError}</p>}
          {rescheduleDate && rescheduleSlot && <div className={styles.comparison}><span>Replacement appointment</span><strong>{rescheduleDate} · {rescheduleSlot}</strong><small>{healers.find((item) => item.id === rescheduleHealer)?.displayName ?? "Select a healer"}</small></div>}
          {rescheduleTarget.requestId
            ? <div className={styles.comparison}><span>Request reason</span><strong>{rescheduleTarget.requestReason}</strong>{rescheduleTarget.requestRemarks && <small>{rescheduleTarget.requestRemarks}</small>}</div>
            : <label>Rescheduling reason<select required value={rescheduleReason} onChange={(event) => setRescheduleReason(event.target.value)}>{REASONS.map((reason) => <option key={reason}>{reason}</option>)}</select></label>}
          <label>Additional remarks<textarea maxLength={900} rows={2} value={rescheduleRemarks} onChange={(event) => setRescheduleRemarks(event.target.value)} placeholder="Optional context"/></label>
          <footer><button className="admin-button secondary" type="button" onClick={() => setRescheduleTarget(null)}>Cancel</button><button className="admin-button primary" type="submit" disabled={!rescheduleSlot || slotLoading}>Review & confirm reschedule</button></footer>
        </form>
      </div>}
    </div>
  );
}
