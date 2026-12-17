"use client";

import { useCallback, useMemo, useRef, useState } from "react";
import type { FormEvent } from "react";
import { adminDownload, healerRequest } from "../lib/api";

type CaseItem = {
  id: string;
  customerId: string;
  caseRef: string;
  title: string;
  status: string;
  customerName: string;
};

type ClinicalRecord = {
  id: string;
  therapySessionId?: string;
  status: string;
  versionNumber: number;
  payload: Record<string, string>;
};

type ClinicalDetail = {
  case: Record<string, unknown>;
  assessment: ClinicalRecord | null;
  sessions: ClinicalRecord[];
  sessionOptions: Array<Record<string, unknown>>;
  progress: ClinicalRecord | null;
  history: Array<Record<string, unknown>>;
  auditHistory: Array<Record<string, unknown>>;
  documents?: Array<Record<string, unknown>>;
};

type Tab = "Assessment" | "Session notes" | "Progress" | "Documents" | "Reports" | "History";

const assessmentFields = [
  ["primaryConcern", "Primary concern / reason for seeking healing"],
  ["reportedSymptoms", "Client-reported symptoms and concerns"],
  ["problemDuration", "Problem duration"],
  ["personalHistory", "Relevant personal history provided by the client"],
  ["previousTreatments", "Previous treatments or healing approaches disclosed"],
  ["clientExpectations", "Client expectations and goals"],
] as const;

const sessionFields = [
  ["conditionBefore", "Client-reported condition before session"],
  ["practitionerObservations", "Practitioner observations"],
  ["healingActivities", "Healing activities performed"],
  ["clientFeedbackAfter", "Client feedback after session"],
  ["progressCompared", "Progress compared with previous sessions"],
  ["recommendations", "Recommendations and follow-up notes"],
  ["nextSessionPlan", "Next session plan"],
] as const;

const progressFields = [
  ["initialCondition", "Initial condition"],
  ["currentReportedCondition", "Current reported condition"],
  ["changesReported", "Changes reported by the client"],
  ["practitionerObservations", "Practitioner observations"],
  ["overallProgressSummary", "Overall progress summary"],
] as const;

export function ClinicalDocumentationPanel({ cases }: { cases: CaseItem[] }) {
  const [caseId, setCaseId] = useState("");
  const [tab, setTab] = useState<Tab>("Assessment");
  const [detail, setDetail] = useState<ClinicalDetail | null>(null);
  const [assessment, setAssessment] = useState<Record<string, string>>({});
  const [sessionPayload, setSessionPayload] = useState<Record<string, string>>({});
  const [sessionId, setSessionId] = useState("");
  const [progress, setProgress] = useState<Record<string, string>>({});
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [language, setLanguage] = useState<"EN" | "TA" | "HI">("EN");
  const [retainRecording, setRetainRecording] = useState(false);
  const [recording, setRecording] = useState(false);
  const [documentFile, setDocumentFile] = useState<File | null>(null);
  const [documentTitle, setDocumentTitle] = useState("");
  const [documentCategory, setDocumentCategory] = useState("CASE_RELATED");
  const [documentShared, setDocumentShared] = useState(false);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);

  const load = useCallback(async (selectedCase: string) => {
    if (!selectedCase) return;
    setBusy(true);
    setError("");
    try {
      const next = await healerRequest<ClinicalDetail>(`/healer/clinical/cases/${selectedCase}`);
      setDetail(next);
      setAssessment(next.assessment?.payload ?? {});
      setProgress(next.progress?.payload ?? {});
      const firstSession = next.sessionOptions[0]?.sessionId;
      setSessionId(String(firstSession ?? ""));
      setSessionPayload(
        next.sessions.find((item) => item.therapySessionId === firstSession)?.payload ?? {}
      );
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Clinical documentation could not be loaded.");
    } finally {
      setBusy(false);
    }
  }, []);

  const selectedCase = useMemo(
    () => cases.find((item) => item.id === caseId),
    [cases, caseId]
  );
  const selectedSession = useMemo(
    () => detail?.sessionOptions.find((item) => String(item.sessionId) === sessionId),
    [detail, sessionId]
  );

  async function saveRecord(
    path: string,
    payload: Record<string, string>,
    status: "DRAFT" | "PENDING_REVIEW"
  ) {
    if (!caseId) return;
    if (path === "assessment" && !payload.primaryConcern?.trim()) {
      setError("Enter the primary concern before saving this assessment.");
      return;
    }
    if (path.startsWith("sessions/") && !payload.conditionBefore?.trim()) {
      setError("Enter the client-reported condition before the session.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const next = await healerRequest<ClinicalDetail>(`/healer/clinical/cases/${caseId}/${path}`, {
        method: "PUT",
        body: JSON.stringify({ status, payload }),
      });
      setDetail(next);
      setAssessment(next.assessment?.payload ?? {});
      setProgress(next.progress?.payload ?? {});
      setNotice(status === "DRAFT"
        ? "Draft saved. A new version was created without overwriting the previous record."
        : "Submitted for practitioner review.");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The documentation could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function startRecording() {
    setError("");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mimeType = ["audio/webm;codecs=opus", "audio/ogg;codecs=opus", "audio/webm"]
        .find((type) => MediaRecorder.isTypeSupported(type));
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      chunksRef.current = [];
      recorder.ondataavailable = (event) => {
        if (event.data.size) chunksRef.current.push(event.data);
      };
      recorder.onstop = async () => {
        stream.getTracks().forEach((track) => track.stop());
        const blob = new Blob(chunksRef.current, { type: recorder.mimeType || "audio/webm" });
        const form = new FormData();
        form.append("audio", blob, "clinical-note.webm");
        form.append("language", language);
        form.append("consentAccepted", String(retainRecording));
        if (sessionId) form.append("therapySessionId", sessionId);
        try {
          setBusy(true);
          const result = await healerRequest<{ text: string }>(
            `/healer/clinical/cases/${caseId}/transcribe`,
            { method: "POST", body: form }
          );
          setSessionPayload((current) => ({
            ...current,
            practitionerObservations: `${current.practitionerObservations || ""}${current.practitionerObservations ? "\n" : ""}${result.text}`,
          }));
          setNotice(retainRecording
            ? "Voice converted to editable text. The original recording is retained according to the configured policy."
            : "Voice converted to editable text. The original recording was not retained.");
        } catch (cause) {
          setError(cause instanceof Error ? cause.message : "Voice transcription was unavailable.");
        } finally {
          setBusy(false);
        }
      };
      recorderRef.current = recorder;
      recorder.start(1000);
      setRecording(true);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Microphone access was unavailable.");
    }
  }

  function stopRecording() {
    if (recorderRef.current?.state === "recording") {
      recorderRef.current.stop();
      setRecording(false);
    }
  }

  async function uploadDocument(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!documentFile || !documentTitle.trim()) {
      setError("Choose a file and enter a document title.");
      return;
    }
    const form = new FormData();
    form.append("file", documentFile);
    form.append("title", documentTitle);
    form.append("category", documentCategory);
    form.append("sharedWithCustomer", String(documentShared));
    if (sessionId) form.append("therapySessionId", sessionId);
    setBusy(true);
    setError("");
    try {
      await healerRequest(`/healer/clinical/cases/${caseId}/documents`, {
        method: "POST",
        body: form,
      });
      setDocumentFile(null);
      setDocumentTitle("");
      setNotice("Supporting document uploaded.");
      await load(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The document could not be uploaded.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="clinical-module">
      <div className="clinical-toolbar">
        <label>Healing case / episode
          <select value={caseId} onChange={(event) => {
            const selected = event.target.value;
            setCaseId(selected);
            void load(selected);
          }}>
            <option value="">Choose an assigned case</option>
            {cases.map((item) => (
              <option key={item.id} value={item.id}>
                {item.caseRef} · {item.customerName} · {item.title}
              </option>
            ))}
          </select>
        </label>
        {selectedCase && (
          <div className="clinical-context">
            <span>Customer ID {selectedCase.customerId}</span>
            <strong>{selectedCase.customerName}</strong>
            <small>{selectedCase.caseRef} · {selectedCase.title}</small>
            {detail?.case && (
              <small>{String(detail.case.customerPhone || "")}
                {detail.case.customerEmail ? ` · ${String(detail.case.customerEmail)}` : ""}
              </small>
            )}
          </div>
        )}
      </div>
      {error && <p className="clinical-error" role="alert">{error}</p>}
      {notice && <p className="clinical-notice" role="status">{notice}</p>}
      {!caseId ? <p className="clinical-empty">Choose an assigned healing case to begin.</p> : (
        <>
          <nav className="clinical-tabs" aria-label="Clinical documentation sections">
            {(["Assessment", "Session notes", "Progress", "Documents", "Reports", "History"] as Tab[])
              .map((item) => <button key={item} className={tab === item ? "active" : ""}
                onClick={() => setTab(item)}>{item}</button>)}
          </nav>
          {tab === "Assessment" && (
            <div className="clinical-section">
              <h3>Initial client assessment</h3>
              <p className="clinical-disclaimer">Client statements are kept separate from practitioner observations.</p>
              {assessmentFields.map(([key, label]) => (
                <label key={key}>{label}
                  <textarea rows={3} value={assessment[key] ?? ""}
                    onChange={(event) => setAssessment({ ...assessment, [key]: event.target.value })} />
                </label>
              ))}
              <label>Initial practitioner observations
                <textarea rows={4} value={assessment.initialPractitionerObservations ?? ""}
                  onChange={(event) => setAssessment({
                    ...assessment, initialPractitionerObservations: event.target.value
                  })} />
              </label>
              <label>Additional notes
                <textarea rows={3} value={assessment.additionalNotes ?? ""}
                  onChange={(event) => setAssessment({ ...assessment, additionalNotes: event.target.value })} />
              </label>
              <Actions busy={busy} onDraft={() => void saveRecord("assessment", assessment, "DRAFT")}
                onReview={() => void saveRecord("assessment", assessment, "PENDING_REVIEW")} />
            </div>
          )}
          {tab === "Session notes" && (
            <div className="clinical-section">
              <h3>Session-wise clinical note</h3>
              <label>Session
                <select value={sessionId} onChange={(event) => {
                  const selected = event.target.value;
                  setSessionId(selected);
                  setSessionPayload(
                    detail?.sessions.find((item) => item.therapySessionId === selected)?.payload ?? {}
                  );
                }}>
                  <option value="">Choose a session</option>
                  {(detail?.sessionOptions ?? []).map((item) => (
                    <option key={String(item.sessionId)} value={String(item.sessionId)}>
                      Session {String(item.sessionNumber)} · {String(item.sessionDate || "Date pending")} · {String(item.sessionFormat)}
                    </option>
                  ))}
                </select>
              </label>
              {sessionId && <>
                {selectedSession && (
                  <div className="clinical-session-context">
                    <strong>Session {String(selectedSession.sessionNumber)}</strong>
                    <span>{String(selectedSession.sessionDate || "Date pending")} ·
                      {" "}{String(selectedSession.sessionFormat || "Format pending")} ·
                      {" "}{String(selectedSession.healerName || "Healer pending")}</span>
                  </div>
                )}
                <div className="clinical-voice">
                  <label>Voice language
                    <select value={language} onChange={(event) => setLanguage(event.target.value as "EN" | "TA" | "HI")}>
                      <option value="EN">English</option><option value="TA">Tamil</option><option value="HI">Hindi</option>
                    </select>
                  </label>
                  <label className="clinical-check">
                    <input type="checkbox" checked={retainRecording}
                      onChange={(event) => setRetainRecording(event.target.checked)} />
                    Retain the original recording only under the configured consent and retention policy
                  </label>
                  <button type="button" className="clinical-button secondary"
                    disabled={busy || recording} onClick={() => void startRecording()}>
                    {recording ? "Recording…" : "Record voice note"}
                  </button>
                  {recording && <button type="button" className="clinical-button primary"
                    onClick={stopRecording}>Stop and transcribe</button>}
                </div>
                {sessionFields.map(([key, label]) => (
                  <label key={key}>{label}
                    <textarea rows={3} value={sessionPayload[key] ?? ""}
                      onChange={(event) => setSessionPayload({ ...sessionPayload, [key]: event.target.value })} />
                  </label>
                ))}
                <label>Progress status
                  <select value={sessionPayload.progressStatus ?? ""}
                    onChange={(event) => setSessionPayload({ ...sessionPayload, progressStatus: event.target.value })}>
                    <option value="">Choose qualitative progress</option>
                    <option value="POSITIVE">Positive</option>
                    <option value="UNCHANGED">Unchanged</option>
                    <option value="WORSENING">Worsening</option>
                  </select>
                </label>
                <Actions busy={busy}
                  onDraft={() => void saveRecord(`sessions/${sessionId}`, sessionPayload, "DRAFT")}
                  onReview={() => void saveRecord(`sessions/${sessionId}`, sessionPayload, "PENDING_REVIEW")} />
              </>}
            </div>
          )}
          {tab === "Progress" && (
            <div className="clinical-section">
              <h3>Progress monitoring</h3>
              <p className="clinical-disclaimer">Record qualitative progress only. This module does not create diagnoses or medical conclusions.</p>
              {progressFields.map(([key, label]) => (
                <label key={key}>{label}
                  <textarea rows={3} value={progress[key] ?? ""}
                    onChange={(event) => setProgress({ ...progress, [key]: event.target.value })} />
                </label>
              ))}
              <label>Progress status
                <select value={progress.progressStatus ?? ""}
                  onChange={(event) => setProgress({ ...progress, progressStatus: event.target.value })}>
                  <option value="">Choose qualitative progress</option>
                  <option value="POSITIVE">Positive</option>
                  <option value="UNCHANGED">Unchanged</option>
                  <option value="WORSENING">Worsening</option>
                </select>
              </label>
              <Actions busy={busy} onDraft={() => void saveRecord("progress", progress, "DRAFT")}
                onReview={() => void saveRecord("progress", progress, "PENDING_REVIEW")} />
            </div>
          )}
          {tab === "Documents" && (
            <div className="clinical-section">
              <h3>Supporting documents</h3>
              <form className="clinical-upload" onSubmit={(event) => void uploadDocument(event)}>
                <label>Document title<input value={documentTitle}
                  onChange={(event) => setDocumentTitle(event.target.value)} /></label>
                <label>Category<select value={documentCategory}
                  onChange={(event) => setDocumentCategory(event.target.value)}>
                  {["CASE_RELATED", "SESSION_REPORT", "BEFORE_AFTER_PHOTO", "MEDICAL_WELLNESS", "OTHER"]
                    .map((item) => <option key={item} value={item}>{item.replaceAll("_", " ")}</option>)}
                </select></label>
                <label>File<input type="file" accept=".pdf,.doc,.docx,.jpg,.jpeg,.png"
                  onChange={(event) => setDocumentFile(event.target.files?.[0] ?? null)} /></label>
                <label className="clinical-check"><input type="checkbox" checked={documentShared}
                  onChange={(event) => setDocumentShared(event.target.checked)} /> Share with customer after approval</label>
                <button className="clinical-button primary" disabled={busy}>Upload document</button>
              </form>
              <div className="clinical-document-list">
                {(detail?.documents ?? []).map((document) => (
                  <article key={String(document.id)}>
                    <div><strong>{String(document.title || document.fileName)}</strong>
                      <small>{String(document.category)} · v{String(document.versionNumber)}</small></div>
                    <button type="button" className="clinical-button secondary"
                      onClick={() => void adminDownload(`/healer/clinical/documents/${String(document.id)}`,
                        String(document.fileName))}>Download</button>
                  </article>
                ))}
              </div>
            </div>
          )}
          {tab === "Reports" && (
            <div className="clinical-section">
              <h3>Approved reports</h3>
              <p>Only approved documentation can be downloaded or printed.</p>
              <div className="clinical-report-grid">
                {(["SESSION", "CASE", "HISTORY"] as const).map((type) => (
                  <button key={type} type="button" className="clinical-report-card"
                    disabled={type === "SESSION" && !sessionId}
                    onClick={() => void adminDownload(
                      `/healer/clinical/cases/${caseId}/reports/${type}${type === "SESSION" ? `?sessionId=${sessionId}` : ""}`,
                      `auralife-${type.toLowerCase()}-${caseId}.pdf`
                    )}>
                    <strong>{type === "SESSION" ? "Individual session report" :
                      type === "CASE" ? "Complete healing case report" :
                        "Consolidated episode history"}</strong>
                    <small>Professional PDF · AuraLife branding · Page numbers</small>
                  </button>
                ))}
              </div>
            </div>
          )}
          {tab === "History" && (
            <div className="clinical-section">
              <h3>Documentation history and audit</h3>
              {(detail?.history ?? []).map((item) => (
                <article className="clinical-history" key={String(item.id)}>
                  <strong>{String(item.entryType).replaceAll("_", " ")} · v{String(item.versionNumber)}</strong>
                  <small>{String(item.status)} · {String(item.createdAt)}</small>
                </article>
              ))}
              {(detail?.auditHistory ?? []).map((item) => (
                <article className="clinical-history" key={String(item.id)}>
                  <strong>{String(item.action).replaceAll("_", " ")}</strong>
                  <small>{String(item.result)} · {String(item.createdAt)} · {String(item.reason || "")}</small>
                </article>
              ))}
            </div>
          )}
        </>
      )}
      <style jsx>{`
        .clinical-module{background:#fff;border:1px solid #e2e9e6;border-radius:14px;padding:20px}
        .clinical-toolbar,.clinical-tabs,.clinical-voice,.clinical-report-grid{display:flex;gap:12px;flex-wrap:wrap}
        .clinical-toolbar{justify-content:space-between;align-items:flex-end;margin-bottom:18px}
        .clinical-toolbar label,.clinical-section label,.clinical-upload label{display:grid;gap:6px;color:#52675e;font-size:13px}
        .clinical-toolbar select,.clinical-section input,.clinical-section select,.clinical-section textarea{width:100%;box-sizing:border-box;border:1px solid #d8e1dd;border-radius:9px;background:#fff;padding:10px;font:inherit}
        .clinical-context{display:grid;text-align:right}.clinical-context span,.clinical-context small{color:#71827b;font-size:12px}
        .clinical-session-context{display:grid;gap:4px;background:#f5f8f6;border-radius:9px;padding:12px;color:#52675e}
        .clinical-tabs{border-bottom:1px solid #e3ebe7;margin-bottom:18px}.clinical-tabs button{border:0;background:transparent;padding:10px 12px;cursor:pointer;color:#62766e}
        .clinical-tabs button.active{border-bottom:2px solid #237456;color:#175940;font-weight:700}
        .clinical-section{display:grid;gap:13px}.clinical-section h3{margin:0}.clinical-disclaimer,.clinical-section>p{color:#71827b;font-size:13px;margin:0}
        .clinical-section textarea{resize:vertical}.clinical-button{border:0;border-radius:9px;padding:10px 14px;cursor:pointer}
        .clinical-button.primary{background:#237456;color:#fff}.clinical-button.secondary{background:#eaf1ee;color:#244b3c}
        .clinical-button:disabled{opacity:.55}.clinical-actions{display:flex;gap:10px;flex-wrap:wrap}
        .clinical-error,.clinical-notice{padding:12px;border-radius:9px}.clinical-error{background:#fff0ee;color:#8c3126}.clinical-notice{background:#e8f5ef;color:#205d45}
        .clinical-empty{color:#71827b}.clinical-voice{background:#f5f8f6;border-radius:10px;padding:14px;align-items:end}
        .clinical-check{display:flex!important;align-items:center;grid-template-columns:auto 1fr!important;gap:8px!important}
        .clinical-check input{width:auto}.clinical-upload{display:grid;grid-template-columns:repeat(2,minmax(180px,1fr));gap:12px}
        .clinical-document-list article,.clinical-history{display:flex;justify-content:space-between;gap:12px;padding:13px 0;border-top:1px solid #edf1ef}
        .clinical-document-list strong,.clinical-document-list small,.clinical-history strong,.clinical-history small{display:block}
        .clinical-history{display:grid}.clinical-history small{color:#71827b}
        .clinical-report-card{display:grid;gap:7px;text-align:left;border:1px solid #dce6e1;border-radius:12px;padding:16px;background:#f8faf9;cursor:pointer}
        .clinical-report-card small{color:#71827b}.clinical-report-card:disabled{opacity:.45}
        @media(max-width:720px){.clinical-module{padding:14px}.clinical-upload{grid-template-columns:1fr}.clinical-toolbar{align-items:stretch}.clinical-context{text-align:left}.clinical-tabs{overflow:auto;flex-wrap:nowrap}}
      `}</style>
    </section>
  );
}

function Actions({ busy, onDraft, onReview }: {
  busy: boolean;
  onDraft: () => void;
  onReview: () => void;
}) {
  return (
    <div className="clinical-actions">
      <button type="button" className="clinical-button secondary" disabled={busy} onClick={onDraft}>
        Save draft
      </button>
      <button type="button" className="clinical-button primary" disabled={busy} onClick={onReview}>
        Submit for review
      </button>
    </div>
  );
}
