"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { formatDateTimeInIndia, dateTimeInputInIndia, dateTimeLocalToIndiaIso, todayInIndia } from "../lib/time";
import { getAuthenticatedRoles, healerRequest, initializeAuthSession } from "../lib/api";

type SessionReportRow = {
  session_id: string;
  appointment_id: string;
  booking_reference: string;
  case_episode_id: string | null;
  case_ref: string | null;
  case_title: string | null;
  customer_id: string;
  customer_name: string;
  healer_id: string | null;
  healer_name: string | null;
  session_format: string;
  session_status: string;
  scheduled_start_at: string | null;
  completion_date: string | null;
  submitted_at: string | null;
  session_number: number;
  case_session_count: number;
  approval_status: string | null;
  lifecycle_status: "DRAFT" | "SUBMITTED" | "LOCKED" | null;
};

type SessionReportDetail = SessionReportRow & {
  phone_e164: string | null;
  guest_email: string | null;
  objectives: string | null;
  healer_observations: string | null;
  activities_performed: string | null;
  customer_feedback: string | null;
  outcome: string | null;
  follow_up_recommendations: string | null;
  next_session_at: string | null;
};

type ReportFields = {
  objectives: string;
  healerObservations: string;
  activitiesPerformed: string;
  customerFeedback: string;
  outcome: string;
  followUpRecommendations: string;
  nextSessionAt: string;
};

const emptyReport: ReportFields = {
  objectives: "",
  healerObservations: "",
  activitiesPerformed: "",
  customerFeedback: "",
  outcome: "",
  followUpRecommendations: "",
  nextSessionAt: "",
};

const statusClass = (status: string) => {
  if (["COMPLETED", "LOCKED", "APPROVED"].includes(status)) return "good";
  if (["MISSED", "CANCELLED"].includes(status)) return "alert";
  return "pending";
};

export function RoleSessionReports({ role }: { role: "LEAD_PRACTITIONER" | "HEALER" }) {
  const router = useRouter();
  const [items, setItems] = useState<SessionReportRow[]>([]);
  const [filters, setFilters] = useState({ search: "", status: "", format: "", from: "", to: "", sessionNumber: "" });
  const [selected, setSelected] = useState<SessionReportDetail | null>(null);
  const [draft, setDraft] = useState<ReportFields>(emptyReport);
  const [today, setToday] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const endpoint = role === "HEALER" ? "/healer/session-reports" : "/lead/session-reports";
  const lifecycleStatus = selected?.lifecycle_status || (selected?.approval_status === "APPROVED"
    ? "LOCKED"
    : ["PENDING_REVIEW", "UNDER_REVIEW"].includes(selected?.approval_status || "")
      ? "SUBMITTED"
      : "DRAFT");

  const load = useCallback(async () => {
    setBusy(true);
    setError("");
    try {
      const query = new URLSearchParams();
      Object.entries(filters).forEach(([key, value]) => { if (value) query.set(key, value); });
      setItems(await healerRequest<SessionReportRow[]>(`${endpoint}?${query.toString()}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Session reports could not be loaded.");
    } finally {
      setBusy(false);
    }
  }, [endpoint, filters]);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((authenticated) => {
      if (!active) return;
      setToday(todayInIndia());
      if (!authenticated || !getAuthenticatedRoles().includes(role)) {
        router.replace("/login");
        return;
      }
      void load();
    });
    return () => { active = false; };
  }, [load, role, router]);

  async function open(sessionId: string) {
    setError("");
    try {
      const report = await healerRequest<SessionReportDetail>(`${endpoint}/${sessionId}`);
      setSelected(report);
      setDraft({
        objectives: report.objectives || "",
        healerObservations: report.healer_observations || "",
        activitiesPerformed: report.activities_performed || "",
        customerFeedback: report.customer_feedback || "",
        outcome: report.outcome || "",
        followUpRecommendations: report.follow_up_recommendations || "",
        nextSessionAt: report.next_session_at ? dateTimeInputInIndia(report.next_session_at) : "",
      });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The session report could not be opened.");
    }
  }

  async function save(submit: boolean) {
    if (!selected || role !== "HEALER") return;
    setBusy(true);
    setError("");
    try {
      const payload = {
        ...draft,
        nextSessionAt: draft.nextSessionAt ? dateTimeLocalToIndiaIso(draft.nextSessionAt) : null,
      };
      const path = `/healer/approvals/sessions/${selected.appointment_id}/report${submit ? "" : "/draft"}`;
      const updated = await healerRequest<SessionReportDetail>(path, {
        method: "POST",
        body: JSON.stringify(payload),
      });
      setSelected(updated);
      setDraft({
        objectives: updated.objectives || "",
        healerObservations: updated.healer_observations || "",
        activitiesPerformed: updated.activities_performed || "",
        customerFeedback: updated.customer_feedback || "",
        outcome: updated.outcome || "",
        followUpRecommendations: updated.follow_up_recommendations || "",
        nextSessionAt: updated.next_session_at ? dateTimeInputInIndia(updated.next_session_at) : "",
      });
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The session report could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  const dateInIndia = (value: string | null) => value
    ? new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(value))
    : "";
  const monday = useMemo(() => {
    if (!today) return "";
    const date = new Date(`${today}T00:00:00Z`);
    date.setUTCDate(date.getUTCDate() - ((date.getUTCDay() + 6) % 7));
    return date.toISOString().slice(0, 10);
  }, [today]);
  const sunday = useMemo(() => {
    if (!monday) return "";
    const date = new Date(`${monday}T00:00:00Z`);
    date.setUTCDate(date.getUTCDate() + 7);
    return date.toISOString().slice(0, 10);
  }, [monday]);
  const metrics = [
    ["Total sessions", items.length],
    ["Completed", items.filter((item) => item.session_status === "COMPLETED").length],
    ["Pending", items.filter((item) => ["SCHEDULED", "IN_PROGRESS"].includes(item.session_status)).length],
    ["Cancelled", items.filter((item) => item.session_status === "CANCELLED").length],
    ["Missed", items.filter((item) => item.session_status === "MISSED").length],
    ["Rescheduled", items.filter((item) => item.session_status === "RESCHEDULED").length],
    ["Today", items.filter((item) => today && dateInIndia(item.scheduled_start_at) === today).length],
    ["This week", items.filter((item) => dateInIndia(item.scheduled_start_at) >= monday && dateInIndia(item.scheduled_start_at) < sunday).length],
    ["This month", items.filter((item) => today && dateInIndia(item.scheduled_start_at).startsWith(today.slice(0, 7))).length],
  ];

  return <div className="role-report-shell">
    <header className="role-report-header">
      <button type="button" onClick={() => router.push(role === "HEALER" ? "/healer" : "/lead")}>← Dashboard</button>
      <div><span>AURALIFE · SESSION REPORTS</span><h1>{role === "HEALER" ? "My session reports" : "Team session reports"}</h1>
        <p>{role === "HEALER" ? "Review and submit reports for sessions assigned to you." : "Monitor session documentation across the active healing team."}</p></div>
    </header>
    {error && <p className="role-report-error" role="alert">{error}</p>}
    <section className="role-report-metrics">{metrics.map(([label, count]) => <article key={label}><span>{label}</span><strong>{count}</strong></article>)}</section>
    <section className="role-report-panel">
      <div className="role-report-filters">
        <label>Customer, customer ID or case<input value={filters.search} onChange={(event) => setFilters({ ...filters, search: event.target.value })} placeholder="Search assigned sessions"/></label>
        <label>Status<select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}><option value="">All statuses</option>{["SCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "CANCELLED", "RESCHEDULED"].map((status) => <option key={status}>{status}</option>)}</select></label>
        <label>Format<select value={filters.format} onChange={(event) => setFilters({ ...filters, format: event.target.value })}><option value="">All formats</option><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-Person</option><option value="ONLINE">Online</option></select></label>
        <label>From<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })}/></label>
        <label>To<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })}/></label>
        <label>Session number<input type="number" min="1" value={filters.sessionNumber} onChange={(event) => setFilters({ ...filters, sessionNumber: event.target.value })}/></label>
      </div>
      <button className="role-report-button" type="button" onClick={() => void load()} disabled={busy}>{busy ? "Refreshing…" : "Apply filters"}</button>
    </section>
    <section className="role-report-panel">
      <h2>Session register <small>{items.length} sessions</small></h2>
      <div className="role-report-table-wrap"><table><thead><tr><th>Session</th><th>Customer / ID</th><th>Case / Episode</th><th>Healer</th><th>Date / time</th><th>Format</th><th>Status</th><th>Completed</th><th>Report</th><th/></tr></thead>
        <tbody>{items.map((item) => <tr key={item.session_id}>
          <td>{item.session_id.slice(0, 8).toUpperCase()}<small>{item.session_number} of {item.case_session_count}</small></td>
          <td>{item.customer_name}<small>{item.customer_id}</small></td>
          <td>{item.case_ref || "—"}<small>{item.case_episode_id || "No episode"}</small></td>
          <td>{item.healer_name || "Unassigned"}</td>
          <td>{item.scheduled_start_at ? formatDateTimeInIndia(item.scheduled_start_at) : "—"}</td>
          <td>{item.session_format === "IN_PERSON" ? "In-Person" : item.session_format === "DISTANCE" ? "Distance" : item.session_format === "ONLINE" ? "Online" : item.session_format}</td>
          <td><span className={`role-report-badge ${statusClass(item.session_status)}`}>{item.session_status.replaceAll("_", " ")}</span></td>
          <td>{item.completion_date ? formatDateTimeInIndia(item.completion_date) : "—"}</td>
          <td><span className={`role-report-badge ${statusClass(item.lifecycle_status || item.approval_status || "DRAFT")}`}>{(item.lifecycle_status || item.approval_status || "DRAFT").replaceAll("_", " ")}</span></td>
          <td><button className="role-report-link" type="button" onClick={() => void open(item.session_id)}>View report</button></td>
        </tr>)}
        {!items.length && <tr><td colSpan={10} className="role-report-empty">{busy ? "Loading assigned sessions…" : "No sessions match these filters."}</td></tr>}</tbody>
      </table></div>
    </section>
    {selected && <section className="role-report-panel role-report-detail" aria-labelledby="role-report-detail-title">
      <div className="role-report-detail-head"><div><span>SESSION {selected.session_id.slice(0, 8).toUpperCase()}</span><h2 id="role-report-detail-title">{selected.customer_name} · {selected.case_ref || "Session report"}</h2></div>
        <button type="button" onClick={() => setSelected(null)}>Close</button></div>
      <div className="role-report-context">
        <div><small>Customer ID</small><strong>{selected.customer_id}</strong></div><div><small>Contact</small><strong>{selected.phone_e164 || selected.guest_email || "—"}</strong></div>
        <div><small>Case / Episode</small><strong>{selected.case_title || selected.case_ref || "—"} · {selected.case_episode_id || "—"}</strong></div><div><small>Healer</small><strong>{selected.healer_name || "Unassigned"}</strong></div>
        <div><small>Session number</small><strong>{selected.session_number} of {selected.case_session_count}</strong></div><div><small>Session date</small><strong>{selected.scheduled_start_at ? formatDateTimeInIndia(selected.scheduled_start_at) : "—"}</strong></div>
        <div><small>Session format / status</small><strong>{selected.session_format === "IN_PERSON" ? "In-Person" : selected.session_format === "DISTANCE" ? "Distance" : selected.session_format === "ONLINE" ? "Online" : selected.session_format} · {selected.session_status}</strong></div><div><small>Report submitted</small><strong>{selected.submitted_at ? formatDateTimeInIndia(selected.submitted_at) : "Not submitted"}</strong></div>
      </div>
      <form className="role-report-form" onSubmit={(event) => { event.preventDefault(); void save(false); }}>
        <label>Session objectives<textarea rows={2} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.objectives} onChange={(event) => setDraft({ ...draft, objectives: event.target.value })}/></label>
        <label>Healer observations<textarea rows={3} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.healerObservations} onChange={(event) => setDraft({ ...draft, healerObservations: event.target.value })}/></label>
        <label>Healing activities performed<textarea rows={3} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.activitiesPerformed} onChange={(event) => setDraft({ ...draft, activitiesPerformed: event.target.value })}/></label>
        <label>Customer feedback<textarea rows={2} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.customerFeedback} onChange={(event) => setDraft({ ...draft, customerFeedback: event.target.value })}/></label>
        <label>Session outcome<textarea rows={2} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.outcome} onChange={(event) => setDraft({ ...draft, outcome: event.target.value })}/></label>
        <label>Follow-up recommendations<textarea rows={2} disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.followUpRecommendations} onChange={(event) => setDraft({ ...draft, followUpRecommendations: event.target.value })}/></label>
        <label>Next session date / time<input type="datetime-local" disabled={role !== "HEALER" || busy || lifecycleStatus !== "DRAFT"} value={draft.nextSessionAt} onChange={(event) => setDraft({ ...draft, nextSessionAt: event.target.value })}/></label>
        <div className="role-report-form-actions"><button type="button" className="role-report-button secondary" onClick={() => window.print()}>Print report</button>
          {role === "HEALER" && <><button type="submit" className="role-report-button secondary" disabled={busy || lifecycleStatus !== "DRAFT"}>Save draft</button>
            <button type="button" className="role-report-button" disabled={busy || lifecycleStatus !== "DRAFT"} onClick={() => void save(true)}>Submit for review</button></>}</div>
      </form>
    </section>}
    <style jsx>{`
      .role-report-shell{width:100%;min-width:0;max-width:1480px;box-sizing:border-box;margin:auto;padding:30px 24px;color:#183a30}
      .role-report-header{display:flex;align-items:flex-start;gap:22px;padding:24px;border:1px solid #e0ebe4;border-radius:20px;background:linear-gradient(125deg,#fff,#edf6f1)}
      .role-report-header>button,.role-report-detail-head button{border:0;border-radius:9px;padding:10px 13px;background:#e4efe9;color:#285d48;cursor:pointer}
      .role-report-header span,.role-report-detail-head span{font-size:10px;letter-spacing:.14em;font-weight:800;color:#438268}
      .role-report-header h1{margin:7px 0;font-size:clamp(27px,4vw,39px)}
      .role-report-header p{margin:0;color:#6b7f75}
      .role-report-metrics{display:grid;grid-template-columns:repeat(5,minmax(120px,1fr));gap:11px;margin:16px 0}
      .role-report-metrics article,.role-report-panel{border:1px solid #e3ebe6;border-radius:15px;background:#fff}
      .role-report-metrics article{padding:15px}.role-report-metrics span,.role-report-metrics strong{display:block}
      .role-report-metrics span{color:#687c72;font-size:12px}.role-report-metrics strong{margin-top:7px;font-size:25px}
      .role-report-panel{padding:18px;margin:14px 0}
      .role-report-filters{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:12px}
      .role-report-filters label,.role-report-form label{display:grid;gap:6px;color:#526b60;font-size:12px}
      .role-report-filters input,.role-report-filters select,.role-report-form input,.role-report-form textarea{box-sizing:border-box;width:100%;border:1px solid #dce7e1;border-radius:8px;padding:10px;background:#fff;color:#183a30;font:inherit}
      .role-report-button{margin-top:13px;border:0;border-radius:9px;padding:10px 14px;background:#246b50;color:white;cursor:pointer}
      .role-report-button.secondary{background:#e8f0ec;color:#285541}
      .role-report-button:disabled{opacity:.55;cursor:not-allowed}
      .role-report-panel h2{margin:0 0 14px;font-size:19px}.role-report-panel h2 small{margin-left:8px;color:#819088;font-size:12px;font-weight:500}
      .role-report-table-wrap{width:100%;min-width:0;max-width:100%;overflow-x:auto;overscroll-behavior-inline:contain;-webkit-overflow-scrolling:touch} .role-report-table-wrap table{width:max-content;min-width:760px;border-collapse:collapse;text-align:left;font-size:12px}
      th,td{padding:11px;border-bottom:1px solid #edf1ef;vertical-align:top;white-space:nowrap}th{color:#65796f;font-size:10px;letter-spacing:.07em;text-transform:uppercase}
      td small{display:block;margin-top:4px;color:#7f8e86;font-size:10px}.role-report-badge{display:inline-flex;padding:5px 8px;border-radius:99px;background:#f0f3f1;color:#56675e;font-size:10px;font-weight:700}
      .role-report-badge.good{background:#e2f3e8;color:#236747}.role-report-badge.pending{background:#fff4db;color:#88621d}.role-report-badge.alert{background:#fff0e8;color:#9a4827}
      .role-report-link{border:0;background:transparent;color:#256a4c;font-weight:700;cursor:pointer}.role-report-empty{text-align:center;color:#718279;padding:25px}
      .role-report-detail-head{display:flex;align-items:center;justify-content:space-between;gap:10px}.role-report-detail-head h2{margin:5px 0}
      .role-report-context{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:9px;margin:16px 0}
      .role-report-context div{min-width:0;padding:11px;border:1px solid #e8eee9;border-radius:9px}.role-report-context small,.role-report-context strong{display:block}
      .role-report-context small{margin-bottom:5px;color:#819087;font-size:10px}.role-report-context strong{overflow-wrap:anywhere;font-size:12px}
      .role-report-form{display:grid;gap:12px}.role-report-form textarea{resize:vertical}.role-report-form input:disabled,.role-report-form textarea:disabled{background:#f7f9f7;color:#52655b}
      .role-report-form-actions{display:flex;gap:9px;flex-wrap:wrap}.role-report-form-actions .role-report-button{margin:0}
      .role-report-error{padding:12px;border-radius:9px;background:#fff0e8;color:#963f22}
      @media(max-width:900px){.role-report-metrics{grid-template-columns:repeat(3,minmax(110px,1fr))}.role-report-context{grid-template-columns:repeat(2,minmax(0,1fr))}}
      @media(max-width:560px){.role-report-shell{padding:16px 10px}.role-report-header{flex-direction:column;padding:17px}.role-report-metrics{grid-template-columns:repeat(2,minmax(0,1fr))}.role-report-panel{padding:13px}}
      @media print{.role-report-shell>*:not(.role-report-detail){display:none!important}.role-report-detail{border:0;padding:0}.role-report-detail-head button,.role-report-form-actions{display:none!important}}
    `}</style>
  </div>;
}
