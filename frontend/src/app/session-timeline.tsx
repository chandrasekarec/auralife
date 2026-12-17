"use client";

import { useEffect, useMemo, useState } from "react";
import {
  Activity,
  CalendarDays,
  CheckCircle2,
  ChevronDown,
  Clock3,
  Download,
  FileText,
  RotateCcw,
  Search,
  XCircle,
} from "lucide-react";
import { formatDateTimeInIndia } from "../lib/time";
import styles from "./session-timeline.module.css";

type TimelineRequest = <T>(path: string, init?: RequestInit) => Promise<T>;
type TimelineDownload = (path: string, fileName: string) => Promise<void>;

type TimelineEvent = {
  id: string;
  eventReference: string;
  category: string;
  eventType: string;
  title: string;
  description: string;
  eventAt: string;
  status: string;
  sessionNumber: number | null;
  healerId: string | null;
  healerName: string | null;
  bookingReference: string | null;
  bookingId: string | null;
  importantMilestone: boolean;
  details: Record<string, unknown>;
};

type TimelineEpisode = {
  caseId: string;
  customerId: string;
  customerName: string;
  caseRef: string;
  title: string;
  status: string;
  startDate: string | null;
  completionDate: string | null;
  healerId: string | null;
  healerName: string | null;
  primaryConcern: string | null;
  preferredSessionFormat: string | null;
  preferredLanguage: string | null;
  healingService: string | null;
};

type TimelineResponse = {
  episode: TimelineEpisode;
  content: TimelineEvent[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export function SessionTimelinePanel({
  caseId,
  request,
  downloadReport,
  locale = "en",
  onOpenProgress,
  onOpenSession,
}: {
  caseId: string;
  request: TimelineRequest;
  downloadReport: TimelineDownload;
  locale?: "en" | "ta";
  onOpenProgress?: () => void;
  onOpenSession?: (event: TimelineEvent) => void;
}) {
  const [data, setData] = useState<TimelineResponse | null>(null);
  const [error, setError] = useState("");
  const [category, setCategory] = useState("ALL");
  const [status, setStatus] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [sessionNumber, setSessionNumber] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [expanded, setExpanded] = useState<string | null>(null);
  const [reportLocale, setReportLocale] = useState<"en" | "ta">(locale);

  useEffect(() => {
    if (!caseId) return;
    let active = true;
    const params = new URLSearchParams({
      page: String(page),
      size: "25",
      category,
    });
    if (status) params.set("status", status);
    if (from) params.set("from", from);
    if (to) params.set("to", to);
    if (sessionNumber) params.set("sessionNumber", sessionNumber);
    if (search.trim()) params.set("search", search.trim());
    request<TimelineResponse>(`/timeline/cases/${caseId}?${params.toString()}`)
      .then((value) => {
        if (active) setData(value);
      })
      .catch((cause: unknown) => {
        if (active) setError(cause instanceof Error
          ? cause.message : "Timeline could not be loaded.");
      });
    return () => { active = false; };
  }, [caseId, category, from, page, request, search, sessionNumber, status, to]);

  const episode = data?.episode;
  const events = data?.content ?? [];
  const statusOptions = useMemo(() => [
    "SCHEDULED", "CONFIRMED", "PENDING", "IN_PROGRESS", "COMPLETED",
    "CANCELLED", "RESCHEDULED", "NO_SHOW", "AWAITING_PROGRESS_ENTRY",
  ], []);

  async function download() {
    if (!caseId) return;
    await downloadReport(
      `/timeline/cases/${caseId}/report.pdf?locale=${reportLocale}`,
      `auralife-session-timeline-${caseId}-${reportLocale}.pdf`
    );
  }

  return <section className={styles.timeline}>
    <header className={styles.header}>
      <div>
        <span className={styles.eyebrow}>SESSION TIMELINE</span>
        <h3>{episode?.title || "Healing journey"}</h3>
        <p>{episode ? `${episode.caseRef} · ${episode.customerName}` : "Complete episode history"}</p>
      </div>
      <div className={styles.reportActions}>
        <select aria-label="Report language" value={reportLocale}
          onChange={(event) => setReportLocale(event.target.value as "en" | "ta")}>
          <option value="en">English PDF</option>
          <option value="ta">தமிழ் PDF</option>
        </select>
        <button type="button" onClick={() => void download()} disabled={!caseId}>
          <Download size={15}/> Download PDF
        </button>
      </div>
    </header>

    {episode && <div className={styles.episodeMeta}>
      <span><small>Customer ID</small><strong>{episode.customerId}</strong></span>
      <span><small>Case / Episode ID</small><strong>{episode.caseId}</strong></span>
      <span><small>Healing Service</small><strong>{episode.healingService || "—"}</strong></span>
      <span><small>Assigned Healer</small><strong>{episode.healerName || "Not assigned"}</strong></span>
      <span><small>Episode Status</small><strong>{episode.status}</strong></span>
    </div>}

    <div className={styles.filters}>
      <label className={styles.search}>
        <Search size={14}/>
        <input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); }}
          placeholder="Search timeline"/>
      </label>
      <select value={category} onChange={(event) => { setCategory(event.target.value); setPage(0); }}>
        <option value="ALL">All Events</option>
        <option value="SESSIONS">Sessions Only</option>
        <option value="BOOKINGS">Bookings Only</option>
        <option value="PROGRESS">Progress Updates</option>
        <option value="PAYMENTS">Payments</option>
        <option value="FOLLOW_UPS">Follow-ups</option>
        <option value="COMPLETED">Completed Events</option>
        <option value="UPCOMING">Upcoming Sessions</option>
        <option value="CANCELLED_RESCHEDULED">Cancelled / Rescheduled</option>
      </select>
      <select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }}>
        <option value="">All statuses</option>
        {statusOptions.map((item) => <option key={item} value={item}>{readable(item)}</option>)}
      </select>
      <label>From<input type="date" value={from} onChange={(event) => { setFrom(event.target.value); setPage(0); }}/></label>
      <label>To<input type="date" value={to} onChange={(event) => { setTo(event.target.value); setPage(0); }}/></label>
      <label>Session #<input type="number" min={1} max={18} value={sessionNumber}
        onChange={(event) => { setSessionNumber(event.target.value); setPage(0); }}/></label>
    </div>

    {error && <p className={styles.error} role="alert">{error}</p>}
    {!error && events.length === 0 &&
      <div className={styles.empty}><Activity size={24}/><p>No timeline events match the filters.</p></div>}

    <div className={styles.track}>
      {events.map((event) => {
        const isExpanded = expanded === event.id;
        const tone = toneFor(event.status);
        return <article className={`${styles.event} ${styles[tone]}`} key={event.id}>
          <div className={styles.marker}>
            {tone === "completed" ? <CheckCircle2 size={16}/> :
              tone === "cancelled" ? <XCircle size={16}/> :
              tone === "rescheduled" ? <RotateCcw size={16}/> :
              <Clock3 size={16}/>}
          </div>
          <button type="button" className={styles.card}
            onClick={() => setExpanded(isExpanded ? null : event.id)}
            aria-expanded={isExpanded}>
            <div className={styles.cardTop}>
              <div>
                <span className={styles.eventType}>{readable(event.eventType)}</span>
                <h4>{event.title}</h4>
              </div>
              <span className={`${styles.status} ${styles[tone]}`}>{readable(event.status)}</span>
            </div>
            <p>{event.description}</p>
            <div className={styles.cardMeta}>
              <span><CalendarDays size={13}/>{event.eventAt ? formatDateTimeInIndia(event.eventAt) : "—"}</span>
              {event.sessionNumber != null && <span>Session #{event.sessionNumber}</span>}
              {event.healerName && <span>{event.healerName}</span>}
              {event.bookingReference && <span>{event.bookingReference}</span>}
              <ChevronDown className={isExpanded ? styles.rotate : ""} size={15}/>
            </div>
          </button>
          {isExpanded && <div className={styles.details}>
            <div className={styles.detailsGrid}>
              {Object.entries(event.details).map(([key, value]) =>
                <div key={key}><small>{readable(key)}</small><strong>{detailValue(value)}</strong></div>)}
            </div>
            <div className={styles.detailActions}>
              {event.category === "PROGRESS" && onOpenProgress &&
                <button type="button" onClick={onOpenProgress}><FileText size={14}/> Open Progress Tracking</button>}
              {event.category === "SESSIONS" && onOpenSession &&
                <button type="button" onClick={() => onOpenSession(event)}><Activity size={14}/> Open Session Entry</button>}
            </div>
          </div>}
        </article>;
      })}
    </div>

    {data && data.totalPages > 1 && <div className={styles.pagination}>
      <button type="button" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</button>
      <span>Page {page + 1} of {data.totalPages}</span>
      <button type="button" disabled={page + 1 >= data.totalPages}
        onClick={() => setPage((value) => value + 1)}>Next</button>
    </div>}
  </section>;
}

function readable(value: string): string {
  return value.replaceAll("_", " ").toLowerCase()
    .replace(/(^|\s)\w/g, (letter) => letter.toUpperCase());
}

function toneFor(status: string): "completed" | "cancelled" | "rescheduled" | "pending" {
  if (status === "COMPLETED") return "completed";
  if (["CANCELLED", "NO_SHOW"].includes(status)) return "cancelled";
  if (status === "RESCHEDULED") return "rescheduled";
  return "pending";
}

function detailValue(value: unknown): string {
  if (value == null || value === "") return "—";
  if (typeof value === "object") {
    try {
      return JSON.stringify(value);
    } catch {
      return String(value);
    }
  }
  return String(value);
}
