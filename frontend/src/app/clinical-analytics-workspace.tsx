"use client";

import { useEffect, useMemo, useState } from "react";
import { adminDownload, adminRequest } from "../lib/api";
import { todayInIndia } from "../lib/time";
import { ProgressPanel } from "./progress-panel";

type Row = Record<string, unknown>;

type ClinicalData = {
  summary: Row;
  cases: Row[];
  healerOperations: Row[];
  caseStatusDistribution: Row[];
  sessionDocumentation: Row;
  sessionProgressTrend: Row[];
  monthlyCaseActivity: Row[];
  feedbackTrends: Row[];
  insights: Row[];
  pagination: { page: number; size: number; total: number; totalPages: number };
};

type Props = { basePath: "/admin" | "/lead" | "/healer" };
type Point = { label: string; value: number; key?: string };
type MetricSeries = { key: string; label: string; points: Point[] };

const palette = ["#438268", "#70a68b", "#bbd7c6", "#d9a441", "#ad6c4d", "#8c7bb8"];

function number(value: unknown): number {
  const parsed = Number(value ?? 0);
  return Number.isFinite(parsed) ? parsed : 0;
}

function text(value: unknown, fallback = "—"): string {
  return value == null || value === "" ? fallback : String(value);
}

function jsonRows(value: unknown): Row[] {
  try {
    const parsed = typeof value === "string" ? JSON.parse(value) : value;
    return Array.isArray(parsed)
      ? parsed.filter((item): item is Row => typeof item === "object" && item !== null)
      : [];
  } catch {
    return [];
  }
}

function dateLabel(value: unknown): string {
  if (!value) return "—";
  const date = new Date(String(value));
  return Number.isNaN(date.getTime())
    ? String(value)
    : date.toLocaleDateString("en-IN", { timeZone: "Asia/Kolkata" });
}

function dateKey(value: unknown): string {
  if (!value) return "";
  const date = new Date(String(value));
  if (Number.isNaN(date.getTime())) return "";
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);
  const part = (type: string) => parts.find((item) => item.type === type)?.value ?? "";
  return `${part("year")}-${part("month")}-${part("day")}`;
}

function isInDateRange(value: unknown, from: string, to: string): boolean {
  const date = dateKey(value);
  return !date || (date >= from && date <= to);
}

function initialFromDate(): string {
  const [year, month, day] = todayInIndia().split("-").map(Number);
  const date = new Date(year, month - 1, day);
  date.setDate(date.getDate() - 29);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

function LineChart({ points, label }: { points: Point[]; label: string }) {
  if (points.length < 2) return <p className="ca-empty">More than one assessment is needed to show a trend.</p>;
  const values = points.map((point) => point.value);
  const min = Math.min(...values);
  const max = Math.max(...values);
  const span = max - min || 1;
  const coordinates = points.map((point, index) => {
    const x = 4 + (index / Math.max(points.length - 1, 1)) * 92;
    const y = 35 - ((point.value - min) / span) * 28;
    return `${x},${y}`;
  }).join(" ");
  return <div className="ca-line-chart">
    <svg viewBox="0 0 100 40" role="img" aria-label={`${label} trend`}>
      <polyline points={coordinates} fill="none" stroke="#438268" strokeWidth="2" vectorEffect="non-scaling-stroke" />
      {points.map((point, index) => {
        const x = 4 + (index / Math.max(points.length - 1, 1)) * 92;
        const y = 35 - ((point.value - min) / span) * 28;
        return <circle key={`${point.label}-${index}`} cx={x} cy={y} r="1.7" fill="#438268">
          <title>{`${point.label}: ${point.value}`}</title>
        </circle>;
      })}
    </svg>
    <div className="ca-chart-foot"><span>{points[0].label}</span><strong>{min === max ? min : `${min} – ${max}`}</strong><span>{points.at(-1)?.label}</span></div>
  </div>;
}

function BarChart({ points, onSelect }: {
  points: Point[];
  onSelect?: (point: Point) => void;
}) {
  const max = Math.max(1, ...points.map((point) => point.value));
  if (!points.length) return <p className="ca-empty">No records in this date range.</p>;
  return <div className="ca-bars">{points.map((point, index) => <div className="ca-bar-row" key={`${point.label}-${index}`}>
    <span title={point.label}>{point.label}</span>
    <div className="ca-bar-track"><i style={{ width: `${Math.max(point.value > 0 ? 2 : 0, point.value / max * 100)}%`, background: palette[index % palette.length] }} /></div>
    {onSelect ? <button type="button" className="ca-bar-value" onClick={() => onSelect(point)}
      aria-label={`View ${point.label}: ${point.value}`}>{point.value}</button> : <strong>{point.value}</strong>}
  </div>)}</div>;
}

function DonutChart({ points, onSelect }: {
  points: Point[];
  onSelect?: (point: Point) => void;
}) {
  const total = points.reduce((sum, point) => sum + point.value, 0);
  const gradient = points.map((point, index) => {
    const accumulated = points.slice(0, index).reduce((sum, previous) => sum + previous.value, 0);
    const from = total ? accumulated / total * 100 : 0;
    const to = total ? (accumulated + point.value) / total * 100 : 0;
    return `${palette[index % palette.length]} ${from}% ${to}%`;
  }).join(", ");
  if (!total) return <p className="ca-empty">No cases in this date range.</p>;
  return <div className="ca-donut-wrap">
    <div className="ca-donut" style={{ background: `conic-gradient(${gradient})` }} aria-label={`${total} cases by status`}>
      <span><strong>{total}</strong><small>cases</small></span>
    </div>
    <ul className="ca-legend">{points.map((point, index) => <li key={point.label}>
      <i style={{ background: palette[index % palette.length] }} />{point.label}
      {onSelect ? <button type="button" className="ca-legend-select" onClick={() => onSelect(point)}
        aria-label={`Filter cases by ${point.label}`}>{point.value}</button> : <strong>{point.value}</strong>}
    </li>)}</ul>
  </div>;
}

function extractProgressSeries(caseItem: Row, from: string, to: string): MetricSeries[] {
  const entries = jsonRows(caseItem.progressHistory);
  const groups = new Map<string, MetricSeries>();
  for (const entry of entries) {
    if (!isInDateRange(entry.date, from, to)) continue;
    const date = dateLabel(entry.date);
    const metrics = Array.isArray(entry.measurements) ? entry.measurements : [];
    for (const rawMetric of metrics) {
      if (typeof rawMetric !== "object" || rawMetric === null) continue;
      const metric = rawMetric as Row;
      const key = `${String(metric.metricKey ?? metric.label)}:${JSON.stringify(metric.scale ?? {})}`;
      const group = groups.get(key) ?? {
        key,
        label: `${text(metric.label, text(metric.metricKey))} · ${text(metric.category, "Metric")}`,
        points: [],
      };
      const value = Number(metric.value);
      if (Number.isFinite(value)) group.points.push({ label: date, value });
      groups.set(key, group);
    }
  }
  for (const entry of entries) {
    if (!isInDateRange(entry.date, from, to)) continue;
    const satisfaction = Number(entry.satisfaction);
    if (!Number.isFinite(satisfaction)) continue;
    const key = "customer-satisfaction";
    const series = groups.get(key) ?? {
      key,
      label: "Customer satisfaction · 0–10",
      points: [],
    };
    series.points.push({ label: dateLabel(entry.date), value: satisfaction });
    groups.set(key, series);
  }
  return [...groups.values()].filter((series) => series.points.length > 1);
}

function extractFeedbackSeries(caseItem: Row, from: string, to: string): MetricSeries[] {
  const groups = new Map<string, MetricSeries>();
  for (const entry of jsonRows(caseItem.indicatorHistory)) {
    if (!isInDateRange(entry.date, from, to)
      || typeof entry.indicators !== "object" || entry.indicators === null) continue;
    for (const [indicator, rawValue] of Object.entries(entry.indicators)) {
      const value = Number(rawValue);
      if (!Number.isFinite(value)) continue;
      const key = `customer-feedback:${indicator}`;
      const series = groups.get(key) ?? {
        key,
        label: `Customer self-report · ${indicator.replaceAll("_", " ")}`,
        points: [],
      };
      series.points.push({ label: dateLabel(entry.date), value });
      groups.set(key, series);
    }
  }
  return [...groups.values()].filter((series) => series.points.length > 1);
}

function extractComparisons(caseItem: Row): Array<{
  label: string; baseline: number; current: number; minimum: number; maximum: number;
}> {
  const entries = jsonRows(caseItem.progressHistory);
  const baseline = entries.find((entry) => entry.entryType === "BASELINE");
  if (!baseline) return [];
  const metrics = (entry: Row) => new Map(
    (Array.isArray(entry.measurements) ? entry.measurements : [])
      .filter((metric): metric is Row => typeof metric === "object" && metric !== null)
      .map((metric) => [`${String(metric.metricKey ?? metric.label)}:${JSON.stringify(metric.scale ?? {})}`, metric]),
  );
  const initialMetrics = metrics(baseline);
  const currentMetrics = new Map<string, Row>();
  for (const entry of [...entries].reverse()) {
    if (entry.entryType === "BASELINE") continue;
    for (const [key, metric] of metrics(entry)) {
      if (!currentMetrics.has(key)) currentMetrics.set(key, metric);
    }
  }
  const comparisons: Array<{
    label: string; baseline: number; current: number; minimum: number; maximum: number;
  }> = [];
  initialMetrics.forEach((initial, key) => {
    const current = currentMetrics.get(key);
    const initialValue = Number(initial.value);
    const currentValue = Number(current?.value);
    if (current && Number.isFinite(initialValue) && Number.isFinite(currentValue)) {
      const scaleValue = initial.scale;
      const scale: Row = typeof scaleValue === "object" && scaleValue !== null
        && !Array.isArray(scaleValue) ? scaleValue as Row : {};
      const minimum = Number(scale.min);
      const scaleMaximum = Number(scale.max);
      comparisons.push({
        label: text(initial.label, text(initial.metricKey)),
        baseline: initialValue,
        current: currentValue,
        minimum: Number.isFinite(minimum) ? minimum : Math.min(initialValue, currentValue),
        maximum: Number.isFinite(scaleMaximum) && scaleMaximum > minimum
          ? scaleMaximum : Math.max(initialValue, currentValue),
      });
    }
  });
  return comparisons;
}

export function ClinicalAnalyticsWorkspace({ basePath }: Props) {
  const [from, setFrom] = useState(initialFromDate);
  const [to, setTo] = useState(todayInIndia());
  const [search, setSearch] = useState("");
  const [caseStatus, setCaseStatus] = useState("");
  const [caseId, setCaseId] = useState("");
  const [healerId, setHealerId] = useState("");
  const [sessionType, setSessionType] = useState("");
  const [sessionStatus, setSessionStatus] = useState("");
  const [sortBy, setSortBy] = useState("startDate");
  const [sortDirection, setSortDirection] = useState("desc");
  const [reportLanguage, setReportLanguage] = useState("EN");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<ClinicalData | null>(null);
  const [error, setError] = useState("");
  const [loadedQuery, setLoadedQuery] = useState("");

  const query = useMemo(() => {
    const params = new URLSearchParams({ from, to, page: String(page), size: "20" });
    if (search.trim()) params.set("search", search.trim());
    if (caseStatus) params.set("status", caseStatus);
    if (caseId) params.set("caseId", caseId);
    if (healerId) params.set("healerId", healerId);
    if (sessionType) params.set("sessionType", sessionType);
    if (sessionStatus) params.set("sessionStatus", sessionStatus);
    params.set("sortBy", sortBy);
    params.set("sortDirection", sortDirection);
    return params.toString();
  }, [from, to, page, search, caseStatus, caseId, healerId, sessionType, sessionStatus, sortBy, sortDirection]);
  const loading = loadedQuery !== query;

  useEffect(() => {
    let active = true;
    void adminRequest<ClinicalData>(`${basePath}/clinical-analytics?${query}`)
      .then((response) => {
        if (active) {
          setData(response);
          setError("");
          setLoadedQuery(query);
        }
      })
      .catch((cause: unknown) => {
        if (active) {
          setError(cause instanceof Error ? cause.message : "Analytics could not be loaded.");
          setLoadedQuery(query);
        }
      });
    return () => { active = false; };
  }, [basePath, query]);

  const summary = data?.summary ?? {};
  const selectedCase = data?.cases.find((item) => String(item.caseId) === caseId);
  const progressSeries = selectedCase ? [
    ...extractFeedbackSeries(selectedCase, from, to),
    ...extractProgressSeries(selectedCase, from, to),
  ] : [];
  const comparisons = selectedCase ? extractComparisons(selectedCase) : [];
  const sessionPoints = (data?.sessionProgressTrend ?? [])
    .filter((item) => item.status === "COMPLETED" && item.selfReportedScore != null
      && isInDateRange(item.date, from, to))
    .map((item) => ({
      label: `S${text(item.sessionNumber, "?")} · ${dateLabel(item.date)}`,
      value: number(item.selfReportedScore),
    }));

  async function downloadReport(id: string) {
    try {
      await adminDownload(`${basePath}/cases/${id}/progress/report?language=${reportLanguage}`,
        `case-progress-${id}.pdf`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The progress report could not be downloaded.");
    }
  }

  function selectMonth(value: unknown) {
    const month = String(value ?? "");
    const match = /^(\d{4})-(\d{2})/.exec(month);
    if (!match) return;
    const year = Number(match[1]);
    const monthNumber = Number(match[2]);
    const lastDay = new Date(year, monthNumber, 0).getDate();
    setFrom(`${match[1]}-${match[2]}-01`);
    setTo(`${match[1]}-${match[2]}-${String(lastDay).padStart(2, "0")}`);
    setPage(0);
  }

  return <section className="ca-shell">
    <header className="ca-header">
      <div><span className="ca-kicker">AURALIFE · WELLNESS OPERATIONS</span>
        <h2>Clinical Progress Analytics</h2>
        <p>Separate customer-reported experience from practitioner documentation. This is not a diagnosis or efficacy assessment.</p>
      </div>
      {loading && <span className="ca-loading" role="status">Updating…</span>}
    </header>
    <div className="ca-filters">
      <label>From<input type="date" value={from} onChange={(event) => { setFrom(event.target.value); setPage(0); }} /></label>
      <label>To<input type="date" value={to} onChange={(event) => { setTo(event.target.value); setPage(0); }} /></label>
      <label>Customer or case<input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); }} placeholder="Search name, ID, or concern" /></label>
      <label>Case<select value={caseId} onChange={(event) => { setCaseId(event.target.value); setPage(0); }}>
        <option value="">All episodes</option>{(data?.cases ?? []).map((item) =>
          <option value={String(item.caseId)} key={String(item.caseId)}>
            {text(item.customerName)} · {text(item.caseRef)}
          </option>)}
      </select></label>
      {basePath !== "/healer" && <label>Healer<select value={healerId} onChange={(event) => { setHealerId(event.target.value); setPage(0); }}>
        <option value="">All healers</option>{(data?.healerOperations ?? []).map((item) =>
          <option value={String(item.healerId)} key={String(item.healerId)}>{text(item.name)}</option>)}
      </select></label>}
      <label>Case status<select value={caseStatus} onChange={(event) => { setCaseStatus(event.target.value); setPage(0); }}>
        <option value="">All statuses</option>{["ACTIVE", "COMPLETED", "MAINTENANCE", "ON_HOLD", "ARCHIVED"].map((item) =>
          <option key={item}>{item}</option>)}
      </select></label>
      <label>Session type<select value={sessionType} onChange={(event) => { setSessionType(event.target.value); setPage(0); }}>
        <option value="">All types</option>{["ONLINE", "DISTANCE", "IN_PERSON"].map((item) =>
          <option key={item}>{item}</option>)}
      </select></label>
      <label>Session status<select value={sessionStatus} onChange={(event) => { setSessionStatus(event.target.value); setPage(0); }}>
        <option value="">All statuses</option>{["SCHEDULED", "RESCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "CANCELLED"].map((item) =>
          <option key={item}>{item}</option>)}
      </select></label>
      <label>PDF language<select value={reportLanguage} onChange={(event) => setReportLanguage(event.target.value)}>
        <option value="EN">English</option><option value="TA">தமிழ்</option>
      </select></label>
      <label>Sort by<select value={sortBy} onChange={(event) => { setSortBy(event.target.value); setPage(0); }}>
        <option value="startDate">Case start date</option><option value="customerName">Customer name</option>
        <option value="status">Case status</option><option value="completedSessions">Completed sessions</option>
        <option value="latestAssessmentAt">Latest assessment</option>
      </select></label>
      <label>Order<select value={sortDirection} onChange={(event) => { setSortDirection(event.target.value); setPage(0); }}>
        <option value="desc">Descending</option><option value="asc">Ascending</option>
      </select></label>
    </div>
    {error && <p className="ca-error" role="alert">{error}</p>}
    {!data && !error ? <p className="ca-empty">Loading live analytics…</p> : null}
    {data && <>
      <div className="ca-cards">
        {[
          ["Active cases", summary.active_cases],
          ["Completed cases", summary.completed_cases],
          ["Sessions conducted", summary.sessions_conducted],
          ["Progress entries pending", summary.sessions_pending_progress_entry],
          ["Awaiting final assessment", summary.cases_awaiting_final_assessment],
          ["Positive self-reported change", summary.positive_self_reported_changes],
          ["Cases requiring review", summary.cases_requiring_review],
          ["Feedback completion", `${number(summary.feedback_completion_rate).toFixed(1)}%`],
        ].map(([label, value]) => <article key={String(label)}>
          <span>{String(label)}</span><strong>{String(value ?? 0)}</strong>
        </article>)}
      </div>
      <div className="ca-chart-grid">
        <article className="ca-panel"><h3>Case status distribution</h3>
          <DonutChart points={data.caseStatusDistribution.map((item) => ({
            label: text(item.status), value: number(item.count), key: String(item.status),
          }))} onSelect={(point) => { setCaseStatus(point.key ?? ""); setPage(0); }} />
        </article>
        <article className="ca-panel"><h3>Session documentation completion</h3>
          <BarChart points={[
            { label: "Progress entries", value: number(data.sessionDocumentation.progress_entries) },
            { label: "Feedback received", value: number(data.sessionDocumentation.feedback_sessions) },
            { label: "Reports submitted", value: number(data.sessionDocumentation.submitted_reports) },
            { label: "Reports pending", value: number(data.sessionDocumentation.pending_reports) },
          ]} onSelect={() => { setSessionStatus("COMPLETED"); setPage(0); }} />
          <small className="ca-note">{number(data.sessionDocumentation.completed_sessions)} completed sessions in the selected range</small>
        </article>
        <article className="ca-panel"><h3>Customer feedback trends</h3>
          <LineChart label="Monthly customer feedback submissions" points={data.feedbackTrends.map((item) => ({
            label: dateLabel(item.month), value: number(item.submissions),
            key: String(item.month),
          }))} />
          <div className="ca-month-drilldown">{data.feedbackTrends.map((item) =>
            <button type="button" key={String(item.month)} onClick={() => selectMonth(item.month)}>
              Filter {dateLabel(item.month)}
            </button>)}</div>
          <small className="ca-note">Submission counts only; scores from separate episodes are not combined.</small>
        </article>
        <article className="ca-panel"><h3>Monthly case activity</h3>
          <BarChart points={data.monthlyCaseActivity.map((item) => ({
            label: dateLabel(item.month), value: number(item.newCases) + number(item.completedCases),
            key: String(item.month),
          }))} onSelect={(point) => selectMonth(point.key)} />
          <small className="ca-note">New and completed episodes; session counts remain separate.</small>
        </article>
        <article className="ca-panel"><h3>Healer workload</h3>
          <BarChart points={data.healerOperations.map((item) => ({
            label: text(item.name), value: number(item.completedSessions), key: String(item.healerId),
          }))} onSelect={(point) => { setHealerId(point.key ?? ""); setPage(0); }} />
          <small className="ca-note">Workload and documentation metrics only; no healer effectiveness ranking.</small>
        </article>
        <article className="ca-panel ca-wide"><h3>Episode-specific progress trend</h3>
          {!caseId ? <p className="ca-empty">Select one episode above to view its progress trend. Separate episodes are never combined.</p> : <>
            {sessionPoints.length > 1 && <div className="ca-series"><strong>Self-reported discomfort by session</strong>
              <LineChart label="Self-reported discomfort" points={sessionPoints} /></div>}
            {progressSeries.map((series) => <div className="ca-series" key={series.key}>
              <strong>{series.label}</strong><LineChart label={series.label} points={series.points} />
            </div>)}
            {!sessionPoints.length && !progressSeries.length && <p className="ca-empty">No comparable assessment history is recorded for this episode.</p>}
          </>}
        </article>
        <article className="ca-panel ca-wide"><h3>Day 1 vs latest assessment</h3>
          {!caseId ? <p className="ca-empty">Select one episode to compare its own baseline and current measures.</p> :
            comparisons.length ? <div className="ca-comparisons">{comparisons.map((item) => <div key={item.label}>
              <span>{item.label}</span><strong>Baseline {item.baseline}</strong><div className="ca-compare-track">
                <i style={{ width: `${Math.max(0, Math.min(100, (item.baseline - item.minimum) / Math.max(1, item.maximum - item.minimum) * 100))}%` }} />
                <i style={{ width: `${Math.max(0, Math.min(100, (item.current - item.minimum) / Math.max(1, item.maximum - item.minimum) * 100))}%` }} />
              </div><strong>Current {item.current}</strong>
            </div>)}</div> : <p className="ca-empty">No matching baseline and current measures are available.</p>}
        </article>
      </div>
      <article className="ca-panel ca-table-panel">
        <h3>Healer workload and documentation</h3>
        <div className="ca-table-scroll"><table><thead><tr>
          <th>Healer</th><th>Assigned cases</th><th>Sessions completed</th>
          <th>Documentation</th><th>Progress entries</th><th>Feedback collected</th>
          <th>Pending reports</th><th>Case reviews</th>
        </tr></thead><tbody>{data.healerOperations.map((item) => <tr key={String(item.healerId)}>
          <td>{text(item.name)}</td><td>{number(item.assignedCases)}</td>
          <td>{number(item.completedSessions)}</td>
          <td>{number(item.documentationCompletionRate).toFixed(1)}%</td>
          <td>{number(item.progressEntryCompletionRate).toFixed(1)}%</td>
          <td>{number(item.customerFeedbackCollectionRate).toFixed(1)}%</td>
          <td>{number(item.pendingSessionReports)}</td><td>{number(item.caseReviewRequirements)}</td>
        </tr>)}</tbody></table></div>
        <small className="ca-note">Operational indicators only. No ranking by customer-reported symptom change.</small>
      </article>
      <article className="ca-panel ca-table-panel">
        <div className="ca-panel-heading"><h3>Case-wise progress</h3>
          <span>{data.pagination.total} episodes · page {data.pagination.totalPages ? data.pagination.page + 1 : 0} of {data.pagination.totalPages}</span></div>
        <div className="ca-table-scroll"><table><thead><tr>
          <th>Customer / case</th><th>Concern</th><th>Start date</th><th>Healer</th><th>Sessions</th>
          <th>Day 1 self-report</th><th>Latest self-report</th><th>Latest assessment</th><th>Report</th>
        </tr></thead><tbody>{data.cases.map((item) => <tr key={String(item.caseId)}>
          <td><strong>{text(item.customerName)}</strong><small>Customer ID {text(item.customerId)}</small>
            <small>{text(item.caseRef)} · {text(item.title)} · Episode ID {text(item.caseId)}</small>
            <button type="button" className="ca-link" onClick={() => setCaseId(String(item.caseId))}>View episode trends</button></td>
          <td>{text(item.primaryConcern)}</td><td>{dateLabel(item.startDate)}</td><td>{text(item.healerName, "Unassigned")}</td>
          <td>{number(item.completedSessions)} / {number(item.plannedSessions)}</td>
          <td>{text(item.baselineSelfReportedScore)}</td><td>{text(item.latestSelfReportedScore)}</td>
          <td>{dateLabel(item.latestAssessmentAt)}</td>
          <td><button type="button" className="ca-report" onClick={() => void downloadReport(String(item.caseId))}>PDF</button></td>
        </tr>)}</tbody></table></div>
        {data.cases.map((item) => <details className="ca-feedback-detail" key={`feedback-${String(item.caseId)}`}>
          <summary>{text(item.customerName)} · {text(item.caseRef)} — feedback and observations</summary>
          <div className="ca-feedback-list">{jsonRows(item.feedbackHistory).map((feedback, index) =>
            <article key={`${String(feedback.date)}-${index}`}><strong>{text(feedback.language)} feedback · {dateLabel(feedback.date)}</strong>
              <p>{text(feedback.comments, "No written comment submitted.")}</p>
              {feedback.score != null && <small>Self-reported discomfort score: {text(feedback.score)}</small>}
              {typeof feedback.indicators === "object" && feedback.indicators !== null
                && <ul className="ca-feedback-indicators">{Object.entries(feedback.indicators).map(([key, value]) =>
                  <li key={key}>{key.replaceAll("_", " ")}: {text(value)}</li>)}</ul>}
            </article>)}
            {jsonRows(item.progressHistory).filter((entry) => entry.observations || entry.customerFeedback).map((entry, index) =>
              <article key={`${String(entry.date)}-note-${index}`}><strong>{text(entry.entryType)} · {dateLabel(entry.date)}</strong>
                <p>{text(entry.customerFeedback || entry.observations)}</p>
                {entry.satisfaction != null
                  && <small>Customer satisfaction (0–10): {text(entry.satisfaction)}</small>}
              </article>)}
            {!jsonRows(item.feedbackHistory).length && !jsonRows(item.progressHistory).some((entry) => entry.observations || entry.customerFeedback)
              && <p className="ca-empty">No comments or observations are recorded for this episode.</p>}
          </div>
        </details>)}
        <div className="ca-pagination">
          <button type="button" disabled={page <= 0 || loading} onClick={() => setPage((value) => value - 1)}>Previous</button>
          <button type="button" disabled={page + 1 >= data.pagination.totalPages || loading}
            onClick={() => setPage((value) => value + 1)}>Next</button>
        </div>
      </article>
      {(basePath === "/lead" || basePath === "/healer") && selectedCase && <ProgressPanel
        caseId={String(selectedCase.caseId)}
        request={adminRequest}
        basePath={`${basePath}/cases`}
        canFinalAssess={basePath === "/lead"}
        downloadReport={adminDownload}
      />}
      <article className="ca-panel ca-table-panel"><h3>Automated review signals</h3>
        <p className="ca-note">These are documentation prompts for practitioner review, not diagnoses or treatment recommendations.</p>
        {data.insights.length ? <ul className="ca-insights">{data.insights.slice(0, 30).map((item, index) => {
          const evidence = typeof item.evidence === "object" && item.evidence !== null ? item.evidence as Row : {};
          return <li key={`${String(item.type)}-${index}`}><strong>{text(item.title)}</strong>
            <span>{text(item.detail)}</span><small>{text(evidence.customerName)} · {text(evidence.caseRef)} · {dateLabel(item.date)}</small>
          </li>;
        })}</ul> : <p className="ca-empty">No review signals match these filters.</p>}
      </article>
    </>}
    <style jsx>{`
      .ca-shell{display:grid;gap:14px;color:#193a31}
      .ca-header{display:flex;align-items:flex-start;justify-content:space-between;gap:16px}
      .ca-kicker{font-size:11px;letter-spacing:.14em;color:#438268;font-weight:700}
      .ca-header h2{font-size:24px;margin:6px 0}
      .ca-header p,.ca-note{color:#70827a;font-size:12px;line-height:1.55;margin:5px 0 0}
      .ca-loading{font-size:12px;color:#438268}
      .ca-filters{display:grid;grid-template-columns:repeat(4,minmax(150px,1fr));gap:10px;background:#fff;border:1px solid #e5ece8;border-radius:12px;padding:14px}
      label{display:grid;gap:5px;font-size:12px;color:#52675e}
      input,select{min-width:0;padding:9px;border:1px solid #d9e4de;border-radius:8px;background:#fff;color:#193a31}
      .ca-cards{display:grid;grid-template-columns:repeat(4,minmax(130px,1fr));gap:10px}
      .ca-cards article,.ca-panel{background:#fff;border:1px solid #e5ece8;border-radius:12px;padding:15px}
      .ca-cards span,.ca-cards strong{display:block}.ca-cards span{font-size:12px;color:#70827a}
      .ca-cards strong{font-size:24px;margin-top:8px}
      .ca-chart-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}
      .ca-panel h3{font-size:15px;margin:0 0 12px}.ca-wide{grid-column:span 2}
      .ca-line-chart svg{width:100%;height:130px;overflow:visible}
      .ca-chart-foot{display:flex;justify-content:space-between;color:#70827a;font-size:10px}
      .ca-empty{font-size:12px;color:#70827a;padding:8px 0}
      .ca-bars{display:grid;gap:10px}.ca-bar-row{display:grid;grid-template-columns:minmax(80px,130px) 1fr 32px;align-items:center;gap:8px;font-size:11px}
      .ca-bar-row>span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:#52675e}
      .ca-bar-value,.ca-legend-select{border:0;background:transparent;color:#193a31;padding:2px 4px;cursor:pointer}
      .ca-month-drilldown{display:flex;flex-wrap:wrap;gap:4px;margin-top:8px}
      .ca-month-drilldown button{font-size:10px;padding:4px 6px}
      .ca-bar-track,.ca-compare-track{height:8px;border-radius:8px;background:#edf2ef;overflow:hidden}
      .ca-bar-track i{height:100%;display:block;border-radius:8px}.ca-donut-wrap{display:flex;align-items:center;gap:20px;flex-wrap:wrap}
      .ca-donut{width:128px;height:128px;border-radius:50%;display:grid;place-items:center}
      .ca-donut span{width:78px;height:78px;border-radius:50%;background:#fff;display:grid;align-content:center;justify-items:center}
      .ca-donut strong{font-size:22px}.ca-donut small{font-size:10px;color:#70827a}
      .ca-legend{list-style:none;padding:0;margin:0;display:grid;gap:7px;min-width:120px;font-size:11px}
      .ca-legend li{display:grid;grid-template-columns:10px 1fr auto;gap:7px;align-items:center}
      .ca-legend i{width:9px;height:9px;border-radius:50%}
      .ca-feedback-indicators{display:flex;flex-wrap:wrap;gap:6px;list-style:none;padding:0;margin:6px 0}
      .ca-feedback-indicators li{background:#edf4ef;border-radius:6px;padding:4px 6px;font-size:10px;text-transform:capitalize}
      .ca-series{margin:12px 0}.ca-series>strong{font-size:12px}
      .ca-comparisons{display:grid;gap:12px}.ca-comparisons>div{display:grid;grid-template-columns:minmax(110px,1fr) auto minmax(100px,1fr) auto;gap:10px;align-items:center;font-size:11px}
      .ca-compare-track{display:flex;gap:2px}.ca-compare-track i{display:block;background:#70a68b;height:100%}.ca-compare-track i+ i{background:#d9a441}
      .ca-panel-heading{display:flex;align-items:center;justify-content:space-between;gap:10px}.ca-panel-heading span{font-size:11px;color:#70827a}
      .ca-table-panel{min-width:0}.ca-table-scroll{overflow:auto}table{width:100%;border-collapse:collapse;text-align:left;font-size:12px}
      th,td{padding:10px;border-bottom:1px solid #edf1ef;white-space:nowrap}th{font-size:10px;color:#70827a;letter-spacing:.06em}
      td small{display:block;color:#788981;margin-top:4px}button{border:0;border-radius:7px;padding:7px 10px;background:#eaf2ed;color:#193a31;cursor:pointer;font-size:11px}
      button:disabled{opacity:.45;cursor:not-allowed}.ca-link{display:block;padding:3px 0;background:none;color:#438268;text-decoration:underline}
      .ca-report{background:#438268;color:white}.ca-pagination{display:flex;justify-content:flex-end;gap:8px;margin-top:12px}
      .ca-feedback-detail{border-bottom:1px solid #edf1ef;padding:10px 2px;font-size:12px}.ca-feedback-detail summary{cursor:pointer;color:#52675e}
      .ca-feedback-list{display:grid;gap:8px;padding:10px}.ca-feedback-list article{background:#f8faf8;border-radius:8px;padding:10px}
      .ca-feedback-list p{white-space:pre-wrap;margin:6px 0;color:#52675e}.ca-insights{list-style:none;padding:0;margin:0;display:grid;gap:8px}
      .ca-insights li{display:grid;gap:3px;border-left:3px solid #d9a441;background:#fafbf9;padding:10px 12px;font-size:12px}
      .ca-insights span,.ca-insights small{color:#70827a}.ca-error{color:#873e1f;background:#fff0e8;border-radius:8px;padding:12px}
      @media(max-width:900px){.ca-filters{grid-template-columns:repeat(2,minmax(0,1fr))}.ca-cards{grid-template-columns:repeat(2,minmax(0,1fr))}}
      @media(max-width:620px){.ca-chart-grid{grid-template-columns:1fr}.ca-wide{grid-column:span 1}.ca-filters{grid-template-columns:1fr}.ca-header{display:block}
        .ca-comparisons>div{grid-template-columns:1fr auto}.ca-compare-track{grid-column:span 2}}
    `}</style>
  </section>;
}
