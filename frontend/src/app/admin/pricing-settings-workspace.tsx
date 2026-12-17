"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import {
  AlertCircle,
  CheckCircle,
  History,
  IndianRupee,
  Package,
  Pencil,
  Percent,
  Plus,
  Search,
  ShieldCheck,
  Wrench,
  X,
} from "lucide-react";
import { adminRequest, type AdminUser } from "../../lib/api";
import "./pricing-settings.css";

type ConfigurationType = "SERVICE" | "HEALING_PACKAGE" | "MAINTENANCE_PACKAGE" | "DISCOUNT";
type PricingTab = "SERVICE" | "HEALING_PACKAGE" | "MAINTENANCE_PACKAGE" | "DISCOUNT" | "HISTORY";

type PricingConfiguration = {
  id: string;
  configurationType: ConfigurationType;
  code: string;
  name: string;
  description: string | null;
  sessionType: "ONLINE" | "DISTANCE" | "IN_PERSON" | null;
  sessionDurationMinutes: number | null;
  standardPrice: number;
  discountedPrice: number | null;
  taxApplicable: boolean;
  active: boolean;
  effectiveFrom: string;
  sessionCount: number | null;
  validityDays: number | null;
  discountType: "PERCENTAGE" | "FIXED_AMOUNT" | null;
  discountValue: number | null;
  maxDiscountAmount: number | null;
  couponCode: string | null;
  offerStartAt: string | null;
  offerEndAt: string | null;
  createdAt: string;
  updatedAt: string;
};

type PricingHistory = {
  id: string;
  configurationId: string;
  configurationCode: string;
  configurationName: string;
  changeType: "CREATED" | "UPDATED" | "DEACTIVATED";
  previousSnapshot: string | null;
  newSnapshot: string | null;
  reason: string;
  changedByName: string | null;
  changedAt: string;
};

type PricingAuthorization = {
  leadUserId: string;
  leadName: string;
  leadEmail: string;
  authorizedBy: string;
  authorizedByName: string;
  authorizedAt: string;
  revokedAt: string | null;
};

type PricingDraft = {
  configurationType: ConfigurationType;
  code: string;
  name: string;
  description: string;
  sessionType: string;
  sessionDurationMinutes: string;
  standardPrice: string;
  discountedPrice: string;
  taxApplicable: boolean;
  active: boolean;
  effectiveFrom: string;
  sessionCount: string;
  validityDays: string;
  discountType: string;
  discountValue: string;
  maxDiscountAmount: string;
  couponCode: string;
  offerStartAt: string;
  offerEndAt: string;
  reason: string;
};

const tabs: Array<{ id: PricingTab; label: string; icon: typeof IndianRupee }> = [
  { id: "SERVICE", label: "Service pricing", icon: IndianRupee },
  { id: "HEALING_PACKAGE", label: "Healing packages", icon: Package },
  { id: "MAINTENANCE_PACKAGE", label: "Maintenance", icon: Wrench },
  { id: "DISCOUNT", label: "Discounts & offers", icon: Percent },
  { id: "HISTORY", label: "Pricing history", icon: History },
];

const emptyDraft = (configurationType: ConfigurationType): PricingDraft => ({
  configurationType,
  code: "",
  name: "",
  description: "",
  sessionType: configurationType === "SERVICE" ? "DISTANCE" : "",
  sessionDurationMinutes: configurationType === "SERVICE" ? "60" : "",
  standardPrice: "",
  discountedPrice: "",
  taxApplicable: false,
  active: true,
  effectiveFrom: new Date().toISOString().slice(0, 10),
  sessionCount: "",
  validityDays: "",
  discountType: "PERCENTAGE",
  discountValue: "",
  maxDiscountAmount: "",
  couponCode: "",
  offerStartAt: "",
  offerEndAt: "",
  reason: "",
});

function toDraft(item: PricingConfiguration): PricingDraft {
  return {
    configurationType: item.configurationType,
    code: item.code,
    name: item.name,
    description: item.description ?? "",
    sessionType: item.sessionType ?? "",
    sessionDurationMinutes: item.sessionDurationMinutes?.toString() ?? "",
    standardPrice: item.standardPrice.toString(),
    discountedPrice: item.discountedPrice?.toString() ?? "",
    taxApplicable: item.taxApplicable,
    active: item.active,
    effectiveFrom: item.effectiveFrom,
    sessionCount: item.sessionCount?.toString() ?? "",
    validityDays: item.validityDays?.toString() ?? "",
    discountType: item.discountType ?? "PERCENTAGE",
    discountValue: item.discountValue?.toString() ?? "",
    maxDiscountAmount: item.maxDiscountAmount?.toString() ?? "",
    couponCode: item.couponCode ?? "",
    offerStartAt: item.offerStartAt ? item.offerStartAt.slice(0, 16) : "",
    offerEndAt: item.offerEndAt ? item.offerEndAt.slice(0, 16) : "",
    reason: "",
  };
}

function optionalNumber(value: string): number | null {
  return value.trim() ? Number(value) : null;
}

function isoDateTime(value: string): string | null {
  return value ? new Date(value).toISOString() : null;
}

function formatRupees(value: number): string {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2,
  }).format(value);
}

function formatDate(value: string): string {
  return new Intl.DateTimeFormat("en-IN", {
    dateStyle: "medium",
    timeStyle: value.includes("T") ? "short" : undefined,
  }).format(new Date(value));
}

export function PricingSettingsWorkspace() {
  const [tab, setTab] = useState<PricingTab>("SERVICE");
  const [items, setItems] = useState<PricingConfiguration[]>([]);
  const [history, setHistory] = useState<PricingHistory[]>([]);
  const [authorizations, setAuthorizations] = useState<PricingAuthorization[]>([]);
  const [leadUsers, setLeadUsers] = useState<AdminUser[]>([]);
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("ALL");
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [editing, setEditing] = useState<PricingConfiguration | null>(null);
  const [draft, setDraft] = useState<PricingDraft>(emptyDraft("SERVICE"));
  const [modalOpen, setModalOpen] = useState(false);
  const [leadUserId, setLeadUserId] = useState("");
  const [authorizationReason, setAuthorizationReason] = useState("");

  async function load() {
    setLoading(true);
    setError("");
    try {
      const [configurations, historyRows, authRows, users] = await Promise.all([
        adminRequest<PricingConfiguration[]>("/admin/pricing"),
        adminRequest<PricingHistory[]>("/admin/pricing/history"),
        adminRequest<PricingAuthorization[]>("/admin/pricing/authorizations"),
        adminRequest<AdminUser[]>("/admin/users"),
      ]);
      setItems(configurations);
      setHistory(historyRows);
      setAuthorizations(authRows);
      setLeadUsers(users.filter((user) => user.roles.includes("LEAD_PRACTITIONER")));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Pricing settings could not be loaded.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      adminRequest<PricingConfiguration[]>("/admin/pricing"),
      adminRequest<PricingHistory[]>("/admin/pricing/history"),
      adminRequest<PricingAuthorization[]>("/admin/pricing/authorizations"),
      adminRequest<AdminUser[]>("/admin/users"),
    ]).then(([configurations, historyRows, authRows, users]) => {
      if (!active) return;
      setItems(configurations);
      setHistory(historyRows);
      setAuthorizations(authRows);
      setLeadUsers(users.filter((user) => user.roles.includes("LEAD_PRACTITIONER")));
    }).catch((cause) => {
      if (active) setError(cause instanceof Error ? cause.message : "Pricing settings could not be loaded.");
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, []);

  const visibleItems = useMemo(() => {
    const query = search.trim().toLowerCase();
    return items.filter((item) => {
      const matchesTab = tab === "HISTORY" || item.configurationType === tab;
      const matchesStatus = status === "ALL"
        || (status === "ACTIVE" ? item.active : !item.active);
      const matchesSearch = !query
        || item.name.toLowerCase().includes(query)
        || item.code.toLowerCase().includes(query)
        || (item.description ?? "").toLowerCase().includes(query);
      return matchesTab && matchesStatus && matchesSearch;
    });
  }, [items, search, status, tab]);

  function openCreate(configurationType: ConfigurationType) {
    setEditing(null);
    setDraft(emptyDraft(configurationType));
    setModalOpen(true);
  }

  function openEdit(item: PricingConfiguration) {
    setEditing(item);
    setDraft(toDraft(item));
    setModalOpen(true);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    const body = {
      configurationType: draft.configurationType,
      code: draft.code.trim(),
      name: draft.name.trim(),
      description: draft.description.trim() || null,
      sessionType: draft.sessionType || null,
      sessionDurationMinutes: optionalNumber(draft.sessionDurationMinutes),
      standardPrice: Number(draft.standardPrice),
      discountedPrice: optionalNumber(draft.discountedPrice),
      taxApplicable: draft.taxApplicable,
      active: draft.active,
      effectiveFrom: draft.effectiveFrom,
      sessionCount: optionalNumber(draft.sessionCount),
      validityDays: optionalNumber(draft.validityDays),
      discountType: draft.configurationType === "DISCOUNT" ? draft.discountType : null,
      discountValue: optionalNumber(draft.discountValue),
      maxDiscountAmount: optionalNumber(draft.maxDiscountAmount),
      couponCode: draft.couponCode.trim() || null,
      offerStartAt: isoDateTime(draft.offerStartAt),
      offerEndAt: isoDateTime(draft.offerEndAt),
      reason: draft.reason.trim(),
    };
    try {
      await adminRequest(editing ? `/admin/pricing/${editing.id}` : "/admin/pricing", {
        method: editing ? "PUT" : "POST",
        body: JSON.stringify(body),
      });
      setModalOpen(false);
      setNotice(editing ? "Pricing configuration updated." : "Pricing configuration created.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Pricing configuration could not be saved.");
    }
  }

  async function deactivate(item: PricingConfiguration) {
    const reason = window.prompt(`Reason for deactivating "${item.name}"`);
    if (!reason?.trim()) return;
    if (!window.confirm(`Deactivate "${item.name}"? Existing bookings and invoices will keep their confirmed prices.`)) return;
    try {
      await adminRequest(`/admin/pricing/${item.id}`, {
        method: "DELETE",
        body: JSON.stringify({ reason: reason.trim() }),
      });
      setNotice("Pricing configuration deactivated.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Pricing configuration could not be deactivated.");
    }
  }

  async function authorizeLead() {
    if (!leadUserId || !authorizationReason.trim()) {
      setError("Choose a lead practitioner and enter an authorization reason.");
      return;
    }
    try {
      await adminRequest("/admin/pricing/authorizations", {
        method: "POST",
        body: JSON.stringify({ leadUserId, reason: authorizationReason.trim() }),
      });
      setAuthorizationReason("");
      setNotice("Lead practitioner pricing access authorized.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Lead access could not be authorized.");
    }
  }

  async function revokeLead(leadUserId: string) {
    const reason = window.prompt("Reason for revoking lead pricing access");
    if (!reason?.trim()) return;
    try {
      await adminRequest(`/admin/pricing/authorizations/${leadUserId}`, {
        method: "DELETE",
        body: JSON.stringify({ reason: reason.trim() }),
      });
      setNotice("Lead pricing access revoked.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Lead access could not be revoked.");
    }
  }

  if (loading) return <div className="pricing-loading">Loading pricing settings…</div>;

  return (
    <div className="pricing-workspace">
      <div className="pricing-summary">
        <div>
          <span className="pricing-eyebrow">CENTRALIZED CONFIGURATION</span>
          <h2>Pricing settings</h2>
          <p>Manage service, package, maintenance and offer pricing without changing source code.</p>
        </div>
        <div className="pricing-summary-badge"><ShieldCheck size={18}/><span><strong>Snapshot protected</strong><small>Confirmed prices remain immutable</small></span></div>
      </div>

      {notice && <p className="pricing-notice" role="status"><CheckCircle size={17}/>{notice}</p>}
      {error && <p className="pricing-error" role="alert"><AlertCircle size={17}/>{error}</p>}

      <div className="pricing-tabs" role="tablist">
        {tabs.map(({ id, label, icon: Icon }) => (
          <button key={id} className={tab === id ? "active" : ""} onClick={() => setTab(id)}>
            <Icon size={16}/>{label}
          </button>
        ))}
      </div>

      {tab !== "HISTORY" && (
        <>
          <div className="pricing-toolbar">
            <label className="pricing-search"><Search size={16}/><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search name, code or description"/></label>
            <select value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Filter status">
              <option value="ALL">All statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="INACTIVE">Inactive</option>
            </select>
            <button className="pricing-primary" onClick={() => openCreate(tab as ConfigurationType)}><Plus size={16}/>Add pricing</button>
          </div>

          <div className="pricing-grid">
            {visibleItems.map((item) => (
              <article className="pricing-card" key={item.id}>
                <div className="pricing-card-top">
                  <span className={`pricing-status ${item.active ? "active" : "inactive"}`}>{item.active ? "Active" : "Inactive"}</span>
                  <button className="pricing-icon-button" onClick={() => openEdit(item)} aria-label={`Edit ${item.name}`}><Pencil size={15}/></button>
                </div>
                <h3>{item.name}</h3>
                <code>{item.code}</code>
                <p>{item.description || "No description provided."}</p>
                <div className="pricing-card-price">
                  <strong>{formatRupees(item.discountedPrice ?? item.standardPrice)}</strong>
                  {item.discountedPrice != null && <del>{formatRupees(item.standardPrice)}</del>}
                  {item.sessionCount != null && (
                    <small>{formatRupees((item.discountedPrice ?? item.standardPrice) / item.sessionCount)} / session</small>
                  )}
                </div>
                <div className="pricing-card-meta">
                  {item.sessionType && <span>{item.sessionType.replaceAll("_", " ")}</span>}
                  {item.sessionCount && <span>{item.sessionCount} sessions</span>}
                  {item.validityDays && <span>{item.validityDays} days validity</span>}
                  {item.sessionDurationMinutes && <span>{item.sessionDurationMinutes} minutes</span>}
                  {item.taxApplicable && <span>GST / tax applicable</span>}
                  <span>Effective {formatDate(item.effectiveFrom)}</span>
                </div>
                {item.active && <button className="pricing-deactivate" onClick={() => void deactivate(item)}>Deactivate</button>}
              </article>
            ))}
            {visibleItems.length === 0 && <div className="pricing-empty">No pricing configurations match these filters.</div>}
          </div>
        </>
      )}

      {tab === "HISTORY" && (
        <div className="pricing-history">
          <div className="pricing-history-head"><div><h3>Complete pricing history</h3><p>Every create, edit and deactivation is retained for audit.</p></div><label className="pricing-search"><Search size={16}/><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search history"/></label></div>
          <div className="pricing-table-wrap">
            <table>
              <thead><tr><th>Date & time</th><th>Configuration</th><th>Change</th><th>Changed by</th><th>Reason</th></tr></thead>
              <tbody>
                {history.filter((row) => !search || `${row.configurationName} ${row.configurationCode} ${row.reason}`.toLowerCase().includes(search.toLowerCase())).map((row) => (
                  <tr key={row.id}>
                    <td>{formatDate(row.changedAt)}</td>
                    <td><strong>{row.configurationName}</strong><code>{row.configurationCode}</code></td>
                    <td><span className={`pricing-change ${row.changeType.toLowerCase()}`}>{row.changeType}</span></td>
                    <td>{row.changedByName ?? "System"}</td>
                    <td>
                      {row.reason}
                      {(row.previousSnapshot || row.newSnapshot) && (
                        <details className="pricing-history-details">
                          <summary>View snapshot</summary>
                          <pre>{row.previousSnapshot ?? "No previous snapshot"}{"\n→\n"}{row.newSnapshot ?? "No new snapshot"}</pre>
                        </details>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <section className="pricing-access">
        <div><ShieldCheck size={20}/><div><h3>Lead practitioner pricing access</h3><p>Lead practitioners can view and modify pricing only when explicitly authorized by an administrator.</p></div></div>
        <div className="pricing-access-controls">
          <select value={leadUserId} onChange={(event) => setLeadUserId(event.target.value)}>
            <option value="">Select lead practitioner</option>
            {leadUsers.map((user) => <option value={user.id} key={user.id}>{user.email}</option>)}
          </select>
          <input value={authorizationReason} onChange={(event) => setAuthorizationReason(event.target.value)} placeholder="Authorization reason"/>
          <button className="pricing-primary" onClick={() => void authorizeLead()}>Authorize</button>
        </div>
        <div className="pricing-access-list">
          {authorizations.filter((row) => row.revokedAt == null).map((row) => (
            <div key={row.leadUserId}><span><strong>{row.leadName || row.leadEmail}</strong><small>Authorized {formatDate(row.authorizedAt)}</small></span><button onClick={() => void revokeLead(row.leadUserId)}>Revoke</button></div>
          ))}
        </div>
      </section>

      {modalOpen && (
        <div className="pricing-modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && setModalOpen(false)}>
          <section className="pricing-modal" role="dialog" aria-modal="true">
            <header><div><span>{editing ? "EDIT" : "CREATE"} PRICING</span><h2>{editing ? editing.name : "Add pricing configuration"}</h2></div><button onClick={() => setModalOpen(false)} aria-label="Close"><X size={18}/></button></header>
            <form onSubmit={save}>
              <div className="pricing-form-grid">
                <label>Configuration name<input required maxLength={160} value={draft.name} onChange={(event) => setDraft({ ...draft, name: event.target.value })}/></label>
                <label>Configuration code<input required maxLength={80} value={draft.code} onChange={(event) => setDraft({ ...draft, code: event.target.value.toUpperCase() })}/></label>
                <label className="pricing-full">Description<textarea maxLength={1000} rows={3} value={draft.description} onChange={(event) => setDraft({ ...draft, description: event.target.value })}/></label>
                {draft.configurationType === "SERVICE" && <>
                  <label>Session type<select value={draft.sessionType} onChange={(event) => setDraft({ ...draft, sessionType: event.target.value })}><option value="DISTANCE">Distance Healing</option><option value="IN_PERSON">In-Person Healing</option><option value="ONLINE">Online Healing</option></select></label>
                  <label>Duration (minutes)<input type="number" min={1} max={1440} value={draft.sessionDurationMinutes} onChange={(event) => setDraft({ ...draft, sessionDurationMinutes: event.target.value })}/></label>
                </>}
                {(draft.configurationType === "HEALING_PACKAGE" || draft.configurationType === "MAINTENANCE_PACKAGE") && <>
                  <label>Number of sessions<input required type="number" min={1} max={365} value={draft.sessionCount} onChange={(event) => setDraft({ ...draft, sessionCount: event.target.value })}/></label>
                  <label>Validity (days)<input required type="number" min={1} max={3650} value={draft.validityDays} onChange={(event) => setDraft({ ...draft, validityDays: event.target.value })}/></label>
                </>}
                <label>Standard price (₹)<input required type="number" min={0} step="0.01" value={draft.standardPrice} onChange={(event) => setDraft({ ...draft, standardPrice: event.target.value })}/></label>
                <label>Discounted price (₹)<input type="number" min={0} step="0.01" value={draft.discountedPrice} onChange={(event) => setDraft({ ...draft, discountedPrice: event.target.value })}/></label>
                {draft.configurationType === "DISCOUNT" && <>
                  <label>Discount type<select value={draft.discountType} onChange={(event) => setDraft({ ...draft, discountType: event.target.value })}><option value="PERCENTAGE">Percentage</option><option value="FIXED_AMOUNT">Fixed amount</option></select></label>
                  <label>Discount value<input required type="number" min={0} step="0.01" value={draft.discountValue} onChange={(event) => setDraft({ ...draft, discountValue: event.target.value })}/></label>
                  <label>Maximum discount (₹)<input type="number" min={0} step="0.01" value={draft.maxDiscountAmount} onChange={(event) => setDraft({ ...draft, maxDiscountAmount: event.target.value })}/></label>
                  <label>Coupon code<input maxLength={80} value={draft.couponCode} onChange={(event) => setDraft({ ...draft, couponCode: event.target.value.toUpperCase() })}/></label>
                  <label>Offer starts<input type="datetime-local" value={draft.offerStartAt} onChange={(event) => setDraft({ ...draft, offerStartAt: event.target.value })}/></label>
                  <label>Offer ends<input type="datetime-local" value={draft.offerEndAt} onChange={(event) => setDraft({ ...draft, offerEndAt: event.target.value })}/></label>
                </>}
                <label>Effective from<input required type="date" value={draft.effectiveFrom} onChange={(event) => setDraft({ ...draft, effectiveFrom: event.target.value })}/></label>
                <label className="pricing-checkbox"><input type="checkbox" checked={draft.taxApplicable} onChange={(event) => setDraft({ ...draft, taxApplicable: event.target.checked })}/>GST / tax applicable</label>
                <label className="pricing-checkbox"><input type="checkbox" checked={draft.active} onChange={(event) => setDraft({ ...draft, active: event.target.checked })}/>Active configuration</label>
                <label className="pricing-full">Reason for change<input required maxLength={1000} value={draft.reason} onChange={(event) => setDraft({ ...draft, reason: event.target.value })} placeholder="Explain why this pricing change is required"/></label>
              </div>
              <footer><button type="button" onClick={() => setModalOpen(false)}>Cancel</button><button type="submit" className="pricing-primary">{editing ? "Save changes" : "Create pricing"}</button></footer>
            </form>
          </section>
        </div>
      )}
    </div>
  );
}
