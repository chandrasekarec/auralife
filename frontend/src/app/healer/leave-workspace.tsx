"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { CalendarDays, Check, Clock3 } from "lucide-react";
import { healerRequest } from "../../lib/api";
import { todayInIndia } from "../../lib/time";

type Holiday = {
  id: string;
  holidayId: string;
  name: string;
  type: string;
  scope: "PRACTICE" | "SELECTED_HEALERS";
  status: string;
  startDate: string;
  endDate: string | null;
  startTime: string | null;
  endTime: string | null;
  recurrenceWeekday: number | null;
  description: string | null;
  healers: Array<{ id: string; name: string }>;
  decisionReason: string | null;
};
type Availability = {
  weeklySchedule: Array<{
    weekday: number;
    startTime: string;
    endTime: string;
    timezone: string;
    effectiveFrom: string | null;
    effectiveTo: string | null;
  }>;
  availableDates: Array<{
    date: string;
    remainingCapacity: number;
    slots: Array<{ time: string; remainingCapacity: number }>;
  }>;
  blockedTimeSlots: Array<{ startsAt: string; endsAt: string }>;
};
type AvailabilityChangeHistory = {
  id: string;
  status: string;
  submittedAt: string | null;
  changeType: string;
  date: string | null;
  effectiveFrom: string | null;
  weekday: string | null;
  closeDate: string | null;
  dayOff: string | null;
  dailyCapacity: string | null;
  startTime: string | null;
  endTime: string | null;
  slotCount: number | null;
};

function shiftDate(date: string, days: number) {
  const value = new Date(`${date}T12:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

function formatBlockedTime(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    hour: "2-digit",
    minute: "2-digit",
  }).format(new Date(value));
}

function dateLabel(date: string, options: Intl.DateTimeFormatOptions = { weekday: "short", day: "numeric", month: "short" }) {
  return new Intl.DateTimeFormat("en-IN", { timeZone: "UTC", ...options })
    .format(new Date(`${date}T12:00:00Z`));
}

function applies(holiday: Holiday, date: string) {
  if (date < holiday.startDate || (holiday.endDate && date > holiday.endDate)) return false;
  return holiday.type !== "WEEKLY_OFF" || holiday.recurrenceWeekday === new Date(`${date}T12:00:00Z`).getUTCDay();
}

export function LeaveWorkspace() {
  const [holidays, setHolidays] = useState<Holiday[]>([]);
  const [availability, setAvailability] = useState<Availability>({
    weeklySchedule: [],
    availableDates: [],
    blockedTimeSlots: [],
  });
  const [todaySlots, setTodaySlots] = useState<Array<{ time: string; remainingCapacity: number }>>([]);
  const [changeRequests, setChangeRequests] = useState<AvailabilityChangeHistory[]>([]);
  const [month, setMonth] = useState(todayInIndia().slice(0, 7));
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [form, setForm] = useState({
    startDate: todayInIndia(),
    endDate: "",
    reason: "",
  });
  const [dateChange, setDateChange] = useState({
    date: todayInIndia(),
    closeDate: false,
    dailyCapacity: "1",
    timeSlots: "09:00",
  });
  const [weeklyChange, setWeeklyChange] = useState({
    weekday: "1",
    effectiveFrom: todayInIndia(),
    dayOff: false,
    startTime: "09:00",
    endTime: "17:00",
  });

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const from = `${month}-01`;
      const to = new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5, 7)), 0))
        .toISOString().slice(0, 10);
      const today = todayInIndia();
      const todayAvailabilityRequest = today.startsWith(month)
        ? Promise.resolve(null)
        : healerRequest<Availability>(`/healer/availability?from=${today}&to=${today}`);
      const [holidayRows, availabilityRows, requestRows, separateTodayAvailability] = await Promise.all([
        healerRequest<Holiday[]>("/healer/holidays"),
        healerRequest<Availability>(`/healer/availability?from=${from}&to=${to}`),
        healerRequest<AvailabilityChangeHistory[]>("/healer/availability/change-requests"),
        todayAvailabilityRequest,
      ]);
      setHolidays(holidayRows);
      setAvailability(availabilityRows);
      setChangeRequests(requestRows);
      const todayRows = separateTodayAvailability ?? availabilityRows;
      setTodaySlots(todayRows.availableDates.find((item) => item.date === today)?.slots ?? []);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Leave and holiday information could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [month]);

  useEffect(() => { void Promise.resolve().then(load); }, [load]);

  const calendarDays = useMemo(() => {
    const first = `${month}-01`;
    const last = new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5, 7)), 0))
      .toISOString().slice(0, 10);
    const firstDay = new Date(`${first}T12:00:00Z`).getUTCDay();
    const from = shiftDate(first, -((firstDay + 6) % 7));
    const lastDay = new Date(`${last}T12:00:00Z`).getUTCDay();
    const to = shiftDate(last, 6 - ((lastDay + 6) % 7));
    const days: string[] = [];
    for (let date = from; date <= to; date = shiftDate(date, 1)) days.push(date);
    return days;
  }, [month]);

  const approvedLeave = useMemo(
    () => holidays.filter((item) => item.type === "HEALER_LEAVE" && item.status === "APPROVED"),
    [holidays],
  );
  const practiceHolidays = useMemo(
    () => holidays.filter((item) => item.scope === "PRACTICE" && item.status === "APPROVED"),
    [holidays],
  );
  const weekdays = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      await healerRequest("/healer/leave-requests", {
        method: "POST",
        body: JSON.stringify({
          name: "Healer leave",
          type: "HEALER_LEAVE",
          scope: "SELECTED_HEALERS",
          startDate: form.startDate,
          endDate: form.endDate || null,
          startTime: null,
          endTime: null,
          recurrenceWeekday: null,
          description: form.reason.trim(),
          internalRemarks: null,
          notificationRequired: false,
          healerIds: [],
        }),
      });
      setNotice("Leave request submitted. Your current availability remains unchanged until an administrator approves it.");
      setForm({ startDate: todayInIndia(), endDate: "", reason: "" });
      await load();
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Leave request could not be submitted.");
    } finally {
      setSaving(false);
    }
  }

  async function submitAvailabilityChange(
    event: FormEvent<HTMLFormElement>,
    request: Record<string, unknown>,
  ) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      await healerRequest("/healer/availability/change-requests", {
        method: "POST",
        body: JSON.stringify(request),
      });
      setNotice("Availability change request submitted for administrator approval. Your current schedule remains unchanged until it is approved.");
      await load();
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Availability change request could not be submitted.");
    } finally {
      setSaving(false);
    }
  }

  function moveMonth(amount: number) {
    setMonth((current) => {
      const date = new Date(`${current}-15T12:00:00Z`);
      date.setUTCMonth(date.getUTCMonth() + amount);
      return date.toISOString().slice(0, 7);
    });
  }

  return <section className="leave-workspace">
    <div className="leave-columns">
      <section className="healer-panel">
        <h3>Request leave</h3>
        <p>Your request is private to you and the authorized practice administrators. Approved leave blocks your booking availability.</p>
        <form className="healer-form" onSubmit={(event) => void submit(event)}>
          <label>Start date<input type="date" required min={todayInIndia()} value={form.startDate} onChange={(event) => setForm({ ...form, startDate: event.target.value })}/></label>
          <label>End date<input type="date" min={form.startDate} value={form.endDate} onChange={(event) => setForm({ ...form, endDate: event.target.value })}/></label>
          <label>Reason<textarea required maxLength={2000} rows={4} value={form.reason} onChange={(event) => setForm({ ...form, reason: event.target.value })}/></label>
          {error && <p className="healer-error" role="alert">{error}</p>}
          {notice && <p className="healer-success" role="status">{notice}</p>}
          <button className="healer-button primary" type="submit" disabled={saving}>{saving ? "Submitting…" : "Submit leave request"}</button>
        </form>
      </section>

      <section className="healer-panel">
        <div className="leave-month-heading">
          <h3>My availability calendar</h3>
          <div><button className="healer-button secondary" onClick={() => moveMonth(-1)} aria-label="Previous month">‹</button><strong>{new Intl.DateTimeFormat("en-IN", { timeZone: "UTC", month: "long", year: "numeric" }).format(new Date(`${month}-15T12:00:00Z`))}</strong><button className="healer-button secondary" onClick={() => moveMonth(1)} aria-label="Next month">›</button></div>
        </div>
        <div className="leave-weekdays">{["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].map((day) => <span key={day}>{day}</span>)}</div>
        <div className="leave-calendar">
          {calendarDays.map((date) => {
            const dayHolidays = holidays.filter((item) => item.status === "APPROVED" && applies(item, date));
            const isCurrentMonth = date.startsWith(month);
            return <div className={`leave-calendar-day ${isCurrentMonth ? "" : "outside"} ${date === todayInIndia() ? "today" : ""}`} key={date}>
              <span>{dateLabel(date, { day: "numeric" })}</span>
              {dayHolidays.map((item) => <small className={item.scope === "PRACTICE" ? "practice" : "leave"} key={`${item.id}-${date}`} title={item.name}>
                {item.scope === "PRACTICE" ? <CalendarDays size={10}/> : <Check size={10}/>}
                {item.name}
              </small>)}
            </div>;
          })}
        </div>
        <div className="leave-legend"><span><i className="practice"/>Practice holiday</span><span><i className="leave"/>My approved leave</span></div>
      </section>
    </div>

    <section className="healer-panel availability-panel">
      <div className="healer-tools"><div><h3>Working hours and open slots</h3><p className="healer-muted">Availability is calculated by the booking engine and reflects existing bookings, reservations, and approved closures.</p></div><button className="healer-button secondary" onClick={() => void load()}>Refresh</button></div>
      {error && <p className="healer-error" role="alert">{error}</p>}
      <div className="availability-columns">
        <div><h4>Weekly working schedule</h4>
          {availability.weeklySchedule.length ? availability.weeklySchedule.map((item, index) => <article className="availability-row" key={`${item.weekday}-${item.startTime}-${index}`}>
            <strong>{weekdays[item.weekday] ?? "Scheduled"}</strong>
            <span>{item.startTime.slice(0, 5)}–{item.endTime.slice(0, 5)} <small>{item.timezone}</small></span>
          </article>) : <p className="healer-empty">No active weekly hours are configured for this date range.</p>}
          {todaySlots.length ? <p className="availability-today"><strong>Today&apos;s open slots:</strong> {todaySlots.map((slot) => slot.time.slice(0, 5)).join(", ")}</p> : <p className="availability-today"><strong>Today&apos;s open slots:</strong> none currently available</p>}
        </div>
        <div><h4>Available appointment slots · {new Intl.DateTimeFormat("en-IN", { timeZone: "UTC", month: "long", year: "numeric" }).format(new Date(`${month}-15T12:00:00Z`))}</h4>
          {availability.availableDates.length ? <div className="availability-open-dates">{availability.availableDates.map((item) => <article className="availability-row" key={item.date}>
            <strong>{dateLabel(item.date, { weekday: "short", day: "numeric", month: "short" })}</strong>
            <span>{item.slots.map((slot) => slot.time.slice(0, 5)).join(", ")}</span>
          </article>)}</div> : <p className="healer-empty">No available appointment slots in this month.</p>}
        </div>
      </div>
      <div className="availability-blocked"><h4>Blocked time slots</h4>
        {availability.blockedTimeSlots.length ? availability.blockedTimeSlots.map((item) => <article className="availability-row" key={`${item.startsAt}-${item.endsAt}`}>
          <strong>{dateLabel(item.startsAt.slice(0, 10), { weekday: "short", day: "numeric", month: "short" })}</strong>
          <span>{formatBlockedTime(item.startsAt)}–{formatBlockedTime(item.endsAt)}</span>
        </article>) : <p className="healer-muted">No blocked time slots in this month.</p>}
      </div>
    </section>

    <section className="availability-columns request-panels">
      <section className="healer-panel">
        <h3>Request a date-specific change</h3>
        <p>Request open slots or a closure for one date. Administrator approval is required before bookings change.</p>
        <form className="healer-form" onSubmit={(event) => void submitAvailabilityChange(event, {
          changeType: "DATE_SPECIFIC",
          date: dateChange.date,
          closeDate: dateChange.closeDate,
          dailyCapacity: Number(dateChange.dailyCapacity),
          timeSlots: dateChange.timeSlots.split(",").map((slot) => slot.trim()).filter(Boolean),
        })}>
          <label>Date<input type="date" min={todayInIndia()} required value={dateChange.date} onChange={(event) => setDateChange({ ...dateChange, date: event.target.value })}/></label>
          <label className="availability-checkbox"><input type="checkbox" checked={dateChange.closeDate} onChange={(event) => setDateChange({ ...dateChange, closeDate: event.target.checked })}/>Request to close this date</label>
          {!dateChange.closeDate && <>
            <label>Daily capacity<input type="number" min="1" max="100" required value={dateChange.dailyCapacity} onChange={(event) => setDateChange({ ...dateChange, dailyCapacity: event.target.value })}/></label>
            <label>Appointment times, comma-separated<input required placeholder="09:00, 10:00, 14:00" value={dateChange.timeSlots} onChange={(event) => setDateChange({ ...dateChange, timeSlots: event.target.value })}/></label>
          </>}
          <button className="healer-button primary" type="submit" disabled={saving}>{saving ? "Submitting…" : "Submit date change"}</button>
        </form>
      </section>

      <section className="healer-panel">
        <h3>Request a weekly schedule change</h3>
        <p>This replaces your recurring hours for the selected weekday from the effective date. Existing bookings must remain covered; bookable times still come from date-specific availability.</p>
        <form className="healer-form" onSubmit={(event) => void submitAvailabilityChange(event, {
          changeType: "WEEKLY_SCHEDULE",
          weekday: Number(weeklyChange.weekday),
          effectiveFrom: weeklyChange.effectiveFrom,
          dayOff: weeklyChange.dayOff,
          startTime: weeklyChange.startTime,
          endTime: weeklyChange.endTime,
        })}>
          <label>Weekday<select value={weeklyChange.weekday} onChange={(event) => setWeeklyChange({ ...weeklyChange, weekday: event.target.value })}>{weekdays.map((day, index) => <option value={index} key={day}>{day}</option>)}</select></label>
          <label>Effective from<input type="date" min={todayInIndia()} required value={weeklyChange.effectiveFrom} onChange={(event) => setWeeklyChange({ ...weeklyChange, effectiveFrom: event.target.value })}/></label>
          <label className="availability-checkbox"><input type="checkbox" checked={weeklyChange.dayOff} onChange={(event) => setWeeklyChange({ ...weeklyChange, dayOff: event.target.checked })}/>Request this weekday off</label>
          {!weeklyChange.dayOff && <div className="availability-time-fields">
            <label>Start time<input type="time" required value={weeklyChange.startTime} onChange={(event) => setWeeklyChange({ ...weeklyChange, startTime: event.target.value })}/></label>
            <label>End time<input type="time" required value={weeklyChange.endTime} onChange={(event) => setWeeklyChange({ ...weeklyChange, endTime: event.target.value })}/></label>
          </div>}
          <button className="healer-button primary" type="submit" disabled={saving}>{saving ? "Submitting…" : "Submit weekly change"}</button>
        </form>
      </section>
    </section>
    {(error || notice) && <div className={error ? "healer-error" : "healer-success"} role={error ? "alert" : "status"}>{error || notice}</div>}

    <section className="healer-panel">
      <h3>Availability change request history</h3>
      {changeRequests.length ? [...changeRequests].sort((a, b) => (b.submittedAt ?? "").localeCompare(a.submittedAt ?? "")).map((item) => {
        const detail = item.changeType === "DATE_SPECIFIC"
          ? `${item.closeDate === "true" ? "Close date" : `${item.slotCount ?? 0} date-specific slots · capacity ${item.dailyCapacity ?? "—"}`} · ${item.date ?? ""}`
          : `${item.dayOff === "true" ? "Weekday off" : `Weekly hours ${item.startTime?.slice(0, 5) ?? ""}–${item.endTime?.slice(0, 5) ?? ""}`} · ${weekdays[Number(item.weekday)] ?? "Weekday"} · from ${item.effectiveFrom ?? ""}`;
        return <article className="availability-row" key={item.id}>
          <div><strong>{detail}</strong><small>{item.submittedAt ? formatBlockedTime(item.submittedAt) : "Draft"}</small></div>
          <span className={`healer-pill ${item.status.toLowerCase()}`}>{item.status.replaceAll("_", " ")}</span>
        </article>;
      }) : <p className="healer-empty">No availability change requests yet.</p>}
    </section>

    {loading ? <p role="status">Loading leave history…</p> : <section className="healer-panel">
      <div className="healer-tools"><div><h3>Leave history and practice closures</h3><p className="healer-muted">Internal remarks and other healers’ leave reasons are not available here.</p></div><button className="healer-button secondary" onClick={() => void load()}>Refresh</button></div>
      {[...holidays].sort((a, b) => b.startDate.localeCompare(a.startDate)).map((item) => <article className="leave-history-row" key={item.id}>
        <div><strong>{item.name}</strong><small>{item.scope === "PRACTICE" ? "Practice closure" : "My leave request"} · {dateLabel(item.startDate, { day: "numeric", month: "short", year: "numeric" })}{item.endDate && item.endDate !== item.startDate ? ` – ${dateLabel(item.endDate, { day: "numeric", month: "short", year: "numeric" })}` : ""}{item.startTime && item.endTime ? ` · ${item.startTime.slice(0, 5)}–${item.endTime.slice(0, 5)}` : ""}</small>
          {item.description && <small>{item.description}</small>}
          {item.decisionReason && <small>Admin decision: {item.decisionReason}</small>}
        </div>
        <span className={`healer-pill ${item.status.toLowerCase()}`}>{item.status.replaceAll("_", " ")}</span>
      </article>)}
      {!holidays.length && <p className="healer-empty">No leave requests or practice holidays found.</p>}
      {!approvedLeave.length && !practiceHolidays.length && <p className="healer-muted"><Clock3 size={13}/> No approved closures are currently affecting your schedule.</p>}
    </section>}

    <style jsx>{`
      .leave-workspace{display:grid;gap:16px}
      .leave-columns{display:grid;grid-template-columns:minmax(260px,.75fr) minmax(0,1.25fr);gap:16px}
      .leave-workspace .healer-panel>p{color:#71827b;font-size:12px;line-height:1.55}
      .leave-month-heading,.leave-month-heading>div{display:flex;align-items:center;justify-content:space-between;gap:10px}
      .leave-month-heading>div strong{min-width:120px;text-align:center;color:#315b49;font-size:13px}
      .leave-month-heading .healer-button{padding:5px 10px}
      .leave-weekdays,.leave-calendar{display:grid;grid-template-columns:repeat(7,minmax(0,1fr))}
      .leave-weekdays{margin:12px 0 5px;text-align:center;color:#829088;font-size:10px}
      .leave-calendar{border-top:1px solid #e8efeb;border-left:1px solid #e8efeb}
      .leave-calendar-day{min-height:75px;overflow:hidden;padding:5px;border-right:1px solid #e8efeb;border-bottom:1px solid #e8efeb;background:#fff}
      .leave-calendar-day>span{display:block;margin-bottom:4px;color:#51665a;font-size:10px}
      .leave-calendar-day.outside{background:#f8faf8}.leave-calendar-day.outside>span{color:#b4beb8}
      .leave-calendar-day.today>span{color:#19714f;font-weight:800}
      .leave-calendar-day small{display:flex;align-items:center;gap:3px;overflow:hidden;margin-top:3px;padding:3px;border-radius:4px;font-size:8px;text-overflow:ellipsis;white-space:nowrap}
      .leave-calendar-day small.practice,.leave-legend i.practice{background:#e8f1e9;color:#477451}
      .leave-calendar-day small.leave,.leave-legend i.leave{background:#f0ecf7;color:#74618e}
      .leave-history-row{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:12px 0;border-top:1px solid #edf1ef}
      .leave-history-row strong,.leave-history-row small{display:block}.leave-history-row small{margin-top:5px;color:#71827b;font-size:11px}
      .leave-legend{display:flex;flex-wrap:wrap;gap:14px;margin-top:12px;color:#6b7e75;font-size:10px}
      .leave-legend span{display:flex;align-items:center;gap:5px}.leave-legend i{width:9px;height:9px;border-radius:3px}
      .availability-columns{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:20px}
      .availability-panel h4{margin:12px 0 8px;color:#405b4d;font-size:12px}
      .availability-row{display:flex;align-items:flex-start;justify-content:space-between;gap:12px;padding:9px 0;border-top:1px solid #edf1ef;font-size:11px}
      .availability-row strong{color:#405b4d}.availability-row span{color:#6b7e75;text-align:right}
      .availability-row small{color:#91a098}.availability-open-dates{max-height:300px;overflow:auto}
      .availability-today{margin:10px 0 0;padding:9px;border-radius:8px;background:#eff7f1;color:#55715f;font-size:11px}
      .availability-blocked{margin-top:14px;padding-top:8px;border-top:1px solid #e8efeb}
      .request-panels>section{min-width:0}
      .request-panels>section>p{color:#71827b;font-size:12px;line-height:1.55}
      .availability-checkbox{display:flex!important;align-items:center;gap:8px}
      .availability-checkbox input{width:auto!important}
      .availability-time-fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
      .availability-row small{display:block;margin-top:3px;color:#91a098;font-size:10px}
      @media(max-width:650px){.availability-columns{grid-template-columns:minmax(0,1fr)}}
      @media(max-width:850px){.leave-columns{grid-template-columns:minmax(0,1fr)}}
      @media(max-width:520px){.leave-calendar-day{min-height:58px;padding:3px}.leave-calendar-day small{font-size:7px}.leave-history-row{align-items:flex-start}}
    `}</style>
  </section>;
}
