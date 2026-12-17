"use client";

import { useEffect, useMemo, useState } from "react";
import { ArrowDownRight, ArrowUpRight, Download, Minus, RefreshCw } from "lucide-react";
import { formatDateTimeInIndia } from "../lib/time";
import styles from "./before-after-comparison.module.css";

type Requester = <T>(path: string, init?: RequestInit) => Promise<T>;

type CaseItem = {
  id: string;
  caseRef: string;
  title: string | null;
  status: string;
  primaryConcern: string | null;
  customerId: string;
  customerName: string;
  healerName: string | null;
};

type Assessment = {
  id: string;
  type: string;
  label: string;
  assessmentDate: string | null;
  sessionNumber: number | null;
  approvalStatus: string;
  content: string | null;
  payload: Record<string, unknown>;
  measurements: Metric[];
  initialClinicalAssessment?: Record<string, unknown>;
  customerFeedback: string | null;
  customerExperience: string | null;
  customerSatisfaction: string | number | null;
  selfReportedChanges: string | null;
  additionalComments: string | null;
  healerObservations: string | null;
  practitionerRemarks?: string | null;
};

type Metric = {
  metricKey?: string;
  label?: string;
  value?: number | null;
  direction?: string;
  scale?: Record<string, unknown> | null;
  definition?: string | null;
  description?: string | null;
};

type MetricComparison = {
  metricKey: string;
  label: string;
  direction: string;
  beforeValue: number | null;
  afterValue: number | null;
  difference: number | null;
  improvementPercent: number | null;
  scale: Record<string, unknown> | null;
  afterScale: Record<string, unknown> | null;
  scaleCompatible: boolean;
  status: "IMPROVEMENT" | "NO_CHANGE" | "DETERIORATION" | "INSUFFICIENT_DATA";
  definition: string | null;
};

type TrendPoint = {
  entryId: string;
  assessmentDate: string | null;
  sessionNumber: number | null;
  metricKey: string;
  label: string;
  value: number | null;
  scale: Record<string, unknown> | null;
};

type ComparisonData = {
  case: CaseItem;
  initialAssessment: { id: string; status: string; payload: Record<string, unknown>; createdAt: string } | null;
  assessments: Assessment[];
  before: Assessment | null;
  after: Assessment | null;
  metrics: MetricComparison[];
  trend: TrendPoint[];
  customerView: boolean;
  finalReportApproval: { approved: boolean; approvedBy?: string; approvedAt?: string } | null;
};

type Props = {
  basePath: string;
  request: Requester;
  downloadReport: (path: string, fileName: string) => Promise<void>;
  customerView?: boolean;
  language?: "EN" | "TA";
  canApproveFinalReport?: boolean;
};

const words = {
  EN: {
    title: "Before & After Comparison",
    subtitle: "Review saved assessments for one healing case at a time.",
    case: "Customer / case episode",
    before: "Before assessment",
    after: "After assessment",
    choose: "Choose an assessment",
    initial: "Day 1 baseline",
    latest: "Latest assessment",
    final: "Final assessment",
    noFinal: "No completed final review is recorded.",
    table: "Metric comparison",
    metric: "Metric",
    scoreBefore: "Before",
    scoreAfter: "After",
    difference: "Difference",
    status: "Change",
    improvement: "Improvement",
    noChange: "No change",
    deterioration: "Deterioration",
    insufficient: "Insufficient data",
    scale: "Recorded scale",
    lower: "Lower is better",
    higher: "Higher is better",
    unknownDirection: "Direction not recorded",
    percent: "Improvement",
    definitionMissing: "Assessment definition not recorded.",
    feedback: "Customer feedback",
    initialExperience: "Initial experience",
    currentExperience: "Current experience",
    satisfaction: "Customer satisfaction",
    selfReported: "Self-reported changes",
    comments: "Additional comments",
    observations: "Healer observations",
    initialObservation: "Initial practitioner observation",
    latestObservation: "Latest practitioner observation",
    remarks: "Practitioner remarks",
    trend: "Session-wise progress trend",
    noTrend: "No session measurements are available to chart.",
    export: "Download PDF report",
    refresh: "Refresh",
    loading: "Loading comparison…",
    noCases: "No authorized cases are available.",
    noBaseline: "No baseline assessment is recorded for this episode.",
    noAfter: "No progress or completed final assessment is recorded yet.",
    missing: "—",
    scaleNote: "Scores are reported wellness measures, not proof of medical recovery or treatment effectiveness.",
    statusLabel: "Assessment status",
    date: "Assessment date",
    concern: "Primary concern",
    session: "Session",
    customerId: "Customer ID",
    caseId: "Case / episode ID",
    interpretation: "Interpretation",
    approveFinal: "Approve final assessment report",
    approved: "Final report approved",
    approvedBy: "Approved by",
    approvalRequiresBaseline: "Select the Day 1 baseline to approve this final report.",
  },
  TA: {
    title: "முன் மற்றும் பின் ஒப்பீடு",
    subtitle: "ஒவ்வொரு குணப்படுத்தும் வழக்கிற்கும் சேமிக்கப்பட்ட மதிப்பீடுகளைப் பாருங்கள்.",
    case: "வாடிக்கையாளர் / வழக்கு",
    before: "முன் மதிப்பீடு",
    after: "பின் மதிப்பீடு",
    choose: "மதிப்பீட்டைத் தேர்ந்தெடுக்கவும்",
    initial: "முதல் நாள் அடிப்படை",
    latest: "சமீபத்திய மதிப்பீடு",
    final: "இறுதி மதிப்பீடு",
    noFinal: "நிறைவு செய்யப்பட்ட இறுதி மதிப்பாய்வு இல்லை.",
    table: "அளவீட்டு ஒப்பீடு",
    metric: "அளவீடு",
    scoreBefore: "முன்",
    scoreAfter: "பின்",
    difference: "வித்தியாசம்",
    status: "மாற்றம்",
    improvement: "முன்னேற்றம்",
    noChange: "மாற்றமில்லை",
    deterioration: "மோசமடைதல்",
    insufficient: "போதிய தகவல் இல்லை",
    scale: "பதிவான அளவுகோல்",
    lower: "குறைந்த மதிப்பு சிறந்தது",
    higher: "அதிக மதிப்பு சிறந்தது",
    unknownDirection: "திசை பதிவு செய்யப்படவில்லை",
    percent: "முன்னேற்றம்",
    definitionMissing: "மதிப்பீட்டு விளக்கம் பதிவு செய்யப்படவில்லை.",
    feedback: "வாடிக்கையாளர் கருத்து",
    initialExperience: "தொடக்க அனுபவம்",
    currentExperience: "தற்போதைய அனுபவம்",
    satisfaction: "வாடிக்கையாளர் திருப்தி",
    selfReported: "சுயமாக தெரிவித்த மாற்றங்கள்",
    comments: "கூடுதல் கருத்துகள்",
    observations: "குணப்படுத்துநர் கவனிப்புகள்",
    initialObservation: "தொடக்க பயிற்சியாளர் கவனிப்பு",
    latestObservation: "சமீபத்திய பயிற்சியாளர் கவனிப்பு",
    remarks: "பயிற்சியாளர் குறிப்புகள்",
    trend: "அமர்வு வாரியான முன்னேற்றப் போக்கு",
    noTrend: "வரைபடம் உருவாக்க அமர்வு அளவீடுகள் இல்லை.",
    export: "PDF அறிக்கையைப் பதிவிறக்கு",
    refresh: "புதுப்பி",
    loading: "ஒப்பீடு ஏற்றப்படுகிறது…",
    noCases: "அங்கீகரிக்கப்பட்ட வழக்குகள் இல்லை.",
    noBaseline: "இந்த நிகழ்விற்கான அடிப்படை மதிப்பீடு பதிவு செய்யப்படவில்லை.",
    noAfter: "முன்னேற்ற அல்லது நிறைவு செய்யப்பட்ட இறுதி மதிப்பீடு இன்னும் இல்லை.",
    missing: "—",
    scaleNote: "இவை பதிவு செய்யப்பட்ட நலன் சார்ந்த மதிப்பீடுகள் மட்டுமே; மருத்துவ மீட்பு அல்லது சிகிச்சை விளைவுக்கான ஆதாரம் அல்ல.",
    statusLabel: "மதிப்பீட்டு நிலை",
    date: "மதிப்பீட்டு தேதி",
    concern: "முதன்மை கவலை",
    session: "அமர்வு",
    customerId: "வாடிக்கையாளர் அடையாள எண்",
    caseId: "வழக்கு / நிகழ்வு அடையாள எண்",
    interpretation: "விளக்கம்",
    approveFinal: "இறுதி மதிப்பீட்டு அறிக்கையை அங்கீகரி",
    approved: "இறுதி அறிக்கை அங்கீகரிக்கப்பட்டது",
    approvedBy: "அங்கீகரித்தவர்",
    approvalRequiresBaseline: "இந்த இறுதி அறிக்கையை அங்கீகரிக்க முதல் நாள் அடிப்படை மதிப்பீட்டைத் தேர்ந்தெடுக்கவும்.",
  },
} as const;

export function BeforeAfterComparisonWorkspace({
  basePath,
  request,
  downloadReport,
  customerView = false,
  language: initialLanguage = "EN",
  canApproveFinalReport = false,
}: Props) {
  const [language, setLanguage] = useState<"EN" | "TA">(initialLanguage);
  const t = words[language];
  const [cases, setCases] = useState<CaseItem[]>([]);
  const [caseId, setCaseId] = useState("");
  const [data, setData] = useState<ComparisonData | null>(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [reportBusy, setReportBusy] = useState(false);
  const [approvalBusy, setApprovalBusy] = useState(false);

  async function loadCases() {
    setError("");
    setLoading(true);
    try {
      const result = await request<CaseItem[]>(`${basePath}/cases`);
      setCases(result);
      const selected = result.find((item) => item.id === caseId) ?? result[0];
      if (!selected) {
        setCaseId("");
        setData(null);
        return;
      }
      setCaseId(selected.id);
      await loadComparison(selected.id);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Comparison cases could not be loaded.");
    } finally {
      setLoading(false);
    }
  }

  async function loadComparison(selectedCaseId: string, beforeId?: string, afterId?: string) {
    if (!selectedCaseId) return;
    setError("");
    setLoading(true);
    try {
      const params = new URLSearchParams();
      if (beforeId) params.set("beforeId", beforeId);
      if (afterId) params.set("afterId", afterId);
      const suffix = params.size ? `?${params.toString()}` : "";
      const result = await request<ComparisonData>(
        `${basePath}/cases/${encodeURIComponent(selectedCaseId)}${suffix}`
      );
      setData(result);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The comparison could not be loaded.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void loadCases();
    // Requests are stable workspace helpers; reload when the role path changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [basePath]);

  const trendGroups = useMemo(() => {
    const groups = new Map<string, TrendPoint[]>();
    for (const point of data?.trend ?? []) {
      const key = `${point.metricKey}:${JSON.stringify(point.scale)}`;
      const points = groups.get(key) ?? [];
      points.push(point);
      groups.set(key, points);
    }
    return [...groups.values()];
  }, [data?.trend]);

  const finalAssessment = data?.assessments.find((item) => item.type === "FINAL_REVIEW") ?? null;
  const latestAssessment = data?.assessments
    .filter((item) => item.type !== "BASELINE")
    .at(-1) ?? null;

  async function exportPdf() {
    if (!data?.case.id) return;
    setReportBusy(true);
    setError("");
    try {
      const params = new URLSearchParams({ language });
      if (data.before) params.set("beforeId", data.before.id);
      if (data.after) params.set("afterId", data.after.id);
      await downloadReport(
        `${basePath}/cases/${encodeURIComponent(data.case.id)}/report?${params.toString()}`,
        `auralife-comparison-${data.case.caseRef}.pdf`
      );
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The comparison report could not be downloaded.");
    } finally {
      setReportBusy(false);
    }
  }

  async function approveFinalReport() {
    if (!data?.before || data.after?.type !== "FINAL_REVIEW") return;
    setApprovalBusy(true);
    setError("");
    try {
      const approval = await request<NonNullable<ComparisonData["finalReportApproval"]>>(
        `${basePath}/cases/${encodeURIComponent(data.case.id)}/approve-final-report`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ beforeId: data.before.id, afterId: data.after.id }),
        }
      );
      setData({ ...data, finalReportApproval: approval });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The final report could not be approved.");
    } finally {
      setApprovalBusy(false);
    }
  }

  function chooseBefore(id: string) {
    void loadComparison(caseId, id, data?.after?.id);
  }

  function chooseAfter(id: string) {
    void loadComparison(caseId, data?.before?.id, id);
  }

  return (
    <section className={styles.workspace} aria-labelledby="comparison-title">
      <header className={styles.header}>
        <div>
          <span className={styles.eyebrow}>AURALIFE · WELLNESS JOURNEY</span>
          <h1 id="comparison-title">{t.title}</h1>
          <p>{t.subtitle}</p>
        </div>
        <div className={styles.actions}>
          <div className={styles.language} role="group" aria-label="Report language">
            <button type="button" className={language === "EN" ? styles.selectedLanguage : ""}
              onClick={() => setLanguage("EN")}>EN</button>
            <button type="button" className={language === "TA" ? styles.selectedLanguage : ""}
              onClick={() => setLanguage("TA")}>தமிழ்</button>
          </div>
          <button type="button" className={styles.secondaryButton} onClick={() => void loadCases()}
            disabled={loading}><RefreshCw size={15}/>{t.refresh}</button>
          <button type="button" className={styles.primaryButton} onClick={() => void exportPdf()}
            disabled={!data || reportBusy}><Download size={15}/>{reportBusy ? t.loading : t.export}</button>
          {canApproveFinalReport && data?.after?.type === "FINAL_REVIEW" &&
            (data.finalReportApproval?.approved
              ? <span className={styles.approvalBadge} role="status">{t.approved}
                {data.finalReportApproval.approvedBy
                  ? ` · ${t.approvedBy} ${data.finalReportApproval.approvedBy}` : ""}</span>
              : <button type="button" className={styles.approveButton}
                onClick={() => void approveFinalReport()}
                disabled={approvalBusy || data.before?.type !== "BASELINE"}>
                {approvalBusy ? t.loading : t.approveFinal}
              </button>)}
          {canApproveFinalReport && data?.after?.type === "FINAL_REVIEW"
            && !data.finalReportApproval?.approved && data.before?.type !== "BASELINE" &&
            <small className={styles.approvalNote}>{t.approvalRequiresBaseline}</small>}
        </div>
      </header>

      {error && <p className={styles.error} role="alert">{error}</p>}
      <div className={styles.selectorRow}>
        <label>{t.case}
          <select value={caseId} onChange={(event) => {
            setCaseId(event.target.value);
            setData(null);
            void loadComparison(event.target.value);
          }}>
            {cases.map((item) => <option key={item.id} value={item.id}>
              {item.customerName} · {item.caseRef} · {item.title || item.primaryConcern || ""}
            </option>)}
          </select>
        </label>
        {data && <>
          <label>{t.before}
            <select value={data.before?.id ?? ""} onChange={(event) => chooseBefore(event.target.value)}>
              <option value="">{t.choose}</option>
              {data.assessments.map((item) => <option key={`before-${item.id}`} value={item.id}
                disabled={item.id === data.after?.id}>{assessmentOption(item, t)}</option>)}
            </select>
          </label>
          <label>{t.after}
            <select value={data.after?.id ?? ""} onChange={(event) => chooseAfter(event.target.value)}>
              <option value="">{t.choose}</option>
              {data.assessments.map((item) => <option key={`after-${item.id}`} value={item.id}
                disabled={item.id === data.before?.id}>{assessmentOption(item, t)}</option>)}
            </select>
          </label>
        </>}
      </div>

      {loading && <p className={styles.loading} role="status">{t.loading}</p>}
      {!loading && cases.length === 0 && <p className={styles.empty}>{t.noCases}</p>}
      {!loading && data && <>
        <section className={styles.caseCard} aria-label="Case details">
          <div><span>{data.case.customerName}</span><strong>{data.case.caseRef} · {data.case.title || t.caseId}</strong></div>
          <div><small>{t.customerId}</small><strong>{data.case.customerId}</strong></div>
          <div><small>{t.caseId}</small><strong>{data.case.id}</strong></div>
          <div><small>{t.concern}</small><strong>{data.case.primaryConcern || t.missing}</strong></div>
        </section>

        <div className={styles.assessmentCards}>
          <AssessmentCard assessment={data.before} label={t.before} missing={t.noBaseline} t={t}/>
          <AssessmentCard assessment={data.after} label={t.after} missing={t.noAfter} t={t}/>
          {latestAssessment && latestAssessment.id !== data.after?.id &&
            <AssessmentCard assessment={latestAssessment} label={t.latest} missing={t.noAfter} t={t}/>}
          {finalAssessment && finalAssessment.id !== data.after?.id &&
            <AssessmentCard assessment={finalAssessment} label={t.final} missing={t.noFinal} t={t}/>}
          {!finalAssessment && <article className={`${styles.assessmentCard} ${styles.finalPlaceholder}`}>
            <span className={styles.cardLabel}>{t.final}</span><p>{t.noFinal}</p>
          </article>}
        </div>

        <section className={styles.panel}>
          <div className={styles.panelHeader}><div><h2>{t.table}</h2><p>{t.scaleNote}</p></div></div>
          {!data.before && <p className={styles.empty}>{t.noBaseline}</p>}
          {!data.after && <p className={styles.empty}>{t.noAfter}</p>}
          <div className={styles.metricList}>
            {data.metrics.map((metric) => <MetricCard key={metric.metricKey} metric={metric} t={t}/>)}
            {data.before && data.after && data.metrics.length === 0 &&
              <p className={styles.empty}>{t.insufficient}</p>}
          </div>
        </section>

        <section className={styles.panel}>
          <div className={styles.panelHeader}><div><h2>{t.trend}</h2><p>{t.scaleNote}</p></div></div>
          {trendGroups.length ? <div className={styles.trendGrid}>
            {trendGroups.map((points) => <TrendChart key={`${points[0].metricKey}:${JSON.stringify(points[0].scale)}`}
              points={points} t={t}/>)}
          </div> : <p className={styles.empty}>{t.noTrend}</p>}
        </section>

        <div className={styles.textColumns}>
          <section className={styles.panel}>
            <h2>{t.feedback}</h2>
            <TextPair label={t.initialExperience} before={feedback(data.before, "customerExperience")} after={feedback(data.after, "customerExperience")}/>
            <TextPair label={t.feedback} before={feedback(data.before, "customerFeedback")} after={feedback(data.after, "customerFeedback")}/>
            <TextPair label={t.satisfaction} before={feedback(data.before, "customerSatisfaction")} after={feedback(data.after, "customerSatisfaction")}/>
            <TextPair label={t.selfReported} before={feedback(data.before, "selfReportedChanges")} after={feedback(data.after, "selfReportedChanges")}/>
            <TextPair label={t.comments} before={feedback(data.before, "additionalComments")} after={feedback(data.after, "additionalComments")}/>
          </section>
          {!customerView && <section className={styles.panel}>
            <h2>{t.observations}</h2>
            <TextPair label={t.initialObservation}
              before={initialObservation(data)} after={t.missing}/>
            <TextPair label={t.latestObservation}
              before={feedback(data.before, "healerObservations")}
              after={feedback(data.after, "healerObservations")}/>
            <TextPair label={t.remarks}
              before={feedback(data.before, "practitionerRemarks")}
              after={feedback(data.after, "practitionerRemarks")}/>
          </section>}
        </div>
        <p className={styles.disclaimer}>{t.scaleNote}</p>
      </>}
    </section>
  );
}

function AssessmentCard({ assessment, label, missing, t }: {
  assessment: Assessment | null;
  label: string;
  missing: string;
  t: typeof words.EN | typeof words.TA;
}) {
  if (!assessment) return <article className={`${styles.assessmentCard} ${styles.missingCard}`}>
    <span className={styles.cardLabel}>{label}</span><p>{missing}</p>
  </article>;
  return <article className={styles.assessmentCard}>
    <span className={styles.cardLabel}>{label}</span>
    <h3>{assessment.label}</h3>
    <dl>
      <div><dt>{t.date}</dt><dd>{dateLabel(assessment.assessmentDate, t.missing)}</dd></div>
      <div><dt>{t.statusLabel}</dt><dd>{assessment.approvalStatus.replaceAll("_", " ")}</dd></div>
      {assessment.sessionNumber && <div><dt>{t.session}</dt><dd>{assessment.sessionNumber}</dd></div>}
    </dl>
    {assessment.content && <p className={styles.assessmentContent}>{assessment.content}</p>}
    {assessment.initialClinicalAssessment && <InitialDetails
      payload={assessment.initialClinicalAssessment} t={t}/>}
  </article>;
}

function InitialDetails({ payload, t }: {
  payload: Record<string, unknown>;
  t: typeof words.EN | typeof words.TA;
}) {
  const fields: Array<[string, string, string]> = [
    ["reportedSymptoms", "Reported symptoms", "தெரிவித்த அறிகுறிகள்"],
    ["problemDuration", "Problem duration", "பிரச்சினையின் காலம்"],
    ["personalHistory", "Relevant personal history", "தொடர்புடைய தனிப்பட்ட வரலாறு"],
    ["previousTreatments", "Previous treatments", "முந்தைய சிகிச்சைகள்"],
    ["clientExpectations", "Customer expectations", "வாடிக்கையாளர் எதிர்பார்ப்புகள்"],
    ["initialPractitionerObservations", "Initial practitioner observations", "தொடக்க பயிற்சியாளர் கவனிப்புகள்"],
    ["additionalNotes", "Additional notes", "கூடுதல் குறிப்புகள்"],
  ];
  const recorded = fields.filter(([key]) =>
    typeof payload[key] === "string" && String(payload[key]).trim());
  if (!recorded.length) return null;
  return <dl className={styles.initialDetails}>
    {recorded.map(([key, english, tamil]) => <div key={key}>
      <dt>{t === words.TA ? tamil : english}</dt>
      <dd>{String(payload[key])}</dd>
    </div>)}
  </dl>;
}

function MetricCard({ metric, t }: { metric: MetricComparison; t: typeof words.EN | typeof words.TA }) {
  const statusText = metric.status === "IMPROVEMENT" ? t.improvement
    : metric.status === "NO_CHANGE" ? t.noChange
      : metric.status === "DETERIORATION" ? t.deterioration : t.insufficient;
  const statusClass = metric.status === "IMPROVEMENT" ? styles.improvement
    : metric.status === "NO_CHANGE" ? styles.noChange
      : metric.status === "DETERIORATION" ? styles.deterioration : styles.insufficient;
  const diff = metric.difference;
  return <article className={styles.metricCard}>
    <div className={styles.metricTitle}>
      <h3>{metric.label}</h3>
      <span className={`${styles.statusBadge} ${statusClass}`}>
        {metric.status === "IMPROVEMENT" ? <ArrowUpRight size={14}/>
          : metric.status === "DETERIORATION" ? <ArrowDownRight size={14}/>
            : metric.status === "NO_CHANGE" ? <Minus size={14}/> : null}
        {statusText}
      </span>
    </div>
    <div className={styles.scoreGrid}>
      <Score label={t.scoreBefore} value={metric.beforeValue} scale={metric.scale} missing={t.missing}/>
      <Score label={t.scoreAfter} value={metric.afterValue} scale={metric.afterScale ?? metric.scale} missing={t.missing}/>
      <div className={styles.score}>
        <span>{t.difference}</span>
        <strong>{diff === null ? t.missing : `${diff > 0 ? "+" : ""}${formatScore(diff)}`}</strong>
      </div>
    </div>
    <div className={styles.comparisonBars} aria-label={`${metric.label}: ${t.scoreBefore} ${scoreText(metric.beforeValue)}, ${t.scoreAfter} ${scoreText(metric.afterValue)}`}>
      <ScoreBar label={t.scoreBefore} value={metric.beforeValue} scale={metric.scale}/>
      <ScoreBar label={t.scoreAfter} value={metric.afterValue} scale={metric.afterScale ?? metric.scale}/>
    </div>
    <div className={styles.metricMeta}>
      <span>{t.scale}: {scaleText(metric.scale, t.missing)}</span>
      <span>{metric.direction === "LOWER_IS_BETTER" ? t.lower
        : metric.direction === "HIGHER_IS_BETTER" ? t.higher : t.unknownDirection}</span>
    </div>
    <p className={styles.metricDefinition}>{metric.definition
      || (metric.direction === "LOWER_IS_BETTER" ? t.lower
        : metric.direction === "HIGHER_IS_BETTER" ? t.higher : t.unknownDirection)}
      {!metric.definition && ` · ${t.definitionMissing}`}</p>
    {metric.improvementPercent !== null && <small className={styles.percent}>
      {t.percent}: {metric.improvementPercent > 0 ? "+" : ""}{formatScore(metric.improvementPercent)}%
    </small>}
    {metric.status === "INSUFFICIENT_DATA" && <small className={styles.reason}>
      {!metric.scaleCompatible ? t.insufficient : t.interpretation + ": " + t.unknownDirection}
    </small>}
  </article>;
}

function Score({ label, value, scale, missing }: {
  label: string; value: number | null; scale: Record<string, unknown> | null; missing: string;
}) {
  return <div className={styles.score}>
    <span>{label}</span>
    <strong>{value === null ? missing : `${formatScore(value)}${scale ? ` / ${scaleText(scale, "")}` : ""}`}</strong>
  </div>;
}

function ScoreBar({ label, value, scale }: {
  label: string; value: number | null; scale: Record<string, unknown> | null;
}) {
  const min = typeof scale?.min === "number" ? scale.min : null;
  const max = typeof scale?.max === "number" ? scale.max : null;
  const percent = value !== null && min !== null && max !== null && max > min
    ? Math.max(0, Math.min(100, ((value - min) / (max - min)) * 100)) : 0;
  return <div className={styles.barRow}>
    <span>{label}</span>
    <div className={styles.scoreTrack} aria-hidden="true">
      {value !== null && min !== null && max !== null && max > min &&
        <span style={{ width: `${percent}%` }}/>}
    </div>
  </div>;
}

function TrendChart({ points, t }: { points: TrendPoint[]; t: typeof words.EN | typeof words.TA }) {
  const sorted = [...points].sort((a, b) => dateValue(a.assessmentDate) - dateValue(b.assessmentDate));
  const scale = sorted[0]?.scale;
  const min = typeof scale?.min === "number" ? scale.min : null;
  const max = typeof scale?.max === "number" ? scale.max : null;
  const valid = sorted.filter((point) => point.value !== null);
  if (!valid.length || min === null || max === null || max <= min) return null;
  const coordinates = valid.map((point, index) => {
    const x = valid.length === 1 ? 50 : 8 + (index * 84) / (valid.length - 1);
    const y = 44 - ((Number(point.value) - min) / (max - min)) * 36;
    return { point, x, y };
  });
  return <article className={styles.trendCard}>
    <h3>{valid[0].label}</h3>
    <svg viewBox="0 0 100 52" role="img"
      aria-label={`${valid[0].label} ${t.trend}: ${valid.map((point) => `${point.sessionNumber ?? "—"} ${scoreText(point.value)}`).join(", ")}`}>
      <line x1="5" x2="95" y1="44" y2="44" className={styles.chartAxis}/>
      <polyline points={coordinates.map(({ x, y }) => `${x},${y}`).join(" ")}
        className={styles.chartLine}/>
      {coordinates.map(({ point, x, y }) => <circle key={point.entryId} cx={x} cy={y} r="2.2"
        className={styles.chartPoint}><title>{`${t.session} ${point.sessionNumber ?? "—"}: ${scoreText(point.value)}`}</title></circle>)}
    </svg>
    <div className={styles.chartCaptions}><span>{t.session} {valid[0].sessionNumber ?? "—"}</span>
      <span>{t.session} {valid.at(-1)?.sessionNumber ?? "—"}</span></div>
    <small>{t.scale}: {scaleText(scale, t.missing)} · {valid.length} points</small>
  </article>;
}

function TextPair({ label, before, after }: { label: string; before: string; after: string }) {
  return <div className={styles.textPair}>
    <strong>{label}</strong>
    <div><span>{before}</span><span>{after}</span></div>
  </div>;
}

function feedback(assessment: Assessment | null, key: keyof Assessment): string {
  if (!assessment) return "—";
  const direct = assessment[key];
  if (typeof direct === "string" || typeof direct === "number") return String(direct) || "—";
  const clinical = assessment.initialClinicalAssessment;
  if (clinical && typeof clinical === "object") {
    const value = (clinical as Record<string, unknown>)[key];
    if (typeof value === "string" || typeof value === "number") return String(value) || "—";
  }
  const payloadValue = assessment.payload?.[key];
  return typeof payloadValue === "string" || typeof payloadValue === "number"
    ? String(payloadValue) || "—" : "—";
}

function initialObservation(data: ComparisonData): string {
  const initial = data.initialAssessment?.payload;
  const observation = initial?.initialPractitionerObservations;
  return typeof observation === "string" && observation.trim() ? observation : "—";
}

function assessmentOption(item: Assessment, t: typeof words.EN | typeof words.TA): string {
  const date = dateLabel(item.assessmentDate, t.missing);
  return `${item.label}${item.sessionNumber ? ` · ${t.session} ${item.sessionNumber}` : ""} · ${date} · ${item.approvalStatus.replaceAll("_", " ")}`;
}

function dateLabel(value: string | null | undefined, missing: string): string {
  if (!value) return missing;
  try {
    return formatDateTimeInIndia(value);
  } catch {
    return missing;
  }
}

function dateValue(value: string | null): number {
  return value ? new Date(value).getTime() : 0;
}

function scaleText(scale: Record<string, unknown> | null, missing: string): string {
  if (!scale) return missing;
  if (typeof scale.label === "string") return scale.label;
  if (typeof scale.min === "number" && typeof scale.max === "number") return `${scale.min}-${scale.max}`;
  return missing;
}

function scoreText(value: number | null | undefined): string {
  return typeof value === "number" ? formatScore(value) : "—";
}

function formatScore(value: number): string {
  return Number.isInteger(value) ? String(value) : value.toFixed(2).replace(/0+$/, "").replace(/\.$/, "");
}
