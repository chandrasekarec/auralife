"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import { formatDateTimeInIndia, todayInIndia } from "../lib/time";
import styles from "./progress-panel.module.css";

type Requester = <T>(path: string, init?: RequestInit) => Promise<T>;

type Metric = {
  metricKey?: string;
  label?: string;
  category?: string;
  value?: number;
  scale?: Record<string, unknown>;
  direction?: string;
  reporter?: string;
};
type StandardMetricKey = "symptomSeverity" | "physicalComfort" | "emotionalWellbeing"
  | "sleepQuality" | "energyLevel" | "stressLevel";
const standardMetrics: Array<{
  metricKey: StandardMetricKey;
  label: string;
  category: "SYMPTOM" | "WELLBEING";
  direction: "LOWER_IS_BETTER" | "HIGHER_IS_BETTER";
}> = [
  { metricKey: "symptomSeverity", label: "Symptom severity", category: "SYMPTOM", direction: "LOWER_IS_BETTER" },
  { metricKey: "physicalComfort", label: "Physical comfort", category: "WELLBEING", direction: "HIGHER_IS_BETTER" },
  { metricKey: "emotionalWellbeing", label: "Emotional wellbeing", category: "WELLBEING", direction: "HIGHER_IS_BETTER" },
  { metricKey: "sleepQuality", label: "Sleep quality", category: "WELLBEING", direction: "HIGHER_IS_BETTER" },
  { metricKey: "energyLevel", label: "Energy level", category: "WELLBEING", direction: "HIGHER_IS_BETTER" },
  { metricKey: "stressLevel", label: "Stress level", category: "SYMPTOM", direction: "LOWER_IS_BETTER" },
];

type Entry = {
  id: string;
  entryType: string;
  content: string;
  recordedAt: string;
  therapySessionId?: string | null;
  sessionNumber?: number | null;
  approvalStatus: string;
  sharedWithCustomer: boolean;
  progressPayload: Record<string, unknown>;
};

type Series = {
  metricKey: string;
  label: string;
  category: string;
  scale: Record<string, unknown>;
  direction: string;
  reporter: string;
  points: Array<{ date: string; value: number; entryId: string }>;
};

type ProgressData = {
  case: {
    id: string;
    caseRef: string;
    title: string;
    primaryConcern?: string;
    startDate?: string;
    status: string;
  };
  baseline: Entry | null;
  entries: Entry[];
  sessionTimeline: Array<Record<string, unknown>>;
  alerts: Array<{
    code: string;
    severity: string;
    message: string;
    sessionId?: string;
    clinicalDisclaimer?: string;
  }>;
  charts: {
    symptomTrend: Series[];
    wellbeingTrend: Series[];
    baselineVsLatest: Array<Record<string, unknown>>;
    summary: Record<string, unknown>;
  };
  summary: Record<string, unknown>;
};

type Props = {
  caseId: string;
  request: Requester;
  basePath: string;
  canEdit?: boolean;
  canFinalAssess?: boolean;
  customerView?: boolean;
  downloadReport?: (path: string, filename: string) => Promise<void>;
};

const visibleMetricOptions = [
  "primaryConcern",
  "customerReportedSymptoms",
  "symptomFrequency",
  "functionalImpact",
  "initialWellbeing",
  "customerReportedExperience",
  "symptomChanges",
  "improvementOrWorsening",
  "customerFeedback",
  "practitionerObservations",
  "practitionerRemarks",
  "customerSatisfactionScore",
  "followUpRequirements",
  "measurements",
] as const;

export function ProgressPanel({
  caseId,
  request,
  basePath,
  canEdit = false,
  canFinalAssess = false,
  customerView = false,
  downloadReport,
}: Props) {
  const [data, setData] = useState<ProgressData | null>(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [reportLanguage, setReportLanguage] = useState("EN");
  const [preset, setPreset] = useState("ALL");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [metricCategory, setMetricCategory] = useState("");
  const [sessionNumber, setSessionNumber] = useState("");
  const [recordedBy, setRecordedBy] = useState("");
  const [customerFeedback, setCustomerFeedback] = useState("");
  const [practitionerObservations, setPractitionerObservations] = useState("");
  const [editingId, setEditingId] = useState("");
  const [history, setHistory] = useState<Array<Record<string, unknown>>>([]);
  const [entryType, setEntryType] = useState(canFinalAssess ? "FINAL_ASSESSMENT" : "SESSION_UPDATE");
  const [therapySessionId, setTherapySessionId] = useState("");
  const [recordedAt, setRecordedAt] = useState("");
  const [content, setContent] = useState("");
  const [customerExperience, setCustomerExperience] = useState("");
  const [symptomChanges, setSymptomChanges] = useState("");
  const [customerFeedbackText, setCustomerFeedbackText] = useState("");
  const [practitionerObservationsText, setPractitionerObservationsText] = useState("");
  const [followUp, setFollowUp] = useState("");
  const [primaryConcern, setPrimaryConcern] = useState("");
  const [customerSymptoms, setCustomerSymptoms] = useState("");
  const [frequency, setFrequency] = useState("");
  const [functionalImpact, setFunctionalImpact] = useState("");
  const [initialWellbeing, setInitialWellbeing] = useState("");
  const [methodology, setMethodology] = useState("");
  const [measurementsJson, setMeasurementsJson] = useState("[]");
  const [scores, setScores] = useState<Record<StandardMetricKey, string>>({
    symptomSeverity: "",
    physicalComfort: "",
    emotionalWellbeing: "",
    sleepQuality: "",
    energyLevel: "",
    stressLevel: "",
  });
  const [visibleMetrics, setVisibleMetrics] = useState<string[]>([]);
  const [shared, setShared] = useState(false);
  const [correctionReason, setCorrectionReason] = useState("");
  const [customerSatisfactionScore, setCustomerSatisfactionScore] = useState("");
  const [practitionerRemarks, setPractitionerRemarks] = useState("");

  async function load() {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams();
      if (from) params.set("from", from);
      if (to) params.set("to", to);
      if (metricCategory) params.set("metricCategory", metricCategory);
      if (sessionNumber) params.set("sessionNumber", sessionNumber);
      if (recordedBy) params.set("recordedBy", recordedBy);
      if (customerFeedback) params.set("customerFeedback", customerFeedback);
      if (practitionerObservations)
        params.set("practitionerObservations", practitionerObservations);
      const suffix = params.size ? `?${params.toString()}` : "";
      setData(await request<ProgressData>(`${basePath}/${caseId}/progress${suffix}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Progress could not be loaded.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
    // The request is stable for each workspace and caseId is the selected case.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [caseId, basePath]);

  function applyPreset(value: string) {
    setPreset(value);
    if (value === "ALL") {
      setFrom("");
      setTo("");
      return;
    }
    const end = todayInIndia();
    const endDate = new Date(`${end}T12:00:00`);
    const start = new Date(endDate);
    if (value === "LAST_7_DAYS") start.setDate(start.getDate() - 6);
    if (value === "LAST_30_DAYS") start.setDate(start.getDate() - 29);
    if (value === "LAST_90_DAYS") start.setDate(start.getDate() - 89);
    if (value === "LAST_6_MONTHS") start.setMonth(start.getMonth() - 6);
    setFrom(start.toISOString().slice(0, 10));
    setTo(end);
  }

  function resetForm() {
    setEditingId("");
    setEntryType(canFinalAssess ? "FINAL_ASSESSMENT" : "SESSION_UPDATE");
    setTherapySessionId("");
    setRecordedAt("");
    setContent("");
    setCustomerExperience("");
    setSymptomChanges("");
    setCustomerFeedbackText("");
    setPractitionerObservationsText("");
    setFollowUp("");
    setPrimaryConcern("");
    setCustomerSymptoms("");
    setFrequency("");
    setFunctionalImpact("");
    setInitialWellbeing("");
    setMethodology("");
    setMeasurementsJson("[]");
    setScores({
      symptomSeverity: "",
      physicalComfort: "",
      emotionalWellbeing: "",
      sleepQuality: "",
      energyLevel: "",
      stressLevel: "",
    });
    setVisibleMetrics([]);
    setShared(false);
    setCorrectionReason("");
    setCustomerSatisfactionScore("");
    setPractitionerRemarks("");
  }

  function edit(entry: Entry) {
    const payload = entry.progressPayload;
    setEditingId(entry.id);
    setEntryType(entry.entryType);
    setTherapySessionId(entry.therapySessionId ?? "");
    setRecordedAt(entry.recordedAt.slice(0, 10));
    setContent(entry.content);
    setCustomerExperience(String(payload.customerReportedExperience ?? ""));
    setSymptomChanges(String(payload.symptomChanges ?? ""));
    setCustomerFeedbackText(String(payload.customerFeedback ?? ""));
    setPractitionerObservationsText(String(payload.practitionerObservations ?? ""));
    setFollowUp(String(payload.followUpRequirements ?? ""));
    setPrimaryConcern(String(payload.primaryConcern ?? ""));
    setCustomerSymptoms(String(payload.customerReportedSymptoms ?? ""));
    setFrequency(String(payload.symptomFrequency ?? ""));
    setFunctionalImpact(String(payload.functionalImpact ?? ""));
    setInitialWellbeing(String(payload.initialWellbeing ?? ""));
    setMethodology(String(payload.assessmentMethodology ?? ""));
    const currentMeasurements = Array.isArray(payload.measurements)
      ? payload.measurements as Metric[] : [];
    setMeasurementsJson(JSON.stringify(currentMeasurements));
    setScores(Object.fromEntries(standardMetrics.map((metric) => [
      metric.metricKey,
      String(currentMeasurements.find((item) => item.metricKey === metric.metricKey)?.value ?? ""),
    ])) as Record<StandardMetricKey, string>);
    setVisibleMetrics(Array.isArray(payload.customerVisibleMetrics)
      ? payload.customerVisibleMetrics.map(String) : []);
    setShared(entry.sharedWithCustomer);
    setCorrectionReason("");
    setCustomerSatisfactionScore(String(payload.customerSatisfactionScore ?? ""));
    setPractitionerRemarks(String(payload.practitionerRemarks ?? ""));
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    try {
      let measurements: Metric[];
      try {
        const existingMetrics = JSON.parse(measurementsJson) as Metric[];
        const standardKeys = new Set(standardMetrics.map((metric) => metric.metricKey));
        measurements = [
          ...existingMetrics.filter((metric) =>
            !standardKeys.has(metric.metricKey as StandardMetricKey)),
          ...standardMetrics.filter((metric) => scores[metric.metricKey] !== "")
            .map((metric) => ({
              ...metric,
              value: Number(scores[metric.metricKey]),
              scale: { min: 0, max: 10 },
              reporter: "CUSTOMER",
            })),
        ];
      } catch {
        throw new Error("The assessment measurements could not be read.");
      }
      const body = {
        entryType,
        therapySessionId: therapySessionId || null,
        recordedAt: recordedAt ? `${recordedAt}T12:00:00+05:30` : null,
        content,
        customerReportedExperience: customerExperience,
        symptomChanges,
        customerFeedback: customerFeedbackText,
        practitionerObservations: practitionerObservationsText,
        followUpRequirements: followUp,
        primaryConcern,
        customerReportedSymptoms: customerSymptoms,
        symptomFrequency: frequency,
        functionalImpact,
        initialWellbeing,
        assessmentMethodology: methodology,
        measurements,
        supportingDocumentIds: [],
        sharedWithCustomer: shared,
        customerVisibleMetrics: visibleMetrics,
        correctionReason: correctionReason || null,
        customerSatisfactionScore: customerSatisfactionScore === ""
          ? null : Number(customerSatisfactionScore),
        practitionerRemarks,
      };
      const path = `${basePath}/${caseId}/progress/entries`;
      if (editingId) {
        await request(`${path}/${editingId}`, {
          method: "PUT",
          body: JSON.stringify(body),
        });
      } else if (entryType === "FINAL_ASSESSMENT" && canFinalAssess) {
        await request(`${basePath}/${caseId}/progress/final-assessment`, {
          method: "POST",
          body: JSON.stringify(body),
        });
      } else {
        await request(path, { method: "POST", body: JSON.stringify(body) });
      }
      resetForm();
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Progress could not be saved.");
    }
  }

  async function submit(entryId: string) {
    setError("");
    try {
      await request(`${basePath}/${caseId}/progress/entries/${entryId}/submit`, {
        method: "POST",
      });
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Progress could not be submitted.");
    }
  }

  async function showHistory(entryId: string) {
    setError("");
    try {
      setHistory(await request<Array<Record<string, unknown>>>(
        `${basePath}/${caseId}/progress/entries/${entryId}/history`,
      ));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "History could not be loaded.");
    }
  }

  const sessionOptions = useMemo(() =>
    (data?.sessionTimeline ?? []).map((item) => ({
      id: String(item.sessionId),
      number: String(item.sessionNumber ?? "—"),
    })), [data]);

  if (!data && loading) return <p className={styles.muted}>Loading progress…</p>;
  if (!data) return <p className={styles.error}>{error || "Progress is unavailable."}</p>;

  return <section className={styles.root}>
    {error && <p className={styles.error} role="alert">{error}</p>}
    <div className={styles.header}>
      <div>
        <span className={styles.eyebrow}>CASE {data.case.caseRef}</span>
        <h2>{data.case.title}</h2>
        <p>{data.case.primaryConcern || "No primary concern recorded."}</p>
      </div>
      {downloadReport && <div className={styles.actions}>
        <label>Report language<select value={reportLanguage}
          onChange={(event) => setReportLanguage(event.target.value)}>
          <option value="EN">English</option><option value="TA">தமிழ்</option>
        </select></label>
        <button type="button" className={styles.secondary}
          onClick={() => void downloadReport(
            `${basePath}/${caseId}/progress/report?language=${reportLanguage}`,
            `case-progress-${caseId}.pdf`,
          )}>{customerView ? "Download my progress report" : "Download PDF report"}</button>
        <button type="button" className={styles.secondary}
          onClick={() => window.print()}>Print progress report</button>
      </div>}
    </div>

    <div className={styles.filters}>
      <label>Range<select value={preset} onChange={(event) => applyPreset(event.target.value)}>
        <option value="ALL">All time</option>
        <option value="LAST_7_DAYS">Last 7 days</option>
        <option value="LAST_30_DAYS">Last 30 days</option>
        <option value="LAST_90_DAYS">Last 90 days</option>
        <option value="LAST_6_MONTHS">Last 6 months</option>
        <option value="CUSTOM">Custom</option>
      </select></label>
      {preset === "CUSTOM" && <>
        <label>From<input type="date" value={from} onChange={(event) => setFrom(event.target.value)}/></label>
        <label>To<input type="date" value={to} onChange={(event) => setTo(event.target.value)}/></label>
      </>}
      <label>Metric category<select value={metricCategory} onChange={(event) => setMetricCategory(event.target.value)}>
        <option value="">All metrics</option><option>SYMPTOM</option><option>WELLBEING</option>
      </select></label>
      <label>Session<select value={sessionNumber} onChange={(event) => setSessionNumber(event.target.value)}>
        <option value="">All sessions</option>{sessionOptions.map((item) =>
          <option key={item.id} value={item.number}>{item.number}</option>)}
      </select></label>
      <label>Recorded by<input value={recordedBy} onChange={(event) => setRecordedBy(event.target.value)}/></label>
      <label>Customer feedback<select value={customerFeedback} onChange={(event) => setCustomerFeedback(event.target.value)}>
        <option value="">Any</option><option value="true">Available</option><option value="false">Not available</option>
      </select></label>
      <label>Practitioner observations<select value={practitionerObservations} onChange={(event) => setPractitionerObservations(event.target.value)}>
        <option value="">Any</option><option value="true">Available</option><option value="false">Not available</option>
      </select></label>
      <button type="button" className={styles.primary} onClick={() => void load()} disabled={loading}>
        {loading ? "Loading…" : "Apply filters"}
      </button>
    </div>

    <div className={styles.summary}>
      {[
        ["Completed sessions", data.summary.completedSessions],
        ["Sessions remaining", data.summary.remainingSessions],
        ["Day 1 baseline", data.summary.baselineAssessmentDate
          ? formatDateTimeInIndia(String(data.summary.baselineAssessmentDate)) : "Not Available"],
        ["Latest assessment", data.summary.latestAssessmentDate
          ? formatDateTimeInIndia(String(data.summary.latestAssessmentDate)) : "Not Available"],
        ["Progress updates", data.summary.progressUpdates],
        ["Progress trend", data.summary.progressTrend],
        ["Customer feedback", data.summary.customerFeedbackSubmissions],
        ["Practitioner observations", data.summary.practitionerObservations],
        ["Last progress update", data.summary.lastProgressUpdate
          ? formatDateTimeInIndia(String(data.summary.lastProgressUpdate)) : "Not Available"],
        ["Case status", data.summary.currentCaseStatus],
      ].map(([label, value]) => <article key={String(label)}>
        <span>{String(label)}</span><strong>{String(value ?? "—")}</strong>
      </article>)}
    </div>

    {data.alerts?.length > 0 && <section className={styles.alerts} aria-label="Progress alerts">
      <h3>Progress alerts</h3>
      {data.alerts.map((alert) => <article key={`${alert.code}:${alert.sessionId ?? ""}`}>
        <strong>{alert.code.replaceAll("_", " ")}</strong>
        <p>{alert.message}</p>
        {alert.clinicalDisclaimer && <small>{alert.clinicalDisclaimer}</small>}
      </article>)}
    </section>}

    {(canEdit || canFinalAssess) && <form className={styles.form} onSubmit={save}>
      <div className={styles.formHeading}>
        <div><h3>{editingId ? "Edit progress entry" : "Add progress entry"}</h3>
          <p>Record observations only. Submitted or approved changes require a correction reason.</p></div>
        {editingId && <button type="button" className={styles.secondary} onClick={resetForm}>Cancel edit</button>}
      </div>
      <div className={styles.formGrid}>
        {canFinalAssess
          ? <label>Assessment type<select value={entryType} onChange={(event) => setEntryType(event.target.value)}>
            <option value="FINAL_ASSESSMENT">Final assessment</option>
          </select></label>
          : <label>Entry type<select value={entryType} onChange={(event) => setEntryType(event.target.value)}>
            <option value="BASELINE">Baseline assessment</option>
            <option value="SESSION_UPDATE">Session progress update</option>
            <option value="OBSERVATION">Practitioner observation</option>
            <option value="CUSTOMER_FEEDBACK">Customer feedback</option>
          </select></label>}
        <label>Session<select value={therapySessionId} onChange={(event) => setTherapySessionId(event.target.value)}>
          <option value="">Not session-linked</option>{sessionOptions.map((item) =>
            <option key={item.id} value={item.id}>Session {item.number}</option>)}
        </select></label>
        <label>Recorded date<input type="date" value={recordedAt} onChange={(event) => setRecordedAt(event.target.value)}/></label>
        <label>Primary concern<input value={primaryConcern} onChange={(event) => setPrimaryConcern(event.target.value)}/></label>
      </div>
      <label>Record summary<textarea required value={content} onChange={(event) => setContent(event.target.value)}/></label>
      {entryType === "FINAL_ASSESSMENT" && <div className={styles.formGrid}>
        <label>Customer satisfaction (0–10)<input type="number" min="0" max="10" step="1"
          value={customerSatisfactionScore}
          onChange={(event) => setCustomerSatisfactionScore(event.target.value)}/></label>
        <label>Practitioner remarks<textarea value={practitionerRemarks}
          onChange={(event) => setPractitionerRemarks(event.target.value)}/></label>
      </div>}
      <div className={styles.formGrid}>
        <label>Customer-reported experience<textarea value={customerExperience} onChange={(event) => setCustomerExperience(event.target.value)}/></label>
        <label>Symptom changes<textarea value={symptomChanges} onChange={(event) => setSymptomChanges(event.target.value)}/></label>
        <label>Customer feedback<textarea value={customerFeedbackText} onChange={(event) => setCustomerFeedbackText(event.target.value)}/></label>
        <label>Practitioner observations<textarea value={practitionerObservationsText} onChange={(event) => setPractitionerObservationsText(event.target.value)}/></label>
        <label>Follow-up requirements<textarea value={followUp} onChange={(event) => setFollowUp(event.target.value)}/></label>
        <label>Customer-reported symptoms<textarea value={customerSymptoms} onChange={(event) => setCustomerSymptoms(event.target.value)}/></label>
        <label>Symptom frequency<input value={frequency} onChange={(event) => setFrequency(event.target.value)}/></label>
        <label>Functional impact<textarea value={functionalImpact} onChange={(event) => setFunctionalImpact(event.target.value)}/></label>
        <label>Initial wellbeing<input value={initialWellbeing} onChange={(event) => setInitialWellbeing(event.target.value)}/></label>
        <label>Assessment methodology<input value={methodology} onChange={(event) => setMethodology(event.target.value)}/></label>
      </div>
      <fieldset className={styles.measurements}>
        <legend>Customer-reported scores (0–10)</legend>
        <p>Leave a score blank when it was not reported. Numerical changes do not prove medical recovery or treatment effectiveness.</p>
        <div className={styles.formGrid}>{standardMetrics.map((metric) =>
          <label key={metric.metricKey}>
            {metric.label} · {metric.direction === "LOWER_IS_BETTER"
              ? "lower is better" : "higher is better"}
            <input type="number" min="0" max="10" step="0.1"
              value={scores[metric.metricKey]}
              onChange={(event) => setScores((current) => ({
                ...current,
                [metric.metricKey]: event.target.value,
              }))}/>
          </label>)}
        </div>
      </fieldset>
      <fieldset className={styles.visibility}>
        <legend>Customer-visible fields</legend>
        {visibleMetricOptions.map((option) => <label key={option}>
          <input type="checkbox" checked={visibleMetrics.includes(option)}
            onChange={(event) => setVisibleMetrics((current) =>
              event.target.checked ? [...current, option]
                : current.filter((item) => item !== option))}/>
          {option.replaceAll(/([A-Z])/g, " $1").trim()}
        </label>)}
        <label><input type="checkbox" checked={shared}
          onChange={(event) => setShared(event.target.checked)}/> Share entire approved entry</label>
      </fieldset>
      {editingId && <label>Correction reason<textarea required value={correctionReason}
        onChange={(event) => setCorrectionReason(event.target.value)}/></label>}
      <button className={styles.primary} type="submit">
        {editingId ? "Save version" : entryType === "FINAL_ASSESSMENT"
          ? "Save final assessment" : "Save draft"}
      </button>
    </form>}

    <div className={styles.grid}>
      <TrendChart title="Symptom progress trend" series={data.charts.symptomTrend}/>
      <TrendChart title="Wellbeing trend" series={data.charts.wellbeingTrend}/>
    </div>

    <section className={styles.panel}>
      <h3>Baseline vs latest assessment</h3>
      {data.charts.baselineVsLatest.length
        ? <div className={styles.tableWrap}><table><thead><tr><th>Metric</th><th>Initial</th><th>Latest</th><th>Absolute difference</th><th>Improvement</th><th>Direction</th></tr></thead><tbody>
          {data.charts.baselineVsLatest.map((item) => <tr key={String(item.metricKey)}>
            <td>{String(item.label)}</td>
            <td>{item.initialValue == null ? "Not Available" : String(item.initialValue)}</td>
            <td>{item.latestValue == null ? "Not Available" : String(item.latestValue)}</td>
            <td>{item.absoluteDifference == null ? "Not Available" : String(item.absoluteDifference)}</td>
            <td>{item.percentageDifference == null ? "Not Available" : `${Number(item.percentageDifference).toFixed(1)}%`}</td>
            <td>{String(item.changeDirection)}</td>
          </tr>)}
        </tbody></table></div>
        : <p className={styles.muted}>Not Available — insufficient recorded data for a meaningful comparison.</p>}
    </section>

    <section className={styles.panel}>
      <h3>Session progress timeline</h3>
      <div className={styles.timeline}>
        {data.baseline && <article>
          <span>Day 1</span>
          <div><strong>{formatDateTimeInIndia(data.baseline.recordedAt)}</strong>
            <p>{data.baseline.content}</p>
            <small>{(Array.isArray(data.baseline.progressPayload.measurements)
              ? data.baseline.progressPayload.measurements as Metric[] : [])
              .map((metric) => `${metric.label ?? metric.metricKey}: ${metric.value ?? "Not Available"}`)
              .join(" · ") || "Baseline scores not recorded."}</small>
          </div>
        </article>}
        {data.sessionTimeline.map((item) => <article key={String(item.sessionId)}>
          <span>{String(item.sessionNumber ?? "—")}</span>
          <div><strong>{item.sessionDate ? formatDateTimeInIndia(String(item.sessionDate)) : "Date unavailable"}</strong>
            <p>{item.sessionType ? String(item.sessionType).replaceAll("_", " ") : "Session"} ·
              {item.healerName ? ` ${String(item.healerName)} ·` : ""}
              {item.progressAssessmentPending ? " Progress assessment pending ·"
                : item.progressUpdateAvailable ? " Progress update recorded ·" : " No progress update ·"}
              {item.customerFeedbackAvailable ? " Customer feedback" : " No customer feedback"} ·
              {item.practitionerObservationAvailable ? " Practitioner observation" : " No practitioner observation"}</p>
          </div>
        </article>)}
        {!data.sessionTimeline.length && <p className={styles.muted}>No session records are available.</p>}
      </div>
    </section>

    <section className={styles.panel}>
      <h3>Progress history</h3>
      <div className={styles.entries}>
        {data.entries.map((entry) => <article key={entry.id}>
          <div><span className={styles.status}>{entry.approvalStatus.replaceAll("_", " ")}</span>
            <strong>{entry.entryType.replaceAll("_", " ")}</strong>
            <small>{formatDateTimeInIndia(entry.recordedAt)} ·
              {entry.sessionNumber ? ` Session ${entry.sessionNumber}` : " Case-level"}</small>
          </div>
          <p>{entry.content}</p>
          {(canEdit || canFinalAssess) && <div className={styles.actions}>
            {canEdit && <button type="button" className={styles.secondary} onClick={() => edit(entry)}>Edit</button>}
            {canEdit && <button type="button" className={styles.secondary} onClick={() => void showHistory(entry.id)}>Versions</button>}
            {(canEdit || (canFinalAssess && entry.entryType === "FINAL_ASSESSMENT"))
              && entry.approvalStatus === "DRAFT" && <button type="button" className={styles.primary}
                onClick={() => void submit(entry.id)}>Submit for review</button>}
          </div>}
        </article>)}
        {!data.entries.length && <p className={styles.muted}>No progress records have been added to this case.</p>}
      </div>
      {history.length > 0 && <div className={styles.history}>
        <h4>Previous versions</h4>
        {history.map((item) => <article key={String(item.id)}>
          <strong>v{String(item.versionNumber)} · {String(item.approvalStatus)}</strong>
          <small>{item.recordedAt ? formatDateTimeInIndia(String(item.recordedAt)) : ""}</small>
          <p>{String(item.content)}</p>
          {typeof item.correctionReason === "string" && item.correctionReason &&
            <small>Correction reason: {item.correctionReason}</small>}
        </article>)}
      </div>}
    </section>
  </section>;
}

function TrendChart({ title, series }: { title: string; series: Series[] }) {
  if (!series.length) return <section className={styles.panel}>
    <h3>{title}</h3><p className={styles.muted}>Insufficient data for a meaningful chart.</p>
  </section>;
  return <section className={styles.panel}>
    <h3>{title}</h3>
    {series.map((item) => {
      const values = item.points.map((point) => point.value);
      const min = Math.min(...values);
      const max = Math.max(...values);
      const range = max - min || 1;
      const width = 520;
      const height = 180;
      const points = item.points.map((point, index) => {
        const x = item.points.length === 1 ? width / 2 :
          32 + index * (width - 64) / (item.points.length - 1);
        const y = 150 - ((point.value - min) / range) * 110;
        return { x, y, point };
      });
      return <div key={`${item.metricKey}:${item.label}`} className={styles.chart}>
        <strong>{item.label}</strong><small>{item.reporter} · {item.direction.replaceAll("_", " ")}</small>
        <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`${item.label} trend`}>
          <line x1="32" y1="150" x2={width - 32} y2="150" />
          {points.length > 1 && <polyline
            points={points.map((point) => `${point.x},${point.y}`).join(" ")}/>}
          {points.map(({ x, y, point }) => <g key={`${point.entryId}-${point.date}`}>
            <circle cx={x} cy={y} r="5"/>
            <title>{formatDateTimeInIndia(point.date)}: {point.value}</title>
          </g>)}
        </svg>
        <div className={styles.chartLabels}>
          {item.points.map((point) => <span key={`${point.entryId}-${point.date}`}>
            {formatDateTimeInIndia(point.date)}
          </span>)}
        </div>
      </div>;
    })}
  </section>;
}
