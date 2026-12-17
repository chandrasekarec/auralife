"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { CalendarDays, Clock3, PackageCheck, Plus, Search, Settings2, X } from "lucide-react";
import { adminRequest } from "../../lib/api";

type Row = Record<string, unknown>;
type PackageConfig = {
  packageType: string;
  packageName: string;
  sequencePosition: number;
  sessionCount: number;
  validityDays: number;
  active: boolean;
};
type CaseOption = {
  caseEpisodeId: string;
  caseRef: string;
  caseName: string | null;
  caseStatus: string;
  customerId: string;
  customerName: string;
  phone: string;
  completedSessions: number;
  existingPackages: number;
};
type Booking = {
  id: string;
  bookingReference: string;
  status: string;
  customerId?: string;
  caseEpisodeId?: string | null;
  scheduledStartAt?: string | null;
  sessionType: string;
};

const SUMMARY_CARDS = [
  ["total_packages", "Total packages", "✦"],
  ["active_packages", "Active packages", "✓"],
  ["pending_activation", "Pending activation", "◷"],
  ["sessions_purchased", "Sessions purchased", "＋"],
  ["sessions_used", "Sessions used", "↗"],
  ["sessions_remaining", "Sessions remaining", "○"],
  ["expiring_soon", "Expiring soon", "⌛"],
  ["completed_packages", "Completed packages", "◆"],
] as const;

function rowText(row: object, key: string, fallback = "—"): string {
  const value = Reflect.get(row, key);
  return value === null || value === undefined || value === "" ? fallback : String(value);
}

function displayDate(value: unknown): string {
  if (typeof value !== "string" || !value) return "Not set";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString("en-IN", {
    day: "numeric", month: "short", year: "numeric", timeZone: "Asia/Kolkata",
  });
}

function rupees(value: unknown): string {
  const amount = typeof value === "number" ? value : Number(value ?? 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency", currency: "INR", maximumFractionDigits: 0,
  }).format(Number.isFinite(amount) ? amount : 0);
}

function packageStatus(status: string): string {
  return status.replaceAll("_", " ").toLowerCase().replace(/^\w/, (letter) => letter.toUpperCase());
}

export function MaintenancePackagesWorkspace({
  customerId,
  customerName,
}: {
  customerId?: string;
  customerName?: string;
}) {
  const [summary, setSummary] = useState<Row>({});
  const [packages, setPackages] = useState<Row[]>([]);
  const [cases, setCases] = useState<CaseOption[]>([]);
  const [config, setConfig] = useState<PackageConfig[]>([]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [priceOptions, setPriceOptions] = useState<Row[]>([]);
  const [report, setReport] = useState<Row | null>(null);
  const [detail, setDetail] = useState<Row | null>(null);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [sortBy, setSortBy] = useState("expiryDate");
  const [sortDirection, setSortDirection] = useState<"asc" | "desc">("asc");
  const [assignOpen, setAssignOpen] = useState(false);
  const [configOpen, setConfigOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [now, setNow] = useState<number | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [selectedCaseId, setSelectedCaseId] = useState("");
  const [packageType, setPackageType] = useState("");
  const [packageName, setPackageName] = useState("");
  const [price, setPrice] = useState("");
  const [discount, setDiscount] = useState("0");
  const [selectedPrice, setSelectedPrice] = useState("");
  const [activationDate, setActivationDate] = useState("");
  const [expiryDate, setExpiryDate] = useState("");
  const [specialInstructions, setSpecialInstructions] = useState("");
  const [overrideEligibility, setOverrideEligibility] = useState(false);
  const [eligibilityReason, setEligibilityReason] = useState("");
  const [allowMultiple, setAllowMultiple] = useState(false);
  const [duplicateReason, setDuplicateReason] = useState("");
  const [renewalSourceId, setRenewalSourceId] = useState("");
  const [renewalReason, setRenewalReason] = useState("");
  const [extensionDate, setExtensionDate] = useState("");
  const [extensionReason, setExtensionReason] = useState("");
  const [statusReason, setStatusReason] = useState("");
  const [bookingId, setBookingId] = useState("");

  const load = useCallback(async () => {
    try {
      setLoading(true);
      setError("");
      const filters = new URLSearchParams();
      if (search.trim()) filters.set("search", search.trim());
      if (statusFilter) filters.set("status", statusFilter);
      if (customerId) filters.set("customerId", customerId);
      const query = filters.toString();
      const caseQuery = customerId
        ? `?${new URLSearchParams({ customerId }).toString()}`
        : "";
      const [dashboard, caseRows, packageConfig, appointmentPage, pricing, reports] = await Promise.all([
        adminRequest<Row>(`/admin/maintenance-packages${query ? `?${query}` : ""}`),
        adminRequest<CaseOption[]>(`/admin/maintenance-packages/cases${caseQuery}`),
        adminRequest<PackageConfig[]>("/admin/maintenance-packages/configuration"),
        adminRequest<{ content: Booking[] }>("/admin/appointments?page=0&size=100"),
        adminRequest<Row[]>("/admin/pricing"),
        customerId
          ? Promise.resolve(null)
          : adminRequest<Row>("/admin/maintenance-packages/reports"),
      ]);
      setSummary((dashboard.summary ?? {}) as Row);
      setPackages((dashboard.packages ?? []) as Row[]);
      setCases(caseRows);
      setConfig(packageConfig);
      setBookings(appointmentPage.content ?? []);
      setPriceOptions(pricing.filter((item) => item.configurationType === "MAINTENANCE_PACKAGE" && item.active === true));
      setReport(reports);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Maintenance package data could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [search, statusFilter, customerId]);

  useEffect(() => {
    const timer = window.setTimeout(() => { void load(); }, 0);
    return () => window.clearTimeout(timer);
  }, [load]);

  useEffect(() => {
    const timer = window.setTimeout(() => setNow(Date.now()), 0);
    return () => window.clearTimeout(timer);
  }, []);

  const selectedConfig = config.find((item) => item.packageType === packageType);
  const selectedCase = cases.find((item) => item.caseEpisodeId === selectedCaseId);
  const applicablePrices = priceOptions.filter((item) =>
    item.sessionCount === selectedConfig?.sessionCount);
  const visiblePackages = useMemo(() => [...packages].sort((left, right) => {
    const a = String(left[sortBy] ?? "");
    const b = String(right[sortBy] ?? "");
    return a.localeCompare(b) * (sortDirection === "asc" ? 1 : -1);
  }), [packages, sortBy, sortDirection]);

  function openAssign() {
    const first = config.find((item) => item.active);
    setSelectedCaseId("");
    setPackageType(first?.packageType ?? "");
    setPackageName(first?.packageName ?? "");
    setPrice("");
    setDiscount("0");
    setSelectedPrice("");
    setActivationDate("");
    setExpiryDate("");
    setSpecialInstructions("");
    setOverrideEligibility(false);
    setEligibilityReason("");
    setAllowMultiple(false);
    setDuplicateReason("");
    setRenewalSourceId("");
    setRenewalReason("");
    setError("");
    setAssignOpen(true);
  }

  function renewPackage() {
    if (!detail) return;
    const sourceId = rowText(detail, "id");
    const sourceType = rowText(detail, "packageType");
    const matchingConfig = config.find((item) => item.packageType === sourceType && item.active);
    setSelectedCaseId(rowText(detail, "caseEpisodeId", ""));
    setPackageType(matchingConfig?.packageType ?? config.find((item) => item.active)?.packageType ?? "");
    setPackageName(matchingConfig?.packageName ?? rowText(detail, "packageName", ""));
    setPrice(String(detail.listPrice ?? ""));
    setDiscount(String(detail.discountAmount ?? 0));
    setSelectedPrice("");
    setActivationDate("");
    setExpiryDate("");
    setSpecialInstructions("");
    setOverrideEligibility(false);
    setEligibilityReason("");
    setAllowMultiple(true);
    setDuplicateReason(`Renewal of ${rowText(detail, "packageReference")}`);
    setRenewalSourceId(sourceId);
    setRenewalReason("");
    setDetail(null);
    setAssignOpen(true);
  }

  async function assign(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedCase || !selectedConfig) return;
    const finalAmount = Number(price) - Number(discount || 0);
    if (!window.confirm(
      `Assign ${packageName} (${selectedConfig.sessionCount} sessions) to ${selectedCase.customerName} for ${rupees(finalAmount)}? This will create an invoice; the package remains pending payment until verified.`
    )) return;
    try {
      setBusy(true);
      setError("");
      const created = await adminRequest<Row>("/admin/maintenance-packages", {
        method: "POST",
        body: JSON.stringify({
          customerId: selectedCase.customerId,
          caseEpisodeId: selectedCase.caseEpisodeId,
          packageName,
          packageType,
          totalSessions: selectedConfig.sessionCount,
          packagePrice: Number(price),
          discountAmount: Number(discount || 0),
          activationDate: activationDate || null,
          expiryDate: expiryDate || null,
          specialInstructions: specialInstructions.trim() || null,
          overrideEligibility,
          eligibilityOverrideReason: eligibilityReason.trim() || null,
          allowMultiple,
          duplicateOverrideReason: duplicateReason.trim() || null,
          renewedFromPackageId: renewalSourceId || null,
          renewalReason: renewalReason.trim() || null,
        }),
      });
      setAssignOpen(false);
      setNotice(`Package ${rowText(created, "packageReference")} assigned. A billing invoice is ready for verified payments.`);
      await load();
      setDetail(created);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Maintenance package could not be assigned.");
    } finally {
      setBusy(false);
    }
  }

  async function saveConfig(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    try {
      setBusy(true);
      await adminRequest("/admin/maintenance-packages/configuration", {
        method: "PUT",
        body: JSON.stringify({ packageTypes: config }),
      });
      setNotice("Maintenance package business rules saved.");
      setConfigOpen(false);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Maintenance package settings could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function openDetail(id: string) {
    try {
      setError("");
      setBusy(true);
      setDetail(await adminRequest<Row>(`/admin/maintenance-packages/${id}`));
      setExtensionDate("");
      setExtensionReason("");
      setStatusReason("");
      setBookingId("");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Package details could not be loaded.");
    } finally {
      setBusy(false);
    }
  }

  async function extendPackage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!detail) return;
    try {
      setBusy(true);
      const updated = await adminRequest<Row>(`/admin/maintenance-packages/${rowText(detail, "id")}/extend`, {
        method: "POST",
        body: JSON.stringify({ expiryDate: extensionDate, reason: extensionReason }),
      });
      setDetail(updated);
      setNotice("Package validity was extended and recorded in its history.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Package validity could not be extended.");
    } finally {
      setBusy(false);
    }
  }

  async function changeStatus(status: string) {
    if (!detail) return;
    if (status === "CANCELLED" && !window.confirm(
      `Cancel package ${rowText(detail, "packageReference")}? Its history will be retained.`
    )) return;
    try {
      setBusy(true);
      const updated = await adminRequest<Row>(`/admin/maintenance-packages/${rowText(detail, "id")}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status, reason: statusReason }),
      });
      setDetail(updated);
      setStatusReason("");
      setNotice(`Package status changed to ${packageStatus(status)}.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Package status could not be changed.");
    } finally {
      setBusy(false);
    }
  }

  async function linkBooking() {
    if (!detail || !bookingId) return;
    try {
      setBusy(true);
      const updated = await adminRequest<Row>(
        `/admin/maintenance-packages/${rowText(detail, "id")}/appointments/${bookingId}`,
        { method: "POST" },
      );
      setDetail(updated);
      setBookingId("");
      setNotice("The confirmed booking is linked. Its session will consume entitlement only when completed.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Booking could not be linked to this package.");
    } finally {
      setBusy(false);
    }
  }

  const eligibleBookings = bookings.filter((item) =>
    item.customerId === detail?.customerId
    && item.caseEpisodeId === detail?.caseEpisodeId
    && ["CONFIRMED", "RESCHEDULED"].includes(item.status)
    && Boolean(item.scheduledStartAt)
    && now !== null
    && new Date(item.scheduledStartAt as string).getTime() >= now);
  const rows = (detail?.sessions ?? []) as Row[];
  const upcoming = (detail?.upcomingAppointments ?? []) as Row[];
  const paymentHistory = (detail?.paymentHistory ?? []) as Row[];
  const refunds = (detail?.refundHistory ?? []) as Row[];
  const history = (detail?.history ?? []) as Row[];
  const paidAmount = Number(detail?.amountPaid ?? 0);
  const totalSessions = Number(detail?.totalSessions ?? 0);
  const usedSessions = Number(detail?.sessionsUsed ?? 0);
  const progress = totalSessions ? Math.min(100, (usedSessions / totalSessions) * 100) : 0;
  const summaryCards = customerId
    ? SUMMARY_CARDS.filter(([key]) => [
      "total_packages", "active_packages", "sessions_used", "sessions_remaining",
      "expiring_soon", "completed_packages",
    ].includes(key))
    : SUMMARY_CARDS;

  return <section className="maintenance-workspace">
    <style jsx>{`
      .maintenance-workspace{display:grid;gap:18px;color:#183b32}
      .maint-header{display:flex;align-items:flex-end;justify-content:space-between;gap:16px;flex-wrap:wrap}
      .maint-header h2{margin:0;font-size:26px;letter-spacing:-.03em}.maint-header p{margin:6px 0 0;color:#6b8178}
      .maint-actions{display:flex;gap:9px;flex-wrap:wrap}.maint-button{border:1px solid #dce8e2;background:#fff;color:#245443;border-radius:10px;padding:10px 14px;font-weight:650;cursor:pointer;display:inline-flex;align-items:center;gap:8px}
      .maint-button.primary{background:#23664f;border-color:#23664f;color:#fff}.maint-button:disabled{opacity:.55;cursor:not-allowed}
      .maint-metrics{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:12px}
      .maint-metric{background:linear-gradient(145deg,#fff,#f8fbf9);border:1px solid #e1ebe5;border-radius:15px;padding:16px;box-shadow:0 6px 18px #204d3b0a}
      .maint-metric span{font-size:12px;color:#6d8279}.maint-metric strong{display:block;font-size:27px;margin-top:8px;letter-spacing:-.03em}
      .maint-toolbar{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.maint-search{position:relative;flex:1;min-width:220px}.maint-search svg{position:absolute;left:12px;top:11px;color:#799087}.maint-search input{padding-left:38px!important}
      .maint-toolbar input,.maint-toolbar select,.maint-form input,.maint-form select,.maint-form textarea,.maint-inline-form input,.maint-inline-form select{border:1px solid #dbe6e0;border-radius:9px;background:#fff;padding:10px 11px;color:#21463a;width:100%;font:inherit}
      .maint-toolbar select{width:auto;min-width:160px}.maint-panel{background:#fff;border:1px solid #e1ebe5;border-radius:16px;padding:17px;box-shadow:0 6px 18px #204d3b0a}
      .maint-panel-head{display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;margin-bottom:12px}.maint-panel h3{margin:0;font-size:17px}
      .maint-cards{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:13px}
      .package-card{border:1px solid #e2ebe6;border-radius:14px;padding:16px;background:linear-gradient(155deg,#fff 55%,#f6faf7);cursor:pointer;transition:transform .16s ease,box-shadow .16s ease}
      .package-card:hover{transform:translateY(-2px);box-shadow:0 12px 25px #194b3615}.package-top{display:flex;align-items:flex-start;justify-content:space-between;gap:10px}
      .package-top h3{margin:0;font-size:16px}.package-ref{display:block;color:#80938b;font-size:11px;margin-top:4px}
      .status-pill{white-space:nowrap;border-radius:99px;background:#edf5f0;color:#2d6c51;padding:5px 9px;font-size:11px;font-weight:700}
      .status-pill.pending-payment,.status-pill.on-hold,.status-pill.refund-pending{background:#fff5df;color:#8a6218}
      .status-pill.expired,.status-pill.cancelled,.status-pill.refunded{background:#faeeee;color:#9a4141}
      .package-customer{margin:15px 0 2px;font-weight:650}.package-case{color:#7b8e86;font-size:12px}
      .progress-track{height:8px;border-radius:20px;background:#eaf1ed;overflow:hidden;margin:13px 0 7px}.progress-track i{height:100%;display:block;background:linear-gradient(90deg,#69a88a,#24674f);border-radius:20px}
      .progress-copy{display:flex;justify-content:space-between;color:#4f7163;font-size:12px}
      .package-foot{display:flex;justify-content:space-between;gap:8px;margin-top:14px;padding-top:12px;border-top:1px solid #eef2ef;color:#71857c;font-size:12px}
      .empty-state{padding:35px 14px;text-align:center;color:#71857c}.error-state{color:#8f3535;background:#fff0ef;border-radius:10px;padding:12px}.success-state{color:#266043;background:#eff8f2;border-radius:10px;padding:11px}
      .maint-modal-backdrop{position:fixed;inset:0;background:#10291fcc;z-index:150;display:grid;place-items:center;padding:18px;overflow:auto}
      .maint-modal{width:min(920px,100%);max-height:min(92vh,1000px);overflow:auto;background:#f9fbfa;border-radius:20px;padding:22px;box-shadow:0 24px 80px #10291f40}
      .maint-modal.wide{width:min(1120px,100%)}.maint-modal-header{display:flex;justify-content:space-between;align-items:flex-start;gap:14px;margin-bottom:18px}
      .maint-modal-header h2{font-size:23px;margin:0}.maint-modal-header p{color:#71857c;margin:5px 0 0}.maint-close{border:0;background:#eaf1ed;border-radius:50%;width:36px;height:36px;cursor:pointer;color:#285342}
      .maint-form{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:13px}.maint-form label,.maint-inline-form label{display:grid;gap:6px;font-size:12px;color:#526c60;font-weight:600}
      .maint-form .full{grid-column:1/-1}.maint-form textarea{resize:vertical;min-height:74px}.maint-check{display:flex!important;align-items:center;gap:8px!important}.maint-check input{width:auto}
      .maint-form-footer{display:flex;justify-content:flex-end;gap:9px;grid-column:1/-1;padding-top:4px}
      .detail-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:11px}.detail-tile{background:white;border:1px solid #e3ebe6;border-radius:12px;padding:13px}.detail-tile span{display:block;color:#7a8c84;font-size:11px}.detail-tile strong{display:block;margin-top:6px;font-size:15px}
      .detail-section{margin-top:16px;background:#fff;border:1px solid #e2ebe6;border-radius:14px;padding:15px}.detail-section h3{font-size:15px;margin:0 0 10px}
      .detail-row{border-top:1px solid #eff3f0;padding:10px 0;display:flex;justify-content:space-between;gap:12px;font-size:13px}.detail-row:first-of-type{border-top:0}
      .maint-inline-form{display:flex;gap:8px;align-items:end;flex-wrap:wrap}.maint-inline-form label{flex:1;min-width:180px}.maint-report{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:9px}.maint-report article{background:#f3f8f5;border-radius:10px;padding:12px}.maint-report span{display:block;color:#72867d;font-size:11px}.maint-report strong{display:block;margin-top:6px}
      @media(max-width:900px){.maint-cards{grid-template-columns:repeat(2,minmax(0,1fr))}.maint-metrics{grid-template-columns:repeat(2,minmax(0,1fr))}.maint-report{grid-template-columns:repeat(3,minmax(0,1fr))}}
      @media(max-width:600px){.maint-cards,.detail-grid{grid-template-columns:1fr}.maint-form{grid-template-columns:1fr}.maint-form .full,.maint-form-footer{grid-column:auto}.maint-report{grid-template-columns:repeat(2,minmax(0,1fr))}.maint-modal{padding:16px}.maint-toolbar select{width:100%}}
    `}</style>

    <div className="maint-header">
      <div><h2>{customerId ? "Active healing packages" : "Maintenance programs"}</h2><p>{customerId
        ? `Manage packages, session balances and billing for ${customerName || "this customer"}.`
        : "Manage post-treatment packages, session balances, renewals and verified billing."}</p></div>
      <div className="maint-actions">
        <button className="maint-button" type="button" onClick={() => setConfigOpen(true)}><Settings2 size={16}/> Configure package types</button>
        <button className="maint-button primary" type="button" onClick={openAssign}><Plus size={17}/> Assign new package</button>
      </div>
    </div>
    {notice && <p className="success-state" role="status">{notice}</p>}
    {error && !assignOpen && !configOpen && !detail && <p className="error-state" role="alert">{error}</p>}
    <div className="maint-metrics">
      {summaryCards.map(([key, label, icon]) => <article className="maint-metric" key={key}>
        <span>{icon} &nbsp;{label}</span><strong>{String(summary[key] ?? "—")}</strong>
      </article>)}
    </div>

    <section className="maint-panel">
      <div className="maint-panel-head"><h3>Package portfolio</h3></div>
      <div className="maint-toolbar">
        <label className="maint-search"><Search size={16}/><input aria-label="Search maintenance packages" placeholder="Search customer, case or package ID" value={search} onChange={(event) => setSearch(event.target.value)}/></label>
        <select aria-label="Filter package status" value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
          <option value="">All statuses</option>
          {["PENDING_PAYMENT","ACTIVE","ON_HOLD","FULLY_UTILIZED","EXPIRED","CANCELLED","REFUND_PENDING","REFUNDED"].map((item) => <option key={item} value={item}>{packageStatus(item)}</option>)}
        </select>
        <select aria-label="Sort packages" value={`${sortBy}:${sortDirection}`} onChange={(event) => {
          const [field, direction] = event.target.value.split(":");
          setSortBy(field); setSortDirection(direction as "asc" | "desc");
        }}>
          <option value="expiryDate:asc">Expiry date · soonest</option><option value="expiryDate:desc">Expiry date · latest</option>
          <option value="customerName:asc">Customer · A to Z</option><option value="createdAt:desc">Recently assigned</option>
        </select>
        <button className="maint-button" type="button" onClick={() => void load()} disabled={loading}><PackageCheck size={16}/> Refresh</button>
      </div>
      {loading ? <div className="empty-state">Loading live package records…</div>
        : visiblePackages.length === 0 ? <div className="empty-state">No packages match these filters. Assign a package after confirming case eligibility.</div>
        : <div className="maint-cards">{visiblePackages.map((item) => {
          const total = Number(item.totalSessions ?? 0);
          const used = Number(item.sessionsUsed ?? 0);
          const percent = total ? Math.min(100, used / total * 100) : 0;
          const status = rowText(item, "status", "UNKNOWN").toLowerCase().replaceAll("_", "-");
          return <article className="package-card" key={rowText(item, "id")} role="button" tabIndex={0}
            onClick={() => void openDetail(rowText(item, "id"))}
            onKeyDown={(event) => { if (event.key === "Enter" || event.key === " ") void openDetail(rowText(item, "id")); }}>
            <div className="package-top"><div><h3>{rowText(item, "packageName")}</h3><span className="package-ref">{rowText(item, "packageReference")}</span></div><span className={`status-pill ${status}`}>{packageStatus(rowText(item, "status", "UNKNOWN"))}</span></div>
            <p className="package-customer">{rowText(item, "customerName")}</p>
            <span className="package-case">{rowText(item, "packageType").replaceAll("_", " ")} · Case {rowText(item, "caseRef")}</span>
            <span className="package-case">Customer ID {rowText(item, "customerId")} · Case ID {rowText(item, "caseEpisodeId")}</span>
            <div className="progress-track"><i style={{ width: `${percent}%` }}/></div>
            <div className="progress-copy"><span>{used} used / {total} sessions</span><strong>{Math.max(0, total - used)} remaining</strong></div>
            <div className="package-foot"><span><CalendarDays size={13}/> Expires {displayDate(item.expiryDate)}{item.remainingValidityDays == null ? "" : ` · ${item.remainingValidityDays} days left`}</span><strong>{rupees(item.finalAmount)} · {rupees(item.amountPaid)} paid</strong></div>
          </article>;
        })}</div>}
    </section>

    {report && <section className="maint-panel">
      <div className="maint-panel-head"><h3>Reports &amp; utilization</h3><span className="package-case">Live database aggregates</span></div>
      <div className="maint-report">
        {Object.entries((report.summary ?? {}) as Row).map(([key, value]) => <article key={key}><span>{key.replaceAll("_", " ")}</span><strong>{String(value)}</strong></article>)}
        {Object.entries((report.financials ?? {}) as Row).map(([key, value]) => <article key={key}><span>{key.replaceAll("_", " ")}</span><strong>{rupees(value)}</strong></article>)}
      </div>
      <div className="detail-section"><h3>Upcoming expirations</h3>
        {((report.expiryReport ?? []) as Row[]).slice(0, 8).map((item) => <div className="detail-row" key={rowText(item, "id")}><span>{rowText(item, "customerName")} · {rowText(item, "caseRef")}</span><strong>{displayDate(item.expiryDate)} · {rowText(item, "remainingSessions")} sessions</strong></div>)}
        {!((report.expiryReport ?? []) as Row[]).length && <p className="package-case">No packages are expiring in the next 60 days.</p>}
      </div>
      <div className="detail-section"><h3>Package utilization</h3>
        {((report.utilization ?? []) as Row[]).map((item) => <div className="detail-row" key={rowText(item, "packageType")}><span>{rowText(item, "packageName")} · {rowText(item, "packages")} packages</span><strong>{rowText(item, "sessionsUsed")} / {rowText(item, "sessionsPurchased")} sessions · {rowText(item, "sessionsRemaining")} remaining</strong></div>)}
        {!((report.utilization ?? []) as Row[]).length && <p className="package-case">No utilization records are available.</p>}
      </div>
    </section>}

    {assignOpen && <div className="maint-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setAssignOpen(false); }}>
      <section className="maint-modal" role="dialog" aria-modal="true" aria-labelledby="assign-maint-title">
        <header className="maint-modal-header"><div><h2 id="assign-maint-title">Assign new package</h2><p>Link the package to a healing case. Billing is created through the existing invoice ledger.</p></div><button className="maint-close" type="button" onClick={() => setAssignOpen(false)} aria-label="Close"><X size={18}/></button></header>
        {error && <p className="error-state" role="alert">{error}</p>}
        <form className="maint-form" onSubmit={(event) => void assign(event)}>
          <label className="full">Original healing case
            <select required value={selectedCaseId} onChange={(event) => setSelectedCaseId(event.target.value)}>
              <option value="">Select customer and case</option>
              {cases.map((item) => <option key={item.caseEpisodeId} value={item.caseEpisodeId}>{item.customerName} · {item.caseRef} · {item.caseStatus} · {item.completedSessions} completed sessions</option>)}
            </select>
          </label>
          {selectedCase && <div className="detail-tile full"><span>Customer</span><strong>{selectedCase.customerName} · {selectedCase.phone}</strong><span>Case {selectedCase.caseRef} · {selectedCase.completedSessions} completed sessions</span></div>}
          <label>Package type<select required value={packageType} onChange={(event) => {
            const nextType = event.target.value;
            setPackageType(nextType);
            setPackageName(config.find((item) => item.packageType === nextType)?.packageName ?? "");
          }}>{config.filter((item) => item.active).map((item) => <option key={item.packageType} value={item.packageType}>{item.packageName} · {item.sessionCount} sessions</option>)}</select></label>
          <label>Package name<input required maxLength={160} value={packageName} onChange={(event) => setPackageName(event.target.value)}/></label>
          <label>Price configuration (optional)
            <select value={selectedPrice} onChange={(event) => {
              const found = priceOptions.find((item) => item.id === event.target.value);
              setSelectedPrice(event.target.value);
              if (found) {
                setPrice(String(found.standardPrice ?? ""));
                setPackageName(String(found.name ?? packageName));
              }
            }}>
              <option value="">Select a configured price</option>
              {applicablePrices.map((item) => <option key={rowText(item, "id")} value={rowText(item, "id")}>{rowText(item, "name")} · {rupees(item.standardPrice)}</option>)}
            </select>
          </label>
          <label>Package price (₹)<input type="number" min="0.01" step="0.01" required value={price} onChange={(event) => setPrice(event.target.value)}/></label>
          <label>Discount (₹)<input type="number" min="0" step="0.01" value={discount} onChange={(event) => setDiscount(event.target.value)}/></label>
          <div className="detail-tile"><span>Final amount</span><strong>{rupees(Number(price || 0) - Number(discount || 0))}</strong></div>
          <label>Activation date (optional)<input type="date" value={activationDate} onChange={(event) => setActivationDate(event.target.value)}/></label>
          <label>Expiry date (optional)<input type="date" value={expiryDate} onChange={(event) => setExpiryDate(event.target.value)}/></label>
          <label className="full">Special instructions<textarea maxLength={2000} value={specialInstructions} onChange={(event) => setSpecialInstructions(event.target.value)}/></label>
          <label className="maint-check full"><input type="checkbox" checked={overrideEligibility} onChange={(event) => setOverrideEligibility(event.target.checked)}/> Override eligibility rules</label>
          {overrideEligibility && <label className="full">Mandatory override reason<textarea required maxLength={1000} value={eligibilityReason} onChange={(event) => setEligibilityReason(event.target.value)}/></label>}
          <label className="maint-check full"><input type="checkbox" checked={allowMultiple} onChange={(event) => setAllowMultiple(event.target.checked)}/> Authorize another package for this case and type</label>
          {allowMultiple && <label className="full">Mandatory authorization reason<textarea required maxLength={1000} value={duplicateReason} onChange={(event) => setDuplicateReason(event.target.value)}/></label>}
          {renewalSourceId && <label className="full">Renewal reason<textarea required maxLength={1000} value={renewalReason} onChange={(event) => setRenewalReason(event.target.value)} placeholder="Explain why a new package is being assigned."/></label>}
          {selectedConfig && <p className="package-case full">Configured entitlement: {selectedConfig.sessionCount} sessions · {selectedConfig.validityDays} validity days. Session counts and validity are snapshotted for this purchase.</p>}
          <div className="maint-form-footer"><button className="maint-button" type="button" onClick={() => setAssignOpen(false)}>Cancel</button><button className="maint-button primary" type="submit" disabled={busy || !selectedCase || !selectedConfig}>Assign and create invoice</button></div>
        </form>
      </section>
    </div>}

    {configOpen && <div className="maint-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setConfigOpen(false); }}>
      <section className="maint-modal" role="dialog" aria-modal="true" aria-labelledby="config-maint-title">
        <header className="maint-modal-header"><div><h2 id="config-maint-title">4-3-2 business settings</h2><p>Session entitlements, validity and names apply to new packages only.</p></div><button className="maint-close" type="button" onClick={() => setConfigOpen(false)} aria-label="Close"><X size={18}/></button></header>
        {error && <p className="error-state" role="alert">{error}</p>}
        <form className="maint-form" onSubmit={(event) => void saveConfig(event)}>
          {config.map((item, index) => <div className="detail-section full" key={item.packageType}>
            <strong>{item.packageType.replaceAll("_", " ")}</strong>
            <div className="maint-form" style={{ marginTop: 10 }}>
              <label>Package name<input required value={item.packageName} onChange={(event) => setConfig((old) => old.map((entry, current) => current === index ? { ...entry, packageName: event.target.value } : entry))}/></label>
              <label>Sequence position<input required type="number" min="1" value={item.sequencePosition} onChange={(event) => setConfig((old) => old.map((entry, current) => current === index ? { ...entry, sequencePosition: Number(event.target.value) } : entry))}/></label>
              <label>Session count<input required type="number" min="1" max="18" value={item.sessionCount} onChange={(event) => setConfig((old) => old.map((entry, current) => current === index ? { ...entry, sessionCount: Number(event.target.value) } : entry))}/></label>
              <label>Validity days<input required type="number" min="1" max="3650" value={item.validityDays} onChange={(event) => setConfig((old) => old.map((entry, current) => current === index ? { ...entry, validityDays: Number(event.target.value) } : entry))}/></label>
              <label className="maint-check"><input type="checkbox" checked={item.active} onChange={(event) => setConfig((old) => old.map((entry, current) => current === index ? { ...entry, active: event.target.checked } : entry))}/> Available to assign</label>
            </div>
          </div>)}
          <div className="maint-form-footer"><button className="maint-button" type="button" onClick={() => setConfigOpen(false)}>Cancel</button><button className="maint-button primary" type="submit" disabled={busy}>Save business settings</button></div>
        </form>
      </section>
    </div>}

    {detail && <div className="maint-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setDetail(null); }}>
      <section className="maint-modal wide" role="dialog" aria-modal="true" aria-labelledby="package-detail-title">
        <header className="maint-modal-header"><div><h2 id="package-detail-title">{rowText(detail, "packageName")}</h2><p>{rowText(detail, "packageReference")} · {rowText(detail, "caseRef")} · {rowText(detail, "customerName")}</p></div><div className="maint-actions"><span className={`status-pill ${rowText(detail, "status").toLowerCase().replaceAll("_", "-")}`}>{packageStatus(rowText(detail, "status"))}</span>{!["CANCELLED","REFUNDED"].includes(rowText(detail, "status")) && <button className="maint-button" type="button" onClick={renewPackage}>Renew package</button>}<button className="maint-close" type="button" onClick={() => setDetail(null)} aria-label="Close"><X size={18}/></button></div></header>
        {error && <p className="error-state" role="alert">{error}</p>}
        <div className="detail-grid">
          <div className="detail-tile"><span>Customer</span><strong>{rowText(detail, "customerName")}</strong><span>{rowText(detail, "customerId")} · {rowText(detail, "customerPhone")}</span></div>
          <div className="detail-tile"><span>Original healing case</span><strong>{rowText(detail, "caseRef")}</strong><span>{rowText(detail, "caseName")} · {rowText(detail, "caseEpisodeId")}</span></div>
          <div className="detail-tile"><span>Sessions remaining</span><strong>{rowText(detail, "sessionsRemaining")} / {totalSessions}</strong><div className="progress-track"><i style={{ width: `${100 - progress}%` }}/></div></div>
          <div className="detail-tile"><span>Package price</span><strong>{rupees(detail.listPrice)}</strong><span>Discount {rupees(detail.discountAmount)}</span></div>
          <div className="detail-tile"><span>Paid / outstanding</span><strong>{rupees(paidAmount)} / {rupees(detail.outstandingAmount)}</strong><span>Invoice {rowText(detail, "invoiceNumber")}</span></div>
          <div className="detail-tile"><span>Validity</span><strong>{displayDate(detail.activationDate)} – {displayDate(detail.expiryDate)}</strong><span>{rowText(detail, "remainingValidityDays")} days remaining</span></div>
        </div>

        <section className="detail-section"><h3>Session progress and appointments</h3>
          <div className="maint-inline-form">
            <label>Link confirmed booking
              <select value={bookingId} onChange={(event) => setBookingId(event.target.value)}>
                <option value="">Select a confirmed booking</option>
                {eligibleBookings.map((item) => <option key={item.id} value={item.id}>{item.bookingReference} · {item.sessionType} · {displayDate(item.scheduledStartAt)}</option>)}
              </select>
            </label>
            <button type="button" className="maint-button primary" disabled={!bookingId || busy} onClick={() => void linkBooking()}><CalendarDays size={15}/> Link session</button>
          </div>
          {upcoming.map((item) => <div className="detail-row" key={rowText(item, "appointmentId")}><span>{rowText(item, "bookingReference")} · {rowText(item, "sessionType")}</span><strong>{displayDate(item.scheduledStartAt)} · {rowText(item, "healerName")}</strong></div>)}
          {rows.map((item) => <div className="detail-row" key={rowText(item, "therapySessionId")}><span>Session {rowText(item, "sessionNumber")} · {rowText(item, "bookingReference")} · {rowText(item, "sessionStatus")}</span><strong>{item.reversedAt ? "Consumption reversed" : `Completed ${displayDate(item.usedAt)}`}</strong></div>)}
          {!rows.length && !upcoming.length && <p className="package-case">No maintenance sessions have been scheduled or completed.</p>}
          <p className="package-case">Create the booking using the existing Calendar and availability workflow, then link it here. Entitlement is deducted only when its therapy session is marked completed.</p>
        </section>

        <section className="detail-section"><h3>Validity extension</h3>
          <form className="maint-inline-form" onSubmit={(event) => void extendPackage(event)}>
            <label>New expiry date<input required type="date" value={extensionDate} onChange={(event) => setExtensionDate(event.target.value)}/></label>
            <label>Mandatory reason<input required maxLength={1000} value={extensionReason} onChange={(event) => setExtensionReason(event.target.value)}/></label>
            <button className="maint-button primary" type="submit" disabled={busy}><Clock3 size={15}/> Extend</button>
          </form>
          <div className="maint-inline-form" style={{ marginTop: 12 }}>
            <label>Status change reason<input required maxLength={1000} value={statusReason} onChange={(event) => setStatusReason(event.target.value)} placeholder="Required for hold, resume or cancellation"/></label>
            <button type="button" className="maint-button" disabled={busy || !statusReason.trim()} onClick={() => void changeStatus(rowText(detail, "status") === "ON_HOLD" ? "ACTIVE" : "ON_HOLD")}>{rowText(detail, "status") === "ON_HOLD" ? "Resume package" : "Place on hold"}</button>
            <button type="button" className="maint-button" disabled={busy || !statusReason.trim() || ["CANCELLED","REFUNDED","FULLY_UTILIZED"].includes(rowText(detail, "status"))} onClick={() => void changeStatus("CANCELLED")}>Cancel package</button>
          </div>
        </section>

        <div className="detail-grid">
          <section className="detail-section"><h3>Payment history</h3>
            {paymentHistory.map((item) => <div className="detail-row" key={rowText(item, "paymentId")}><span>{rowText(item, "method")} · {rowText(item, "status")}</span><strong>{rupees(item.amount)}</strong></div>)}
            {!paymentHistory.length && <p className="package-case">No verified or pending payments yet. Use the existing Billing module to record and verify payments.</p>}
          </section>
          <section className="detail-section"><h3>Refund history</h3>
            {refunds.map((item) => <div className="detail-row" key={rowText(item, "refundId")}><span>{rowText(item, "status")} · {rowText(item, "reason")}</span><strong>{rupees(item.amount)}</strong></div>)}
            {!refunds.length && <p className="package-case">No refunds recorded.</p>}
          </section>
        </div>
        <section className="detail-section"><h3>Audit and renewal history</h3>
          {typeof detail.renewedFromPackageId === "string" && <div className="detail-row"><span>Renewed from package</span><strong>{rowText(detail, "renewedFromPackageId")}</strong></div>}
          {rowText(detail, "renewalReason", "") && <div className="detail-row"><span>Renewal reason</span><strong>{rowText(detail, "renewalReason")}</strong></div>}
          {((detail.renewalHistory ?? []) as Row[]).map((item) => <div className="detail-row" key={rowText(item, "id")}><span>Renewed package · {rowText(item, "packageName")} · {rowText(item, "status")}</span><strong>{displayDate(item.createdAt)}</strong></div>)}
          {history.map((item) => <div className="detail-row" key={rowText(item, "id")}><span>{rowText(item, "eventType").replaceAll("_", " ")} · {rowText(item, "reason")}</span><strong>{displayDate(item.createdAt)}</strong></div>)}
          {!history.length && <p className="package-case">No additional package events recorded.</p>}
        </section>
      </section>
    </div>}
  </section>;
}
