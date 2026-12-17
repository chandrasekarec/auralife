"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import {
  ArrowLeft, ArrowRight, CalendarDays, Check, Clock3, Filter,
  MapPin, Plus, Search, Users, X,
} from "lucide-react";
import {
  adminRequest,
  type AdminCalendarBlock,
  type AdminCalendarEvent,
  type AdminCalendarResponse,
  type AdminDailyAvailability,
  type AdminHealer,
  type AdminProgram,
  type AvailableDate,
} from "../../lib/api";
import {
  dateTimeLocalToIndiaIso,
  formatDateTimeInIndia,
  todayInIndia,
} from "../../lib/time";

type CalendarView = "day" | "week" | "month" | "agenda";
type CalendarItem =
  | { kind: "booking"; value: AdminCalendarEvent }
  | { kind: "block"; value: AdminCalendarBlock };
type ScheduleAction = "CONFIRMED" | "RESCHEDULED";

const INDIA_ZONE = "Asia/Kolkata";
const SCHEDULED_STATUSES = new Set(["CONFIRMED", "RESCHEDULED"]);
const CANCELLED_STATUSES = new Set(["CANCELLED", "REJECTED"]);
const BOOKING_STATUSES = ["PENDING", "CONFIRMED", "RESCHEDULED", "COMPLETED", "CANCELLED", "REJECTED"];
const SESSION_STATUSES = ["SCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "CANCELLED", "NOT_SCHEDULED"];

function shiftDate(value: string, days: number) {
  const date = new Date(`${value}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function startOfWeek(value: string) {
  const day = new Date(`${value}T12:00:00Z`).getUTCDay();
  return shiftDate(value, -((day + 6) % 7));
}

function rangeFor(view: CalendarView, selectedDate: string) {
  if (view === "day") return { from: selectedDate, to: selectedDate };
  if (view === "week") {
    const from = startOfWeek(selectedDate);
    return { from, to: shiftDate(from, 6) };
  }
  if (view === "month") {
    const first = `${selectedDate.slice(0, 7)}-01`;
    const monthEnd = new Date(Date.UTC(
      Number(selectedDate.slice(0, 4)),
      Number(selectedDate.slice(5, 7)),
      0,
    )).toISOString().slice(0, 10);
    const from = startOfWeek(first);
    return { from, to: shiftDate(startOfWeek(monthEnd), 6) };
  }
  const from = startOfWeek(selectedDate);
  return { from, to: shiftDate(from, 6) };
}

function visibleDays(from: string, to: string) {
  const days: string[] = [];
  for (let day = from; day <= to; day = shiftDate(day, 1)) days.push(day);
  return days;
}

function eventDate(event: AdminCalendarEvent) {
  return (event.scheduledStartAt ?? event.requestedStartAt).slice(0, 10);
}

function eventStart(event: AdminCalendarEvent) {
  return event.scheduledStartAt ?? event.requestedStartAt;
}

function localTime(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: INDIA_ZONE,
    hour: "2-digit",
    minute: "2-digit",
    hour12: true,
  }).format(new Date(value));
}

function currentIndiaTime() {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: INDIA_ZONE,
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date());
  const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  return `${values.hour}:${values.minute}`;
}

function readableDate(value: string, options?: Intl.DateTimeFormatOptions) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: INDIA_ZONE,
    ...(options ?? { weekday: "long", day: "numeric", month: "long", year: "numeric" }),
  }).format(new Date(`${value}T12:00:00+05:30`));
}

function weekdayName(date: string) {
  return new Intl.DateTimeFormat("en-IN", {
    weekday: "long",
    timeZone: "UTC",
  }).format(new Date(`${date}T12:00:00Z`));
}

function titleForRange(view: CalendarView, selectedDate: string, from: string, to: string) {
  if (view === "day") return readableDate(selectedDate);
  if (view === "month") return readableDate(selectedDate, { month: "long", year: "numeric" });
  if (from.slice(0, 7) === to.slice(0, 7)) {
    return `${readableDate(from, { day: "numeric", month: "short" })} – ${readableDate(to, { day: "numeric", month: "short", year: "numeric" })}`;
  }
  return `${readableDate(from, { day: "numeric", month: "short", year: "numeric" })} – ${readableDate(to, { day: "numeric", month: "short", year: "numeric" })}`;
}

function isTrial(event: AdminCalendarEvent) {
  return event.bookingType === "FREE_SAMPLE" || event.bookingType === "THURSDAY_CAMP";
}

function eventTone(event: AdminCalendarEvent) {
  if (CANCELLED_STATUSES.has(event.bookingStatus)) return "cancelled";
  if (event.bookingStatus === "PENDING") return "pending";
  return isTrial(event) ? "trial" : "confirmed";
}

function eventLabel(event: AdminCalendarEvent) {
  if (event.bookingStatus === "PENDING") return "Pending request";
  if (event.bookingStatus === "RESCHEDULED") return "Rescheduled";
  if (event.bookingStatus === "COMPLETED") return "Completed";
  if (CANCELLED_STATUSES.has(event.bookingStatus)) return event.bookingStatus === "CANCELLED" ? "Cancelled" : "Rejected";
  return isTrial(event) ? "Free trial" : "Confirmed";
}

function searchText(event: AdminCalendarEvent) {
  return [
    event.customerName, event.bookingReference, event.programName, event.healerName,
    event.caseReference, event.caseName, event.caseId,
  ].filter(Boolean).join(" ").toLowerCase();
}

function overlaps(start: number, end: number, otherStart: string, otherEnd: string | null, durationMinutes: number | null) {
  const otherStartTime = new Date(otherStart).getTime();
  const otherEndTime = otherEnd
    ? new Date(otherEnd).getTime()
    : otherStartTime + (durationMinutes ?? 60) * 60_000;
  return start < otherEndTime && end > otherStartTime;
}

export function CalendarPanel({
  healers,
  programs,
  refreshCounter,
  mutate,
  onRefresh,
  onCreateTrial,
}: {
  healers: AdminHealer[];
  programs: AdminProgram[];
  refreshCounter: number;
  mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean>;
  onRefresh: () => void;
  onCreateTrial: () => void;
}) {
  const [view, setView] = useState<CalendarView>("week");
  const [selectedDate, setSelectedDate] = useState(todayInIndia());
  const [data, setData] = useState<AdminCalendarResponse | null>(null);
  const [loadedRangeKey, setLoadedRangeKey] = useState("");
  const [failedRangeKey, setFailedRangeKey] = useState("");
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [healerFilter, setHealerFilter] = useState("");
  const [customerFilter, setCustomerFilter] = useState("");
  const [caseFilter, setCaseFilter] = useState("");
  const [bookingTypeFilter, setBookingTypeFilter] = useState("");
  const [formatFilter, setFormatFilter] = useState("");
  const [bookingStatusFilter, setBookingStatusFilter] = useState("");
  const [sessionStatusFilter, setSessionStatusFilter] = useState("");
  const [showCancelled, setShowCancelled] = useState(false);
  const [selected, setSelected] = useState<CalendarItem | null>(null);
  const [scheduleTarget, setScheduleTarget] = useState<AdminCalendarEvent | null>(null);
  const [scheduleAction, setScheduleAction] = useState<ScheduleAction>("CONFIRMED");
  const [scheduleHealer, setScheduleHealer] = useState("");
  const [scheduleDate, setScheduleDate] = useState("");
  const [scheduleSlot, setScheduleSlot] = useState("");
  const [scheduleReason, setScheduleReason] = useState("");
  const [availableSlots, setAvailableSlots] = useState<string[]>([]);
  const [loadedSlotKey, setLoadedSlotKey] = useState("");
  const [failedSlotKey, setFailedSlotKey] = useState("");
  const [slotError, setSlotError] = useState("");
  const [blockOpen, setBlockOpen] = useState(false);
  const [blockHealer, setBlockHealer] = useState(healers[0]?.id ?? "");
  const [blockStart, setBlockStart] = useState("");
  const [blockEnd, setBlockEnd] = useState("");
  const [blockReason, setBlockReason] = useState("");
  const [blockError, setBlockError] = useState("");
  const [bookingOpen, setBookingOpen] = useState(false);
  const [bookingName, setBookingName] = useState("");
  const [bookingPhone, setBookingPhone] = useState("");
  const [bookingEmail, setBookingEmail] = useState("");
  const [bookingProgram, setBookingProgram] = useState("");
  const [bookingFormat, setBookingFormat] = useState("ONLINE");
  const [bookingHealer, setBookingHealer] = useState(healers[0]?.id ?? "");
  const [bookingDate, setBookingDate] = useState(todayInIndia());
  const [bookingSlot, setBookingSlot] = useState("");
  const [bookingSlots, setBookingSlots] = useState<AvailableDate["slots"]>([]);
  const [loadedBookingSlotKey, setLoadedBookingSlotKey] = useState("");
  const [failedBookingSlotKey, setFailedBookingSlotKey] = useState("");
  const [bookingSlotError, setBookingSlotError] = useState("");
  const [bookingPrivacyConsent, setBookingPrivacyConsent] = useState(false);
  const [bookingWellnessConsent, setBookingWellnessConsent] = useState(false);
  const [bookingEmailOptIn, setBookingEmailOptIn] = useState(false);
  const [bookingWhatsappOptIn, setBookingWhatsappOptIn] = useState(false);
  const [bookingPhotoUrl, setBookingPhotoUrl] = useState("");
  const [bookingIdempotencyKey, setBookingIdempotencyKey] = useState("");
  const [bookingSubmitting, setBookingSubmitting] = useState(false);
  const [bookingError, setBookingError] = useState("");
  const [bookingNotice, setBookingNotice] = useState("");

  const range = useMemo(() => rangeFor(view, selectedDate), [view, selectedDate]);
  const rangeKey = `${range.from}:${range.to}:${refreshCounter}`;
  const loading = loadedRangeKey !== rangeKey && failedRangeKey !== rangeKey;
  const rangeError = failedRangeKey === rangeKey ? error : "";
  const slotKey = scheduleTarget && scheduleHealer && scheduleDate
    ? `${scheduleTarget.id}:${scheduleHealer}:${scheduleDate}`
    : "";
  const slotLoading = Boolean(slotKey && loadedSlotKey !== slotKey && failedSlotKey !== slotKey);
  const currentSlotError = failedSlotKey === slotKey ? slotError : "";
  const bookingSlotKey = bookingOpen && bookingHealer && bookingDate
    ? `${bookingHealer}:${bookingDate}`
    : "";
  const bookingSlotsLoading = Boolean(
    bookingSlotKey && loadedBookingSlotKey !== bookingSlotKey && failedBookingSlotKey !== bookingSlotKey,
  );
  const currentBookingSlotError = failedBookingSlotKey === bookingSlotKey ? bookingSlotError : "";

  useEffect(() => {
    let active = true;
    adminRequest<AdminCalendarResponse>(`/admin/calendar?from=${range.from}&to=${range.to}`)
      .then((response) => {
        if (active) {
          setData(response);
          setLoadedRangeKey(rangeKey);
          setFailedRangeKey("");
          setError("");
        }
      })
      .catch((loadError: unknown) => {
        if (active) {
          setFailedRangeKey(rangeKey);
          setError(loadError instanceof Error ? loadError.message : "The calendar could not be loaded.");
        }
      });
    return () => { active = false; };
  }, [range.from, range.to, rangeKey]);

  useEffect(() => {
    if (!scheduleTarget || !scheduleHealer || !scheduleDate) {
      return;
    }
    let active = true;
    adminRequest<string[]>(
      `/admin/calendar/slots?appointmentId=${scheduleTarget.id}&healerId=${scheduleHealer}&date=${scheduleDate}`,
    )
      .then((slots) => {
        if (!active) return;
        setAvailableSlots(slots);
        setLoadedSlotKey(slotKey);
        setFailedSlotKey("");
        setSlotError("");
        setScheduleSlot((current) => slots.includes(current) ? current : slots[0] ?? "");
        if (!slots.length) setSlotError("No available slots are configured for this healer on that date.");
      })
      .catch((loadError: unknown) => {
        if (!active) return;
        setAvailableSlots([]);
        setFailedSlotKey(slotKey);
        setSlotError(loadError instanceof Error ? loadError.message : "Availability could not be loaded.");
      });
    return () => { active = false; };
  }, [scheduleTarget, scheduleHealer, scheduleDate, slotKey]);

  useEffect(() => {
    if (!bookingOpen || !bookingHealer || !bookingDate) return;
    let active = true;
    adminRequest<AvailableDate[]>(
      `/appointments/availability?healerId=${bookingHealer}&from=${bookingDate}&to=${bookingDate}`,
    )
      .then((dates) => {
        if (!active) return;
        let slots = (dates.find((item) => item.date === bookingDate)?.slots ?? [])
          .filter((slot) => slot.remainingCapacity > 0);
        if (bookingDate === todayInIndia()) {
          slots = slots.filter((slot) => slot.time.slice(0, 5) > currentIndiaTime());
        }
        setBookingSlots(slots);
        setLoadedBookingSlotKey(bookingSlotKey);
        setFailedBookingSlotKey("");
        setBookingSlotError("");
        setBookingSlot((current) => slots.some((slot) => slot.time === current)
          ? current
          : slots[0]?.time ?? "");
      })
      .catch((loadError: unknown) => {
        if (!active) return;
        setBookingSlots([]);
        setFailedBookingSlotKey(bookingSlotKey);
        setBookingSlotError(loadError instanceof Error ? loadError.message : "Available slots could not be loaded.");
      });
    return () => { active = false; };
  }, [bookingOpen, bookingHealer, bookingDate, bookingSlotKey]);

  const events = useMemo(() => data?.events ?? [], [data?.events]);
  const blocks = useMemo(() => data?.blocks ?? [], [data?.blocks]);
  const holidayEvents = useMemo(() => (data?.holidays ?? []).filter((holiday) =>
    !healerFilter || holiday.scope === "PRACTICE" || holiday.healerId === healerFilter,
  ), [data?.holidays, healerFilter]);
  const filteredEvents = useMemo(() => {
    const query = search.trim().toLowerCase();
    return events.filter((event) => {
      if (!showCancelled && !bookingStatusFilter && CANCELLED_STATUSES.has(event.bookingStatus)) return false;
      if (healerFilter && event.healerId !== healerFilter) return false;
      if (customerFilter && event.customerId !== customerFilter) return false;
      if (caseFilter && event.caseId !== caseFilter) return false;
      if (bookingTypeFilter && (bookingTypeFilter === "TRIAL") !== isTrial(event)) return false;
      if (formatFilter && event.sessionType !== formatFilter) return false;
      if (bookingStatusFilter && event.bookingStatus !== bookingStatusFilter) return false;
      if (sessionStatusFilter && (event.sessionStatus ?? "NOT_SCHEDULED") !== sessionStatusFilter) return false;
      if (query && !searchText(event).includes(query)) return false;
      return true;
    });
  }, [
    events, search, healerFilter, customerFilter, caseFilter, bookingTypeFilter,
    formatFilter, bookingStatusFilter, sessionStatusFilter, showCancelled,
  ]);
  const visibleBlocks = useMemo(() => blocks.filter((block) =>
    !healerFilter || block.healerId === healerFilter), [blocks, healerFilter]);
  const days = useMemo(() => visibleDays(range.from, range.to), [range.from, range.to]);
  const customerOptions = useMemo(() => [...new Map(events.map((event) => [
    event.customerId, event.customerName,
  ])).entries()].sort((a, b) => a[1].localeCompare(b[1])), [events]);
  const caseOptions = useMemo(() => [...new Map(events.filter((event) => event.caseId).map((event) => [
    event.caseId as string, event.caseReference || event.caseName || "Case",
  ])).entries()].sort((a, b) => a[1].localeCompare(b[1])), [events]);
  const hasFilters = Boolean(search || healerFilter || customerFilter || caseFilter || bookingTypeFilter
    || formatFilter || bookingStatusFilter || sessionStatusFilter || showCancelled);

  function clearFilters() {
    setSearch("");
    setHealerFilter("");
    setCustomerFilter("");
    setCaseFilter("");
    setBookingTypeFilter("");
    setFormatFilter("");
    setBookingStatusFilter("");
    setSessionStatusFilter("");
    setShowCancelled(false);
  }

  function navigateDate(direction: number) {
    const amount = view === "day" ? 1 : view === "week" || view === "agenda" ? 7 : 0;
    if (amount) {
      setSelectedDate((current) => shiftDate(current, direction * amount));
      return;
    }
    const date = new Date(`${selectedDate}T12:00:00Z`);
    const dayOfMonth = date.getUTCDate();
    date.setUTCDate(1);
    date.setUTCMonth(date.getUTCMonth() + direction);
    const lastDay = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0)).getUTCDate();
    date.setUTCDate(Math.min(dayOfMonth, lastDay));
    setSelectedDate(`${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, "0")}-${String(date.getUTCDate()).padStart(2, "0")}`);
  }

  function showScheduleDialog(event: AdminCalendarEvent, action: ScheduleAction) {
    const initial = event.scheduledStartAt ?? event.requestedStartAt;
    setLoadedSlotKey("");
    setFailedSlotKey("");
    setSlotError("");
    setScheduleTarget(event);
    setScheduleAction(action);
    setScheduleHealer(event.healerId ?? healers[0]?.id ?? "");
    setScheduleDate(initial.slice(0, 10));
    setScheduleSlot(initial.slice(11, 16));
    setScheduleReason("");
    setSlotError("");
  }

  function openBookingForm() {
    const activePrograms = programs.filter((program) => program.active && program.published);
    setBookingProgram(activePrograms[0]?.slug ?? "");
    setBookingFormat(activePrograms[0]?.sessionTypes[0] ?? "ONLINE");
    setBookingHealer(healers[0]?.id ?? "");
    setBookingDate(todayInIndia());
    setBookingSlot("");
    setBookingSlots([]);
    setLoadedBookingSlotKey("");
    setFailedBookingSlotKey("");
    setBookingSlotError("");
    setBookingError("");
    setBookingNotice("");
    setBookingPrivacyConsent(false);
    setBookingWellnessConsent(false);
    setBookingEmailOptIn(false);
    setBookingWhatsappOptIn(false);
    setBookingPhotoUrl("");
    setBookingIdempotencyKey(crypto.randomUUID());
    setBookingOpen(true);
  }

  const selectableSlots = useMemo(() => {
    if (!scheduleTarget || !scheduleHealer || !scheduleDate || slotLoading) return [];
    return availableSlots.filter((slot) => {
      const localSlot = `${scheduleDate}T${slot.slice(0, 5)}`;
      let start: number;
      try {
        start = new Date(dateTimeLocalToIndiaIso(localSlot)).getTime();
      } catch {
        return false;
      }
      const end = start + (scheduleTarget.durationMinutes ?? 60) * 60_000;
      const conflicts = events.some((event) =>
        event.id !== scheduleTarget.id
        && event.healerId === scheduleHealer
        && SCHEDULED_STATUSES.has(event.bookingStatus)
        && overlaps(start, end, eventStart(event), event.scheduledEndAt, event.durationMinutes),
      );
      const blocked = blocks.some((block) =>
        block.healerId === scheduleHealer
        && start < new Date(block.endsAt).getTime()
        && end > new Date(block.startsAt).getTime(),
      );
      return !conflicts && !blocked;
    });
  }, [availableSlots, scheduleTarget, scheduleHealer, scheduleDate, events, blocks, slotLoading]);

  async function saveSchedule(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!scheduleTarget || !scheduleHealer || !scheduleSlot) {
      setSlotError("Choose an active healer and an available slot.");
      return;
    }
    if (scheduleAction === "RESCHEDULED" && !scheduleReason.trim()) {
      setSlotError("Add a reason for this reschedule.");
      return;
    }
    setSlotError("");
    try {
      const scheduledStartAt = dateTimeLocalToIndiaIso(`${scheduleDate}T${scheduleSlot.slice(0, 5)}`);
      const saved = await mutate(`/admin/appointments/${scheduleTarget.id}/status`, "PATCH", {
        status: scheduleAction,
        healerId: scheduleHealer,
        scheduledStartAt,
        ...(scheduleAction === "RESCHEDULED" ? { reason: scheduleReason.trim() } : {}),
      }, scheduleAction === "CONFIRMED" ? "Booking confirmed and scheduled." : "Appointment rescheduled.");
      if (saved) {
        setScheduleTarget(null);
        setSelected(null);
      }
    } catch (saveError) {
      setSlotError(saveError instanceof Error ? saveError.message : "The appointment could not be scheduled.");
    }
  }

  async function saveBlock(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBlockError("");
    try {
      const saved = await mutate("/admin/calendar/blocks", "POST", {
        healerId: blockHealer,
        startsAt: dateTimeLocalToIndiaIso(blockStart),
        endsAt: dateTimeLocalToIndiaIso(blockEnd),
        reason: blockReason.trim(),
      }, "Availability block created.");
      if (saved) {
        setBlockOpen(false);
        setBlockReason("");
      }
    } catch (saveError) {
      setBlockError(saveError instanceof Error ? saveError.message : "The time could not be blocked.");
    }
  }

  async function createBooking(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBookingError("");
    const program = programs.find((item) => item.slug === bookingProgram && item.active && item.published);
    if (!program || !bookingHealer || !bookingSlot) {
      setBookingError("Choose a published program, healer, date and available slot.");
      return;
    }
    if (!bookingPrivacyConsent || !bookingWellnessConsent) {
      setBookingError("Record the customer's acceptance of both required consent statements.");
      return;
    }
    if (bookingFormat === "DISTANCE" && !bookingPhotoUrl.trim()) {
      setBookingError("A client photo URL is required for Distance Healing.");
      return;
    }
    setBookingSubmitting(true);
    try {
      const requestedStartAt = dateTimeLocalToIndiaIso(`${bookingDate}T${bookingSlot.slice(0, 5)}`);
      const result = await adminRequest<{ bookingReference: string }>("/admin/calendar/bookings", {
        method: "POST",
        headers: { "Idempotency-Key": bookingIdempotencyKey },
        body: JSON.stringify({
          fullName: bookingName.trim(),
          phoneE164: bookingPhone.trim(),
          email: bookingEmail.trim() || null,
          city: null,
          country: null,
          programSlug: bookingProgram,
          requestedStartAt,
          timezone: INDIA_ZONE,
          sessionType: bookingFormat,
          privacyConsentAccepted: bookingPrivacyConsent,
          wellnessDisclaimerAccepted: bookingWellnessConsent,
          emailNotificationsConsentAccepted: bookingEmailOptIn,
          whatsappNotificationsConsentAccepted: bookingWhatsappOptIn,
          healerId: bookingHealer,
          healingPurpose: null,
          preferredTimeSlot: bookingSlot,
          clientPhotoUrl: bookingPhotoUrl.trim() || null,
          wellnessCategoryId: null,
          wellnessSubcategoryId: null,
          wellnessProgramId: null,
        }),
      });
      setBookingNotice(`Pending booking request created · ${result.bookingReference}`);
      setBookingOpen(false);
      setSelectedDate(bookingDate);
      onRefresh();
    } catch (saveError) {
      setBookingError(saveError instanceof Error ? saveError.message : "The booking request could not be created.");
    } finally {
      setBookingSubmitting(false);
    }
  }

  async function removeBlock(block: AdminCalendarBlock) {
    if (!window.confirm(`Unblock ${block.healerName}'s time on ${formatDateTimeInIndia(block.startsAt)}?`)) return;
    await mutate(`/admin/calendar/blocks/${block.id}`, "DELETE", undefined, "Availability block removed.");
    setSelected(null);
  }

  function itemForDay(date: string): CalendarItem[] {
    const bookingItems = filteredEvents
      .filter((event) => eventDate(event) === date)
      .map((value): CalendarItem => ({ kind: "booking", value }));
    const blockItems = visibleBlocks
      .filter((block) => block.startsAt.slice(0, 10) === date)
      .map((value): CalendarItem => ({ kind: "block", value }));
    return [...bookingItems, ...blockItems].sort((a, b) => {
      const aStart = a.kind === "booking" ? eventStart(a.value) : a.value.startsAt;
      const bStart = b.kind === "booking" ? eventStart(b.value) : b.value.startsAt;
      return aStart.localeCompare(bStart);
    });
  }

  function renderItem(item: CalendarItem) {
    if (item.kind === "block") {
      const block = item.value;
      return <button className="calendar-event block" key={`block-${block.id}`} onClick={() => setSelected(item)}>
        <span className="calendar-event-time">{localTime(block.startsAt)} – {localTime(block.endsAt)}</span>
        <strong>Blocked · {block.healerName}</strong>
        <small>{block.reason || "Unavailable"}</small>
      </button>;
    }
    const appointment = item.value;
    return <button
      className={`calendar-event ${eventTone(appointment)}`}
      key={appointment.id}
      onClick={() => setSelected(item)}
      aria-label={`${appointment.customerName}, ${eventLabel(appointment)}, ${formatDateTimeInIndia(eventStart(appointment))}`}
    >
      <span className="calendar-event-time">{localTime(eventStart(appointment))}</span>
      <strong>{appointment.customerName}</strong>
      <small>{appointment.caseReference || appointment.bookingReference} · {appointment.sessionType.replaceAll("_", " ")} · {appointment.healerName || "Unassigned"} · {eventLabel(appointment)}</small>
    </button>;
  }

  function renderDateList(date: string) {
    const items = itemForDay(date);
    const holidaysOnDate = holidayEvents.filter((holiday) => holiday.date === date);
    return <section className="calendar-day-list" key={date}>
      <h3><span>{readableDate(date, { weekday: "short" })}</span><strong>{readableDate(date, { day: "numeric" })}</strong><small>{items.length + holidaysOnDate.length} {items.length + holidaysOnDate.length === 1 ? "event" : "events"}</small></h3>
      <div className="calendar-day-events">
        {holidaysOnDate.map(renderHoliday)}
        {items.map(renderItem)}
        {!items.length && !holidaysOnDate.length && <span className="calendar-empty-day">No appointments</span>}
      </div>
    </section>;
  }

  function renderHoliday(holiday: AdminCalendarResponse["holidays"][number]) {
    const timing = holiday.startTime && holiday.endTime
      ? `${holiday.startTime.slice(0, 5)}–${holiday.endTime.slice(0, 5)}`
      : "All day";
    const title = holiday.scope === "PRACTICE"
      ? holiday.name
      : `${holiday.name} · ${holiday.healerName ?? "Healer"}`;
    return <article className={`calendar-holiday-event ${holiday.type.toLowerCase()}`} key={`${holiday.id}-${holiday.date}-${holiday.healerId ?? "practice"}`}>
      <span>{timing}</span><strong>{title}</strong><small>{holiday.type.replaceAll("_", " ")}</small>
    </article>;
  }

  function renderCalendar() {
    if (view === "day" || view === "agenda") return <div className="calendar-agenda">{days.map(renderDateList)}</div>;
    if (view === "week") return <div className="calendar-week-grid">
      {days.map((day) => <section className={`calendar-week-day ${day === todayInIndia() ? "today" : ""}`} key={day}>
        <button className="calendar-day-heading" onClick={() => { setSelectedDate(day); setView("day"); }}>
          <span>{readableDate(day, { weekday: "short" })}</span><strong>{readableDate(day, { day: "numeric" })}</strong>
        </button>
        <div className="calendar-week-events">
          {holidayEvents.filter((holiday) => holiday.date === day).map(renderHoliday)}
          {itemForDay(day).map(renderItem)}
          {!itemForDay(day).length && !holidayEvents.some((holiday) => holiday.date === day) && <span className="calendar-empty-day">No bookings</span>}
        </div>
      </section>)}
    </div>;
    const monthRange = rangeFor("month", selectedDate);
    const monthDays = visibleDays(monthRange.from, monthRange.to);
    const activeMonth = selectedDate.slice(0, 7);
    return <div className="calendar-month">
      <div className="calendar-month-head">{["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].map((day) => <span key={day}>{day}</span>)}</div>
      <div className="calendar-month-grid">{monthDays.map((day) => {
        const items = itemForDay(day);
        return <section className={`calendar-month-cell ${day.slice(0, 7) !== activeMonth ? "outside" : ""} ${day === todayInIndia() ? "today" : ""}`} key={day}>
          <button className="calendar-month-date" onClick={() => { setSelectedDate(day); setView("day"); }}>{readableDate(day, { day: "numeric" })}</button>
          <div className="calendar-month-events">
            {holidayEvents.filter((holiday) => holiday.date === day).map(renderHoliday)}
            {items.slice(0, 3).map(renderItem)}
            {items.length > 3 && <span className="calendar-more">+{items.length - 3} more</span>}
          </div>
        </section>;
      })}</div>
    </div>;
  }

  const stats = data?.stats;
  return <section className="calendar-workspace">
    <div className="calendar-stat-grid">
      {[
        ["Today's sessions", stats?.todaySessions ?? 0, "mint"],
        ["Upcoming sessions", stats?.upcomingSessions ?? 0, "blue"],
        ["Pending confirmations", stats?.pendingConfirmations ?? 0, "amber"],
        ["Free trial sessions", stats?.freeTrialSessions ?? 0, "violet"],
        ["Completed sessions", stats?.completedSessions ?? 0, "mint"],
        ["Cancelled / no-show", stats?.cancelledOrNoShowSessions ?? 0, "rose"],
      ].map(([label, count, tone]) => <article className={`calendar-stat ${tone}`} key={label as string}>
        <span>{label}</span><strong>{count}</strong>
      </article>)}
    </div>

    <div className="calendar-toolbar">
      <div className="calendar-date-navigation">
        <button className="calendar-icon-button" aria-label="Previous date range" onClick={() => navigateDate(-1)}><ArrowLeft size={16}/></button>
        <button className="admin-button secondary" onClick={() => setSelectedDate(todayInIndia())}>Today</button>
        <button className="calendar-icon-button" aria-label="Next date range" onClick={() => navigateDate(1)}><ArrowRight size={16}/></button>
        <strong>{titleForRange(view, selectedDate, range.from, range.to)}</strong>
      </div>
      <div className="calendar-toolbar-actions">
        <div className="calendar-view-switch" role="group" aria-label="Calendar view">
          {(["day", "week", "month", "agenda"] as const).map((option) => <button
            className={view === option ? "active" : ""}
            key={option}
            onClick={() => setView(option)}
          >{option === "agenda" ? "Agenda" : `${option[0].toUpperCase()}${option.slice(1)}`}</button>)}
        </div>
        <button className="admin-button secondary" onClick={() => setBlockOpen(true)} disabled={!healers.length}><Clock3 size={14}/> Block time</button>
        <button className="admin-button secondary" onClick={onCreateTrial}><Plus size={14}/> Free trial</button>
        <button className="admin-button primary" onClick={openBookingForm} disabled={!programs.some((program) => program.active && program.published) || !healers.length}><Plus size={14}/> New booking</button>
      </div>
    </div>

    <div className="calendar-filter-bar">
      <label className="calendar-search"><Search size={15}/><input aria-label="Search calendar" placeholder="Search customer, case or reference" value={search} onChange={(event) => setSearch(event.target.value)}/></label>
      <label><span>Healer</span><select value={healerFilter} onChange={(event) => setHealerFilter(event.target.value)}><option value="">All healers</option>{healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label>
      <label><span>Customer</span><select value={customerFilter} onChange={(event) => setCustomerFilter(event.target.value)}><option value="">All customers</option>{customerOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select></label>
      <label><span>Case</span><select value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}><option value="">All cases</option>{caseOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select></label>
      <label><span>Type</span><select value={bookingTypeFilter} onChange={(event) => setBookingTypeFilter(event.target.value)}><option value="">All types</option><option value="REGULAR">Regular booking</option><option value="TRIAL">Free trial</option></select></label>
      <label><span>Format</span><select value={formatFilter} onChange={(event) => setFormatFilter(event.target.value)}><option value="">All formats</option><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-person</option><option value="ONLINE">Online</option></select></label>
      <label><span>Booking status</span><select value={bookingStatusFilter} onChange={(event) => setBookingStatusFilter(event.target.value)}><option value="">All statuses</option>{BOOKING_STATUSES.map((status) => <option key={status} value={status}>{status.replaceAll("_", " ")}</option>)}</select></label>
      <label><span>Session status</span><select value={sessionStatusFilter} onChange={(event) => setSessionStatusFilter(event.target.value)}><option value="">All session statuses</option>{SESSION_STATUSES.map((status) => <option key={status} value={status}>{status.replaceAll("_", " ")}</option>)}</select></label>
      <label className="calendar-cancel-toggle"><input type="checkbox" checked={showCancelled} onChange={(event) => setShowCancelled(event.target.checked)}/> Show cancelled</label>
      <button className="calendar-clear-button" disabled={!hasFilters} onClick={clearFilters}><Filter size={13}/> Clear filters</button>
    </div>

    {rangeError && <p className="admin-error" role="alert">{rangeError}</p>}
    {loading && <p className="calendar-loading" role="status">Loading live appointment records…</p>}
    {!loading && !rangeError && <div className={`calendar-main-layout ${selected ? "with-detail" : ""}`}>
      <div className="calendar-board">
        {renderCalendar()}
        {!filteredEvents.length && !visibleBlocks.length && !holidayEvents.length && <div className="calendar-empty-state">
          <CalendarDays size={24}/><strong>{hasFilters ? "No matching appointments" : "No appointments in this date range"}</strong>
          <span>{hasFilters ? "Try changing the search or filters." : "Bookings from the live schedule will appear here."}</span>
        </div>}
      </div>
      {selected && <aside className="calendar-detail-panel" aria-label="Calendar event details">
        <header><span>APPOINTMENT DETAILS</span><button className="calendar-icon-button" aria-label="Close event details" onClick={() => setSelected(null)}><X size={16}/></button></header>
        {selected.kind === "booking" ? <BookingDetails
          event={selected.value}
          healers={healers}
          onConfirm={() => showScheduleDialog(selected.value, "CONFIRMED")}
          onReschedule={() => showScheduleDialog(selected.value, "RESCHEDULED")}
          onCancel={() => {
            if (window.confirm(`Cancel booking ${selected.value.bookingReference}?`)) {
              void mutate(`/admin/appointments/${selected.value.id}/status`, "PATCH", { status: "CANCELLED" }, "Appointment cancelled.");
            }
          }}
        /> : <div className="calendar-detail-body">
          <span className="calendar-detail-label">Availability block</span>
          <h2>{selected.value.healerName}</h2>
          <p>{formatDateTimeInIndia(selected.value.startsAt)} – {formatDateTimeInIndia(selected.value.endsAt)}</p>
          <dl><div><dt>Reason</dt><dd>{selected.value.reason || "Unavailable"}</dd></div></dl>
          <button className="admin-button danger" onClick={() => void removeBlock(selected.value)}>Unblock availability</button>
        </div>}
      </aside>}
    </div>}

    <div className="calendar-lower-grid">
      <section className="calendar-info-card">
        <div className="calendar-info-heading"><span><Users size={15}/> Today’s healer workload</span><small>Based on scheduled bookings</small></div>
        {(data?.healerWorkload ?? []).map((healer) => <div className="calendar-workload-row" key={healer.healerId}>
          <span>{healer.healerName}</span><strong>{healer.sessions}</strong>
          <i><b style={{ width: `${Math.min(100, healer.sessions * 14)}%` }}/></i>
        </div>)}
        {!data?.healerWorkload.length && <p className="admin-muted">No active healers are configured.</p>}
      </section>
      <section className="calendar-info-card">
        <div className="calendar-info-heading"><span><MapPin size={15}/> Availability snapshot</span><small>Asia/Kolkata · live configuration</small></div>
        <AvailabilitySnapshot healerId={healerFilter || healers[0]?.id || ""} date={selectedDate} refreshCounter={refreshCounter}/>
      </section>
    </div>

    {scheduleTarget && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setScheduleTarget(null); }}>
      <section className="admin-modal calendar-action-modal" role="dialog" aria-modal="true" aria-labelledby="calendar-schedule-title">
        <header><h2 id="calendar-schedule-title">{scheduleAction === "CONFIRMED" ? "Confirm booking" : "Reschedule appointment"}</h2><button className="admin-icon-btn" onClick={() => setScheduleTarget(null)} aria-label="Close"><X size={18}/></button></header>
        <form className="admin-form" onSubmit={(event) => void saveSchedule(event)}>
          <p className="admin-muted">{scheduleTarget.customerName} · {scheduleTarget.bookingReference} · {scheduleTarget.durationMinutes ?? "—"} minutes</p>
          <label>Assigned healer<select required value={scheduleHealer} onChange={(event) => setScheduleHealer(event.target.value)}><option value="">Choose healer</option>{healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label>
          <label>Session date ({INDIA_ZONE})<input type="date" min={todayInIndia()} required value={scheduleDate} onChange={(event) => setScheduleDate(event.target.value)}/></label>
          <label>Available session slot<select required value={scheduleSlot} onChange={(event) => setScheduleSlot(event.target.value)} disabled={slotLoading || !selectableSlots.length}><option value="">{slotLoading ? "Checking availability…" : "Select an available slot"}</option>{selectableSlots.map((slot) => <option key={slot} value={slot}>{slot.slice(0, 5)}</option>)}</select></label>
          {scheduleAction === "RESCHEDULED" && <label>Rescheduling reason<textarea required maxLength={1000} value={scheduleReason} onChange={(event) => setScheduleReason(event.target.value)} rows={3}/></label>}
          {currentSlotError && <p className="admin-error" role="alert">{currentSlotError}</p>}
          {!currentSlotError && !slotLoading && !selectableSlots.length && <p className="admin-muted">There are no available slots for this healer and date. Choose another date or healer.</p>}
          <p className="calendar-validation-note"><Check size={14}/> Availability and conflicts are validated again by the server before saving.</p>
          <div className="admin-form-actions"><button className="admin-button secondary" type="button" onClick={() => setScheduleTarget(null)}>Cancel</button><button className="admin-button primary" type="submit" disabled={!selectableSlots.length || slotLoading}>{scheduleAction === "CONFIRMED" ? "Confirm booking" : "Save reschedule"}</button></div>
        </form>
      </section>
    </div>}

    {blockOpen && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setBlockOpen(false); }}>
      <section className="admin-modal calendar-action-modal" role="dialog" aria-modal="true" aria-labelledby="calendar-block-title">
        <header><h2 id="calendar-block-title">Block healer availability</h2><button className="admin-icon-btn" onClick={() => setBlockOpen(false)} aria-label="Close"><X size={18}/></button></header>
        <form className="admin-form" onSubmit={(event) => void saveBlock(event)}>
          <p className="admin-muted">The block is stored in the shared healer availability engine. Existing bookings cannot be blocked.</p>
          <label>Healer<select required value={blockHealer} onChange={(event) => setBlockHealer(event.target.value)}>{healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label>
          <label>Starts ({INDIA_ZONE})<input type="datetime-local" required value={blockStart} min={`${todayInIndia()}T00:00`} onChange={(event) => setBlockStart(event.target.value)}/></label>
          <label>Ends ({INDIA_ZONE})<input type="datetime-local" required value={blockEnd} min={blockStart} onChange={(event) => setBlockEnd(event.target.value)}/></label>
          <label>Reason<input required maxLength={240} value={blockReason} onChange={(event) => setBlockReason(event.target.value)}/></label>
          {blockError && <p className="admin-error" role="alert">{blockError}</p>}
          <div className="admin-form-actions"><button className="admin-button secondary" type="button" onClick={() => setBlockOpen(false)}>Cancel</button><button className="admin-button primary" type="submit">Block availability</button></div>
        </form>
      </section>
    </div>}

    {bookingNotice && <p className="admin-notice" role="status">{bookingNotice}</p>}
    {bookingOpen && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setBookingOpen(false); }}>
      <section className="admin-modal calendar-action-modal" role="dialog" aria-modal="true" aria-labelledby="calendar-booking-title">
        <header><h2 id="calendar-booking-title">Create a booking request</h2><button className="admin-icon-btn" onClick={() => setBookingOpen(false)} aria-label="Close"><X size={18}/></button></header>
        <form className="admin-form" onSubmit={(event) => void createBooking(event)}>
          <p className="admin-muted">Creates a regular paid booking request in Pending status. It will not create a completed session or deduct package sessions.</p>
          <label>Customer name<input required minLength={2} maxLength={160} value={bookingName} onChange={(event) => setBookingName(event.target.value)}/></label>
          <label>Customer phone (E.164)<input required minLength={8} maxLength={20} value={bookingPhone} onChange={(event) => setBookingPhone(event.target.value)}/></label>
          <label>Email (optional)<input type="email" maxLength={254} value={bookingEmail} onChange={(event) => setBookingEmail(event.target.value)}/></label>
          <label>Program<select required value={bookingProgram} onChange={(event) => {
            const nextProgram = programs.find((program) => program.slug === event.target.value);
            setBookingProgram(event.target.value);
            setBookingFormat(nextProgram?.sessionTypes[0] ?? "ONLINE");
          }}>{programs.filter((program) => program.active && program.published).map((program) => <option key={program.slug} value={program.slug}>{program.translations.en?.title || program.slug}</option>)}</select></label>
          <label>Session format<select required value={bookingFormat} onChange={(event) => setBookingFormat(event.target.value)}>{(programs.find((program) => program.slug === bookingProgram)?.sessionTypes ?? []).map((format) => <option key={format} value={format}>{format.replaceAll("_", " ")}</option>)}</select></label>
          <label>Healer<select required value={bookingHealer} onChange={(event) => { setBookingHealer(event.target.value); setBookingSlot(""); }}>{healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label>
          <label>Date ({INDIA_ZONE})<input type="date" min={todayInIndia()} required value={bookingDate} onChange={(event) => { setBookingDate(event.target.value); setBookingSlot(""); }}/></label>
          <label>Available slot<select required value={bookingSlot} onChange={(event) => setBookingSlot(event.target.value)} disabled={bookingSlotsLoading || !bookingSlots.length}><option value="">{bookingSlotsLoading ? "Checking availability…" : "Select an available slot"}</option>{bookingSlots.filter((slot) => slot.remainingCapacity > 0).map((slot) => <option key={slot.time} value={slot.time}>{slot.time.slice(0, 5)}</option>)}</select></label>
          {bookingFormat === "DISTANCE" && <label>Customer photo URL<input type="url" required value={bookingPhotoUrl} onChange={(event) => setBookingPhotoUrl(event.target.value)}/></label>}
          <label className="calendar-consent"><input type="checkbox" required checked={bookingPrivacyConsent} onChange={(event) => setBookingPrivacyConsent(event.target.checked)}/> Customer has accepted the privacy policy</label>
          <label className="calendar-consent"><input type="checkbox" required checked={bookingWellnessConsent} onChange={(event) => setBookingWellnessConsent(event.target.checked)}/> Customer has accepted the wellness disclaimer</label>
          <label className="calendar-consent"><input type="checkbox" checked={bookingEmailOptIn} onChange={(event) => setBookingEmailOptIn(event.target.checked)}/> Customer opted in to email notifications</label>
          <label className="calendar-consent"><input type="checkbox" checked={bookingWhatsappOptIn} onChange={(event) => setBookingWhatsappOptIn(event.target.checked)}/> Customer opted in to WhatsApp notifications</label>
          {currentBookingSlotError && <p className="admin-error" role="alert">{currentBookingSlotError}</p>}
          {!currentBookingSlotError && !bookingSlotsLoading && !bookingSlots.length && <p className="admin-muted">No available slots are configured for this healer on that date.</p>}
          {bookingError && <p className="admin-error" role="alert">{bookingError}</p>}
          <p className="calendar-validation-note"><Check size={14}/> Availability is checked again by the backend before the request is accepted.</p>
          <div className="admin-form-actions"><button className="admin-button secondary" type="button" onClick={() => setBookingOpen(false)}>Cancel</button><button className="admin-button primary" type="submit" disabled={bookingSubmitting || bookingSlotsLoading || !bookingSlots.some((slot) => slot.time === bookingSlot && slot.remainingCapacity > 0)}>{bookingSubmitting ? "Creating…" : "Create pending request"}</button></div>
        </form>
      </section>
    </div>}
  </section>;
}

function BookingDetails({
  event,
  healers,
  onConfirm,
  onReschedule,
  onCancel,
}: {
  event: AdminCalendarEvent;
  healers: AdminHealer[];
  onConfirm: () => void;
  onReschedule: () => void;
  onCancel: () => void;
}) {
  const sessionTime = event.scheduledStartAt ?? event.requestedStartAt;
  return <div className="calendar-detail-body">
    <div className={`calendar-detail-badge ${eventTone(event)}`}>{eventLabel(event)}</div>
    <h2>{event.customerName}</h2>
    <p>{event.caseName || event.programName}</p>
    <dl>
      <div><dt>Customer ID</dt><dd>{event.customerId}</dd></div>
      <div><dt>Case</dt><dd>{event.caseReference || "Not linked"}{event.caseId ? ` · ${event.caseId}` : ""}</dd></div>
      <div><dt>Booking reference</dt><dd>{event.bookingReference}</dd></div>
      <div><dt>Date & time</dt><dd>{formatDateTimeInIndia(sessionTime)} ({INDIA_ZONE})</dd></div>
      <div><dt>Session format</dt><dd>{event.sessionType.replaceAll("_", " ")}</dd></div>
      <div><dt>Duration</dt><dd>{event.durationMinutes ? `${event.durationMinutes} minutes` : "Not configured"}</dd></div>
      <div><dt>Assigned healer</dt><dd>{event.healerName || "Unassigned"}</dd></div>
      <div><dt>Booking status</dt><dd>{event.bookingStatus.replaceAll("_", " ")}</dd></div>
      <div><dt>Session status</dt><dd>{event.sessionStatus?.replaceAll("_", " ") || "Not scheduled"}</dd></div>
      <div><dt>Payment status</dt><dd>{event.paymentStatus?.replaceAll("_", " ") || "No payment record"}</dd></div>
      <div><dt>Package status</dt><dd>{event.packageStatus?.replaceAll("_", " ") || "No package linked"}</dd></div>
    </dl>
    <div className="calendar-detail-actions">
      {event.bookingStatus === "PENDING" && <button className="admin-button primary" onClick={onConfirm} disabled={!healers.length}><Check size={14}/> Confirm & schedule</button>}
      {SCHEDULED_STATUSES.has(event.bookingStatus) && <button className="admin-button secondary" onClick={onReschedule}><CalendarDays size={14}/> Reschedule / assign healer</button>}
      {event.bookingStatus === "PENDING" || SCHEDULED_STATUSES.has(event.bookingStatus)
        ? <button className="admin-button danger" onClick={onCancel}><X size={14}/> Cancel appointment</button>
        : null}
    </div>
  </div>;
}

function AvailabilitySnapshot({
  healerId,
  date,
  refreshCounter,
}: {
  healerId: string;
  date: string;
  refreshCounter: number;
}) {
  const [row, setRow] = useState<AdminDailyAvailability | null>(null);
  const [blocks, setBlocks] = useState<AdminCalendarBlock[]>([]);
  const [workingHours, setWorkingHours] = useState<AdminCalendarResponse["weeklyAvailability"]>([]);
  const [holiday, setHoliday] = useState<AdminCalendarResponse["holidays"][number] | null>(null);
  const [error, setError] = useState("");
  useEffect(() => {
    if (!healerId) return;
    let active = true;
    Promise.all([
      adminRequest<AdminDailyAvailability[]>(`/admin/healers/${healerId}/availability?from=${date}&to=${date}`),
      adminRequest<AdminCalendarResponse>(`/admin/calendar?from=${date}&to=${date}`),
    ]).then(([availability, calendar]) => {
      if (!active) return;
      setRow(availability.find((item) => item.availableDate === date && item.active) ?? null);
      setBlocks(calendar.blocks.filter((block) => block.healerId === healerId));
      setWorkingHours(calendar.weeklyAvailability.filter((item) => item.healerId === healerId
        && item.weekday === new Date(`${date}T12:00:00Z`).getUTCDay()
        && (!item.effectiveFrom || item.effectiveFrom <= date)
        && (!item.effectiveTo || item.effectiveTo >= date)));
      setHoliday(calendar.holidays.find((item) => item.date === date
        && (item.scope === "PRACTICE" || item.healerId === healerId)) ?? null);
      setError("");
    }).catch((loadError: unknown) => {
      if (active) setError(loadError instanceof Error ? loadError.message : "Availability could not be loaded.");
    });
    return () => { active = false; };
  }, [healerId, date, refreshCounter]);

  if (error) return <p className="admin-error" role="alert">{error}</p>;
  return <>
    <p className="calendar-availability-date">{readableDate(date)}</p>
    <div className="calendar-working-hours">
      <strong>{weekdayName(date)} hours</strong>
      {holiday
        ? <span className="calendar-holiday">{holiday.name}{holiday.healerName ? ` · ${holiday.healerName}` : ""}</span>
        : workingHours.length
          ? workingHours.map((hours, index) => <span key={`${hours.startTime}-${index}`}>{hours.startTime.slice(0, 5)}–{hours.endTime.slice(0, 5)}</span>)
          : <span>Weekly off / no recurring hours</span>}
    </div>
    {row ? <div className="calendar-availability-content">
      <span>{row.remainingCapacity} of {row.dailyCapacity} daily slots remain</span>
      <div>{row.timeSlots.map((slot) => <span className="calendar-slot-pill" key={slot}>{slot.slice(0, 5)}</span>)}</div>
    </div> : <p className="admin-muted">No daily availability is configured for this date.</p>}
    {blocks.map((block) => <div className="calendar-block-row" key={block.id}>
      <Clock3 size={13}/><span>{localTime(block.startsAt)}–{localTime(block.endsAt)} · {block.reason || "Blocked"}</span>
    </div>)}
  </>;
}
