"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import {
  adminDownload,
  adminRequest,
} from "../lib/api";
import { DualPdfReportPanel } from "./dual-pdf-report-panel";
import styles from "./reports-workspace.module.css";

type ReportRole = "ADMIN" | "LEAD_PRACTITIONER" | "HEALER" | "CUSTOMER";
type ReportFormat = "CSV" | "EXCEL" | "PDF";

type ReportCard = {
  key: string;
  title: string;
  category: string;
  description: string;
  available: boolean;
  financial: boolean;
  summaryLabel: string;
  summaryValue: number;
};

type ReportColumn = {
  key: string;
  label: string;
  date: boolean;
  currency: boolean;
};

type ReportPreview = {
  reportKey: string;
  title: string;
  category: string;
  columns: ReportColumn[];
  headers: string[];
  rows: Array<Record<string, unknown>>;
  summary: Record<string, unknown>;
  filters: Record<string, unknown>;
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type CustomConfiguration = {
  id: string;
  name: string;
  category: string;
  columns: string[];
  filters: string;
  groupBy: string | null;
  sortBy: string | null;
  format: ReportFormat;
};

type HistoryItem = {
  id: string;
  reportKey: string;
  category: string;
  title: string;
  format: ReportFormat;
  status: "QUEUED" | "RUNNING" | "READY" | "FAILED" | "EXPIRED";
  fileName: string | null;
  fileSizeBytes: number | null;
  recordCount: number;
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
  expiresAt: string;
};

type HistoryResponse = {
  content: HistoryItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type Schedule = {
  id: string;
  reportKey: string;
  category: string;
  title: string;
  frequency: "DAILY" | "WEEKLY" | "MONTHLY" | "QUARTERLY" | "ANNUAL";
  enabled: boolean;
  filters: string;
  format: ReportFormat;
  recipientEmails: string[];
  nextRunAt: string;
  lastRunAt: string | null;
  lastStatus: "SUCCESS" | "FAILED" | null;
  lastError: string | null;
  createdAt: string;
  updatedAt: string;
};

type Delivery = {
  id: string;
  recipientEmail: string;
  status: "QUEUED" | "SENT" | "FAILED";
  sentAt: string | null;
  errorMessage: string | null;
  createdAt: string;
};

type FilterState = {
  from: string;
  to: string;
  customerId: string;
  episodeId: string;
  healerId: string;
  customerName: string;
  sessionStatus: string;
  bookingStatus: string;
  packageType: string;
  communicationChannel: string;
  paymentStatus: string;
  status: string;
};

const EMPTY_FILTERS: FilterState = {
  from: "",
  to: "",
  customerId: "",
  episodeId: "",
  healerId: "",
  customerName: "",
  sessionStatus: "",
  bookingStatus: "",
  packageType: "",
  communicationChannel: "",
  paymentStatus: "",
  status: "",
};

function valueLabel(value: unknown): string {
  if (value === null || value === undefined || value === "") return "—";
  if (typeof value === "boolean") return value ? "Yes" : "No";
  if (typeof value === "number") return value.toLocaleString("en-IN");
  if (typeof value === "string") {
    if (/^\d{4}-\d{2}-\d{2}T/.test(value)) {
      return new Date(value).toLocaleString("en-IN", { timeZone: "Asia/Kolkata" });
    }
    return value.replaceAll("_", " ");
  }
  return String(value);
}

function filterParams(filters: FilterState): URLSearchParams {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value) params.set(key, value);
  });
  return params;
}

function filterObject(filters: FilterState): Record<string, string> {
  return Object.fromEntries(Object.entries(filters).filter(([, value]) => value));
}

export function ReportsWorkspace({
  basePath,
  role,
  allowCustom = false,
  allowSchedules = false,
}: {
  basePath: "/admin/reports" | "/lead/reports" | "/healer/reports" | "/customer/reports";
  role: ReportRole;
  allowCustom?: boolean;
  allowSchedules?: boolean;
}) {
  const [catalogue, setCatalogue] = useState<ReportCard[]>([]);
  const [selectedKey, setSelectedKey] = useState("");
  const [search, setSearch] = useState("");
  const [filters, setFilters] = useState<FilterState>(EMPTY_FILTERS);
  const [preview, setPreview] = useState<ReportPreview | null>(null);
  const [history, setHistory] = useState<HistoryResponse | null>(null);
  const [format, setFormat] = useState<ReportFormat>("CSV");
  const [generationId, setGenerationId] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [customFields, setCustomFields] = useState<Record<string, ReportColumn[]>>({});
  const [customCategory, setCustomCategory] = useState("");
  const [customColumns, setCustomColumns] = useState<string[]>([]);
  const [customGroup, setCustomGroup] = useState("");
  const [customSort, setCustomSort] = useState("");
  const [customPreview, setCustomPreview] = useState<ReportPreview | null>(null);
  const [customConfigurations, setCustomConfigurations] = useState<CustomConfiguration[]>([]);
  const [configurationName, setConfigurationName] = useState("");
  const [schedules, setSchedules] = useState<Schedule[]>([]);
  const [scheduleDraft, setScheduleDraft] = useState({
    reportKey: "",
    frequency: "DAILY",
    format: "CSV" as ReportFormat,
    recipientEmails: "",
    enabled: true,
  });
  const [deliveries, setDeliveries] = useState<Record<string, Delivery[]>>({});

  const loadHistory = useCallback(async () => {
    const result = await adminRequest<HistoryResponse>(`${basePath}/history?page=0&size=25`);
    setHistory(result);
    if (generationId) {
      const item = result.content.find((entry) => entry.id === generationId);
      if (item && ["READY", "FAILED", "EXPIRED"].includes(item.status)) {
        setGenerationId("");
        setNotice(item.status === "READY"
          ? "Report generated and ready to download."
          : "Report generation did not complete.");
      }
    }
  }, [basePath, generationId]);

  const loadCatalogue = useCallback(async () => {
    const result = await adminRequest<ReportCard[]>(`${basePath}/catalogue`);
    setCatalogue(result);
    setSelectedKey((current) => current || result[0]?.key || "");
  }, [basePath]);

  const loadCustomFields = useCallback(async () => {
    if (!allowCustom) return;
    const result = await adminRequest<{ categories: Record<string, ReportColumn[]> }>(
      `${basePath}/custom/fields`);
    setCustomFields(result.categories);
    setCustomCategory((current) => current || Object.keys(result.categories)[0] || "");
  }, [allowCustom, basePath]);

  const loadCustomConfigurations = useCallback(async () => {
    if (!allowCustom) return;
    setCustomConfigurations(await adminRequest<CustomConfiguration[]>(
      `${basePath}/custom/configurations`));
  }, [allowCustom, basePath]);

  const loadSchedules = useCallback(async () => {
    if (!allowSchedules) return;
    setSchedules(await adminRequest<Schedule[]>(`${basePath}/schedules`));
  }, [allowSchedules, basePath]);

  useEffect(() => {
    let active = true;
    const timer = window.setTimeout(() => {
      void Promise.all([
        loadCatalogue(),
        loadHistory(),
        loadCustomFields(),
        loadCustomConfigurations(),
        loadSchedules(),
      ])
        .catch((cause: unknown) => {
          if (active) setError(cause instanceof Error ? cause.message : "Reports could not be loaded.");
        })
        .finally(() => {
          if (active) setLoading(false);
        });
    }, 0);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [loadCatalogue, loadCustomConfigurations, loadCustomFields, loadHistory, loadSchedules]);

  useEffect(() => {
    if (!generationId) return;
    const timer = window.setInterval(() => {
      void loadHistory();
    }, 2500);
    return () => window.clearInterval(timer);
  }, [generationId, loadHistory]);

  const filteredCards = useMemo(() => {
    const term = search.trim().toLowerCase();
    return catalogue.filter((item) =>
      !term || `${item.title} ${item.category} ${item.description}`.toLowerCase().includes(term));
  }, [catalogue, search]);

  async function loadPreview() {
    if (!selectedKey) return;
    setError("");
    setNotice("");
    try {
      const params = filterParams(filters);
      params.set("reportKey", selectedKey);
      params.set("page", "0");
      params.set("size", "25");
      setPreview(await adminRequest<ReportPreview>(
        `${basePath}/preview?${params.toString()}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report preview failed.");
    }
  }

  async function generateReport() {
    if (!selectedKey) return;
    setError("");
    setNotice("");
    try {
      const response = await adminRequest<{ id: string; status: string }>(
        `${basePath}/generate`, {
          method: "POST",
          body: JSON.stringify({
            reportKey: selectedKey,
            format,
            filters: filterObject(filters),
          }),
        });
      setGenerationId(response.id);
      setNotice("Report queued in the background.");
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report generation failed.");
    }
  }

  async function downloadHistory(item: HistoryItem) {
    if (!item.fileName) return;
    try {
      await adminDownload(`${basePath}/history/${item.id}/download`, item.fileName);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report download failed.");
    }
  }

  async function retryHistory(item: HistoryItem) {
    try {
      setError("");
      const response = await adminRequest<{ id: string; status: string }>(
        `${basePath}/history/${item.id}/retry`, { method: "POST" });
      setGenerationId(response.id);
      setNotice("Failed report queued for retry.");
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report retry failed.");
    }
  }

  async function loadCustomPreview() {
    if (!customCategory || customColumns.length === 0) {
      setError("Choose a custom report category and at least one column.");
      return;
    }
    try {
      setError("");
      setCustomPreview(await adminRequest<ReportPreview>(`${basePath}/custom/preview`, {
        method: "POST",
        body: JSON.stringify({
          category: customCategory,
          columns: customColumns,
          filters: filterObject(filters),
          groupBy: customGroup || null,
          sortBy: customSort || null,
        }),
      }));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Custom preview failed.");
    }
  }

  async function generateCustomReport() {
    if (!customCategory || customColumns.length === 0) return;
    try {
      setError("");
      const response = await adminRequest<{ id: string; status: string }>(
        `${basePath}/custom/generate`, {
          method: "POST",
          body: JSON.stringify({
            category: customCategory,
            columns: customColumns,
            filters: filterObject(filters),
            groupBy: customGroup || null,
            sortBy: customSort || null,
            format,
          }),
        });
      setGenerationId(response.id);
      setNotice("Custom report queued in the background.");
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Custom report generation failed.");
    }
  }

  async function saveCustomConfiguration() {
    if (!configurationName.trim() || !customCategory || customColumns.length === 0) {
      setError("Enter a configuration name and select at least one column.");
      return;
    }
    try {
      setError("");
      await adminRequest(`${basePath}/custom/configurations`, {
        method: "POST",
        body: JSON.stringify({
          name: configurationName.trim(),
          category: customCategory,
          columns: customColumns,
          filters: filterObject(filters),
          groupBy: customGroup || null,
          sortBy: customSort || null,
          format,
        }),
      });
      setNotice("Export configuration saved.");
      await loadCustomConfigurations();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Export configuration could not be saved.");
    }
  }

  function applyCustomConfiguration(config: CustomConfiguration) {
    let savedFilters: Record<string, string> = {};
    try {
      savedFilters = JSON.parse(config.filters) as Record<string, string>;
    } catch {
      setError("The saved export filters are invalid.");
      return;
    }
    setCustomCategory(config.category);
    setCustomColumns(config.columns);
    setCustomGroup(config.groupBy ?? "");
    setCustomSort(config.sortBy ?? "");
    setFormat(config.format);
    setFilters({ ...EMPTY_FILTERS, ...savedFilters });
    setNotice(`Applied export configuration "${config.name}".`);
  }

  function moveCustomColumn(key: string, direction: -1 | 1) {
    setCustomColumns((current) => {
      const index = current.indexOf(key);
      const target = index + direction;
      if (index < 0 || target < 0 || target >= current.length) return current;
      const next = [...current];
      [next[index], next[target]] = [next[target], next[index]];
      return next;
    });
  }

  async function deleteCustomConfiguration(configId: string) {
    try {
      await adminRequest(`${basePath}/custom/configurations/${configId}`, {
        method: "DELETE",
      });
      await loadCustomConfigurations();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Export configuration could not be deleted.");
    }
  }

  async function createSchedule() {
    if (!scheduleDraft.reportKey || !scheduleDraft.recipientEmails.trim()) {
      setError("Choose a report and enter at least one delivery email.");
      return;
    }
    try {
      setError("");
      await adminRequest(`${basePath}/schedules`, {
        method: "POST",
        body: JSON.stringify({
          reportKey: scheduleDraft.reportKey,
          frequency: scheduleDraft.frequency,
          format: scheduleDraft.format,
          recipientEmails: scheduleDraft.recipientEmails.split(",")
            .map((email) => email.trim()).filter(Boolean),
          filters: filterObject(filters),
          enabled: scheduleDraft.enabled,
        }),
      });
      setNotice("Scheduled report created.");
      await loadSchedules();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Scheduled report creation failed.");
    }
  }

  async function toggleSchedule(schedule: Schedule) {
    try {
      await adminRequest(`${basePath}/schedules/${schedule.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          enabled: !schedule.enabled,
          recipientEmails: schedule.recipientEmails,
          format: schedule.format,
          filters: null,
        }),
      });
      await loadSchedules();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Schedule update failed.");
    }
  }

  async function loadDeliveries(scheduleId: string) {
    try {
      const items = await adminRequest<Delivery[]>(
        `${basePath}/schedules/${scheduleId}/deliveries`);
      setDeliveries((current) => ({
        ...current,
        [scheduleId]: items,
      }));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Delivery history failed.");
    }
  }

  const customFieldOptions = customFields[customCategory] ?? [];
  const dualBasePath = basePath.replace("/reports", "/dual-reports") as
    | "/admin/dual-reports"
    | "/lead/dual-reports"
    | "/healer/dual-reports"
    | "/customer/dual-reports";

  return (
    <div className={styles.root}>
      <header className={styles.header}>
        <div>
          <span className={styles.kicker}>AURALIFE · REPORTS CENTRE</span>
          <h1>Reports &amp; Data Export Centre</h1>
          <p>Secure reporting from actual AuraLife records in Asia/Kolkata.</p>
        </div>
        <span className={styles.role}>{role.replaceAll("_", " ")}</span>
      </header>

      {error && <p className={styles.error} role="alert">{error}</p>}
      {notice && <p className={styles.notice} role="status">{notice}</p>}
      {loading && <p className={styles.muted}>Loading secure report catalogue…</p>}

      {!loading && <>
        <section className={styles.metrics}>
          {catalogue.slice(0, 6).map((item) => (
            <article key={item.key}>
              <span>{item.summaryLabel}</span>
              <strong>{item.summaryValue.toLocaleString("en-IN")}</strong>
              <small>{item.title}</small>
            </article>
          ))}
        </section>

        <DualPdfReportPanel role={role} basePath={dualBasePath} />

        <section className={styles.panel}>
          <div className={styles.panelHeading}>
            <div><span>REPORT CATALOGUE</span><h2>Search and select a report</h2></div>
            <input
              aria-label="Search reports"
              placeholder="Search reports"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
          </div>
          <div className={styles.catalogue}>
            {filteredCards.map((item) => (
              <button
                type="button"
                key={item.key}
                className={selectedKey === item.key ? styles.selectedCard : ""}
                onClick={() => setSelectedKey(item.key)}
              >
                <span>{item.category}</span>
                <strong>{item.title}</strong>
                <small>{item.description}</small>
                <em>{item.summaryValue.toLocaleString("en-IN")} · {item.summaryLabel}</em>
              </button>
            ))}
          </div>
        </section>

        <section className={styles.panel}>
          <div className={styles.panelHeading}>
            <div><span>ADVANCED FILTERS</span><h2>Customize report scope</h2></div>
            <button type="button" className={styles.secondary} onClick={() => setFilters(EMPTY_FILTERS)}>
              Clear filters
            </button>
          </div>
          <div className={styles.filters}>
            <label>From date<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })} /></label>
            <label>To date<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })} /></label>
            {role !== "CUSTOMER" && <label>Customer ID<input value={filters.customerId} onChange={(event) => setFilters({ ...filters, customerId: event.target.value })} /></label>}
            <label>Episode ID<input value={filters.episodeId} onChange={(event) => setFilters({ ...filters, episodeId: event.target.value })} /></label>
            {role !== "CUSTOMER" && <label>Healer ID<input value={filters.healerId} onChange={(event) => setFilters({ ...filters, healerId: event.target.value })} /></label>}
            {role !== "CUSTOMER" && <label>Customer name<input value={filters.customerName} onChange={(event) => setFilters({ ...filters, customerName: event.target.value })} /></label>}
            <label>Session status<select value={filters.sessionStatus} onChange={(event) => setFilters({ ...filters, sessionStatus: event.target.value })}><option value="">All</option>{["SCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "RESCHEDULED", "CANCELLED"].map((value) => <option key={value}>{value}</option>)}</select></label>
            <label>Booking status<select value={filters.bookingStatus} onChange={(event) => setFilters({ ...filters, bookingStatus: event.target.value })}><option value="">All</option>{["PENDING", "CONFIRMED", "RESCHEDULED", "CANCELLED", "COMPLETED"].map((value) => <option key={value}>{value}</option>)}</select></label>
            <label>Package type<select value={filters.packageType} onChange={(event) => setFilters({ ...filters, packageType: event.target.value })}><option value="">All</option>{["PENDING_PAYMENT", "ACTIVE", "PAUSED", "CANCELLED"].map((value) => <option key={value}>{value}</option>)}</select></label>
            <label>Channel<select value={filters.communicationChannel} onChange={(event) => setFilters({ ...filters, communicationChannel: event.target.value })}><option value="">All</option>{["EMAIL", "WHATSAPP", "FOLLOW_UP"].map((value) => <option key={value}>{value}</option>)}</select></label>
            {role === "ADMIN" && <label>Payment status<select value={filters.paymentStatus} onChange={(event) => setFilters({ ...filters, paymentStatus: event.target.value })}><option value="">All</option>{["PENDING", "PAID", "FAILED", "REFUNDED", "CANCELLED"].map((value) => <option key={value}>{value}</option>)}</select></label>}
            <label>Generic status<input value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })} /></label>
          </div>
          <div className={styles.actions}>
            <button type="button" className={styles.primary} onClick={() => void loadPreview()}>
              Preview report
            </button>
            <select aria-label="Export format" value={format} onChange={(event) => setFormat(event.target.value as ReportFormat)}>
              <option>CSV</option><option>EXCEL</option><option>PDF</option>
            </select>
            <button type="button" className={styles.secondary} onClick={() => void generateReport()}>
              Generate {format}
            </button>
          </div>
        </section>

        {preview && (
          <section className={styles.panel}>
            <div className={styles.panelHeading}>
              <div><span>PREVIEW</span><h2>{preview.title}</h2></div>
              <span>{preview.totalElements.toLocaleString("en-IN")} records</span>
            </div>
            <div className={styles.tableWrap}>
              <table className={styles.table}>
                <thead><tr>{preview.columns.map((column) => <th key={column.key}>{column.label}</th>)}</tr></thead>
                <tbody>{preview.rows.map((row, index) => <tr key={index}>{preview.columns.map((column) => <td key={column.key}>{valueLabel(row[column.key])}</td>)}</tr>)}</tbody>
              </table>
            </div>
            {!preview.rows.length && <p className={styles.muted}>No records matched the applied filters.</p>}
          </section>
        )}

        {allowCustom && (
          <section className={styles.panel}>
            <div className={styles.panelHeading}>
              <div><span>CUSTOM REPORT BUILDER</span><h2>Choose columns and grouping</h2></div>
            </div>
            <div className={styles.builder}>
              <label>Category<select value={customCategory} onChange={(event) => { setCustomCategory(event.target.value); setCustomColumns([]); setCustomGroup(""); setCustomSort(""); }}>{Object.keys(customFields).map((key) => <option key={key} value={key}>{key.replaceAll("_", " ")}</option>)}</select></label>
              <div className={styles.columns}>
                {customFieldOptions.map((column) => (
                  <label key={column.key}>
                    <input type="checkbox" checked={customColumns.includes(column.key)} onChange={(event) => setCustomColumns((current) => event.target.checked ? [...current, column.key] : current.filter((key) => key !== column.key))} />
                    {column.label}
                  </label>
                ))}
              </div>
              {customColumns.length > 0 && (
                <div className={styles.columns}>
                  {customColumns.map((key, index) => {
                    const label = customFieldOptions.find((column) => column.key === key)?.label ?? key;
                    return (
                      <label key={key}>
                        <span>{index + 1}. {label}</span>
                        <button type="button" className={styles.secondary} disabled={index === 0} onClick={() => moveCustomColumn(key, -1)}>Up</button>
                        <button type="button" className={styles.secondary} disabled={index === customColumns.length - 1} onClick={() => moveCustomColumn(key, 1)}>Down</button>
                      </label>
                    );
                  })}
                </div>
              )}
              <label>Group by<select value={customGroup} onChange={(event) => setCustomGroup(event.target.value)}><option value="">No grouping</option>{customFieldOptions.filter((column) => customColumns.includes(column.key)).map((column) => <option key={column.key} value={column.key}>{column.label}</option>)}</select></label>
              <label>Sort by<select value={customSort} onChange={(event) => setCustomSort(event.target.value)}><option value="">No sorting</option>{customFieldOptions.filter((column) => customColumns.includes(column.key)).map((column) => <option key={column.key} value={column.key}>{column.label}</option>)}</select></label>
              <label>Configuration name<input value={configurationName} onChange={(event) => setConfigurationName(event.target.value)} placeholder="Monthly customer export" /></label>
            </div>
            <div className={styles.actions}>
              <button type="button" className={styles.primary} onClick={() => void loadCustomPreview()}>Preview custom report</button>
              <button type="button" className={styles.secondary} onClick={() => void generateCustomReport()}>Generate custom {format}</button>
              <button type="button" className={styles.secondary} onClick={() => void saveCustomConfiguration()}>Save configuration</button>
            </div>
            {customConfigurations.length > 0 && (
              <div className={styles.scheduleList}>
                {customConfigurations.map((config) => (
                  <article key={config.id}>
                    <div><strong>{config.name}</strong><small>{config.category.replaceAll("_", " ")} · {config.columns.length} columns · {config.format}</small></div>
                    <button type="button" className={styles.secondary} onClick={() => applyCustomConfiguration(config)}>Apply</button>
                    <button type="button" className={styles.secondary} onClick={() => void deleteCustomConfiguration(config.id)}>Delete</button>
                  </article>
                ))}
              </div>
            )}
            {customPreview && <div className={styles.tableWrap}><table className={styles.table}><thead><tr>{customPreview.columns.map((column) => <th key={column.key}>{column.label}</th>)}</tr></thead><tbody>{customPreview.rows.map((row, index) => <tr key={index}>{customPreview.columns.map((column) => <td key={column.key}>{valueLabel(row[column.key])}</td>)}</tr>)}</tbody></table></div>}
          </section>
        )}

        {allowSchedules && (
          <section className={styles.panel}>
            <div className={styles.panelHeading}>
              <div><span>SCHEDULED REPORTS</span><h2>Automated generation and email delivery</h2></div>
            </div>
            <div className={styles.scheduleForm}>
              <label>Report<select value={scheduleDraft.reportKey} onChange={(event) => setScheduleDraft({ ...scheduleDraft, reportKey: event.target.value })}><option value="">Choose report</option>{catalogue.map((item) => <option key={item.key} value={item.key}>{item.title}</option>)}</select></label>
              <label>Frequency<select value={scheduleDraft.frequency} onChange={(event) => setScheduleDraft({ ...scheduleDraft, frequency: event.target.value })}>{["DAILY", "WEEKLY", "MONTHLY", "QUARTERLY", "ANNUAL"].map((value) => <option key={value}>{value}</option>)}</select></label>
              <label>Format<select value={scheduleDraft.format} onChange={(event) => setScheduleDraft({ ...scheduleDraft, format: event.target.value as ReportFormat })}><option>CSV</option><option>EXCEL</option><option>PDF</option></select></label>
              <label>Recipient emails<textarea rows={2} value={scheduleDraft.recipientEmails} onChange={(event) => setScheduleDraft({ ...scheduleDraft, recipientEmails: event.target.value })} placeholder="admin@example.com, finance@example.com" /></label>
              <label className={styles.checkbox}><input type="checkbox" checked={scheduleDraft.enabled} onChange={(event) => setScheduleDraft({ ...scheduleDraft, enabled: event.target.checked })} /> Enable schedule</label>
              <button type="button" className={styles.primary} onClick={() => void createSchedule()}>Create schedule</button>
            </div>
            <div className={styles.scheduleList}>
              {schedules.map((schedule) => (
                <article key={schedule.id}>
                  <div><strong>{schedule.title}</strong><small>{schedule.frequency} · {schedule.format} · next {new Date(schedule.nextRunAt).toLocaleString("en-IN", { timeZone: "Asia/Kolkata" })}</small></div>
                  <span className={schedule.enabled ? styles.enabled : styles.disabled}>{schedule.enabled ? "Enabled" : "Disabled"}</span>
                  <button type="button" className={styles.secondary} onClick={() => void toggleSchedule(schedule)}>{schedule.enabled ? "Disable" : "Enable"}</button>
                  <button type="button" className={styles.secondary} onClick={() => void loadDeliveries(schedule.id)}>Delivery history</button>
                  {deliveries[schedule.id]?.map((delivery) => <small key={delivery.id}>{delivery.recipientEmail} · {delivery.status} · {delivery.sentAt ? new Date(delivery.sentAt).toLocaleString("en-IN", { timeZone: "Asia/Kolkata" }) : delivery.errorMessage || "Pending"}</small>)}
                </article>
              ))}
            </div>
          </section>
        )}

        <section className={styles.panel}>
          <div className={styles.panelHeading}>
            <div><span>DOWNLOAD HISTORY</span><h2>Generated report files</h2></div>
            <button type="button" className={styles.secondary} onClick={() => void loadHistory()}>Refresh</button>
          </div>
          <div className={styles.tableWrap}>
            <table className={styles.table}>
              <thead><tr><th>Report</th><th>Category</th><th>Generated</th><th>Format</th><th>Records</th><th>Status</th><th>Download</th></tr></thead>
              <tbody>{history?.content.map((item) => <tr key={item.id}><td>{item.title}</td><td>{item.category}</td><td>{new Date(item.createdAt).toLocaleString("en-IN", { timeZone: "Asia/Kolkata" })}</td><td>{item.format}</td><td>{item.recordCount.toLocaleString("en-IN")}</td><td><span className={item.status === "READY" ? styles.ready : item.status === "FAILED" ? styles.failed : item.status === "EXPIRED" ? styles.expired : item.status === "RUNNING" ? styles.running : styles.queued}>{item.status}</span></td><td>{item.status === "READY" ? <button type="button" className={styles.secondary} onClick={() => void downloadHistory(item)}>Download</button> : item.status === "FAILED" ? <button type="button" className={styles.secondary} onClick={() => void retryHistory(item)}>Retry</button> : item.errorMessage || "Unavailable"}</td></tr>)}</tbody>
            </table>
          </div>
          {!history?.content.length && <p className={styles.muted}>No reports generated yet.</p>}
        </section>
      </>}
    </div>
  );
}
