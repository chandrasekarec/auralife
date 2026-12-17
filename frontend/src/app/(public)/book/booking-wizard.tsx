"use client";

import {
  useEffect,
  useRef,
  useState,
  useSyncExternalStore,
  type FormEvent,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from "react";
import Link from "next/link";
import CampBookingWizard from "./camp-booking-wizard";
import CountryPhoneField, { normalizeInternationalPhone } from "../../country-phone-field";
import { getCountryCallingCode, type CountryCode } from "libphonenumber-js/max";
import {
  ArrowLeft,
  ArrowRight,
  CalendarDays,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock3,
  Copy,
  Mic,
  Square,
  X,
} from "lucide-react";
import { useLanguage } from "../../language-provider";
import {
  extractVoiceBooking,
  customerSessionActive,
  getBookingAvailability,
  getPublicHolidays,
  getPrograms,
  localVoiceAiEnabled,
  submitBooking,
  submitCustomerBooking,
  transcribeVoiceLocally,
  getWellnessCategories,
  getWellnessSubcategories,
  getWellnessPrograms,
  type ApiProgram,
  type AvailableDate,
  type BookingRequest,
  type PublicHoliday,
  type VoiceFollowUpField,
  type WellnessCategory,
  type WellnessSubcategory,
  type WellnessProgram,
} from "../../../lib/api";
import {
  APP_TIME_ZONE,
  APP_TIME_ZONE_LABEL,
  bookingTimeToIndiaIso,
  todayInIndia,
} from "../../../lib/time";

interface SpeechRecognitionAlternative {
  transcript: string;
}

interface SpeechRecognitionResult extends ArrayLike<SpeechRecognitionAlternative> {
  isFinal: boolean;
}

interface SpeechRecognitionEvent extends Event {
  results: ArrayLike<SpeechRecognitionResult>;
}

interface SpeechRecognitionErrorEvent extends Event {
  error: string;
}

interface SpeechRecognition {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: SpeechRecognitionEvent) => void) | null;
  onerror: ((event: SpeechRecognitionErrorEvent) => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
  abort(): void;
}

type SpeechRecognitionConstructor = new () => SpeechRecognition;

declare global {
  interface Window {
    SpeechRecognition?: SpeechRecognitionConstructor;
    webkitSpeechRecognition?: SpeechRecognitionConstructor;
  }
}

function subscribeToUrl(onChange: () => void) {
  window.addEventListener("popstate", onChange);
  return () => window.removeEventListener("popstate", onChange);
}

function getProgramFromUrl() {
  return new URLSearchParams(window.location.search).get("package") || "";
}

function getCampModeFromUrl() {
  return new URLSearchParams(window.location.search).get("camp") || "";
}

function getCampDateFromUrl() {
  return new URLSearchParams(window.location.search).get("date") || "";
}

function subscribeToFocus(onChange: () => void) {
  window.addEventListener("focus", onChange);
  return () => window.removeEventListener("focus", onChange);
}

type BookingDetails = {
  program: string;
  name: string;
  countryCode: string;
  phoneRegion: CountryCode;
  phone: string;
  email: string;
  city: string;
  country: string;
  format: BookingRequest["sessionType"] | "";
  date: string;
  time: string;
  privacyConsent: boolean;
  disclaimerConsent: boolean;
  emailNotificationsConsent: boolean;
  whatsappNotificationsConsent: boolean;
  healingPurpose: string;
  preferredTimeSlot: string;
  clientPhotoUrl: string;
  wellnessCategoryId: string;
  wellnessSubcategoryId: string;
  wellnessProgramId: string;
};

type TimePeriod = "MORNING" | "AFTERNOON" | "EVENING";

const emptyBooking: BookingDetails = {
  program: "free-sample",
  name: "",
  countryCode: "+91",
  phoneRegion: "IN",
  phone: "",
  email: "",
  city: "",
  country: "",
  format: "",
  date: "",
  time: "",
  privacyConsent: false,
  disclaimerConsent: false,
  emailNotificationsConsent: false,
  whatsappNotificationsConsent: false,
  healingPurpose: "",
  preferredTimeSlot: "",
  clientPhotoUrl: "",
  wellnessCategoryId: "",
  wellnessSubcategoryId: "",
  wellnessProgramId: "",
};

type CompactOption = {
  value: string;
  label: string;
};

function CompactWellnessSelect({
  label,
  placeholder,
  options,
  value,
  onChange,
  required = false,
}: {
  label: ReactNode;
  placeholder: string;
  options: CompactOption[];
  value: string;
  onChange: (value: string) => void;
  required?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const rootRef = useRef<HTMLDivElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const selected = options.find((option) => option.value === value);

  useEffect(() => {
    if (!open) return;
    const closeOnOutsideClick = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", closeOnOutsideClick);
    return () => document.removeEventListener("mousedown", closeOnOutsideClick);
  }, [open]);

  function choose(option: CompactOption) {
    onChange(option.value);
    setOpen(false);
  }

  function toggleOpen() {
    setOpen((current) => {
      if (!current) {
        const selectedIndex = options.findIndex((option) => option.value === value);
        setActiveIndex(selectedIndex >= 0 ? selectedIndex : 0);
      }
      return !current;
    });
  }

  function handleKeyDown(event: ReactKeyboardEvent<HTMLButtonElement>) {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      if (!open) {
        const selectedIndex = options.findIndex((option) => option.value === value);
        setActiveIndex(selectedIndex >= 0 ? selectedIndex : 0);
        setOpen(true);
        return;
      }
      setActiveIndex((current) => {
        if (options.length === 0) return -1;
        const direction = event.key === "ArrowDown" ? 1 : -1;
        const next = current < 0 ? 0 : (current + direction + options.length) % options.length;
        const item = listRef.current?.querySelectorAll<HTMLElement>('[role="option"]')[next];
        if (item && listRef.current) {
          const top = item.offsetTop;
          const bottom = top + item.offsetHeight;
          if (top < listRef.current.scrollTop) listRef.current.scrollTop = top;
          if (bottom > listRef.current.scrollTop + listRef.current.clientHeight) {
            listRef.current.scrollTop = bottom - listRef.current.clientHeight;
          }
        }
        return next;
      });
    } else if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      if (!open) {
        const selectedIndex = options.findIndex((option) => option.value === value);
        setActiveIndex(selectedIndex >= 0 ? selectedIndex : 0);
        setOpen(true);
      } else if (activeIndex >= 0 && options[activeIndex]) choose(options[activeIndex]);
    } else if (event.key === "Escape") {
      event.preventDefault();
      setOpen(false);
    } else if (event.key === "Home" && open) {
      event.preventDefault();
      setActiveIndex(0);
      if (listRef.current) listRef.current.scrollTop = 0;
    } else if (event.key === "End" && open) {
      event.preventDefault();
      setActiveIndex(options.length - 1);
      if (listRef.current) listRef.current.scrollTop = listRef.current.scrollHeight;
    }
  }

  return (
    <div className="compact-wellness-select" ref={rootRef}>
      <span className="booking-field-label">{label}</span>
      <button
        type="button"
        className={`compact-wellness-trigger ${open ? "open" : ""}`}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-required={required}
        onClick={toggleOpen}
        onKeyDown={handleKeyDown}
      >
        <span>{selected?.label ?? placeholder}</span>
        <span aria-hidden="true" className="compact-wellness-chevron">⌄</span>
      </button>
      {open && (
        <div
          className="compact-wellness-popup"
          role="listbox"
          ref={listRef}
          aria-label={typeof label === "string" ? label : placeholder}
        >
          {options.map((option, index) => (
            <button
              type="button"
              role="option"
              aria-selected={option.value === value}
              className={option.value === value ? "selected" : index === activeIndex ? "active" : ""}
              key={option.value}
              onMouseEnter={() => setActiveIndex(index)}
              onClick={() => choose(option)}
            >
              {option.label}
            </button>
          ))}
        </div>
      )}
      {required && <input type="hidden" name="wellnessCategoryId" required value={value} readOnly />}
    </div>
  );
}


const voiceFollowUpDetailKeys: Record<VoiceFollowUpField, keyof BookingDetails> = {
  fullName: "name",
  countryCode: "countryCode",
  phone: "phone",
  email: "email",
  city: "city",
  country: "country",
  programSlug: "program",
  sessionType: "format",
  date: "date",
  time: "time",
};

const MAX_LOCAL_RECORDING_MS = 90_000;

function dateFromIso(value: string): Date {
  const [year, month, day] = value.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1, day));
}

function dateToIso(value: Date): string {
  return value.toISOString().slice(0, 10);
}

function startOfMonth(value: string): string {
  const date = dateFromIso(value);
  return dateToIso(new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), 1)));
}

function addMonths(value: string, amount: number): string {
  const date = dateFromIso(value);
  return dateToIso(new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + amount, 1)));
}

function calendarDays(month: string): Date[] {
  const first = dateFromIso(month);
  const firstWeekday = first.getUTCDay();
  const gridStart = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth(), 1 - firstWeekday));
  return Array.from({ length: 42 }, (_, index) =>
    new Date(Date.UTC(gridStart.getUTCFullYear(), gridStart.getUTCMonth(), gridStart.getUTCDate() + index)));
}

function bookingCandidateTimes(): string[] {
  return Array.from({ length: 39 }, (_, index) => {
    const totalMinutes = (4 * 60) + (index * 30);
    const hours = Math.floor(totalMinutes / 60);
    const minutes = totalMinutes % 60;
    return `${String(hours).padStart(2, "0")}:${String(minutes).padStart(2, "0")}`;
  });
}

function timePeriodFor(time: string): TimePeriod {
  const [hours, minutes] = time.split(":").map(Number);
  const totalMinutes = (hours * 60) + minutes;
  if (totalMinutes < 12 * 60) return "MORNING";
  if (totalMinutes < 17 * 60) return "AFTERNOON";
  return "EVENING";
}

function formatTime12Hour(time: string): string {
  const [hours, minutes] = time.split(":").map(Number);
  const period = hours >= 12 ? "PM" : "AM";
  const displayHours = hours % 12 || 12;
  return `${String(displayHours).padStart(2, "0")}:${String(minutes).padStart(2, "0")} ${period}`;
}

function normalizeCountryCode(value: string | null): string | null {
  if (!value) return null;
  const digits = value.replace(/\D/g, "");
  return digits ? `+${digits}` : null;
}

function dateCardParts(value: string) {
  const date = dateFromIso(value);
  return {
    weekday: new Intl.DateTimeFormat("en-IN", {
      weekday: "short",
      timeZone: "UTC",
    }).format(date).toUpperCase(),
    day: new Intl.DateTimeFormat("en-IN", {
      day: "2-digit",
      timeZone: "UTC",
    }).format(date),
    month: new Intl.DateTimeFormat("en-IN", {
      month: "short",
      timeZone: "UTC",
    }).format(date).toUpperCase(),
  };
}

export default function BookingWizard() {
  const campMode = useSyncExternalStore(subscribeToUrl, getCampModeFromUrl, () => "");
  const campDate = useSyncExternalStore(subscribeToUrl, getCampDateFromUrl, () => "");
  if (campMode === "thursday") {
    return <CampBookingWizard initialDate={campDate} />;
  }
  return <BookingWizardContent />;
}

function BookingWizardContent() {
  const { t, language } = useLanguage();
  const requestedProgram = useSyncExternalStore(subscribeToUrl, getProgramFromUrl, () => "");
  const today = useSyncExternalStore(subscribeToFocus, todayInIndia, () => "");
  const [programs, setPrograms] = useState<ApiProgram[]>([]);
  const [wellnessCategories,setWellnessCategories]=useState<WellnessCategory[]>([]);
  const [wellnessSubcategories,setWellnessSubcategories]=useState<WellnessSubcategory[]>([]);
  const [wellnessPrograms,setWellnessPrograms]=useState<WellnessProgram[]>([]);
  const [wellnessLoadError,setWellnessLoadError]=useState("");
  const [wellnessLoading,setWellnessLoading]=useState(true);
  const [availability, setAvailability] = useState<AvailableDate[]>([]);
  const [availabilityLoading, setAvailabilityLoading] = useState(true);
  const [availabilityLoadError, setAvailabilityLoadError] = useState("");
  const [availabilityRetry, setAvailabilityRetry] = useState(0);
  const [practiceClosures, setPracticeClosures] = useState<PublicHoliday[]>([]);
  const [practiceClosuresError, setPracticeClosuresError] = useState("");
  const [practiceClosuresRetry, setPracticeClosuresRetry] = useState(0);
  const [practiceClosuresLoaded, setPracticeClosuresLoaded] = useState(false);
  const [programLoadError, setProgramLoadError] = useState<{ locale: string; message: string } | null>(null);
  const [programsLocale, setProgramsLocale] = useState<string | null>(null);
  const [programRetry, setProgramRetry] = useState(0);
  const [step, setStep] = useState(1);
  const [details, setDetails] = useState<BookingDetails>(emptyBooking);
  const [reference, setReference] = useState("");
  const [referenceCopied, setReferenceCopied] = useState(false);
  const [copyError, setCopyError] = useState("");
  const [submissionError, setSubmissionError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [phoneValid, setPhoneValid] = useState(true);
  const [voiceListening, setVoiceListening] = useState(false);
  const [voiceProcessing, setVoiceProcessing] = useState(false);
  const [voiceTranscript, setVoiceTranscript] = useState("");
  const [voiceMessage, setVoiceMessage] = useState("");
  const [voiceFollowUpField, setVoiceFollowUpField] = useState<VoiceFollowUpField | null>(null);
  const [localRecording, setLocalRecording] = useState(false);
  const [calendarOpen, setCalendarOpen] = useState(false);
  const [calendarMonth, setCalendarMonth] = useState("");
  const [timePeriod, setTimePeriod] = useState<TimePeriod>("MORNING");
  const calendarButtonRef = useRef<HTMLButtonElement>(null);
  const calendarDialogRef = useRef<HTMLDivElement>(null);
  const formRef = useRef<HTMLFormElement>(null);
  const submissionStarted = useRef(false);
  const bookingAttempt = useRef<{ fingerprint: string; key: string } | null>(null);
  const recognitionRef = useRef<SpeechRecognition | null>(null);
  const finalTranscriptRef = useRef("");
  const committedTranscriptRef = useRef("");
  const requestedProgramRef = useRef(requestedProgram);
  const recognitionFailedRef = useRef(false);
  const stopRecognitionRef = useRef(false);
  const localRecorderRef = useRef<MediaRecorder | null>(null);
  const localStreamRef = useRef<MediaStream | null>(null);
  const localChunksRef = useRef<Blob[]>([]);
  const localStopTimerRef = useRef<number | null>(null);
  const locale = language === "tx" ? "tanglish" : language;
  const programsLoading = programsLocale !== locale;
  const availablePrograms = programsLoading ? [] : programs;
  const availableWellnessPrograms = details.wellnessSubcategoryId ? wellnessPrograms : [];
  const currentProgramLoadError = programLoadError?.locale === locale ? programLoadError.message : "";
  const selectedProgram = availablePrograms.some((program) => program.slug === details.program)
    ? details.program
    : availablePrograms.some((program) => program.slug === requestedProgram) ? requestedProgram : "";
  const selectedProgramData = availablePrograms.find((program) => program.slug === selectedProgram);
  const mergedAvailability = Array.from(
    availability.reduce((dates, item) => {
      const existing = dates.get(item.date);
      const slots = new Map(existing?.slots.map((slot) => [slot.time, slot.remainingCapacity]) ?? []);
      item.slots.forEach((slot) => {
        slots.set(slot.time, Math.max(slots.get(slot.time) ?? 0, slot.remainingCapacity));
      });
      dates.set(item.date, {
        healerId: existing?.healerId ?? item.healerId,
        date: item.date,
        capacity: (existing?.capacity ?? 0) + item.capacity,
        remainingCapacity: (existing?.remainingCapacity ?? 0) + item.remainingCapacity,
        slots: Array.from(slots.entries())
          .map(([time, remainingCapacity]) => ({ time, remainingCapacity }))
          .sort((a, b) => a.time.localeCompare(b.time)),
      });
      return dates;
    }, new Map<string, AvailableDate>()).values(),
  ).sort((a, b) => a.date.localeCompare(b.date));
  const selectedAvailability = mergedAvailability.find((item) => item.date === details.date);
  const availableTimes = selectedAvailability?.slots.map((slot) => slot.time) ?? [];
  const availableTimeSet = new Set(availableTimes);
  const candidateTimes = Array.from(new Set([
    ...bookingCandidateTimes(),
    ...availableTimes,
  ])).sort((a, b) => a.localeCompare(b));
  const periodTimes = candidateTimes.filter((time) => timePeriodFor(time) === timePeriod);
  const timePeriodOptions: Array<{ value: TimePeriod; label: string; range: string }> = [
    { value: "MORNING", label: "Morning", range: "04:00 AM–11:30 AM" },
    { value: "AFTERNOON", label: "Afternoon", range: "12:00 PM–04:30 PM" },
    { value: "EVENING", label: "Evening", range: "05:00 PM–11:00 PM" },
  ];
  const availableDateSet = new Set(mergedAvailability.map((item) => item.date));
  const dateCards = mergedAvailability.slice(0, 7);
  const selectedWellnessCategoryName = wellnessCategories.find(item=>item.id===details.wellnessCategoryId)?.name ?? "";
  const selectedWellnessSubcategoryName = wellnessSubcategories.find(item=>item.id===details.wellnessSubcategoryId)?.name ?? "";
  const selectedProgramName = selectedWellnessCategoryName || "Wellness category";
  const availableSessionTypes = (selectedProgramData?.sessionTypes ?? [])
    .filter((type): type is BookingRequest["sessionType"] =>
      type === "ONLINE" || type === "DISTANCE" || type === "IN_PERSON");
  const visibleSessionTypes = availableSessionTypes.length > 0
    ? availableSessionTypes
    : (["ONLINE", "DISTANCE", "IN_PERSON"] as BookingRequest["sessionType"][]);
  const sessionFormatOptions = [
    { value: "ONLINE", label: t.bookingFormats[0] },
    { value: "DISTANCE", label: t.bookingFormats[1] },
    { value: "IN_PERSON", label: t.bookingFormats[2] },
  ] as const;
  const voiceFollowUpPrompts: Record<VoiceFollowUpField, string> = {
    fullName: t.bookingVoiceAsk.fullName,
    countryCode: t.bookingVoiceAsk.countryCode,
    phone: t.bookingVoiceAsk.phone,
    email: t.bookingVoiceAsk.email,
    city: t.bookingVoiceAsk.city,
    country: t.bookingVoiceAsk.country,
    programSlug: t.bookingVoiceAsk.programSlug,
    sessionType: t.bookingVoiceAsk.sessionType,
    date: t.bookingVoiceAsk.date,
    time: t.bookingVoiceAsk.time,
  };

  useEffect(() => {
    requestedProgramRef.current = requestedProgram;
  }, [requestedProgram]);

  useEffect(() => {
    let active = true;
    getWellnessCategories()
      .then((result)=>{if(active){setWellnessCategories(result);setWellnessLoadError("");}})
      .catch(()=>{if(active){setWellnessCategories([]);setWellnessLoadError(t.contentUnavailable);}})
      .finally(()=>{if(active)setWellnessLoading(false);});
    return()=>{active=false;};
  }, [t.contentUnavailable]);

  useEffect(() => {
    if(!details.wellnessCategoryId){return;}
    let active=true;
    getWellnessSubcategories(details.wellnessCategoryId)
      .then((result)=>{if(active){setWellnessSubcategories(result);setWellnessLoadError("");}})
      .catch(()=>{if(active){setWellnessSubcategories([]);setWellnessLoadError(t.contentUnavailable);}})
      .finally(()=>{if(active)setWellnessLoading(false);});
    return()=>{active=false;};
  },[details.wellnessCategoryId,t.contentUnavailable]);

  useEffect(() => {
    if (!details.wellnessSubcategoryId) return;
    let active=true;
    getWellnessPrograms(details.wellnessSubcategoryId)
      .then((result)=>{if(active)setWellnessPrograms(result);})
      .catch(()=>{if(active)setWellnessPrograms([]);});
    return()=>{active=false;};
  },[details.wellnessSubcategoryId]);

  useEffect(() => {
    let active = true;
    getPrograms(locale)
      .then((result) => {
        if (active) {
          setPrograms(result);
          setProgramLoadError(null);
          setDetails((current) => {
            if (current.program) return current;
            const requested = result.find((program) => program.slug === requestedProgramRef.current);
            const fallback = requested ?? (result.length === 1 ? result[0] : null);
            return fallback ? { ...current, program: fallback.slug } : current;
          });
        }
      })
      .catch(() => {
        if (active) setProgramLoadError({ locale, message: t.contentUnavailable });
      })
      .finally(() => {
        if (active) setProgramsLocale(locale);
      });
    return () => { active = false; };
  }, [locale, t.contentUnavailable, programRetry]);

  useEffect(() => {
    if (!calendarOpen) return;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    calendarDialogRef.current?.querySelector<HTMLElement>("[data-calendar-close]")?.focus();
    return () => {
      document.body.style.overflow = previousOverflow;
    };
  }, [calendarOpen]);

  useEffect(() => {
    if (!today) return;
    let active = true;
    const to = new Date(`${today}T00:00:00Z`);
    to.setUTCDate(to.getUTCDate() + 90);
    getBookingAvailability(today, to.toISOString().slice(0, 10))
      .then((result) => {
        if (active) setAvailability(result);
      })
      .catch(() => {
        if (active) {
          setAvailability([]);
          setAvailabilityLoadError(t.contentUnavailable);
        }
      })
      .finally(() => {
        if (active) setAvailabilityLoading(false);
      });
    return () => { active = false; };
  }, [today, t.contentUnavailable, availabilityRetry]);

  useEffect(() => {
    if (!today) return;
    let active = true;
    const to = new Date(`${today}T00:00:00Z`);
    to.setUTCDate(to.getUTCDate() + 90);
    getPublicHolidays(today, to.toISOString().slice(0, 10))
      .then((result) => {
        if (active) {
          setPracticeClosures(result);
          setPracticeClosuresError("");
          setPracticeClosuresLoaded(true);
        }
      })
      .catch((cause: unknown) => {
        if (active) {
          setPracticeClosures([]);
          setPracticeClosuresError(cause instanceof Error ? cause.message : "Practice closure information is unavailable.");
          setPracticeClosuresLoaded(true);
        }
      });
    return () => { active = false; };
  }, [today, practiceClosuresRetry]);

  useEffect(() => () => {
    if (recognitionRef.current) {
      recognitionRef.current.onend = null;
      recognitionRef.current.abort();
      recognitionRef.current = null;
    }
    if (localStopTimerRef.current !== null) window.clearTimeout(localStopTimerRef.current);
    if (localRecorderRef.current) {
      localRecorderRef.current.onstop = null;
      if (localRecorderRef.current.state === "recording") localRecorderRef.current.stop();
    }
    localStreamRef.current?.getTracks().forEach((track) => track.stop());
  }, []);

  function update<K extends keyof BookingDetails>(key: K, value: BookingDetails[K]) {
    setDetails((current) => ({ ...current, [key]: value }));
    if (voiceFollowUpField && voiceFollowUpDetailKeys[voiceFollowUpField] === key) {
      setVoiceFollowUpField(null);
    }
  }

  function selectProgram(program: string) {
    const nextProgram = availablePrograms.find((item) => item.slug === program);
    setDetails((current) => ({
      ...current,
      program,
      format: nextProgram?.sessionTypes.includes(current.format) ? current.format : "",
    }));
  }

  function selectDate(date: string) {
    if (!availableDateSet.has(date)) return;
    setDetails((current) => ({ ...current, date, time: "" }));
    setTimePeriod("MORNING");
    if (calendarOpen) closeCalendar();
  }

  function openCalendar() {
    const baseDate = details.date && availableDateSet.has(details.date) ? details.date : today;
    setCalendarMonth(startOfMonth(baseDate));
    setCalendarOpen(true);
  }

  function closeCalendar() {
    setCalendarOpen(false);
    window.requestAnimationFrame(() => calendarButtonRef.current?.focus());
  }

  function handleCalendarKeyDown(event: ReactKeyboardEvent<HTMLDivElement>) {
    if (event.key === "Escape") {
      event.preventDefault();
      closeCalendar();
      return;
    }

    if (event.key !== "Tab") return;

    const focusable = Array.from(
      event.currentTarget.querySelectorAll<HTMLElement>("button:not([disabled])"),
    );
    if (focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  function handleTimePeriodKeyDown(event: ReactKeyboardEvent<HTMLDivElement>) {
    if (!["ArrowLeft", "ArrowRight", "Home", "End"].includes(event.key)) return;
    event.preventDefault();
    const currentIndex = timePeriodOptions.findIndex((period) => period.value === timePeriod);
    const nextIndex = event.key === "Home"
      ? 0
      : event.key === "End"
        ? timePeriodOptions.length - 1
        : (currentIndex + (event.key === "ArrowRight" ? 1 : -1) + timePeriodOptions.length)
          % timePeriodOptions.length;
    setTimePeriod(timePeriodOptions[nextIndex].value);
    window.requestAnimationFrame(() => {
      event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="tab"]')[nextIndex]?.focus();
    });
  }

  function parseSessionType(value: string): BookingDetails["format"] {
    return value === "ONLINE" || value === "DISTANCE" || value === "IN_PERSON" ? value : "";
  }

  async function fillFromVoice(transcript: string) {
    setVoiceProcessing(true);
    setVoiceMessage("");
    try {
      const currentFields = {
        fullName: details.name,
        countryCode: details.countryCode,
        phone: details.phone,
        email: details.email,
        city: details.city,
        country: details.country,
        programSlug: details.program,
        sessionType: details.format,
        date: details.date,
        time: details.time,
      };
      const extraction = await extractVoiceBooking(
        transcript,
        locale,
        currentFields,
        voiceFollowUpField,
      );
      if (extraction.extractedFields.length === 0 && !extraction.followUpField) {
        setVoiceMessage(t.bookingVoiceNoMatches);
        return;
      }

      const matchedProgram = availablePrograms.find((program) => program.slug === extraction.programSlug);
      const requestedFormat = parseSessionType(extraction.sessionType ?? "");
      const requestedTime = extraction.time && availableTimes.includes(extraction.time)
        ? extraction.time
        : null;
      setVoiceFollowUpField(extraction.followUpField);
      setDetails((current) => {
        const extractedCountryCode = normalizeCountryCode(extraction.countryCode);
        const extractedRegion: CountryCode = extractedCountryCode === "+91" ? "IN"
          : extractedCountryCode === "+44" ? "GB"
          : extractedCountryCode === "+971" ? "AE"
          : extractedCountryCode === "+65" ? "SG"
          : extractedCountryCode === "+60" ? "MY"
          : extractedCountryCode === "+94" ? "LK"
          : extractedCountryCode === "+64" ? "NZ"
          : extractedCountryCode === "+49" ? "DE"
          : extractedCountryCode === "+33" ? "FR"
          : extractedCountryCode === "+61" ? "AU"
          : extractedCountryCode === "+1" ? "US"
          : current.phoneRegion;
        const nextProgram = matchedProgram?.slug
          ?? (programsLoading
            ? extraction.programSlug ?? current.program
            : current.program || requestedProgram);
        const nextProgramData = availablePrograms.find((program) => program.slug === nextProgram);
        const nextFormat = requestedFormat
          && (
            programsLoading
              ? Boolean(nextProgram)
              : nextProgram
                ? nextProgramData?.sessionTypes.includes(requestedFormat)
                : true
          )
          ? requestedFormat
          : current.format;
        return {
          ...current,
          name: extraction.fullName ?? current.name,
          countryCode: extractedCountryCode ?? current.countryCode,
          phoneRegion: extractedRegion,
          phone: extraction.phone ?? current.phone,
          email: extraction.email ?? current.email,
          city: extraction.city ?? current.city,
          country: extraction.country ?? current.country,
          program: nextProgram,
          format: nextFormat,
          date: extraction.date ?? current.date,
          time: requestedTime ?? current.time,
        };
      });
      if (requestedTime) setTimePeriod(timePeriodFor(requestedTime));
      setVoiceMessage(extraction.provider === "OLLAMA" ? t.bookingVoiceReview : t.bookingVoiceRulesFallback);
    } catch {
      setVoiceMessage(t.bookingVoiceExtractionError);
    } finally {
      setVoiceProcessing(false);
    }
  }

  async function startLocalWhisperRecording() {
    if (!localVoiceAiEnabled) {
      setVoiceMessage(t.bookingVoiceLocalUnavailable);
      return;
    }
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      setVoiceMessage(t.voiceUnsupported);
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      localStreamRef.current = stream;
      localChunksRef.current = [];
      const mimeType = MediaRecorder.isTypeSupported("audio/webm;codecs=opus")
        ? "audio/webm;codecs=opus"
        : "";
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      localRecorderRef.current = recorder;
      recorder.ondataavailable = (event) => {
        if (event.data.size > 0) localChunksRef.current.push(event.data);
      };
      recorder.onerror = () => {
        localStreamRef.current?.getTracks().forEach((track) => track.stop());
        localStreamRef.current = null;
        localRecorderRef.current = null;
        setLocalRecording(false);
        setVoiceListening(false);
        setVoiceMessage(t.bookingVoiceError);
      };
      recorder.onstop = () => {
        if (localStopTimerRef.current !== null) window.clearTimeout(localStopTimerRef.current);
        localStopTimerRef.current = null;
        localStreamRef.current?.getTracks().forEach((track) => track.stop());
        localStreamRef.current = null;
        localRecorderRef.current = null;
        setLocalRecording(false);
        setVoiceListening(false);

        const recording = new Blob(localChunksRef.current, { type: recorder.mimeType || "audio/webm" });
        localChunksRef.current = [];
        if (recording.size === 0) {
          setVoiceMessage(t.bookingVoiceNoMatches);
          return;
        }

        setVoiceProcessing(true);
        void transcribeVoiceLocally(recording)
          .then(async (result) => {
            setVoiceTranscript(result.transcript);
            await fillFromVoice(result.transcript);
          })
          .catch(() => {
            setVoiceProcessing(false);
            setVoiceMessage(t.bookingVoiceLocalUnavailable);
          });
      };
      recorder.start(1000);
      setLocalRecording(true);
      setVoiceListening(true);
      setVoiceMessage(t.bookingVoiceLocalRecording);
      localStopTimerRef.current = window.setTimeout(() => {
        if (recorder.state === "recording") recorder.stop();
      }, MAX_LOCAL_RECORDING_MS);
    } catch {
      localStreamRef.current?.getTracks().forEach((track) => track.stop());
      localStreamRef.current = null;
      localRecorderRef.current = null;
      setLocalRecording(false);
      setVoiceListening(false);
      setVoiceMessage(t.bookingVoiceError);
    }
  }

  function toggleVoiceRecognition() {
    if (voiceListening) {
      if (localRecording) {
        if (localRecorderRef.current?.state === "recording") localRecorderRef.current.stop();
        return;
      }
      stopRecognitionRef.current = true;
      recognitionRef.current?.stop();
      return;
    }

    const Recognition = window.SpeechRecognition ?? window.webkitSpeechRecognition;
    if (!Recognition) {
      if (localVoiceAiEnabled) {
        void startLocalWhisperRecording();
      } else {
        setVoiceMessage(t.voiceUnsupported);
      }
      return;
    }
    const RecognitionConstructor: SpeechRecognitionConstructor = Recognition;

    const recognition = new RecognitionConstructor();
    recognitionFailedRef.current = false;
    stopRecognitionRef.current = false;
    committedTranscriptRef.current = "";
    finalTranscriptRef.current = "";
    setVoiceTranscript("");
    setVoiceMessage("");

    function listen(activeRecognition: SpeechRecognition) {
      activeRecognition.lang = language === "en" ? "en-IN" : "ta-IN";
      activeRecognition.continuous = true;
      activeRecognition.interimResults = true;
      activeRecognition.onresult = (event) => {
        const results = Array.from(event.results);
        finalTranscriptRef.current = results
          .map((result) => result[0]?.transcript ?? "")
          .join(" ")
          .trim();
        setVoiceTranscript(
          [committedTranscriptRef.current, finalTranscriptRef.current].filter(Boolean).join(" "),
        );
      };
      activeRecognition.onerror = (event) => {
        if (event.error !== "no-speech" && event.error !== "aborted") {
          recognitionFailedRef.current = true;
          setVoiceMessage(t.bookingVoiceError);
        }
      };
      activeRecognition.onend = () => {
        const segment = finalTranscriptRef.current;
        if (segment) {
          committedTranscriptRef.current = [committedTranscriptRef.current, segment]
            .filter(Boolean)
            .join(" ");
          setVoiceTranscript(committedTranscriptRef.current);
        }
        finalTranscriptRef.current = "";

        if (recognitionFailedRef.current) {
          recognitionRef.current = null;
          setVoiceListening(false);
          if (committedTranscriptRef.current) {
            void fillFromVoice(committedTranscriptRef.current);
          }
          return;
        }

        if (stopRecognitionRef.current) {
          recognitionRef.current = null;
          setVoiceListening(false);
          stopRecognitionRef.current = false;
          if (committedTranscriptRef.current) {
            void fillFromVoice(committedTranscriptRef.current);
          } else {
            setVoiceMessage(t.bookingVoiceNoMatches);
          }
          return;
        }

        try {
          const nextRecognition = new RecognitionConstructor();
          recognitionRef.current = nextRecognition;
          listen(nextRecognition);
        } catch {
          recognitionRef.current = null;
          setVoiceListening(false);
          setVoiceMessage(t.bookingVoiceError);
        }
      };
      activeRecognition.start();
    }

    try {
      recognitionRef.current = recognition;
      listen(recognition);
      setVoiceListening(true);
    } catch {
      recognitionRef.current = null;
      setVoiceMessage(t.bookingVoiceError);
    }
  }

  function validateAndContinue() {
    if (!formRef.current?.reportValidity()) return;
    if (step === 1 && !phoneValid) {
      setSubmissionError("Enter a valid phone number for the selected country.");
      return;
    }
    setSubmissionError("");
    setStep((current) => Math.min(current + 1, 4));
  }

  async function copyBookingReference() {
    setCopyError("");
    try {
      if (navigator.clipboard?.writeText) {
        try {
          await navigator.clipboard.writeText(reference);
        } catch {
          const textArea = document.createElement("textarea");
          textArea.value = reference;
          textArea.style.position = "fixed";
          textArea.style.opacity = "0";
          document.body.appendChild(textArea);
          textArea.select();
          const copied = document.execCommand("copy");
          textArea.remove();
          if (!copied) throw new Error("Copy is unavailable");
        }
      } else {
        const textArea = document.createElement("textarea");
        textArea.value = reference;
        textArea.style.position = "fixed";
        textArea.style.opacity = "0";
        document.body.appendChild(textArea);
        textArea.select();
        const copied = document.execCommand("copy");
        textArea.remove();
        if (!copied) throw new Error("Copy is unavailable");
      }
      setReferenceCopied(true);
      window.setTimeout(() => setReferenceCopied(false), 1800);
    } catch {
      setReferenceCopied(false);
      setCopyError("Could not copy the reference. Please select and copy it manually.");
    }
  }

  async function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (step < 4) {
      validateAndContinue();
      return;
    }
    if (submissionStarted.current || submitting || !formRef.current?.reportValidity()) return;
    if (!selectedProgram || !details.format || !selectedAvailability || !details.time) {
      setSubmissionError(t.bookingNoPrograms);
      return;
    }
    if (!details.wellnessCategoryId) {
      setSubmissionError("Select a wellness category.");
      return;
    }
    if (!details.healingPurpose.trim()) {
      setSubmissionError("Healing purpose is required.");
      return;
    }
    if (details.format === "DISTANCE" && !details.clientPhotoUrl) {
      setSubmissionError("A client photo is required for Distance Healing.");
      return;
    }
    if (!details.privacyConsent || !details.disclaimerConsent) {
      setSubmissionError("Privacy consent and wellness disclaimer consent are required.");
      return;
    }
    if (!phoneValid) {
      setSubmissionError("Enter a valid phone number for the selected country.");
      return;
    }
    const phoneE164 = normalizeInternationalPhone(details.phone, details.phoneRegion);
    if (!phoneE164) {
      setSubmissionError("Enter a valid phone number for the selected country.");
      return;
    }
    setSubmissionError("");
    submissionStarted.current = true;
    setSubmitting(true);
    try {
      const bookingRequest: BookingRequest = {
        fullName: details.name.trim(),
        phoneE164,
        ...(details.email.trim() ? { email: details.email.trim() } : {}),
        ...(details.city.trim() ? { city: details.city.trim() } : {}),
        ...(details.country.trim() ? { country: details.country.trim() } : {}),
        programSlug: selectedProgram,
        requestedStartAt: bookingTimeToIndiaIso(details.date, details.time),
        timezone: APP_TIME_ZONE,
        sessionType: details.format,
        privacyConsentAccepted: details.privacyConsent,
        wellnessDisclaimerAccepted: details.disclaimerConsent,
        emailNotificationsConsentAccepted: details.emailNotificationsConsent,
        whatsappNotificationsConsentAccepted: details.whatsappNotificationsConsent,
        healerId: selectedAvailability.healerId,
        healingPurpose: details.healingPurpose.trim(),
        preferredTimeSlot: details.preferredTimeSlot.trim() || details.time,
        ...(details.format === "DISTANCE" ? { clientPhotoUrl: details.clientPhotoUrl } : {}),
        wellnessCategoryId: details.wellnessCategoryId,
        ...(details.wellnessSubcategoryId ? { wellnessSubcategoryId: details.wellnessSubcategoryId } : {}),
        ...(details.wellnessProgramId ? { wellnessProgramId: details.wellnessProgramId } : {}),
      };
      const fingerprint = JSON.stringify(bookingRequest);
      const idempotencyKey = bookingAttempt.current?.fingerprint === fingerprint
        ? bookingAttempt.current.key
        : crypto.randomUUID();
      bookingAttempt.current = { fingerprint, key: idempotencyKey };
      const result = customerSessionActive()
        ? await submitCustomerBooking(bookingRequest, idempotencyKey)
        : await submitBooking(bookingRequest, idempotencyKey);
      bookingAttempt.current = null;
      setReference(result.bookingReference);
      setStep(5);
    } catch (error) {
      submissionStarted.current = false;
      setSubmissionError(error instanceof Error ? error.message : t.bookingSubmissionError);
    } finally {
      setSubmitting(false);
    }
  }

  if (step === 5) {
    return (
      <main className="booking-wizard booking-confirmation-page">
        <section className="booking-confirmation" role="status" aria-live="polite">
          <CheckCircle2 size={54} aria-hidden="true" />
          <h1 className="serif">Booking successful</h1>
          <p>{t.bookingConfirmationCopy}</p>
          <div className="booking-reference-block">
            <span className="booking-reference-label">{t.bookingReference}</span>
            <div className="booking-reference-row">
              <strong className="booking-reference">{reference}</strong>
              <button
                className="booking-copy-button"
                type="button"
                onClick={copyBookingReference}
                aria-label={`Copy booking reference ${reference}`}
              >
                <Copy size={15} aria-hidden="true" />
                {referenceCopied ? "Copied" : "Copy"}
              </button>
            </div>
            {copyError && <p className="booking-copy-error" role="alert">{copyError}</p>}
          </div>
          <p className="booking-status-line">
            {t.bookingRequestStatus}: <strong className="booking-status-badge">PENDING</strong>
          </p>
          <Link className="btn btn-primary" href="/">Return to Home</Link>
        </section>
      </main>
    );
  }

  return (
    <main className="booking-wizard">
      <div className="booking-wizard-content">
        <div className="booking-wizard-intro">
          <span className="eyebrow">{t.wellnessProfile}</span>
          <h1 className="serif">{t.bookingTitle}</h1>
          <p>{t.bookingCopy}</p>
        </div>

        <ol className="booking-progress" aria-label={t.bookingStepsAria}>
          {t.bookingStepLabels.map((label, index) => {
            const number = index + 1;
            return (
              <li className={number === step ? "current" : number < step ? "complete" : ""} key={label}>
                <span aria-current={number === step ? "step" : undefined}>{number < step ? "✓" : number}</span>
                <small>{label}</small>
              </li>
            );
          })}
        </ol>

        <form className="booking-wizard-form" ref={formRef} onSubmit={submitRequest} noValidate>
          <fieldset className="booking-step-panel" disabled={step !== 1} hidden={step !== 1}>
            <legend>{t.bookingStepLabels[0]}</legend>
            <p className="booking-step-copy">{t.bookingPersonalPrompt}</p>
            <div className="booking-voice-input">
              <button
                className="booking-secondary-button"
                type="button"
                onClick={toggleVoiceRecognition}
                disabled={voiceProcessing}
                aria-pressed={voiceListening}
              >
                {voiceListening ? <Square size={15} aria-hidden="true" /> : <Mic size={16} aria-hidden="true" />}
                {voiceListening ? t.bookingVoiceStop : t.bookingVoiceStart}
              </button>
              {localVoiceAiEnabled && (
                <button
                  className="booking-secondary-button"
                  type="button"
                  onClick={() => void startLocalWhisperRecording()}
                  disabled={voiceProcessing || voiceListening}
                >
                  <Mic size={15} aria-hidden="true" />
                  {t.bookingVoiceLocalStart}
                </button>
              )}
              <p>{t.bookingVoiceDisclosure}</p>
              {voiceListening && <p role="status">{t.listening}</p>}
              {localRecording && <p role="status">{t.bookingVoiceLocalRecording}</p>}
              {voiceProcessing && <p role="status">{t.bookingVoiceProcessing}</p>}
              {voiceTranscript && <p className="booking-voice-transcript"><strong>{t.bookingVoiceTranscript}:</strong> {voiceTranscript}</p>}
              {voiceMessage && <p role="status" aria-live="polite">{voiceMessage}</p>}
              {voiceFollowUpField && (
                <p role="status" aria-live="polite">{voiceFollowUpPrompts[voiceFollowUpField]}</p>
              )}
            </div>
            <div className="booking-fields-grid">
              <label className="wide-field"><span className="booking-field-label">{t.fullName}<span className="booking-required-mark" aria-hidden="true">*</span></span><input name="name" placeholder={t.fullName} autoComplete="name" required minLength={2} value={details.name} onChange={(event) => update("name", event.target.value)} /></label>
              <div className="wide-field">
                <CountryPhoneField
                  region={details.phoneRegion}
                  nationalNumber={details.phone}
                  phoneLabel={t.phone}
                  countryLabel={t.bookingCountryCode}
                  optionalPhoneFormat={t.bookingPhoneFormat}
                  namePrefix="booking"
                  onValidityChange={setPhoneValid}
                  onChange={(region, nationalNumber) => {
                    setDetails((current) => ({
                      ...current,
                      phoneRegion: region,
                      countryCode: `+${getCountryCallingCode(region)}`,
                      phone: nationalNumber,
                    }));
                  }}
                />
              </div>
              <label><span className="booking-field-label">{t.bookingEmail}<small>{t.bookingOptional}</small></span><input name="email" type="email" placeholder="name@example.com" autoComplete="email" value={details.email} onChange={(event) => update("email", event.target.value)} /></label>
              <label><span className="booking-field-label">{t.bookingCity}<small>{t.bookingOptional}</small></span><input name="city" placeholder={t.bookingCity} autoComplete="address-level2" value={details.city} onChange={(event) => update("city", event.target.value)} /></label>
              <label><span className="booking-field-label">{t.bookingCountry}<small>{t.bookingOptional}</small></span><input name="country" placeholder={t.bookingCountry} autoComplete="country-name" value={details.country} onChange={(event) => update("country", event.target.value)} /></label>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 2} hidden={step !== 2}>
            <legend>{t.bookingStepLabels[1]}</legend>
            <p className="booking-step-copy">{t.bookingProgramPrompt}</p>
            <div className="booking-wellness-category-grid">
              {wellnessLoading && <p className="booking-step-copy" role="status">{t.contentLoading}</p>}
              {wellnessLoadError && (
                <div className="booking-load-state" role="alert">
                  <p className="booking-error">{wellnessLoadError}</p>
                  <button className="booking-secondary-button" type="button" onClick={()=>{
                    setWellnessLoading(true);
                    setWellnessLoadError("");
                    getWellnessCategories()
                      .then((result)=>{setWellnessCategories(result);setWellnessLoadError("");})
                      .catch(()=>{setWellnessCategories([]);setWellnessLoadError(t.contentUnavailable);})
                      .finally(()=>setWellnessLoading(false));
                  }}>Retry</button>
                </div>
              )}
              {!wellnessLoading && wellnessCategories.length === 0 && !wellnessLoadError && <p className="booking-step-copy">No wellness categories are available.</p>}
              {wellnessCategories.length > 0 && (
                <CompactWellnessSelect
                  label={<><span>Wellness Category</span><span className="booking-required-mark" aria-hidden="true">*</span></>}
                  placeholder="Select a wellness category"
                  options={wellnessCategories.map((category)=>({value:category.id,label:category.name}))}
                  value={details.wellnessCategoryId}
                  required
                  onChange={(value)=>{
                    update("wellnessCategoryId",value);
                    setDetails(current=>({...current,wellnessSubcategoryId:"",wellnessProgramId:""}));
                    setWellnessPrograms([]);
                  }}
                />
              )}
              {details.wellnessCategoryId && (
                <CompactWellnessSelect
                  label={<><span>Wellness Subcategory</span><small>(Optional)</small></>}
                  placeholder="Skip subcategory"
                  options={[
                    {value:"",label:"Skip subcategory"},
                    ...wellnessSubcategories.map((subcategory)=>({value:subcategory.id,label:subcategory.name}))
                  ]}
                  value={details.wellnessSubcategoryId}
                  onChange={(value)=>{
                    update("wellnessSubcategoryId",value);
                    setDetails(current=>({...current,wellnessProgramId:""}));
                    setWellnessPrograms([]);
                  }}
                />
              )}
              {details.wellnessSubcategoryId && (
                <CompactWellnessSelect
                  label={<><span>Wellness Program / Service</span><small>(Optional)</small></>}
                  placeholder="Skip program / service"
                  options={[
                    {value:"",label:"Skip program / service"},
                    ...availableWellnessPrograms.map((program)=>({value:program.id,label:program.name}))
                  ]}
                  value={details.wellnessProgramId}
                  onChange={(value)=>update("wellnessProgramId",value)}
                />
              )}
              {details.wellnessSubcategoryId && (
                <div className="booking-wellness-description">
                  <small>Description</small>
                  <p>{wellnessSubcategories.find(item=>item.id===details.wellnessSubcategoryId)?.description || "Complementary wellness support."}</p>
                </div>
              )}
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 3} hidden={step !== 3}>
            <legend>{t.bookingStepLabels[2]}</legend>
            <p className="booking-step-copy">{t.bookingTimePrompt}</p>
            <div className="booking-fields-grid booking-preferred-time-fields">
              <label className="booking-format-field">
                <span className="booking-format-label"><span className="booking-field-label">{t.bookingPreferredFormat}<span className="booking-required-mark" aria-hidden="true">*</span></span></span>
                <select name="format" required value={details.format} onChange={(event) => update("format", parseSessionType(event.target.value))}>
                  <option value="">{t.bookingSelectFormat}</option>
                  {sessionFormatOptions.filter((option) => visibleSessionTypes.includes(option.value)).map((option) =>
                    <option key={option.value} value={option.value}>{option.label}</option>)}
                </select>
                <small>{t.bookingFormatAvailabilityNote}</small>
              </label>
              <label className="booking-format-field">
                <span className="booking-format-label"><span className="booking-field-label">Healing purpose<span className="booking-required-mark" aria-hidden="true">*</span></span></span>
                <input
                  required
                  maxLength={500}
                  placeholder="Describe the condition or healing need"
                  value={details.healingPurpose}
                  onChange={(event) => update("healingPurpose", event.target.value)}
                />
              </label>
              <label className="booking-format-field">
                <span className="booking-format-label">Preferred time slot</span>
                <input
                  maxLength={80}
                  value={details.preferredTimeSlot}
                  onChange={(event) => update("preferredTimeSlot", event.target.value)}
                  placeholder="For example, 6:00 PM"
                />
              </label>
              {details.format === "DISTANCE" && (
                <label className="booking-format-field">
                  <span className="booking-format-label"><span className="booking-field-label">Client photo<span className="booking-required-mark" aria-hidden="true">*</span></span></span>
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    required
                    onChange={(event) => {
                      const file = event.target.files?.[0];
                      if (!file) {
                        update("clientPhotoUrl", "");
                        return;
                      }
                      if (file.size > 5 * 1024 * 1024) {
                        setSubmissionError("The client photo must be 5 MB or smaller.");
                        event.target.value = "";
                        update("clientPhotoUrl", "");
                        return;
                      }
                      const reader = new FileReader();
                      reader.onload = () => update("clientPhotoUrl", typeof reader.result === "string" ? reader.result : "");
                      reader.readAsDataURL(file);
                    }}
                  />
                </label>
              )}
              <div className="booking-date-time-layout">
                <div className="booking-date-column">
                  <div className="booking-selection-heading">
                    <div>
                      <span>Choose your preferred date</span>
                      <small>Quick dates</small>
                    </div>
                    <button
                      ref={calendarButtonRef}
                      className="booking-calendar-button"
                      type="button"
                      aria-haspopup="dialog"
                      aria-controls="booking-calendar-dialog"
                      aria-expanded={calendarOpen}
                      onClick={openCalendar}
                    >
                      <CalendarDays size={16} aria-hidden="true" />
                      Choose date
                    </button>
                  </div>
                  {availabilityLoading ? (
                    <p className="booking-step-copy" role="status">{t.contentLoading}</p>
                  ) : dateCards.length > 0 ? (
                    <div className="booking-date-card-grid">
                      {dateCards.map((item) => {
                        const parts = dateCardParts(item.date);
                        return (
                          <button
                            type="button"
                            className={`booking-date-card ${details.date === item.date ? "selected" : ""}`}
                            aria-pressed={details.date === item.date}
                            onClick={() => selectDate(item.date)}
                            key={item.date}
                          >
                            <span>{parts.weekday}</span>
                            <strong>{parts.day}</strong>
                            <small>{parts.month}</small>
                          </button>
                        );
                      })}
                    </div>
                  ) : (
                    <p className="booking-no-availability">{availabilityLoadError ? "" : "No available dates are currently listed."}</p>
                  )}
                  {calendarOpen && (
                    <div
                      className="booking-calendar-overlay"
                      onMouseDown={(event) => {
                        if (event.target === event.currentTarget) closeCalendar();
                      }}
                    >
                      <div
                        ref={calendarDialogRef}
                        id="booking-calendar-dialog"
                        className="booking-calendar-popup"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby="booking-calendar-title"
                        aria-describedby="booking-calendar-help"
                        onKeyDown={handleCalendarKeyDown}
                      >
                        <div className="booking-calendar-head">
                          <button type="button" aria-label="Previous month" onClick={() => setCalendarMonth(addMonths(calendarMonth, -1))}>
                            <ChevronLeft size={18} />
                          </button>
                          <strong id="booking-calendar-title">{new Intl.DateTimeFormat("en-IN", { month: "long", year: "numeric", timeZone: "UTC" }).format(dateFromIso(calendarMonth))}</strong>
                          <button type="button" aria-label="Next month" onClick={() => setCalendarMonth(addMonths(calendarMonth, 1))}>
                            <ChevronRight size={18} />
                          </button>
                          <button data-calendar-close type="button" aria-label="Close calendar" onClick={closeCalendar}>
                            <X size={18} />
                          </button>
                        </div>
                        <div className="booking-calendar-weekdays" aria-hidden="true">
                          {["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].map((day) => <span key={day}>{day}</span>)}
                        </div>
                        <div className="booking-calendar-grid">
                          {calendarDays(calendarMonth).map((day) => {
                            const date = dateToIso(day);
                            const available = availableDateSet.has(date);
                            const past = date < today;
                            const disabled = past || !available;
                            return (
                              <button
                                type="button"
                                disabled={disabled}
                                className={details.date === date ? "selected" : ""}
                                aria-label={available ? `Available date ${date}` : `Unavailable date ${date}`}
                                onClick={() => selectDate(date)}
                                key={date}
                              >
                                {day.getUTCDate()}
                              </button>
                            );
                          })}
                        </div>
                        <p id="booking-calendar-help" className="booking-calendar-help">Past and unavailable dates are disabled.</p>
                      </div>
                    </div>
                  )}
                  {availabilityLoadError && (
                    <div className="booking-load-state" role="alert">
                      <p className="booking-error">{availabilityLoadError}</p>
                      <button className="booking-secondary-button" type="button" onClick={() => {
                        setAvailabilityLoading(true);
                        setAvailabilityLoadError("");
                        setAvailabilityRetry((current) => current + 1);
                      }}>Retry</button>
                    </div>
                  )}
                  <aside className="booking-practice-closures" aria-label="Upcoming practice closures">
                    <strong>Upcoming practice closures</strong>
                    {practiceClosuresError ? (
                      <div role="alert">
                        <p>{practiceClosuresError}</p>
                        <button
                          className="booking-secondary-button"
                          type="button"
                          onClick={() => {
                            setPracticeClosuresError("");
                            setPracticeClosuresLoaded(false);
                            setPracticeClosuresRetry((current) => current + 1);
                          }}
                        >
                          Retry
                        </button>
                      </div>
                    ) : !practiceClosuresLoaded ? (
                      <p role="status">{t.contentLoading}</p>
                    ) : practiceClosures.length > 0 ? (
                      <ul>
                        {practiceClosures.map((closure) => {
                          const weekdays = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
                          const dateRange = closure.recurrenceWeekday !== null
                            ? `Every ${weekdays[closure.recurrenceWeekday] ?? "week"}, starting ${closure.startDate}`
                            : closure.endDate && closure.endDate !== closure.startDate
                              ? `${closure.startDate} to ${closure.endDate}`
                              : closure.startDate;
                          const timeRange = closure.startTime && closure.endTime
                            ? `, ${closure.startTime.slice(0, 5)}–${closure.endTime.slice(0, 5)}`
                            : "";
                          return (
                            <li key={`${closure.name}-${closure.startDate}-${closure.type}-${closure.startTime ?? "all-day"}`}>
                              <span>{closure.name}</span>
                              <small>{closure.type.replaceAll("_", " ")} · {dateRange}{timeRange}</small>
                            </li>
                          );
                        })}
                      </ul>
                    ) : (
                      <p>No practice closures are listed for the next 90 days.</p>
                    )}
                  </aside>
                </div>
                <div className="booking-time-column">
                  <div className="booking-selection-heading">
                    <div>
                      <span>{t.bookingSelectTime}</span>
                      <small>{details.date ? `Available for ${details.date}` : "Select a date to view times"}</small>
                    </div>
                    <span className="booking-timezone"><Clock3 size={15} aria-hidden="true" /> India Standard Time (IST)</span>
                  </div>
                  {availableTimes.length > 0 ? (
                    <>
                      <div
                        className="booking-time-tabs"
                        role="tablist"
                        aria-label="Appointment time periods"
                        onKeyDown={handleTimePeriodKeyDown}
                      >
                        {timePeriodOptions.map((period) => (
                          <button
                            type="button"
                            role="tab"
                            aria-selected={timePeriod === period.value}
                            tabIndex={timePeriod === period.value ? 0 : -1}
                            className={timePeriod === period.value ? "selected" : ""}
                            onClick={() => setTimePeriod(period.value)}
                            key={period.value}
                          >
                            <span>{period.label}</span>
                            <small>{period.range}</small>
                          </button>
                        ))}
                      </div>
                      <div className="booking-time-grid" role="radiogroup" aria-label={`${timePeriod.toLowerCase()} appointment times`}>
                        {periodTimes.map((time) => {
                          const available = availableTimeSet.has(time);
                          return (
                            <button
                              type="button"
                              role="radio"
                              aria-checked={details.time === time}
                              aria-label={`${formatTime12Hour(time)} ${available ? "available" : "unavailable"}`}
                              disabled={!available}
                              className={`${details.time === time ? "selected" : ""} ${available ? "available" : "unavailable"}`}
                              onClick={() => update("time", time)}
                              key={time}
                            >
                              {formatTime12Hour(time)}
                            </button>
                          );
                        })}
                      </div>
                    </>
                  ) : (
                    <p className="booking-no-availability">
                      {details.date ? "No slots are available for this date." : "Choose an available date to see appointment times."}
                    </p>
                  )}
                  <input type="hidden" name="time" required value={details.time} />
                </div>
              </div>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 4} hidden={step !== 4}>
            <legend>{t.bookingReviewTitle}</legend>
            <div className="booking-review-grid">
              <div><small>Selected Wellness Category</small><strong>{selectedProgramName}</strong></div>
              <div><small>Wellness Category</small><strong>{selectedWellnessCategoryName || "—"}</strong></div>
              <div><small>Wellness Subcategory (Optional)</small><strong>{selectedWellnessSubcategoryName || "—"}</strong></div>
              <div><small>Wellness Program / Service (Optional)</small><strong>{availableWellnessPrograms.find(item=>item.id===details.wellnessProgramId)?.name || "—"}</strong></div>
              <div><small>{t.fullName}</small><strong>{details.name}</strong></div>
              <div><small>{t.phone}</small><strong>{details.countryCode} {details.phone}</strong></div>
              <div><small>{t.bookingEmail}</small><strong>{details.email || "—"}</strong></div>
              <div><small>{t.bookingCity} / {t.bookingCountry}</small><strong>{[details.city, details.country].filter(Boolean).join(", ") || "—"}</strong></div>
              <div><small>{t.bookingPreferredFormat}</small><strong>{details.format === "ONLINE" ? t.bookingFormats[0] : details.format === "DISTANCE" ? t.bookingFormats[1] : t.bookingFormats[2]}</strong></div>
              <div><small>{t.date} &amp; {t.bookingSelectTime}</small><strong>{details.date} · {details.time} · {APP_TIME_ZONE_LABEL}</strong></div>
              <div><small>{t.bookingHealingPurpose}</small><strong>{details.healingPurpose || "—"}</strong></div>
              <div><small>{t.bookingPreferredTimeNote}</small><strong>{details.preferredTimeSlot || "—"}</strong></div>
              <div><small>{t.emailNotificationsTitle}</small><strong>{details.emailNotificationsConsent ? t.bookingSelected : t.bookingNotSelected}</strong></div>
              <div><small>{t.whatsappNotificationsTitle}</small><strong>{details.whatsappNotificationsConsent ? t.bookingSelected : t.bookingNotSelected}</strong></div>
            </div>
            <label className="booking-consent"><input type="checkbox" required checked={details.privacyConsent} onChange={(event) => update("privacyConsent", event.target.checked)} /><span><strong><span>{t.bookingPrivacyConsent}</span><span className="booking-required-mark" aria-hidden="true">*</span></strong><small>{t.bookingPrivacyCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" required checked={details.disclaimerConsent} onChange={(event) => update("disclaimerConsent", event.target.checked)} /><span><strong><span>{t.bookingDisclaimerConsent}</span><span className="booking-required-mark" aria-hidden="true">*</span></strong><small>{t.disclaimer}</small></span></label>
            <label className="booking-consent"><input type="checkbox" checked={details.emailNotificationsConsent} disabled={!details.email} onChange={(event) => update("emailNotificationsConsent", event.target.checked)} /><span><strong>{t.emailNotificationsTitle}</strong><small>{t.emailNotificationsCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" checked={details.whatsappNotificationsConsent} onChange={(event) => update("whatsappNotificationsConsent", event.target.checked)} /><span><strong>{t.whatsappNotificationsTitle}</strong><small>{t.whatsappNotificationsCopy}</small></span></label>
          </fieldset>

          {submissionError && <p className="booking-error" role="alert">{submissionError}</p>}
          <div className="booking-wizard-actions">
            {step > 1 && <button className="booking-secondary-button" type="button" onClick={() => setStep((current) => Math.max(current - 1, 1))}><ArrowLeft size={16} aria-hidden="true" />{t.bookingPrevious}</button>}
            {step < 4
              ? <button className="btn btn-primary" type="button" disabled={voiceListening || voiceProcessing || (step === 2 && (!details.wellnessCategoryId || !selectedProgram))} onClick={validateAndContinue}>{t.bookingNext}<ArrowRight size={16} aria-hidden="true" /></button>
              : <button className="btn btn-primary" type="submit" disabled={submitting}>{submitting ? t.bookingSubmitting : t.bookingConfirm}<CheckCircle2 size={17} aria-hidden="true" /></button>}
          </div>
        </form>
      </div>
    </main>
  );
}
