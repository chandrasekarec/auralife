"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { CalendarDays, Check, Clock3, Eye, FileClock, Plus, Search, X } from "lucide-react";
import { adminRequest, type AdminHealer } from "../../lib/api";
import { todayInIndia } from "../../lib/time";

type HolidayStatus = "PENDING" | "PENDING_REVIEW" | "APPROVED" | "REJECTED" | "CANCELLED";
type HolidayType =
  | "PRACTICE_HOLIDAY" | "PUBLIC_HOLIDAY" | "HEALER_LEAVE" | "WEEKLY_OFF"
  | "SPECIAL_HOLIDAY" | "EMERGENCY_CLOSURE" | "HALF_DAY_HOLIDAY";
type Holiday = {
  id: string;
  holidayId: string;
  name: string;
  type: HolidayType;
  scope: "PRACTICE" | "SELECTED_HEALERS";
  status: HolidayStatus;
  startDate: string;
  endDate: string | null;
  startTime: string | null;
  endTime: string | null;
  recurrenceWeekday: number | null;
  description: string | null;
  internalRemarks: string | null;
  notificationRequired: boolean;
  healers: Array<{ id: string; name: string }>;
  createdBy: string;
  createdAt: string;
  updatedBy: string;
  updatedAt: string;
  conflicts: HolidayConflict[];
};
type HolidayConflict = {
  appointmentId: string;
  customerName: string;
  bookingReference: string;
  bookingStatus: string;
  startsAt: string;
  endsAt: string;
  healerId: string | null;
  healerName: string | null;
};
type Summary = {
  totalHolidays: number;
  upcomingHolidays: number;
  practiceHolidays: number;
  healerHolidays: number;
  pendingHolidayRequests: number;
  approvedLeaveRequests: number;
};
type Draft = {
  name: string;
  type: HolidayType;
  scope: "PRACTICE" | "SELECTED_HEALERS";
  startDate: string;
  endDate: string;
  startTime: string;
  endTime: string;
  recurrenceWeekday: string;
  description: string;
  internalRemarks: string;
  notificationRequired: boolean;
  healerIds: string[];
  changeReason: string;
};

const holidayTypes: Array<{ value: HolidayType; label: string }> = [
  { value: "PRACTICE_HOLIDAY", label: "Practice holiday" },
  { value: "PUBLIC_HOLIDAY", label: "Public holiday" },
  { value: "HEALER_LEAVE", label: "Healer leave" },
  { value: "WEEKLY_OFF", label: "Weekly off" },
  { value: "SPECIAL_HOLIDAY", label: "Special holiday" },
  { value: "EMERGENCY_CLOSURE", label: "Emergency closure" },
  { value: "HALF_DAY_HOLIDAY", label: "Half-day holiday" },
];
const weekdays = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];

function emptyDraft(): Draft {
  return {
    name: "",
    type: "PRACTICE_HOLIDAY",
    scope: "PRACTICE",
    startDate: todayInIndia(),
    endDate: "",
    startTime: "",
    endTime: "",
    recurrenceWeekday: "",
    description: "",
    internalRemarks: "",
    notificationRequired: false,
    healerIds: [],
    changeReason: "",
  };
}

function shiftDate(date: string, days: number) {
  const value = new Date(`${date}T12:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

function daysBetween(from: string, to: string) {
  const dates: string[] = [];
  for (let date = from; date <= to; date = shiftDate(date, 1)) dates.push(date);
  return dates;
}

function localDate(date: string, options: Intl.DateTimeFormatOptions = { weekday: "short", day: "numeric", month: "short" }) {
  return new Intl.DateTimeFormat("en-IN", { ...options, timeZone: "UTC" })
    .format(new Date(`${date}T12:00:00Z`));
}

function labelForType(type: string) {
  return type.replaceAll("_", " ").toLowerCase().replace(/(^|\s)\S/g, (letter) => letter.toUpperCase());
}

function holidayAppliesOn(holiday: Holiday, date: string) {
  if (date < holiday.startDate || (holiday.endDate && date > holiday.endDate)) return false;
  if (holiday.type === "WEEKLY_OFF" && holiday.recurrenceWeekday !== null) {
    return new Date(`${date}T12:00:00Z`).getUTCDay() === holiday.recurrenceWeekday;
  }
  return true;
}

function statusTone(status: HolidayStatus) {
  if (status === "APPROVED") return "green";
  if (status === "PENDING" || status === "PENDING_REVIEW") return "amber";
  if (status === "REJECTED" || status === "CANCELLED") return "rose";
  return "neutral";
}

function dateTime(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(value));
}

export function HolidayManagementWorkspace({
  healers,
  onOpenCalendar,
}: {
  healers: AdminHealer[];
  onOpenCalendar: () => void;
}) {
  const [holidays, setHolidays] = useState<Holiday[]>([]);
  const [summary, setSummary] = useState<Summary>({
    totalHolidays: 0,
    upcomingHolidays: 0,
    practiceHolidays: 0,
    healerHolidays: 0,
    pendingHolidayRequests: 0,
    approvedLeaveRequests: 0,
  });
  const [filters, setFilters] = useState({ search: "", type: "", status: "", healerId: "", from: "", to: "", period: "" });
  const [view, setView] = useState<"MONTH" | "WEEK" | "LIST">("MONTH");
  const [cursorDate, setCursorDate] = useState(todayInIndia());
  const [draft, setDraft] = useState<Draft>(emptyDraft());
  const [editing, setEditing] = useState<Holiday | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [expandedId, setExpandedId] = useState("");
  const [conflicts, setConflicts] = useState<Record<string, HolidayConflict[]>>({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams();
      if (filters.from) params.set("from", filters.from);
      if (filters.to) params.set("to", filters.to);
      if (filters.type) params.set("type", filters.type);
      if (filters.status) params.set("status", filters.status);
      if (filters.healerId) params.set("healerId", filters.healerId);
      if (filters.search.trim()) params.set("search", filters.search.trim());
      const [records, totals] = await Promise.all([
        adminRequest<Holiday[]>(`/admin/holidays${params.size ? `?${params.toString()}` : ""}`),
        adminRequest<Summary>("/admin/holidays/summary"),
      ]);
      setHolidays(records);
      setSummary(totals);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Holiday records could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => { void Promise.resolve().then(load); }, [load]);

  const range = useMemo(() => {
    if (view === "LIST") return { from: "", to: "" };
    if (view === "WEEK") {
      const weekday = new Date(`${cursorDate}T12:00:00Z`).getUTCDay();
      const from = shiftDate(cursorDate, -((weekday + 6) % 7));
      return { from, to: shiftDate(from, 6) };
    }
    const first = `${cursorDate.slice(0, 7)}-01`;
    const day = new Date(`${first}T12:00:00Z`).getUTCDay();
    const from = shiftDate(first, -((day + 6) % 7));
    const month = Number(cursorDate.slice(5, 7));
    const year = Number(cursorDate.slice(0, 4));
    const last = new Date(Date.UTC(year, month, 0)).toISOString().slice(0, 10);
    const lastDay = new Date(`${last}T12:00:00Z`).getUTCDay();
    return { from, to: shiftDate(last, (7 - ((lastDay + 6) % 7) + 6) % 7) };
  }, [cursorDate, view]);

  const calendarDays = useMemo(
    () => range.from && range.to ? daysBetween(range.from, range.to) : [],
    [range.from, range.to],
  );
  const visibleHolidays = useMemo(() => holidays.filter((holiday) => {
    if (view === "LIST") return true;
    return calendarDays.some((date) => holidayAppliesOn(holiday, date));
  }), [calendarDays, holidays, view]);

  function startCreate() {
    setEditing(null);
    setDraft(emptyDraft());
    setFormOpen(true);
    setError("");
  }

  function startEdit(holiday: Holiday) {
    setEditing(holiday);
    setDraft({
      name: holiday.name,
      type: holiday.type,
      scope: holiday.scope,
      startDate: holiday.startDate,
      endDate: holiday.endDate ?? "",
      startTime: holiday.startTime?.slice(0, 5) ?? "",
      endTime: holiday.endTime?.slice(0, 5) ?? "",
      recurrenceWeekday: holiday.recurrenceWeekday === null ? "" : String(holiday.recurrenceWeekday),
      description: holiday.description ?? "",
      internalRemarks: holiday.internalRemarks ?? "",
      notificationRequired: holiday.notificationRequired,
      healerIds: holiday.healers.map((item) => item.id),
      changeReason: "",
    });
    setFormOpen(true);
    setError("");
  }

  function setType(type: HolidayType) {
    setDraft((current) => ({
      ...current,
      type,
      scope: type === "HEALER_LEAVE" ? "SELECTED_HEALERS" : current.scope,
      recurrenceWeekday: type === "WEEKLY_OFF"
        ? String(new Date(`${current.startDate}T12:00:00Z`).getUTCDay())
        : "",
    }));
  }

  async function saveHoliday(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      const body = {
        name: draft.name.trim(),
        type: draft.type,
        scope: draft.scope,
        startDate: draft.startDate,
        endDate: draft.endDate || null,
        startTime: draft.startTime || null,
        endTime: draft.endTime || null,
        recurrenceWeekday: draft.type === "WEEKLY_OFF" && draft.recurrenceWeekday
          ? Number(draft.recurrenceWeekday) : null,
        description: draft.description.trim() || null,
        internalRemarks: draft.internalRemarks.trim() || null,
        notificationRequired: draft.notificationRequired,
        healerIds: draft.scope === "SELECTED_HEALERS" ? draft.healerIds : [],
        changeReason: editing ? draft.changeReason.trim() : null,
      };
      if (draft.scope === "SELECTED_HEALERS"
        && (draft.healerIds.length === 0 || (draft.type === "HEALER_LEAVE" && draft.healerIds.length !== 1))) {
        setError(draft.type === "HEALER_LEAVE"
          ? "Select exactly one healer for a leave record."
          : "Select at least one healer.");
        return;
      }
      const saved = await adminRequest<Holiday>(
        editing ? `/admin/holidays/${editing.id}` : "/admin/holidays",
        { method: editing ? "PUT" : "POST", body: JSON.stringify(body) },
      );
      setNotice(saved.status === "PENDING_REVIEW"
        ? "Holiday saved for review. Existing confirmed bookings must be resolved before approval."
        : editing ? "Holiday updated." : "Holiday created and approved.");
      setFormOpen(false);
      await load();
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "The holiday could not be saved.");
    } finally {
      setSaving(false);
    }
  }

  async function loadConflicts(holiday: Holiday) {
    if (expandedId === holiday.id) {
      setExpandedId("");
      return;
    }
    setExpandedId(holiday.id);
    if (conflicts[holiday.id]) return;
    try {
      const rows = await adminRequest<HolidayConflict[]>(`/admin/holidays/${holiday.id}/conflicts`);
      setConflicts((current) => ({ ...current, [holiday.id]: rows }));
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Booking conflicts could not be loaded.");
    }
  }

  async function decide(holiday: Holiday, decision: "APPROVED" | "REJECTED") {
    const reason = decision === "REJECTED"
      ? window.prompt("Reason for rejecting this request:")
      : window.prompt("Approval note:", "Reviewed by administrator");
    if (reason === null || !reason.trim()) return;
    setError("");
    setNotice("");
    try {
      await adminRequest(`/admin/holidays/${holiday.id}/decision`, {
        method: "POST",
        body: JSON.stringify({ decision, reason: reason.trim() }),
      });
      setNotice(decision === "APPROVED" ? "Holiday request approved." : "Holiday request rejected.");
      await load();
    } catch (decisionError) {
      setError(decisionError instanceof Error ? decisionError.message : "The holiday request could not be updated.");
      if (!conflicts[holiday.id]) {
        try {
          const rows = await adminRequest<HolidayConflict[]>(`/admin/holidays/${holiday.id}/conflicts`);
          setConflicts((current) => ({ ...current, [holiday.id]: rows }));
          setExpandedId(holiday.id);
        } catch (conflictError) {
          setError(`${decisionError instanceof Error ? decisionError.message : "The request could not be updated."} ${conflictError instanceof Error ? conflictError.message : "Conflict details could not be loaded."}`);
        }
      }
    }
  }

  async function cancel(holiday: Holiday) {
    const reason = window.prompt(`Reason for cancelling ${holiday.name}:`);
    if (reason === null || !reason.trim()) return;
    setError("");
    try {
      await adminRequest(`/admin/holidays/${holiday.id}`, {
        method: "DELETE",
        body: JSON.stringify({ reason: reason.trim() }),
      });
      setNotice("Holiday cancelled. Existing bookings were not changed.");
      await load();
    } catch (cancelError) {
      setError(cancelError instanceof Error ? cancelError.message : "The holiday could not be cancelled.");
    }
  }

  function adjustPeriod(direction: number) {
    setCursorDate((current) => {
      const date = new Date(`${current}T12:00:00Z`);
      if (view === "WEEK") date.setUTCDate(date.getUTCDate() + direction * 7);
      else if (view === "MONTH") date.setUTCMonth(date.getUTCMonth() + direction);
      else date.setUTCDate(date.getUTCDate() + direction);
      return date.toISOString().slice(0, 10);
    });
  }

  function updatePeriodFilter(value: string) {
    const today = todayInIndia();
    setFilters((current) => ({
      ...current,
      period: value,
      from: value === "UPCOMING" ? today : value === "PAST" ? "" : "",
      to: value === "PAST" ? shiftDate(today, -1) : "",
    }));
  }

  const rangeTitle = view === "MONTH"
    ? localDate(cursorDate, { month: "long", year: "numeric" })
    : view === "WEEK"
      ? `${localDate(range.from)} – ${localDate(range.to)}`
      : "All holidays and leave";

  function renderHoliday(holiday: Holiday, date?: string) {
    const dateLine = date
      ? localDate(date, { day: "numeric", month: "short" })
      : holiday.endDate && holiday.endDate !== holiday.startDate
        ? `${localDate(holiday.startDate, { day: "numeric", month: "short" })} – ${localDate(holiday.endDate, { day: "numeric", month: "short", year: "numeric" })}`
        : localDate(holiday.startDate, { day: "numeric", month: "short", year: "numeric" });
    const assigned = holiday.scope === "PRACTICE"
      ? "Entire practice"
      : holiday.healers.map((healer) => healer.name).join(", ");
    const timeLabel = holiday.startTime && holiday.endTime
      ? `${holiday.startTime.slice(0, 5)}–${holiday.endTime.slice(0, 5)}`
      : "All day";
    return <article className={`holiday-card type-${holiday.type.toLowerCase()}`} key={date ? `${holiday.id}-${date}` : holiday.id}>
      <div className="holiday-card-marker" aria-hidden="true"><CalendarDays size={16}/></div>
      <div className="holiday-card-main">
        <div className="holiday-card-title"><strong>{holiday.name}</strong><span className={`admin-pill ${statusTone(holiday.status)}`}>{labelForType(holiday.status)}</span></div>
        <p>{labelForType(holiday.type)} <span>·</span> {assigned} <span>·</span> {dateLine}</p>
        <small><Clock3 size={12}/>{timeLabel}{holiday.type === "WEEKLY_OFF" && holiday.recurrenceWeekday !== null ? ` · Every ${weekdays[holiday.recurrenceWeekday]}` : ""}</small>
        <small>{holiday.holidayId} · Created {dateTime(holiday.createdAt)} · Updated {holiday.updatedBy}</small>
        {holiday.description && <small className="holiday-description">{holiday.description}</small>}
      </div>
      <div className="holiday-card-actions">
        {(holiday.status === "PENDING" || holiday.status === "PENDING_REVIEW") && <>
          <button className="admin-button tiny secondary" onClick={() => void loadConflicts(holiday)}><Eye size={13}/>{holiday.status === "PENDING_REVIEW" ? "Review conflicts" : "Bookings"}</button>
          <button className="admin-button tiny primary" onClick={() => void decide(holiday, "APPROVED")}><Check size={13}/>Approve</button>
          <button className="admin-button tiny danger" onClick={() => void decide(holiday, "REJECTED")}>Reject</button>
        </>}
        {holiday.status === "APPROVED" && <>
          <button className="admin-button tiny secondary" onClick={() => startEdit(holiday)}>Edit</button>
          <button className="admin-button tiny danger" onClick={() => void cancel(holiday)}>Cancel</button>
        </>}
      </div>
      {expandedId === holiday.id && <div className="holiday-conflicts">
        <div><strong>Existing affected appointments</strong><button className="calendar-icon-button" onClick={() => setExpandedId("")} aria-label="Close conflicts"><X size={14}/></button></div>
        {(conflicts[holiday.id] ?? []).length ? <>
          <p>Reschedule or cancel these bookings in the session calendar before approving. No appointment has been changed.</p>
          {(conflicts[holiday.id] ?? []).map((conflict) => <div className="holiday-conflict-row" key={conflict.appointmentId}>
            <strong>{conflict.customerName}</strong>
            <span>{conflict.bookingReference} · {conflict.bookingStatus.replaceAll("_", " ")} · {dateTime(conflict.startsAt)} – {new Intl.DateTimeFormat("en-IN", { timeZone: "Asia/Kolkata", hour: "numeric", minute: "2-digit" }).format(new Date(conflict.endsAt))}</span>
            <small>{conflict.healerName ?? "Healer unassigned"}</small>
          </div>)}
          <button className="admin-button secondary" onClick={onOpenCalendar}>Open session calendar</button>
        </> : <p>No confirmed appointments overlap this holiday. You can approve it now.</p>}
      </div>}
    </article>;
  }

  return <section className="holiday-workspace">
    <div className="holiday-heading">
      <div><span className="admin-eyebrow">SCHEDULING & STAFF AVAILABILITY</span><h2>Holiday Management</h2><p>One source of truth for practice closures, weekly offs, healer leave and booking availability.</p></div>
      <button className="admin-button primary" onClick={startCreate}><Plus size={15}/> Add Holiday</button>
    </div>

    <div className="holiday-stat-grid">
      {[
        ["Total holidays", summary.totalHolidays, "mint"],
        ["Upcoming holidays", summary.upcomingHolidays, "blue"],
        ["Practice holidays", summary.practiceHolidays, "violet"],
        ["Healer holidays", summary.healerHolidays, "amber"],
        ["Pending requests", summary.pendingHolidayRequests, "rose"],
        ["Approved leave", summary.approvedLeaveRequests, "mint"],
      ].map(([label, count, tone]) => <article className={`holiday-stat ${tone}`} key={label as string}>
        <span>{label}</span><strong>{count}</strong>
      </article>)}
    </div>

    <div className="holiday-filter-panel">
      <label className="holiday-search"><Search size={15}/><input aria-label="Search holidays and healers" placeholder="Search holiday or healer name" value={filters.search} onChange={(event) => setFilters({ ...filters, search: event.target.value })}/></label>
      <label><span>Type</span><select value={filters.type} onChange={(event) => setFilters({ ...filters, type: event.target.value })}><option value="">All types</option>{holidayTypes.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</select></label>
      <label><span>Healer</span><select value={filters.healerId} onChange={(event) => setFilters({ ...filters, healerId: event.target.value })}><option value="">Practice and all healers</option>{healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label>
      <label><span>Approval</span><select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}><option value="">All statuses</option>{(["PENDING", "PENDING_REVIEW", "APPROVED", "REJECTED", "CANCELLED"] as const).map((status) => <option key={status} value={status}>{labelForType(status)}</option>)}</select></label>
      <label><span>Period</span><select value={filters.period} onChange={(event) => updatePeriodFilter(event.target.value)}><option value="">Any time</option><option value="UPCOMING">Upcoming</option><option value="PAST">Past</option></select></label>
      <label><span>From</span><input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, period: "", from: event.target.value })}/></label>
      <label><span>To</span><input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, period: "", to: event.target.value })}/></label>
      <button className="admin-button secondary" onClick={() => setFilters({ search: "", type: "", status: "", healerId: "", from: "", to: "", period: "" })}>Clear filters</button>
    </div>

    {notice && <p className="admin-notice" role="status">{notice}</p>}
    {error && <p className="admin-error" role="alert">{error}</p>}

    <div className="holiday-calendar-toolbar">
      <div className="holiday-range-nav">
        <button className="calendar-icon-button" onClick={() => adjustPeriod(-1)} aria-label="Previous period">‹</button>
        <strong>{rangeTitle}</strong>
        <button className="calendar-icon-button" onClick={() => adjustPeriod(1)} aria-label="Next period">›</button>
      </div>
      <div className="calendar-view-switch" role="group" aria-label="Holiday calendar view">
        {(["MONTH", "WEEK", "LIST"] as const).map((option) => <button key={option} className={view === option ? "active" : ""} onClick={() => setView(option)}>{option[0] + option.slice(1).toLowerCase()}</button>)}
      </div>
    </div>

    {loading && <p className="admin-muted">Loading holiday records…</p>}
    {!loading && view === "LIST" && <div className="holiday-list">{visibleHolidays.map((holiday) => renderHoliday(holiday))}{!visibleHolidays.length && <p className="holiday-empty">No holidays match these filters.</p>}</div>}
    {!loading && view !== "LIST" && <div className={`holiday-grid ${view === "WEEK" ? "week" : ""}`}>
      {calendarDays.map((date) => {
        const records = holidays.filter((holiday) => holidayAppliesOn(holiday, date));
        return <section className={`holiday-day ${date === todayInIndia() ? "today" : ""}`} key={date}>
          <header><span>{localDate(date, { weekday: "short" })}</span><strong>{localDate(date, { day: "numeric" })}</strong></header>
          <div>{records.map((holiday) => renderHoliday(holiday, date))}</div>
          {!records.length && <small className="holiday-day-empty">Available</small>}
        </section>;
      })}
    </div>}

    <div className="holiday-footnote"><FileClock size={15}/><span>All changes are audited in Asia/Kolkata. Existing confirmed bookings are never cancelled automatically.</span></div>

    {formOpen && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setFormOpen(false); }}>
      <section className="admin-modal holiday-modal" role="dialog" aria-modal="true" aria-labelledby="holiday-form-title">
        <header><h2 id="holiday-form-title">{editing ? "Edit holiday" : "Add holiday"}</h2><button className="admin-icon-btn" onClick={() => setFormOpen(false)} aria-label="Close"><X size={18}/></button></header>
        <form className="admin-form" onSubmit={(event) => void saveHoliday(event)}>
          <label>Holiday name<input required maxLength={160} value={draft.name} onChange={(event) => setDraft({ ...draft, name: event.target.value })}/></label>
          <div className="holiday-form-two">
            <label>Holiday type<select value={draft.type} onChange={(event) => setType(event.target.value as HolidayType)}>{holidayTypes.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</select></label>
            <label>Applicable to<select value={draft.scope} disabled={draft.type === "HEALER_LEAVE"} onChange={(event) => setDraft({ ...draft, scope: event.target.value as Draft["scope"] })}><option value="PRACTICE">Entire practice</option><option value="SELECTED_HEALERS">Selected healers</option></select></label>
          </div>
          {draft.scope === "SELECTED_HEALERS" && <fieldset className="holiday-healer-select"><legend>Healers</legend>{healers.map((healer) => <label key={healer.id}><input type="checkbox" checked={draft.healerIds.includes(healer.id)} onChange={(event) => setDraft({
            ...draft,
            healerIds: event.target.checked
              ? [...draft.healerIds, healer.id]
              : draft.healerIds.filter((id) => id !== healer.id),
          })}/>{healer.displayName}</label>)}</fieldset>}
          <div className="holiday-form-two">
            <label>Start date ({ "Asia/Kolkata" })<input type="date" required value={draft.startDate} onChange={(event) => setDraft({ ...draft, startDate: event.target.value })}/></label>
            <label>End date<input type="date" min={draft.startDate} value={draft.endDate} onChange={(event) => setDraft({ ...draft, endDate: event.target.value })}/></label>
          </div>
          {draft.type === "WEEKLY_OFF" && <label>Repeats every weekday<select required value={draft.recurrenceWeekday} onChange={(event) => setDraft({ ...draft, recurrenceWeekday: event.target.value })}>{weekdays.map((day, index) => <option key={day} value={index}>{day}</option>)}</select></label>}
          <div className="holiday-form-two">
            <label>Start time (optional)<input type="time" required={draft.type === "HALF_DAY_HOLIDAY"} value={draft.startTime} onChange={(event) => setDraft({ ...draft, startTime: event.target.value })}/></label>
            <label>End time (optional)<input type="time" required={draft.type === "HALF_DAY_HOLIDAY"} value={draft.endTime} onChange={(event) => setDraft({ ...draft, endTime: event.target.value })}/></label>
          </div>
          <label>Description / reason<textarea rows={3} maxLength={2000} value={draft.description} onChange={(event) => setDraft({ ...draft, description: event.target.value })}/></label>
          <label>Internal remarks<textarea rows={2} maxLength={2000} value={draft.internalRemarks} onChange={(event) => setDraft({ ...draft, internalRemarks: event.target.value })}/></label>
          <label className="calendar-consent"><input type="checkbox" checked={draft.notificationRequired} onChange={(event) => setDraft({ ...draft, notificationRequired: event.target.checked })}/> Notification required</label>
          {editing && <label>Reason for edit<input required maxLength={500} value={draft.changeReason} onChange={(event) => setDraft({ ...draft, changeReason: event.target.value })}/></label>}
          {error && <p className="admin-error" role="alert">{error}</p>}
          <div className="admin-form-actions"><button className="admin-button secondary" type="button" onClick={() => setFormOpen(false)}>Cancel</button><button className="admin-button primary" type="submit" disabled={saving}>{saving ? "Saving…" : editing ? "Save changes" : "Add holiday"}</button></div>
        </form>
      </section>
    </div>}
  </section>;
}
