"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import {
  adminDocumentPreview,
  adminDownload,
  adminRequest,
} from "../lib/api";

type ReportRole = "ADMIN" | "LEAD_PRACTITIONER" | "HEALER" | "CUSTOMER";
type ReportType = "CUSTOMER" | "INTERNAL";

type DualCase = {
  caseEpisodeId: string;
  caseRef: string;
  caseTitle: string;
  customerId: string;
  customerName: string;
};

type ReportMetadata = {
  reportId: string;
  reportType: ReportType;
  versionNumber: number;
  documentVersion: string;
  status: "DRAFT" | "PENDING_REVIEW" | "IN_REVIEW" | "APPROVED";
  generatedAt: string;
  generatedByEmail: string | null;
  submittedByEmail: string | null;
  reviewedByEmail: string | null;
  approvedByEmail: string | null;
  reviewedAt: string | null;
  approvedAt: string | null;
  reviewComments: string | null;
  lifecycle?: {
    status: "DRAFT" | "SUBMITTED" | "LOCKED";
    createdByEmail: string | null;
    createdAt: string;
    submittedByEmail: string | null;
    submittedAt: string | null;
    reviewedByEmail: string | null;
    reviewedAt: string | null;
    lockedByEmail: string | null;
    lockedAt: string | null;
    returnReason: string | null;
    approvalComments: string | null;
    history: Array<{
      id: string;
      oldStatus: string | null;
      newStatus: string;
      actor: string;
      reason: string | null;
      comments: string | null;
      timestamp: string;
    }>;
    versions: Array<{
      version: number;
      actor: string;
      capturedAt: string;
      reason: string | null;
      payload: Record<string, unknown>;
    }>;
  };
};

type DualStatus = {
  case: Record<string, unknown>;
  customerReport: ReportMetadata | null;
  internalReport: ReportMetadata | null;
  versions: ReportMetadata[];
};

function dateLabel(value: string | null): string {
  if (!value) return "Not recorded";
  try {
    return new Date(value).toLocaleString("en-IN", {
      timeZone: "Asia/Kolkata",
      dateStyle: "medium",
      timeStyle: "short",
    });
  } catch {
    return value;
  }
}

function reportName(type: ReportType): string {
  return type === "CUSTOMER"
    ? "Customer-Facing Healing Journey Report"
    : "Internal Practitioner Case Documentation";
}

export function DualPdfReportPanel({
  role,
  basePath,
}: {
  role: ReportRole;
  basePath: "/admin/dual-reports" | "/lead/dual-reports" | "/healer/dual-reports" | "/customer/dual-reports";
}) {
  const [cases, setCases] = useState<DualCase[]>([]);
  const [caseId, setCaseId] = useState("");
  const [status, setStatus] = useState<DualStatus | null>(null);
  const [previewUrl, setPreviewUrl] = useState("");
  const [comment, setComment] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const selectedCase = useMemo(
    () => cases.find((item) => item.caseEpisodeId === caseId),
    [cases, caseId]
  );

  const loadStatus = useCallback(async (selected: string) => {
    if (!selected) {
      setStatus(null);
      return;
    }
    try {
      setBusy(true);
      setError("");
      setStatus(await adminRequest<DualStatus>(`${basePath}/cases/${selected}/status`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report status could not be loaded.");
    } finally {
      setBusy(false);
    }
  }, [basePath]);

  useEffect(() => {
    let active = true;
    void adminRequest<DualCase[]>(`${basePath}/cases`)
      .then((next) => {
        if (!active) return;
        setCases(next);
        setCaseId((current) => current || next[0]?.caseEpisodeId || "");
      })
      .catch((cause) => {
        if (active) {
          setError(cause instanceof Error ? cause.message : "Reporting cases could not be loaded.");
        }
      });
    return () => {
      active = false;
    };
  }, [basePath]);

  useEffect(() => {
    let active = true;
    if (!caseId) {
      return () => {
        active = false;
      };
    }
    void adminRequest<DualStatus>(`${basePath}/cases/${caseId}/status`)
      .then((next) => {
        if (active) setStatus(next);
      })
      .catch((cause) => {
        if (active) {
          setError(cause instanceof Error ? cause.message : "Report status could not be loaded.");
        }
      });
    return () => {
      active = false;
    };
  }, [basePath, caseId]);

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  async function generate(type: ReportType) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await adminRequest(`${basePath}/cases/${caseId}/reports/${type}/generate`, {
        method: "POST",
      });
      setNotice(`${reportName(type)} generated from the latest approved documentation.`);
      await loadStatus(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be generated.");
    } finally {
      setBusy(false);
    }
  }

  async function submit(type: ReportType, reportId: string) {
    if (!window.confirm("Submit this report for review? Editing will be disabled while it is under review.")) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`${basePath}/cases/${caseId}/reports/${type}/${reportId}/submit`, {
        method: "POST",
      });
      setNotice("Report submitted for Lead Practitioner review.");
      await loadStatus(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function review(type: ReportType, reportId: string) {
    setBusy(true);
    setError("");
    try {
      await adminRequest(`${basePath}/cases/${caseId}/reports/${type}/${reportId}/review`, {
        method: "POST",
        body: JSON.stringify({ comment }),
      });
      setNotice("Report marked for Lead Practitioner review.");
      await loadStatus(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be reviewed.");
    } finally {
      setBusy(false);
    }
  }

  async function approve(type: ReportType, reportId: string) {
    if (!window.confirm("Approve and lock this report? The finalized record will become read-only.")) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`${basePath}/cases/${caseId}/reports/${type}/${reportId}/approve`, {
        method: "POST",
        body: JSON.stringify({ comment }),
      });
      setNotice(`${reportName(type)} approved.`);
      await loadStatus(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be approved.");
    } finally {
      setBusy(false);
    }
  }

  async function returnForCorrection(type: ReportType, reportId: string) {
    const reason = window.prompt("Reason for returning this internal report for correction:");
    if (!reason || !reason.trim()) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`${basePath}/cases/${caseId}/reports/${type}/${reportId}/return`, {
        method: "POST",
        body: JSON.stringify({ comment: reason.trim() }),
      });
      setNotice("Internal report returned for correction.");
      await loadStatus(caseId);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be returned for correction.");
    } finally {
      setBusy(false);
    }
  }

  async function preview(type: ReportType, reportId?: string) {
    setBusy(true);
    setError("");
    try {
      const path = role === "CUSTOMER"
        ? `${basePath}/cases/${caseId}/report/preview`
        : `${basePath}/cases/${caseId}/reports/${type}/${reportId}/preview`;
      const url = await adminDocumentPreview(path);
      if (previewUrl) URL.revokeObjectURL(previewUrl);
      setPreviewUrl(url);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The PDF preview could not be loaded.");
    } finally {
      setBusy(false);
    }
  }

  async function download(type: ReportType, reportId?: string) {
    setBusy(true);
    setError("");
    try {
      const path = role === "CUSTOMER"
        ? `${basePath}/cases/${caseId}/report/download`
        : `${basePath}/cases/${caseId}/reports/${type}/${reportId}/download`;
      await adminDownload(path, `auralife-${type.toLowerCase()}-${caseId}.pdf`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The PDF could not be downloaded.");
    } finally {
      setBusy(false);
    }
  }

  async function print(type: ReportType, reportId?: string) {
    setBusy(true);
    setError("");
    try {
      const path = role === "CUSTOMER"
        ? `${basePath}/cases/${caseId}/report/preview`
        : `${basePath}/cases/${caseId}/reports/${type}/${reportId}/preview`;
      const url = await adminDocumentPreview(path);
      const popup = window.open(url, "_blank");
      if (!popup) {
        URL.revokeObjectURL(url);
        throw new Error("Allow pop-ups to preview and print the report.");
      }
      setTimeout(() => {
        popup.focus();
        popup.print();
      }, 700);
      setTimeout(() => URL.revokeObjectURL(url), 30_000);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The report could not be prepared for printing.");
    } finally {
      setBusy(false);
    }
  }

  function reportCard(type: ReportType, report: ReportMetadata | null) {
    const canPreview = role === "CUSTOMER"
      ? report?.status === "APPROVED"
      : Boolean(report);
    return (
      <article className="dual-report-card" key={type}>
        <div>
          <span>{type === "CUSTOMER" ? "CUSTOMER-FACING" : "CONFIDENTIAL INTERNAL"}</span>
          <h3>{reportName(type)}</h3>
          <p>{type === "CUSTOMER"
            ? "Elegant, easy-to-understand wellness journey documentation."
            : "Detailed practitioner observations, session history and documentation audit."}</p>
        </div>
        {report && (
          <div className="dual-report-meta">
            <strong>{report.documentVersion} · {report.status.replaceAll("_", " ")}</strong>
            {report.lifecycle && <span className={`admin-pill ${report.lifecycle.status === "LOCKED" ? "success" : report.lifecycle.status === "SUBMITTED" ? "warning" : "neutral"}`}>{report.lifecycle.status}</span>}
            <small>Generated {dateLabel(report.generatedAt)}</small>
            {report.reviewedAt && <small>Reviewed {dateLabel(report.reviewedAt)}</small>}
            {report.approvedAt && <small>Approved {dateLabel(report.approvedAt)}</small>}
            {report.lifecycle && <details><summary>Lifecycle history and saved versions</summary>
              <p>Created by {report.lifecycle.createdByEmail || "—"} · {dateLabel(report.lifecycle.createdAt)}</p>
              <p>Submitted by {report.lifecycle.submittedByEmail || "—"} · {dateLabel(report.lifecycle.submittedAt)}</p>
              <p>Reviewed by {report.lifecycle.reviewedByEmail || "—"} · {dateLabel(report.lifecycle.reviewedAt)}</p>
              <p>Locked by {report.lifecycle.lockedByEmail || "—"} · {dateLabel(report.lifecycle.lockedAt)}</p>
              {report.lifecycle.returnReason && <p>Return reason: {report.lifecycle.returnReason}</p>}
              {report.lifecycle.approvalComments && <p>Approval comments: {report.lifecycle.approvalComments}</p>}
              {report.lifecycle.history.map((event) => <p key={event.id}>{event.oldStatus || "Created"} → {event.newStatus} · {event.actor} · {dateLabel(event.timestamp)}{event.reason ? ` · Reason: ${event.reason}` : ""}{event.comments ? ` · ${event.comments}` : ""}</p>)}
              {report.lifecycle.versions.map((version) => <details key={version.version}><summary>Lifecycle version {version.version} · {version.actor} · {dateLabel(version.capturedAt)}</summary>{version.reason && <p>{version.reason}</p>}<pre>{JSON.stringify(version.payload, null, 2)}</pre></details>)}
            </details>}
          </div>
        )}
        <div className="dual-report-actions">
          {role !== "CUSTOMER" && (
            <button type="button" disabled={busy} onClick={() => void generate(type)}>
              Generate {type === "CUSTOMER" ? "Customer" : "Internal"} Report
            </button>
          )}
          {role === "HEALER" && report?.status === "DRAFT" && (
            <button type="button" disabled={busy} onClick={() => void submit(type, report.reportId)}>
              Submit for Review
            </button>
          )}
          {role === "LEAD_PRACTITIONER" && report
            && "PENDING_REVIEW" === report.status && (
            <button type="button" disabled={busy} onClick={() => void review(type, report.reportId)}>
              Mark in Review
            </button>
          )}
          {role === "LEAD_PRACTITIONER" && report?.status === "IN_REVIEW" && (
            <button type="button" disabled={busy} onClick={() => void approve(type, report.reportId)}>
              Approve Report
            </button>
          )}
          {role === "LEAD_PRACTITIONER" && type === "INTERNAL" && report
            && ["PENDING_REVIEW", "IN_REVIEW"].includes(report.status) && (
            <button type="button" disabled={busy} onClick={() => void returnForCorrection(type, report.reportId)}>
              Return for Correction
            </button>
          )}
          {canPreview && (
            <>
              <button type="button" disabled={busy} onClick={() => void preview(type, report?.reportId)}>
                Preview PDF
              </button>
              <button type="button" disabled={busy} onClick={() => void download(type, report?.reportId)}>
                Download PDF
              </button>
              <button type="button" disabled={busy} onClick={() => void print(type, report?.reportId)}>
                Print
              </button>
            </>
          )}
        </div>
      </article>
    );
  }

  return (
    <section className="dual-report-panel">
      <header>
        <div><span>PREMIUM DUAL PDF REPORTING</span><h2>Healing Case Reports</h2></div>
        <small>Separate customer-facing and confidential practitioner documentation.</small>
      </header>
      {error && <p className="dual-error" role="alert">{error}</p>}
      {notice && <p className="dual-notice" role="status">{notice}</p>}
      <label>Healing case / episode
        <select value={caseId} onChange={(event) => {
          setCaseId(event.target.value);
          setStatus(null);
        }}>
          <option value="">Choose a case</option>
          {cases.map((item) => (
            <option key={item.caseEpisodeId} value={item.caseEpisodeId}>
              {item.caseRef} · {item.customerName} · {item.caseTitle}
            </option>
          ))}
        </select>
      </label>
      {selectedCase && <p className="dual-context">
        {selectedCase.customerName} · Customer ID {selectedCase.customerId} · {selectedCase.caseRef}
      </p>}
      {role === "LEAD_PRACTITIONER" && (
        <label>Review comment
          <textarea rows={2} value={comment} onChange={(event) => setComment(event.target.value)} />
        </label>
      )}
      {status && (
        <div className="dual-report-grid">
          {reportCard("CUSTOMER", status.customerReport)}
          {role !== "CUSTOMER" && reportCard("INTERNAL", status.internalReport)}
        </div>
      )}
      {previewUrl && (
        <div className="dual-preview">
          <div><strong>PDF preview</strong><button type="button" onClick={() => {
            URL.revokeObjectURL(previewUrl);
            setPreviewUrl("");
          }}>Close preview</button></div>
          <iframe title="AuraLife PDF preview" src={previewUrl} />
        </div>
      )}
      <style jsx>{`
        .dual-report-panel{display:grid;gap:16px;background:#fff;border:1px solid #dfe9e4;border-radius:14px;padding:22px;color:#19372f}
        .dual-report-panel header{display:flex;justify-content:space-between;gap:16px;align-items:flex-end}
        .dual-report-panel header span{font-size:11px;letter-spacing:.14em;color:#397b61;font-weight:700}
        .dual-report-panel h2,.dual-report-panel h3{margin:5px 0}
        .dual-report-panel header small,.dual-context{color:#6d7d76}
        .dual-report-panel label{display:grid;gap:6px;font-size:13px;color:#52685f}
        .dual-report-panel select,.dual-report-panel textarea{border:1px solid #d2ded8;border-radius:9px;padding:10px;font:inherit;background:#fff}
        .dual-report-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}
        .dual-report-card{display:grid;gap:12px;border:1px solid #dfe9e4;border-radius:12px;padding:18px;background:#fbfdfc}
        .dual-report-card>div:first-child>span{font-size:10px;letter-spacing:.12em;color:#397b61;font-weight:700}
        .dual-report-card p{color:#65766f;margin:0;font-size:13px}
        .dual-report-meta{display:grid;gap:4px;border-top:1px solid #e5ece8;padding-top:10px}
        .dual-report-meta small{color:#6d7d76}
        .dual-report-actions{display:flex;gap:8px;flex-wrap:wrap}
        .dual-report-actions button,.dual-preview button{border:0;border-radius:8px;padding:9px 11px;background:#e8f1ed;color:#205742;cursor:pointer}
        .dual-report-actions button:disabled{opacity:.55}
        .dual-error,.dual-notice{margin:0;padding:11px;border-radius:8px}
        .dual-error{background:#fff0ed;color:#8a3529}.dual-notice{background:#e8f6ef;color:#205d45}
        .dual-preview{display:grid;gap:8px}.dual-preview>div{display:flex;justify-content:space-between}
        .dual-preview iframe{width:100%;height:720px;border:1px solid #dbe5e0;border-radius:10px}
        @media(max-width:850px){.dual-report-grid{grid-template-columns:1fr}.dual-report-panel header{display:grid}}
      `}</style>
    </section>
  );
}
