"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent, type ReactNode } from "react";
import { Check, GitBranch, RotateCcw, X } from "lucide-react";
import { adminRequest } from "../../lib/api";
import { formatDateTimeInIndia } from "../../lib/time";

type ApprovalItem = {
  id: string;
  recordType: string;
  action: string;
  recordId: string;
  version: number;
  status: string;
  lifecycleStatus: "DRAFT" | "SUBMITTED" | "LOCKED" | null;
  priority: string;
  currentLevel: number;
  submittedBy: string;
  assignedReviewer: string | null;
  customerName: string | null;
  caseReference: string | null;
  submittedAt: string;
  dueAt: string | null;
  lastUpdated: string;
};

type ApprovalDetail = ApprovalItem & {
  previousSubmissionId: string | null;
  supersededBySubmissionId: string | null;
  payload: Record<string, unknown>;
  originalPayload: Record<string, unknown>;
  levels: Array<{
    id: string;
    levelNumber: number;
    reviewer: string | null;
    status: string;
    comments: string | null;
    fieldsRequested: string[];
    reviewStartedAt: string | null;
    decidedAt: string | null;
  }>;
  history: Array<{
    id: string;
    actor: string | null;
    action: string;
    previousStatus: string | null;
    newStatus: string | null;
    version: number;
    comments: string | null;
    fieldsRequested: string[];
    reason: string | null;
    createdAt: string;
  }>;
  assignments: Array<{
    id: string;
    reviewer: string;
    reason: string | null;
    assignedAt: string;
    unassignedAt: string | null;
  }>;
  versions: Array<{
    id: string;
    version: number;
    status: string;
    submittedAt: string | null;
    approvedAt: string | null;
    previousSubmissionId: string | null;
    supersededBySubmissionId: string | null;
  }>;
  related: {
    customer?: { id: string; name: string; phone: string | null; email: string | null };
    case?: {
      id: string;
      customerId: string;
      caseReference: string;
      title: string;
      status: string;
      startDate: string | null;
      completionDate: string | null;
    };
    caseTimeline?: Array<{ id: string; eventType: string; title: string; description: string; eventAt: string }>;
    caseStatusHistory?: Array<{ id: string; fromStatus: string | null; toStatus: string; reason: string | null; changedAt: string }>;
    session?: {
      id: string;
      status: string;
      sessionNumber: number | null;
      actualStartAt: string | null;
      actualEndAt: string | null;
      scheduledStartAt: string | null;
      bookingReference: string;
      sessionType: string;
    };
    sessionReport?: Record<string, unknown>;
  };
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
    versions: Array<{
      version: number;
      actor: string;
      capturedAt: string;
      reason: string | null;
      payload: Record<string, unknown>;
    }>;
    history: Array<{
      id: string;
      oldStatus: string | null;
      newStatus: string;
      actor: string;
      reason: string | null;
      comments: string | null;
      timestamp: string;
    }>;
  };
};

type QueueResponse = {
  summary: Record<string, number>;
  items: ApprovalItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type Reviewer = { id: string; email: string; roles: string };
type Policy = {
  id: string;
  recordType: string;
  action: string;
  requiredLevelCount: number;
  allRequired: boolean;
  dueHours: number;
  allowSelfApproval: boolean;
  downstreamAction: string | null;
  active: boolean;
  levels: Array<{
    levelNumber: number;
    requiredRole: string;
    requiredCount: number;
    minimumApprovals: number;
    sequential: boolean;
  }>;
};

function Panel({ title, children }: { title: string; children: ReactNode }) {
  return <section className="admin-panel"><div className="admin-panel-head"><h2>{title}</h2></div>{children}</section>;
}

function json(value: unknown) {
  return JSON.stringify(value ?? {}, null, 2);
}

function statusTone(status: string) {
  if (["LOCKED", "APPROVED", "COMPLETED"].includes(status)) return "green";
  if (["REJECTED", "CANCELLED", "WITHDRAWN"].includes(status)) return "rose";
  if (["CHANGES_REQUESTED", "UNDER_REVIEW", "SUBMITTED_FOR_REVIEW", "RESUBMITTED"].includes(status)) return "amber";
  return "neutral";
}

function lifecycleStatus(item: ApprovalItem) {
  if (item.lifecycleStatus) return item.lifecycleStatus;
  if (item.recordType === "CASE_EPISODE") return item.status;
  if (["APPROVED", "LOCKED"].includes(item.status)) return "LOCKED";
  if (["DRAFT", "CHANGES_REQUESTED", "REJECTED"].includes(item.status)) return "DRAFT";
  return "SUBMITTED";
}

export function ApprovalsWorkspace({ canConfigurePolicies = true }: { canConfigurePolicies?: boolean }) {
  const [queue, setQueue] = useState<QueueResponse>({
    summary: {}, items: [], page: 0, size: 25, totalElements: 0, totalPages: 0,
  });
  const [filters, setFilters] = useState({
    status: "", recordType: "", priority: "", search: "", customerId: "", caseId: "",
    submittedBy: "", assignedReviewer: "", from: "", to: "", sort: "submittedAt",
    direction: "DESC", page: 0, size: 25,
  });
  const [selected, setSelected] = useState<ApprovalDetail | null>(null);
  const [reviewers, setReviewers] = useState<Reviewer[]>([]);
  const [policies, setPolicies] = useState<Policy[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [comments, setComments] = useState("");
  const [reason, setReason] = useState("");
  const [fields, setFields] = useState("");
  const [reassignReviewer, setReassignReviewer] = useState("");
  const [reassignReason, setReassignReason] = useState("");
  const [policyDraft, setPolicyDraft] = useState({
    recordType: "SESSION_REPORT",
    action: "SUBMIT_FOR_REVIEW",
    requiredLevelCount: 1,
    allRequired: true,
    dueHours: 48,
    allowSelfApproval: false,
    downstreamAction: "MARK_SESSION_REPORT_APPROVED",
    levelsJson: '[{"levelNumber":1,"requiredRole":"LEAD_PRACTITIONER","requiredCount":1,"minimumApprovals":1,"sequential":true}]',
  });

  const load = useCallback(async (pageOverride?: number) => {
    setBusy(true);
    setError("");
    try {
      const params = new URLSearchParams();
      const effectiveFilters = pageOverride === undefined
        ? filters
        : { ...filters, page: pageOverride };
      Object.entries(effectiveFilters).forEach(([key, value]) => {
        if (value !== "" && value !== 0) params.set(key, String(value));
      });
      const result = await adminRequest<QueueResponse>(`/approvals/queue?${params.toString()}`);
      setQueue(result);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Approvals could not be loaded.");
    } finally {
      setBusy(false);
    }
  }, [filters]);

  const loadConfiguration = useCallback(async () => {
    try {
      const reviewerResult = await adminRequest<Reviewer[]>("/approvals/reviewers");
      setReviewers(reviewerResult);
      if (canConfigurePolicies) {
        setPolicies(await adminRequest<Policy[]>("/approvals/policies"));
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Approval configuration could not be loaded.");
    }
  }, [canConfigurePolicies]);

  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => { void load(); }, [load]);
  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => { void loadConfiguration(); }, [loadConfiguration]);

  const summaryCards = useMemo(() => [
    ["Pending", queue.summary.pending_reviews ?? 0],
    ["Under review", queue.summary.under_review ?? 0],
    ["Changes requested", queue.summary.changes_requested ?? 0],
    ["Resubmitted", queue.summary.resubmitted ?? 0],
    ["Overdue", queue.summary.overdue_reviews ?? 0],
    ["Approved", queue.summary.approved ?? 0],
    ["Rejected", queue.summary.rejected_items ?? 0],
  ], [queue.summary]);

  const submissionTypes = useMemo(() => [
    ...new Set([
      "SESSION_REPORT", "CASE_EPISODE", "CASE_DOCUMENT", "CASE_NOTE", "OTHER",
      ...policies.map((policy) => policy.recordType),
    ]),
  ], [policies]);

  function toggleSort(column: string) {
    setFilters({
      ...filters,
      sort: column,
      direction: filters.sort === column && filters.direction === "DESC" ? "ASC" : "DESC",
      page: 0,
    });
  }

  async function open(id: string) {
    setBusy(true);
    setError("");
    try {
      let detail = await adminRequest<ApprovalDetail>(`/approvals/${id}`);
      if (["SUBMITTED_FOR_REVIEW", "RESUBMITTED"].includes(detail.status)) {
        detail = await adminRequest<ApprovalDetail>(`/approvals/${id}/start`, { method: "POST" });
      }
      setSelected(detail);
      setComments("");
      setReason("");
      setFields("");
      setReassignReviewer("");
      setReassignReason("");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The approval could not be opened.");
    } finally {
      setBusy(false);
    }
  }

  async function decide(decision: "APPROVE" | "REQUEST_CHANGES" | "REJECT") {
    if (!selected) return;
    if (decision === "REQUEST_CHANGES" && !comments.trim()) {
      setError("Provide reviewer comments explaining the requested changes.");
      return;
    }
    if (decision === "REJECT" && !reason.trim()) {
      setError("A rejection reason is required.");
      return;
    }
    if (decision === "APPROVE" && !window.confirm("Approve and lock this record? It will become read-only.")) return;
    if (decision === "REJECT" && !window.confirm("Reject this submission? This action is final for the current version.")) return;
    setBusy(true);
    setError("");
    try {
      const detail = await adminRequest<ApprovalDetail>(`/approvals/${selected.id}/decision`, {
        method: "POST",
        body: JSON.stringify({
          decision,
          comments: comments.trim() || null,
          fields: fields.split(",").map((value) => value.trim()).filter(Boolean),
          reason: reason.trim() || null,
        }),
      });
      setSelected(detail);
      setNotice(decision === "APPROVE" ? "Submission approved." : decision === "REJECT" ? "Submission rejected." : "Changes requested.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The decision could not be recorded.");
    } finally {
      setBusy(false);
    }
  }

  async function reassign() {
    if (!selected || !reassignReviewer || !reassignReason.trim()) {
      setError("Choose a reviewer and provide a reassignment reason.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const detail = await adminRequest<ApprovalDetail>(`/approvals/${selected.id}/reassign`, {
        method: "POST",
        body: JSON.stringify({ reviewerId: reassignReviewer, reason: reassignReason.trim() }),
      });
      setSelected(detail);
      setNotice("Review reassigned.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The review could not be reassigned.");
    } finally {
      setBusy(false);
    }
  }

  async function savePolicy(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const levels = JSON.parse(policyDraft.levelsJson) as Policy["levels"];
      await adminRequest<Policy>(`/approvals/policies/${policyDraft.recordType}/${policyDraft.action}`, {
        method: "PUT",
        body: JSON.stringify({
          requiredLevelCount: policyDraft.requiredLevelCount,
          allRequired: policyDraft.allRequired,
          dueHours: policyDraft.dueHours,
          allowSelfApproval: policyDraft.allowSelfApproval,
          downstreamAction: policyDraft.downstreamAction || null,
          levels,
        }),
      });
      setNotice("Approval policy saved.");
      await loadConfiguration();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The approval policy could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  return <div className="admin-report-stack">
    <Panel title="Review & approvals overview"><div className="admin-stat-grid">
      {summaryCards.map(([label, value]) => <article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{String(value)}</strong></article>)}
    </div></Panel>
    <Panel title="Review queue"><div className="admin-form-row">
      <label>Search<input value={filters.search} onChange={(event) => setFilters({ ...filters, search: event.target.value, page: 0 })} placeholder="Customer, case, submitter or record ID"/></label>
      <label>Customer ID<input value={filters.customerId} onChange={(event) => setFilters({ ...filters, customerId: event.target.value, page: 0 })}/></label>
      <label>Case ID<input value={filters.caseId} onChange={(event) => setFilters({ ...filters, caseId: event.target.value, page: 0 })}/></label>
      <label>Healer user ID<input value={filters.submittedBy} onChange={(event) => setFilters({ ...filters, submittedBy: event.target.value, page: 0 })}/></label>
      <label>Reviewer<select value={filters.assignedReviewer} onChange={(event) => setFilters({ ...filters, assignedReviewer: event.target.value, page: 0 })}><option value="">All reviewers</option>{reviewers.map((reviewer) => <option key={reviewer.id} value={reviewer.id}>{reviewer.email}</option>)}</select></label>
      <label>Submission type<select value={filters.recordType} onChange={(event) => setFilters({ ...filters, recordType: event.target.value, page: 0 })}><option value="">All submission types</option>{submissionTypes.map((recordType) => <option key={recordType} value={recordType}>{recordType.replaceAll("_", " ")}</option>)}</select></label>
      <label>Status<select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value, page: 0 })}><option value="">All statuses</option>{["DRAFT","SUBMITTED_FOR_REVIEW","UNDER_REVIEW","CHANGES_REQUESTED","RESUBMITTED","APPROVED","REJECTED","WITHDRAWN","CANCELLED"].map((status) => <option key={status}>{status}</option>)}</select></label>
      <label>Priority<select value={filters.priority} onChange={(event) => setFilters({ ...filters, priority: event.target.value, page: 0 })}><option value="">All priorities</option>{["LOW","NORMAL","HIGH","URGENT"].map((priority) => <option key={priority}>{priority}</option>)}</select></label>
      <label>Submitted from<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value, page: 0 })}/></label>
      <label>Submitted to<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value, page: 0 })}/></label>
    </div><div className="admin-form-actions"><button className="admin-button secondary" onClick={() => void load()} disabled={busy}>Apply filters</button></div>
      {error && <p className="admin-error" role="alert">{error}</p>}
      {notice && <p className="admin-notice" role="status">{notice}</p>}
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th><button className="admin-button secondary tiny" onClick={() => toggleSort("recordType")}>Submission</button></th><th><button className="admin-button secondary tiny" onClick={() => toggleSort("customerName")}>Customer / case</button></th><th>Type</th><th>Submitted by</th><th>Reviewer</th><th><button className="admin-button secondary tiny" onClick={() => toggleSort("priority")}>Priority</button></th><th><button className="admin-button secondary tiny" onClick={() => toggleSort("status")}>Status</button></th><th><button className="admin-button secondary tiny" onClick={() => toggleSort("dueAt")}>Due</button></th><th/></tr></thead><tbody>
        {queue.items.map((item) => <tr key={item.id}><td><strong>{item.recordType.replaceAll("_", " ")}</strong><small>v{item.version} · {item.recordId.slice(0, 8)}</small></td><td>{item.customerName || "—"}<small>{item.caseReference || "No case reference"}</small></td><td>{item.action.replaceAll("_", " ")}</td><td>{item.submittedBy}</td><td>{item.assignedReviewer || "Unassigned"}</td><td>{item.priority}</td><td><span className={`admin-pill ${statusTone(lifecycleStatus(item))}`}>{lifecycleStatus(item).replaceAll("_", " ")}</span></td><td>{item.dueAt ? formatDateTimeInIndia(item.dueAt) : "—"}</td><td><button className="admin-button secondary tiny" onClick={() => void open(item.id)}>Review</button></td></tr>)}
        {!queue.items.length && <tr><td colSpan={9} className="admin-empty">{busy ? "Loading approvals…" : "No approval submissions match these filters."}</td></tr>}
      </tbody></table></div>
      <div className="admin-form-actions">
        <span>{queue.totalElements} submission(s) · page {queue.page + 1} of {Math.max(1, queue.totalPages)}</span>
        <button className="admin-button secondary" disabled={busy || queue.page === 0} onClick={() => { setFilters({ ...filters, page: queue.page - 1 }); void load(queue.page - 1); }}>Previous</button>
        <button className="admin-button secondary" disabled={busy || queue.page + 1 >= queue.totalPages} onClick={() => { setFilters({ ...filters, page: queue.page + 1 }); void load(queue.page + 1); }}>Next</button>
      </div>
    </Panel>
    {canConfigurePolicies && <Panel title="Approval policy configuration"><div className="approval-policy-grid">
      <div><h3>Active policies</h3>{policies.map((policy) => <article className="approval-policy-card" key={policy.id}><strong>{policy.recordType} · {policy.action}</strong><small>{policy.requiredLevelCount} level(s) · {policy.dueHours} hours · {policy.allowSelfApproval ? "Self approval allowed" : "No self approval"}</small><p>{policy.levels.map((level) => `${level.levelNumber}: ${level.requiredRole} (${level.minimumApprovals}/${level.requiredCount})`).join(" → ")}</p></article>)}</div>
      <form className="admin-form" onSubmit={(event) => void savePolicy(event)}>
        <label>Record type<input value={policyDraft.recordType} onChange={(event) => setPolicyDraft({ ...policyDraft, recordType: event.target.value })}/></label>
        <label>Action<input value={policyDraft.action} onChange={(event) => setPolicyDraft({ ...policyDraft, action: event.target.value })}/></label>
        <div className="admin-form-row"><label>Required levels<input type="number" min="1" max="10" value={policyDraft.requiredLevelCount} onChange={(event) => setPolicyDraft({ ...policyDraft, requiredLevelCount: Number(event.target.value) })}/></label><label>Due hours<input type="number" min="1" max="720" value={policyDraft.dueHours} onChange={(event) => setPolicyDraft({ ...policyDraft, dueHours: Number(event.target.value) })}/></label></div>
        <label>Levels JSON<textarea rows={6} value={policyDraft.levelsJson} onChange={(event) => setPolicyDraft({ ...policyDraft, levelsJson: event.target.value })}/></label>
        <label>Downstream action<input value={policyDraft.downstreamAction} onChange={(event) => setPolicyDraft({ ...policyDraft, downstreamAction: event.target.value })}/></label>
        <label className="approval-checkbox"><input type="checkbox" checked={policyDraft.allRequired} onChange={(event) => setPolicyDraft({ ...policyDraft, allRequired: event.target.checked })}/> Require all configured approvals</label>
        <label className="approval-checkbox"><input type="checkbox" checked={policyDraft.allowSelfApproval} onChange={(event) => setPolicyDraft({ ...policyDraft, allowSelfApproval: event.target.checked })}/> Allow self approval</label>
        <button className="admin-button primary" disabled={busy}>Save policy</button>
      </form>
    </div></Panel>}
    {selected && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null); }}><section className="admin-modal approval-modal" role="dialog" aria-modal="true" aria-labelledby="approval-title">
      <header><div><h2 id="approval-title">{selected.recordType.replaceAll("_", " ")} · v{selected.version}</h2><small>{selected.customerName || "Customer"} · {selected.caseReference || "No case reference"}</small><span className={`admin-pill ${statusTone(lifecycleStatus(selected))}`}>{lifecycleStatus(selected).replaceAll("_", " ")}</span></div><button className="admin-icon-btn" onClick={() => setSelected(null)} aria-label="Close"><X size={18}/></button></header>
      <div className="approval-detail-grid">
        <section><h3>Original approved version</h3><pre>{json(selected.originalPayload)}</pre></section>
        <section><h3>New proposed version</h3><pre>{json(selected.payload)}</pre></section>
      </div>
      <div className="approval-detail-grid">
        <section><h3>Related context</h3>
          {selected.related.customer && <p><strong>{selected.related.customer.name}</strong><small>{selected.related.customer.phone || selected.related.customer.email || "Customer"}</small></p>}
          {selected.related.case && <p><strong>{selected.related.case.caseReference}</strong><small>{selected.related.case.title} · {selected.related.case.status}</small></p>}
          {selected.related.session && <p><strong>Session {selected.related.session.sessionNumber ?? "—"}</strong><small>{selected.related.session.bookingReference} · {selected.related.session.status}</small></p>}
        </section>
        <section><h3>Version history</h3>
          {selected.versions.map((version) => <article className="approval-history" key={version.id}><strong>v{version.version} · {version.status.replaceAll("_", " ")}</strong><small>{version.submittedAt ? formatDateTimeInIndia(version.submittedAt) : "Draft"}</small></article>)}
        </section>
      </div>
      <div className="approval-detail-grid">
        <section><h3>Review levels</h3>{selected.levels.map((level) => <article className="approval-level" key={level.id}><strong>Level {level.levelNumber} · {level.status.replaceAll("_", " ")}</strong><small>{level.reviewer || "Unassigned"}</small>{level.comments && <p>{level.comments}</p>}</article>)}</section>
        <section><h3>Decision history</h3>{selected.history.map((event) => <article className="approval-history" key={event.id}><strong>{event.action.replaceAll("_", " ")}</strong><small>{event.actor || "System"} · {formatDateTimeInIndia(event.createdAt)}</small>{event.reason && <p>{event.reason}</p>}</article>)}</section>
      </div>
      {selected.lifecycle && <section className="approval-actions"><h3>Lifecycle &amp; status history</h3><div className="info-grid">{[["Created by", selected.lifecycle.createdByEmail], ["Created date", selected.lifecycle.createdAt], ["Submitted by", selected.lifecycle.submittedByEmail], ["Submitted date", selected.lifecycle.submittedAt], ["Reviewed by", selected.lifecycle.reviewedByEmail], ["Review date", selected.lifecycle.reviewedAt], ["Locked by", selected.lifecycle.lockedByEmail], ["Locked date", selected.lifecycle.lockedAt], ["Return reason", selected.lifecycle.returnReason], ["Approval comments", selected.lifecycle.approvalComments]].map(([label, value]) => <div className="info-field" key={label ?? "field"}><small>{label}</small><strong>{value ? String(label).endsWith("date") ? formatDateTimeInIndia(value) : value : "—"}</strong></div>)}</div>{selected.lifecycle.history.map((event) => <article className="approval-history" key={event.id}><strong>{event.oldStatus || "Created"} → {event.newStatus}</strong><small>{event.actor} · {formatDateTimeInIndia(event.timestamp)}</small>{event.reason && <p>Reason: {event.reason}</p>}{event.comments && <p>{event.comments}</p>}</article>)}<h4>Saved record versions</h4>{selected.lifecycle.versions.map((version) => <details className="approval-history" key={version.version}><summary>v{version.version} · {version.actor} · {formatDateTimeInIndia(version.capturedAt)}</summary>{version.reason && <p>{version.reason}</p>}<pre>{json(version.payload)}</pre></details>)}</section>}
      <section className="approval-actions"><h3>Reviewer decision</h3><label>Comments<textarea rows={3} value={comments} onChange={(event) => setComments(event.target.value)}/></label><label>Fields requiring changes<input value={fields} onChange={(event) => setFields(event.target.value)} placeholder="Comma-separated field names"/></label><label>Rejection reason<input value={reason} onChange={(event) => setReason(event.target.value)}/></label><div className="admin-form-actions"><button className="admin-button primary" disabled={busy} onClick={() => void decide("APPROVE")}><Check size={15}/> Approve &amp; Lock</button><button className="admin-button secondary" disabled={busy} onClick={() => void decide("REQUEST_CHANGES")}><RotateCcw size={15}/> Return for Correction</button><button className="admin-button danger" disabled={busy} onClick={() => void decide("REJECT")}><X size={15}/> Reject</button></div></section>
      <section className="approval-actions"><h3>Reassign review</h3><div className="admin-form-row"><label>Reviewer<select value={reassignReviewer} onChange={(event) => setReassignReviewer(event.target.value)}><option value="">Choose reviewer</option>{reviewers.map((reviewer) => <option key={reviewer.id} value={reviewer.id}>{reviewer.email} · {reviewer.roles}</option>)}</select></label><label>Reason<input value={reassignReason} onChange={(event) => setReassignReason(event.target.value)}/></label></div><button className="admin-button secondary" disabled={busy} onClick={() => void reassign()}><GitBranch size={15}/> Reassign</button></section>
      <section className="approval-actions"><h3>Assignment history</h3>{selected.assignments.map((assignment) => <article className="approval-history" key={assignment.id}><strong>{assignment.reviewer}</strong><small>{formatDateTimeInIndia(assignment.assignedAt)} · {assignment.unassignedAt ? "Unassigned" : "Active"}</small>{assignment.reason && <p>{assignment.reason}</p>}</article>)}</section>
    </section></div>}
  </div>;
}
