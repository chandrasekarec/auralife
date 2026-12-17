"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import Image from "next/image";
import { CheckCircle2, Plus, RefreshCw } from "lucide-react";
import {
  adminRequest,
  type AdminCustomer,
  type AdminHealer,
  type CustomerProfileDetail,
} from "../../lib/api";

type AssignmentStatus =
  | "PENDING" | "ACTIVE" | "ON_HOLD" | "REASSIGNMENT_REQUESTED"
  | "REASSIGNED" | "COMPLETED" | "CANCELLED" | "REMOVED";

type AssignmentRow = {
  id: string;
  caseId: string;
  caseRef: string;
  caseName: string;
  caseStatus: string;
  customerId: string;
  customerName: string;
  healerId: string;
  healerName: string;
  profilePhotoUrl: string | null;
  designation: string | null;
  qualifications: string[];
  qualificationsVerified: boolean;
  experienceYears: number;
  languages: string[];
  sessionFormat: string;
  healerActive: boolean;
  assignmentType: "PRIMARY" | "SUPPORTING";
  assignedAt: string;
  startDate: string | null;
  endDate: string | null;
  status: AssignmentStatus;
  reason: string | null;
  assignmentNotes: string | null;
  unassignedAt: string | null;
  reassignedFromAssignmentId: string | null;
  assignedByName: string | null;
  currentWorkload: number;
};

type CaseOption = {
  caseId: string;
  caseRef: string;
  caseName: string;
  caseStatus: string;
  customerId: string;
  customerName: string;
};

type Candidate = {
  healerId: string;
  healerName: string;
  profilePhotoUrl: string | null;
  designation: string | null;
  qualifications: string[];
  qualificationsVerified: boolean;
  experienceYears: number;
  languages: string[];
  sessionFormat: string;
  available: boolean;
  currentWorkload: number;
  eligible: boolean;
  ineligibilityReasons: string[];
};

type DashboardResponse = {
  summary: {
    total_assignments: number;
    active_assignments: number;
    pending_assignments: number;
    cases_without_healer: number;
    reassignment_requests: number;
    completed_assignments: number;
  };
  assignments: AssignmentRow[];
  unassignedCases: CaseOption[];
  caseOptions: CaseOption[];
  healerOptions: Array<{ healerId: string; healerName: string; active: boolean }>;
};

const STATUSES: AssignmentStatus[] = [
  "PENDING", "ACTIVE", "ON_HOLD", "REASSIGNMENT_REQUESTED",
  "REASSIGNED", "COMPLETED", "CANCELLED", "REMOVED",
];

function localDate(value: string | null) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : new Intl.DateTimeFormat("en-IN", {
      dateStyle: "medium",
      timeZone: "Asia/Kolkata",
    }).format(date);
}

function titleCase(value: string) {
  return value.toLocaleLowerCase().replaceAll("_", " ")
    .replace(/\b\w/g, (letter) => letter.toLocaleUpperCase());
}

function statusColor(status: string) {
  if (["ACTIVE", "COMPLETED"].includes(status)) return "green";
  if (["PENDING", "ON_HOLD", "REASSIGNMENT_REQUESTED"].includes(status)) return "amber";
  if (["CANCELLED", "REASSIGNED", "REMOVED"].includes(status)) return "rose";
  return "neutral";
}

export function HealerAssignmentWorkspace({
  customers,
  healers,
  refreshCounter,
}: {
  customers: AdminCustomer[];
  healers: AdminHealer[];
  refreshCounter: number;
}) {
  const [data, setData] = useState<DashboardResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [localRefresh, setLocalRefresh] = useState(0);
  const [error, setError] = useState("");
  const [healerFilter, setHealerFilter] = useState("");
  const [customerFilter, setCustomerFilter] = useState("");
  const [caseFilter, setCaseFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [assignedFrom, setAssignedFrom] = useState("");
  const [assignedTo, setAssignedTo] = useState("");
  const [assignmentOpen, setAssignmentOpen] = useState(false);
  const [customerId, setCustomerId] = useState("");
  const [caseId, setCaseId] = useState("");
  const [caseDetail, setCaseDetail] = useState<CustomerProfileDetail | null>(null);
  const [assignmentType, setAssignmentType] = useState<"PRIMARY" | "SUPPORTING">("PRIMARY");
  const [replacement, setReplacement] = useState<AssignmentRow | null>(null);
  const [selectedHealerId, setSelectedHealerId] = useState("");
  const [startDate, setStartDate] = useState(() => new Date().toLocaleDateString("en-CA", { timeZone: "Asia/Kolkata" }));
  const [endDate, setEndDate] = useState("");
  const [reason, setReason] = useState("");
  const [internalRemarks, setInternalRemarks] = useState("");
  const [candidates, setCandidates] = useState<Candidate[]>([]);
  const [candidateLoading, setCandidateLoading] = useState(false);
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [statusTarget, setStatusTarget] = useState<AssignmentRow | null>(null);
  const [nextStatus, setNextStatus] = useState<AssignmentStatus>("ON_HOLD");
  const [statusReason, setStatusReason] = useState("");

  const query = useMemo(() => {
    const params = new URLSearchParams();
    if (healerFilter) params.set("healerId", healerFilter);
    if (customerFilter) params.set("customerId", customerFilter);
    if (caseFilter) params.set("caseId", caseFilter);
    if (statusFilter) params.set("status", statusFilter);
    if (assignedFrom) params.set("assignedFrom", assignedFrom);
    if (assignedTo) params.set("assignedTo", assignedTo);
    return params.toString();
  }, [healerFilter, customerFilter, caseFilter, statusFilter, assignedFrom, assignedTo]);

  useEffect(() => {
    let active = true;
    adminRequest<DashboardResponse>(
      `/admin/healer-assignments${query ? `?${query}` : ""}`,
    ).then((result) => {
      if (active) {
        setData(result);
        setError("");
      }
    }).catch((loadError) => {
      if (active) setError(loadError instanceof Error
        ? loadError.message : "The assignment dashboard could not be loaded.");
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [query, refreshCounter, localRefresh]);

  useEffect(() => {
    if (!assignmentOpen || !customerId) return;
    let active = true;
    adminRequest<CustomerProfileDetail>(`/admin/customers/${encodeURIComponent(customerId)}`)
      .then((detail) => {
        if (!active) return;
        setCaseDetail(detail);
        if (!detail.cases.some((item) => item.id === caseId)) {
          setCaseId("");
        }
      })
      .catch((loadError) => {
        if (active) setError(loadError instanceof Error
          ? loadError.message : "Customer cases could not be loaded.");
      });
    return () => { active = false; };
  }, [assignmentOpen, customerId, caseId]);

  useEffect(() => {
    if (!assignmentOpen || !caseId || !startDate) return;
    let active = true;
    adminRequest<Candidate[]>(
      `/admin/healer-assignments/candidates?caseId=${encodeURIComponent(caseId)}&startDate=${encodeURIComponent(startDate)}`,
    ).then((items) => {
      if (active) setCandidates(items);
    }).catch((candidateError) => {
      if (active) setError(candidateError instanceof Error
        ? candidateError.message : "Eligible healers could not be loaded.");
    }).finally(() => {
      if (active) setCandidateLoading(false);
    });
    return () => { active = false; };
  }, [assignmentOpen, caseId, startDate]);

  function openAssignment(caseOption?: CaseOption, current?: AssignmentRow) {
    setError("");
    setCustomerId(caseOption?.customerId ?? current?.customerId ?? "");
    setCaseId(caseOption?.caseId ?? current?.caseId ?? "");
    setCaseDetail(null);
    setAssignmentType(current?.assignmentType ?? "PRIMARY");
    setReplacement(current ?? null);
    setSelectedHealerId("");
    setCandidates([]);
    setCandidateLoading(Boolean(caseOption?.caseId || current?.caseId));
    setStartDate(new Date().toLocaleDateString("en-CA", { timeZone: "Asia/Kolkata" }));
    setEndDate("");
    setReason("");
    setInternalRemarks("");
    setConfirmed(false);
    setAssignmentOpen(true);
  }

  async function saveAssignment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!caseId || !selectedHealerId || !reason.trim() || !confirmed) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/cases/${encodeURIComponent(caseId)}/healers`, {
        method: "PATCH",
        body: JSON.stringify({
          healerIds: [selectedHealerId],
          assignmentType,
          replacesAssignmentId: replacement?.id ?? null,
          startDate,
          endDate: endDate || null,
          reason: reason.trim(),
          assignmentNotes: internalRemarks.trim() || null,
        }),
      });
      setAssignmentOpen(false);
      setLocalRefresh((value) => value + 1);
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Assignment could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function saveStatus(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!statusTarget || !statusReason.trim()) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/case-assignments/${encodeURIComponent(statusTarget.id)}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status: nextStatus, reason: statusReason.trim() }),
      });
      setStatusTarget(null);
      setStatusReason("");
      setLocalRefresh((value) => value + 1);
    } catch (statusError) {
      setError(statusError instanceof Error
        ? statusError.message : "Assignment status could not be changed.");
    } finally {
      setBusy(false);
    }
  }

  const summary = data?.summary;
  const healerOptions = Array.from(new Map([
    ...(data?.healerOptions ?? []).map((item) => [item.healerId, item] as const),
    ...healers.map((item) => [item.id, {
      healerId: item.id, healerName: item.displayName, active: item.active,
    }] as const),
  ]).values()).sort((left, right) => left.healerName.localeCompare(right.healerName));
  const customerOptions = Array.from(new Map([
    ...customers.map((item) => [item.id, { id: item.id, fullName: item.fullName }] as const),
    ...(data?.caseOptions ?? []).map((item) => [item.customerId, {
      id: item.customerId, fullName: item.customerName,
    }] as const),
  ]).values()).sort((left, right) => left.fullName.localeCompare(right.fullName));
  return <section className="assignment-dashboard">
    <div className="assignment-stats">
      {[
        ["Total assignments", summary?.total_assignments ?? 0],
        ["Active assignments", summary?.active_assignments ?? 0],
        ["Pending assignments", summary?.pending_assignments ?? 0],
        ["Cases without healer", summary?.cases_without_healer ?? 0],
        ["Reassignment requests", summary?.reassignment_requests ?? 0],
        ["Completed assignments", summary?.completed_assignments ?? 0],
      ].map(([label, count]) => <article key={label}>
        <small>{label}</small><strong>{count}</strong>
      </article>)}
    </div>

    {error && <p className="admin-error" role="alert">{error}</p>}
    <section className="admin-panel">
      <div className="admin-panel-head">
        <h2>Case-wise healer allocation</h2>
        <button className="admin-button primary" onClick={() => openAssignment()}>
          <Plus size={14}/> Assign healer
        </button>
      </div>
      <div className="assignment-filters">
        <label>Healer<select value={healerFilter} onChange={(event) => setHealerFilter(event.target.value)}>
          <option value="">All healers</option>
          {healerOptions.map((item) => <option key={item.healerId} value={item.healerId}>
            {item.healerName}{item.active ? "" : " · inactive"}
          </option>)}
        </select></label>
        <label>Customer<select value={customerFilter} onChange={(event) => setCustomerFilter(event.target.value)}>
          <option value="">All customers</option>
          {customerOptions.map((item) => <option key={item.id} value={item.id}>{item.fullName}</option>)}
        </select></label>
        <label>Case<select value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}>
          <option value="">All cases</option>
          {(data?.caseOptions ?? []).map((item) => <option key={item.caseId} value={item.caseId}>
            {item.caseRef} · {item.customerName}
          </option>)}
        </select></label>
        <label>Status<select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
          <option value="">All statuses</option>
          {STATUSES.map((item) => <option key={item} value={item}>{titleCase(item)}</option>)}
        </select></label>
        <label>Assigned from<input type="date" value={assignedFrom} onChange={(event) => setAssignedFrom(event.target.value)}/></label>
        <label>Assigned to<input type="date" value={assignedTo} onChange={(event) => setAssignedTo(event.target.value)}/></label>
      </div>
      {loading ? <p className="admin-muted">Loading current assignment records…</p>
        : <div className="admin-table-wrap"><table className="admin-table">
          <thead><tr><th>ASSIGNMENT / STATUS</th><th>CUSTOMER & CASE</th><th>HEALER</th><th>PERIOD</th><th>REASON / AUDIT</th><th>ACTIONS</th></tr></thead>
          <tbody>{(data?.assignments ?? []).map((item) => <tr key={item.id}>
            <td className="mono">{item.id}<small>{item.assignmentType} · <span className={`admin-pill ${statusColor(item.status)}`}>{titleCase(item.status)}</span></small></td>
            <td>{item.customerName}<small>{item.caseRef} · {item.caseName} · {titleCase(item.caseStatus)}</small></td>
            <td>{item.healerName}<small>{item.designation || "AuraLife healer"} · {item.currentWorkload} active assignment(s)</small></td>
            <td>{localDate(item.startDate)} – {localDate(item.endDate)}</td>
            <td>{item.reason || "—"}<small>Assigned {localDate(item.assignedAt)} by {item.assignedByName || "Administrator"}</small></td>
            <td><div className="assignment-row-actions">
              {!item.unassignedAt && <button className="admin-button tiny secondary" onClick={() => openAssignment(undefined, item)}>Reassign</button>}
              {!item.unassignedAt && <button className="admin-button tiny secondary" onClick={() => {
                setStatusTarget(item);
                setNextStatus(item.status === "ON_HOLD" ? "ACTIVE" : "ON_HOLD");
                setStatusReason("");
              }}>{item.status === "ON_HOLD" ? "Resume" : "On hold"}</button>}
              {item.status === "REASSIGNMENT_REQUESTED" && <button className="admin-button tiny primary" onClick={() => openAssignment(undefined, item)}>
                Review & reassign
              </button>}
              {item.status === "REASSIGNMENT_REQUESTED" && <button className="admin-button tiny danger" onClick={() => {
                setStatusTarget(item); setNextStatus("ACTIVE"); setStatusReason("");
              }}>Reject request</button>}
            </div></td>
          </tr>)}</tbody>
        </table>{!data?.assignments.length && <p className="admin-muted">No assignments match these filters.</p>}</div>}
    </section>

    <section className="admin-panel">
      <div className="admin-panel-head">
        <h2>Cases without a primary healer</h2>
        <span className="admin-muted">{data?.unassignedCases.length ?? 0} open case(s)</span>
      </div>
      <div className="assignment-unassigned-list">
        {(data?.unassignedCases ?? []).map((item) => <article key={item.caseId}>
          <span><strong>{item.caseRef} · {item.caseName}</strong><small>{item.customerName} · {titleCase(item.caseStatus)}</small></span>
          <button className="admin-button tiny primary" onClick={() => openAssignment(item)}>
            <Plus size={12}/> Assign
          </button>
        </article>)}
        {!data?.unassignedCases.length && <p className="admin-muted">Every open case has a primary healer.</p>}
      </div>
    </section>

    {assignmentOpen && <div className="admin-modal-backdrop" onMouseDown={(event) => {
      if (event.target === event.currentTarget && !busy) setAssignmentOpen(false);
    }}>
      <section className="admin-modal assignment-modal" role="dialog" aria-modal="true" aria-labelledby="assignment-title">
        <header><div><h2 id="assignment-title">{replacement ? "Reassign healer" : "Assign healer"}</h2>
          <p>Assignments are case-specific. Existing sessions and booking history remain unchanged.</p></div>
          <button className="admin-icon-btn" type="button" onClick={() => setAssignmentOpen(false)} aria-label="Close">×</button>
        </header>
        <form className="admin-form" onSubmit={(event) => void saveAssignment(event)}>
          <label>Customer<select required value={customerId} disabled={Boolean(replacement)}
            onChange={(event) => { setCustomerId(event.target.value); setCaseId(""); setCaseDetail(null); setCandidates([]); }}>
            <option value="">Select customer</option>
            {customerOptions.map((item) => <option key={item.id} value={item.id}>{item.fullName}</option>)}
          </select></label>
          <label>Case<select required value={caseId} disabled={Boolean(replacement)}
            onChange={(event) => { setCaseId(event.target.value); setCandidates([]); setCandidateLoading(true); }}>
            <option value="">Select a case</option>
            {(caseDetail?.cases ?? []).map((item) => <option key={item.id} value={item.id}>
              {item.caseRef} · {item.title || item.primaryAilment || "Healing case"} · {titleCase(item.status)}
            </option>)}
          </select></label>
          {caseId && <p className="admin-muted">Case {caseId} · {caseDetail?.cases.find((item) => item.id === caseId)?.status}</p>}
          <div className="admin-form-row">
            <label>Assignment type<select value={assignmentType} disabled={Boolean(replacement)}
              onChange={(event) => setAssignmentType(event.target.value as "PRIMARY" | "SUPPORTING")}>
              <option value="PRIMARY">Primary healer</option><option value="SUPPORTING">Supporting healer</option>
            </select></label>
            <label>Start date<input type="date" required value={startDate} onChange={(event) => {
              setStartDate(event.target.value); setCandidates([]); setCandidateLoading(true);
            }}/></label>
            <label>Expected end date (optional)<input type="date" min={startDate} value={endDate}
              onChange={(event) => setEndDate(event.target.value)}/></label>
          </div>
          {replacement && <p className="assignment-replacement-note">
            Replacing {replacement.healerName} · {replacement.assignmentType.toLocaleLowerCase()} ·
            {localDate(replacement.startDate)} – {localDate(replacement.endDate)}
          </p>}
          <fieldset className="assignment-candidate-list">
            <legend>Eligible healer comparison</legend>
            {candidateLoading && <p className="admin-muted">Validating case format, language, qualifications and availability…</p>}
            {!candidateLoading && candidates.map((candidate) => <label key={candidate.healerId}
              className={`assignment-candidate ${candidate.eligible ? "" : "ineligible"}`}>
              <input type="radio" name="healer-candidate" value={candidate.healerId}
                checked={selectedHealerId === candidate.healerId} disabled={!candidate.eligible}
                onChange={() => setSelectedHealerId(candidate.healerId)}/>
              {candidate.profilePhotoUrl ? <Image src={candidate.profilePhotoUrl} alt="" width={48} height={48} unoptimized/>
                : <span className="healer-avatar">{candidate.healerName.split(" ").map((word) => word[0]).join("").slice(0, 2)}</span>}
              <span className="assignment-candidate-details">
                <strong>{candidate.healerName} · {candidate.experienceYears} years</strong>
                <small>{candidate.designation || "AuraLife healer"} · {candidate.sessionFormat.replaceAll("_", " ")}</small>
                <small>{candidate.qualificationsVerified ? candidate.qualifications.join(", ") || "Verified" : "Qualifications unverified"}</small>
                <small>{candidate.languages.join(", ") || "Languages not listed"} · {candidate.currentWorkload} active case(s)</small>
                <small className={candidate.eligible ? "candidate-eligible" : "candidate-ineligible"}>
                  {candidate.eligible ? "Available and eligible" : candidate.ineligibilityReasons.join(" ")}
                </small>
              </span>
            </label>)}
            {!candidateLoading && caseId && candidates.length === 0 && <p className="admin-muted">No healer profiles found.</p>}
          </fieldset>
          {replacement && <p className="admin-muted">Old assignment will be ended with its history preserved. Future bookings will not be changed.</p>}
          <label>Assignment reason<textarea required maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)}/></label>
          <label>Internal remarks<textarea maxLength={2000} value={internalRemarks}
            onChange={(event) => setInternalRemarks(event.target.value)}/></label>
          <label className="assignment-confirmation"><input type="checkbox" required checked={confirmed}
            onChange={(event) => setConfirmed(event.target.checked)}/>
            I reviewed this case and healer selection and confirm the assignment.</label>
          <div className="admin-form-actions">
            <button type="button" className="admin-button secondary" disabled={busy}
              onClick={() => setAssignmentOpen(false)}>Cancel</button>
            <button className="admin-button primary" disabled={busy || candidateLoading
              || !candidates.some((candidate) => candidate.healerId === selectedHealerId && candidate.eligible)}>
              {busy ? "Saving…" : "Confirm assignment"}
            </button>
          </div>
        </form>
      </section>
    </div>}

    {statusTarget && <div className="admin-modal-backdrop">
      <section className="admin-modal" role="dialog" aria-modal="true" aria-labelledby="assignment-status-title">
        <header><div><h2 id="assignment-status-title">
          {statusTarget.status === "REASSIGNMENT_REQUESTED" && nextStatus === "ACTIVE"
            ? "Reject reassignment request" : `${titleCase(nextStatus)} assignment`}
        </h2>
          <p>{statusTarget.healerName} · {statusTarget.caseRef}</p></div></header>
        <form className="admin-form" onSubmit={(event) => void saveStatus(event)}>
          {statusTarget.status !== "REASSIGNMENT_REQUESTED" && <label>Status<select value={nextStatus} onChange={(event) => setNextStatus(event.target.value as AssignmentStatus)}>
            {STATUSES.filter((status) => status !== "REASSIGNED" && status !== "REMOVED").map((status) =>
              <option key={status} value={status}>{titleCase(status)}</option>)}
          </select></label>}
          <label>{statusTarget.status === "REASSIGNMENT_REQUESTED" && nextStatus === "ACTIVE"
            ? "Reason for rejection" : "Reason"}<textarea required maxLength={500} value={statusReason}
            onChange={(event) => setStatusReason(event.target.value)}/></label>
          <div className="admin-form-actions">
            <button type="button" className="admin-button secondary" disabled={busy} onClick={() => setStatusTarget(null)}>Cancel</button>
            <button className="admin-button primary" disabled={busy}>{busy ? "Saving…" : "Confirm status change"}</button>
          </div>
        </form>
      </section>
    </div>}
    {data && !error && <p className="assignment-live-note">
      {loading ? <RefreshCw size={13}/> : <CheckCircle2 size={13}/>}
      Dashboard reflects current case assignment records{data.assignments.some((item) => item.assignmentNotes) ? " · internal remarks are restricted to administrators" : ""}.
    </p>}
  </section>;
}
