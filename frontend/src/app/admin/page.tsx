"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  Activity, Bell, CalendarDays, Check, ChevronRight, FileText, Flower2,
  HeartPulse, LayoutDashboard, LogOut, Mail, Menu, MessageSquare, Package, ShieldCheck,
  SlidersHorizontal, Users, X,
} from "lucide-react";
import { LanguageSwitcher } from "../language-provider";
import ThemeSelector from "../theme-selector";
import { useTheme } from "../theme-provider";
import { getThemeDefinition, THEMES, type Theme } from "../themes";
import {
  APP_TIME_ZONE_LABEL,
  dateTimeInputInIndia,
  dateTimeLocalToIndiaIso,
  formatDateTimeInIndia,
} from "../../lib/time";
import {
  adminRequest,
  logout,
  type AdminAppointment,
  type AdminChakra,
  type AdminCondition,
  type AdminContactMessage,
  type AdminCustomer,
  type AdminDashboard,
  type AdminFaq,
  type AdminHealer,
  type AdminNotification,
  type AdminProgram,
  type AdminSession,
  type AdminTestimonial,
  type AdminUser,
  type ApiPage,
} from "../../lib/api";
import "./admin.css";

const sections = [
  { name: "Overview", icon: LayoutDashboard },
  { name: "Bookings", icon: CalendarDays },
  { name: "Customers", icon: Users },
  { name: "Sessions", icon: HeartPulse },
  { name: "Programs", icon: Package },
  { name: "Conditions", icon: Activity },
  { name: "Chakras", icon: Flower2 },
  { name: "FAQs", icon: MessageSquare },
  { name: "Testimonials", icon: ShieldCheck },
  { name: "Contact messages", icon: Mail },
  { name: "Notifications", icon: Bell },
  { name: "Website content", icon: FileText },
  { name: "Theme settings", icon: SlidersHorizontal },
  { name: "Admin users", icon: ShieldCheck },
] as const;

type SectionName = (typeof sections)[number]["name"];
type WorkspaceData = {
  dashboard: AdminDashboard;
  appointments: AdminAppointment[];
  healers: AdminHealer[];
  customers: AdminCustomer[];
  sessions: AdminSession[];
  programs: AdminProgram[];
  conditions: AdminCondition[];
  chakras: AdminChakra[];
  faqs: AdminFaq[];
  testimonials: AdminTestimonial[];
  contacts: AdminContactMessage[];
  users: AdminUser[];
  notifications: AdminNotification[];
};

const emptyData: WorkspaceData = {
  dashboard: { customers: 0, pendingAppointments: 0, confirmedAppointments: 0, completedSessions: 0, openContactMessages: 0 },
  appointments: [], healers: [], customers: [], sessions: [], programs: [], conditions: [], chakras: [],
  faqs: [], testimonials: [], contacts: [], users: [],
  notifications: [],
};

function displayDate(value: string) {
  return value ? formatDateTimeInIndia(value) : "—";
}

function statusLabel(status: string) {
  if (status === "CONFIRMED" || status === "RESCHEDULED") return "Approved";
  return status.replaceAll("_", " ");
}

function statusTone(value: string) {
  const status = value.toLowerCase().replaceAll("_", " ");
  if (["approved", "confirmed", "rescheduled", "completed", "active", "published"].includes(status)) return "green";
  if (["pending", "pending activation", "pending review", "new", "in review", "scheduled", "in progress"].includes(status)) return "amber";
  if (["rejected", "cancelled", "inactive", "missed", "closed", "suspended", "disabled", "withheld"].includes(status)) return "rose";
  return "neutral";
}

function Panel({ title, children }: { title: string; children: React.ReactNode }) {
  return <section className="admin-panel"><div className="admin-panel-head"><h2>{title}</h2></div>{children}</section>;
}

function ThemeSettingsPanel() {
  const { adminSettings, setAdminSettings } = useTheme();
  const [notice, setNotice] = useState("");
  const [saveError, setSaveError] = useState("");

  function updateSettings(next: { defaultTheme: Theme; availableThemes: Theme[] }) {
    try {
      setAdminSettings(next);
      setSaveError("");
      setNotice("Theme settings saved in this browser.");
    } catch (error) {
      setSaveError(error instanceof Error ? error.message : "Theme settings could not be saved.");
    }
  }

  return (
    <Panel title="Theme availability and default">
      <p className="admin-muted theme-settings-note">
        These settings control theme availability and the fallback theme in this browser. Individual visitors can still choose their own theme.
      </p>
      <label className="theme-default-field">
        Default theme
        <select
          value={adminSettings.defaultTheme}
          onChange={(event) => updateSettings({
            ...adminSettings,
            defaultTheme: event.target.value as Theme,
          })}
        >
          {adminSettings.availableThemes.map((themeId) => (
            <option value={themeId} key={themeId}>{getThemeDefinition(themeId).label}</option>
          ))}
        </select>
      </label>
      <div className="theme-settings-list">
        {THEMES.map(({ id, label }) => {
          const enabled = adminSettings.availableThemes.includes(id);
          const previews = getThemeDefinition(id).tokens;
          return (
            <label className="theme-settings-option" key={id}>
              <input
                type="checkbox"
                checked={enabled}
                disabled={enabled && adminSettings.availableThemes.length === 1}
                onChange={(event) => {
                  const availableThemes = event.target.checked
                    ? [...adminSettings.availableThemes, id]
                    : adminSettings.availableThemes.filter((themeId) => themeId !== id);
                  updateSettings({
                    defaultTheme:
                      adminSettings.defaultTheme === id && !event.target.checked
                        ? availableThemes[0]
                        : adminSettings.defaultTheme,
                    availableThemes,
                  });
                }}
              />
              <span className="theme-settings-preview" aria-hidden="true">
                {[previews.preview1, previews.preview2, previews.preview3, previews.preview4].map((color) => (
                  <i key={color} style={{ backgroundColor: color }} />
                ))}
              </span>
              <span>{label}</span>
            </label>
          );
        })}
      </div>
      {notice && <p className="admin-muted" role="status">{notice}</p>}
      {saveError && <p className="admin-error" role="alert">{saveError}</p>}
    </Panel>
  );
}

function JsonManager<T extends { id: string }>({
  title, endpoint, items, example, refresh, describe,
}: {
  title: string;
  endpoint: string;
  items: T[];
  example: string;
  refresh: () => Promise<void>;
  describe: (item: T) => string;
}) {
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [newDraft, setNewDraft] = useState(example);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function save(path: string, method: "POST" | "PUT", json: string) {
    let body: unknown;
    try {
      body = JSON.parse(json);
    } catch {
      setError("Enter valid JSON before saving.");
      return;
    }
    setError("");
    setBusy(true);
    try {
      await adminRequest(path, { method, body: JSON.stringify(body) });
      await refresh();
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "The change could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function deactivate(id: string) {
    setBusy(true);
    setError("");
    try {
      await adminRequest(`${endpoint}/${id}`, { method: "DELETE" });
      await refresh();
    } catch (deleteError) {
      setError(deleteError instanceof Error ? deleteError.message : "The item could not be deactivated.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Panel title={title}>
      <details className="admin-json-editor">
        <summary className="admin-button primary">Add item</summary>
        <form onSubmit={(event) => { event.preventDefault(); void save(endpoint, "POST", newDraft); }}>
          <label>New item JSON<textarea value={newDraft} onChange={(event) => setNewDraft(event.target.value)} rows={8} /></label>
          <button className="admin-button primary" type="submit" disabled={busy}>Create</button>
        </form>
      </details>
      {error && <p className="admin-error" role="alert">{error}</p>}
      <div className="admin-resource-list">
        {items.map((item) => {
          const draft = drafts[item.id] ?? JSON.stringify(
            Object.fromEntries(Object.entries(item).filter(([key]) => key !== "id")),
            null,
            2,
          );
          return (
            <details className="admin-resource-item" key={item.id}>
              <summary>{describe(item)} <span className="admin-pill">{item.id.slice(0, 8)}</span></summary>
              <form onSubmit={(event) => { event.preventDefault(); void save(`${endpoint}/${item.id}`, "PUT", draft); }}>
                <label>Editable JSON<textarea value={draft} onChange={(event) => setDrafts((current) => ({ ...current, [item.id]: event.target.value }))} rows={8} /></label>
                <div className="admin-resource-actions">
                  <button className="admin-button primary" type="submit" disabled={busy}>Save</button>
                  <button className="admin-button danger" type="button" disabled={busy} onClick={() => void deactivate(item.id)}>Deactivate</button>
                </div>
              </form>
            </details>
          );
        })}
        {items.length === 0 && <p className="admin-muted">No records are available.</p>}
      </div>
    </Panel>
  );
}

export default function AdminPage() {
  const router = useRouter();
  const [section, setSection] = useState<SectionName>("Overview");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [data, setData] = useState<WorkspaceData>(emptyData);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [notice, setNotice] = useState("");
  const [refreshCounter, setRefreshCounter] = useState(0);
  const [selectedAppointment, setSelectedAppointment] = useState<AdminAppointment | null>(null);
  const [scheduleHealer, setScheduleHealer] = useState("");
  const [scheduleDate, setScheduleDate] = useState("");
  const [scheduleError, setScheduleError] = useState("");
  const [programDraft, setProgramDraft] = useState("");
  const [newProgramOpen, setNewProgramOpen] = useState(false);
  const [siteContentJson, setSiteContentJson] = useState("{\n  \n}");
  const [siteContentKey, setSiteContentKey] = useState("");
  const [siteContentError, setSiteContentError] = useState("");

  const refresh = useCallback(async () => {
    const [
      dashboard, appointmentPage, healers, customerPage, sessionPage, programs,
      conditions, chakras, faqs, testimonials, contactPage, users,
      notificationPage,
    ] = await Promise.all([
      adminRequest<AdminDashboard>("/admin/dashboard"),
      adminRequest<ApiPage<AdminAppointment>>("/admin/appointments?page=0&size=100"),
      adminRequest<AdminHealer[]>("/admin/healers"),
      adminRequest<ApiPage<AdminCustomer>>("/admin/customers?page=0&size=100"),
      adminRequest<ApiPage<AdminSession>>("/admin/sessions?page=0&size=100"),
      adminRequest<AdminProgram[]>("/admin/programs"),
      adminRequest<AdminCondition[]>("/admin/conditions"),
      adminRequest<AdminChakra[]>("/admin/chakras"),
      adminRequest<AdminFaq[]>("/admin/faqs"),
      adminRequest<AdminTestimonial[]>("/admin/testimonials"),
      adminRequest<ApiPage<AdminContactMessage>>("/admin/contact-messages?page=0&size=100"),
      adminRequest<AdminUser[]>("/admin/users"),
      adminRequest<ApiPage<AdminNotification>>("/admin/notifications?page=0&size=100"),
    ]);
    setData({
      dashboard, appointments: appointmentPage.content, healers, customers: customerPage.content,
      sessions: sessionPage.content, programs, conditions, chakras, faqs, testimonials,
      contacts: contactPage.content, users,
      notifications: notificationPage.content,
    });
  }, []);

  useEffect(() => {
    let active = true;
    Promise.resolve()
      .then(() => refresh())
      .then(() => {
        if (active) {
          setLoadError("");
          setLoading(false);
        }
      })
      .catch((error: unknown) => {
        if (!active) return;
        if (typeof error === "object" && error !== null && "status" in error && error.status === 401) {
          router.replace("/login");
          return;
        }
        setLoadError(error instanceof Error ? error.message : "The admin workspace could not be loaded.");
        setLoading(false);
      });
    return () => { active = false; };
  }, [refresh, refreshCounter, router]);

  const pendingCount = useMemo(() => data.appointments.filter((item) => item.status === "PENDING").length, [data.appointments]);

  async function mutate(path: string, method: string, body?: unknown, successMessage?: string): Promise<boolean> {
    setNotice("");
    setLoadError("");
    try {
      await adminRequest(path, { method, ...(body ? { body: JSON.stringify(body) } : {}) });
      if (successMessage) setNotice(successMessage);
      setRefreshCounter((value) => value + 1);
      return true;
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : "The change could not be saved.");
      return false;
    }
  }

  async function approveAppointment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedAppointment || !scheduleHealer || !scheduleDate) {
      setScheduleError("Choose an active healer and a schedule time.");
      return;
    }
    setScheduleError("");
    try {
      const scheduledStartAt = dateTimeLocalToIndiaIso(scheduleDate);
      const saved = await mutate(`/admin/appointments/${selectedAppointment.id}/status`, "PATCH", {
        status: "CONFIRMED",
        healerId: scheduleHealer,
        scheduledStartAt,
      }, "Appointment approved and scheduled.");
      if (saved) setSelectedAppointment(null);
    } catch (error) {
      setScheduleError(error instanceof Error ? error.message : "The appointment could not be scheduled.");
    }
  }

  async function saveProgram(id?: string) {
    let parsed: unknown;
    try {
      parsed = JSON.parse(programDraft);
    } catch {
      setLoadError("Program configuration must be valid JSON.");
      return;
    }
    const saved = await mutate(id ? `/admin/programs/${id}` : "/admin/programs", id ? "PUT" : "POST", parsed, "Program saved.");
    if (!saved) return;
    setProgramDraft("");
    setNewProgramOpen(false);
  }

  async function saveSiteContent(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    let content: unknown;
    try {
      content = JSON.parse(siteContentJson);
    } catch {
      setSiteContentError("Content must be valid JSON.");
      return;
    }
    setSiteContentError("");
    try {
      await adminRequest("/admin/site-content", {
        method: "PUT",
        body: JSON.stringify({ contentKey: siteContentKey, locale: "en", content, published: true }),
      });
      setNotice("Website content saved.");
      setSiteContentKey("");
      setSiteContentJson("{\n  \n}");
    } catch (error) {
      setSiteContentError(error instanceof Error ? error.message : "Website content could not be saved.");
    }
  }

  async function signOut() {
    try {
      await logout();
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : "Sign-out could not be completed.");
    } finally {
      router.replace("/login");
    }
  }

  function changeSection(value: SectionName) {
    setSection(value);
    setMobileNavOpen(false);
  }

  return (
    <main className="admin-app">
      <aside className={`admin-sidebar ${mobileNavOpen ? "open" : ""}`}>
        <div className="admin-logo-row"><span className="admin-logo"><Flower2 size={20} /></span><span className="admin-logo-copy"><strong>AuraLife</strong><small>WELLNESS WORKSPACE</small></span><button className="admin-close-mobile" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation"><X size={18}/></button></div>
        <span className="admin-sidebar-caption">WORKSPACE</span>
        <nav className="admin-navigation" aria-label="Admin sections">
          {sections.map(({ name, icon: Icon }) => <button key={name} onClick={() => changeSection(name)} className={`admin-nav-item ${section === name ? "selected" : ""}`}><Icon size={16}/>{name}{name === "Bookings" && pendingCount > 0 && <em>{pendingCount}</em>}</button>)}
        </nav>
        <div className="admin-sidebar-bottom"><span className="admin-avatar">AL</span><div><strong>Administrator</strong><small>Secure workspace</small></div></div>
      </aside>

      <div className="admin-workspace">
        <header className="admin-topbar">
          <div className="admin-top-left"><button className="admin-menu-toggle" onClick={() => setMobileNavOpen(true)} aria-label="Open navigation"><Menu size={18}/></button><div className="admin-breadcrumb"><span>AuraLife</span><ChevronRight size={14}/><strong>{section}</strong></div></div>
          <div className="admin-top-actions"><ThemeSelector/><LanguageSwitcher/><button className="admin-button secondary" onClick={() => void signOut()}><LogOut size={15}/> Sign out</button></div>
        </header>

        <div className="admin-page-content">
          <div className="admin-section-heading"><div><span className="admin-eyebrow">AUTHENTICATED ADMIN WORKSPACE</span><h1>{section}</h1><p>Live records from the AuraLife backend. Appointment requests remain pending until explicitly approved and scheduled.</p></div><button className="admin-button secondary" onClick={() => setRefreshCounter((value) => value + 1)}>Refresh data</button></div>
          {notice && <p className="admin-notice" role="status">{notice}</p>}
          {loadError && section !== "Theme settings" && <p className="admin-error" role="alert">{loadError}</p>}
          {loading && section !== "Theme settings" && <p className="admin-muted">Loading secure workspace…</p>}
          {!loading && !loadError && section === "Overview" && <Overview data={data} go={changeSection}/>}
          {!loading && !loadError && section === "Bookings" && <Bookings data={data} schedule={(item) => { setSelectedAppointment(item); setScheduleHealer(data.healers[0]?.id ?? ""); setScheduleDate(item.requestedStartAt ? dateTimeInputInIndia(item.requestedStartAt) : ""); setScheduleError(""); }} mutate={mutate}/>}
          {!loading && !loadError && section === "Customers" && <Customers items={data.customers}/>}
          {!loading && !loadError && section === "Sessions" && <Sessions items={data.sessions} mutate={mutate}/>}
          {!loading && !loadError && section === "Programs" && <Programs items={data.programs} refresh={refresh} setDraft={setProgramDraft} draft={programDraft} newOpen={newProgramOpen} setNewOpen={setNewProgramOpen} save={saveProgram}/>}
          {!loading && !loadError && section === "Conditions" && <JsonManager title="Conditions" endpoint="/admin/conditions" items={data.conditions} example={'{\n  "slug": "",\n  "category": "health",\n  "name": "",\n  "description": "",\n  "sortOrder": 0,\n  "published": false\n}'} refresh={refresh} describe={(item) => `${item.name} · ${item.category} · ${item.published ? "Published" : "Draft"}`}/>}
          {!loading && !loadError && section === "Chakras" && <JsonManager title="Chakra information" endpoint="/admin/chakras" items={data.chakras} example={'{\n  "slug": "",\n  "color": "#668877",\n  "sortOrder": 1,\n  "name": "",\n  "location": "",\n  "description": "",\n  "active": false\n}'} refresh={refresh} describe={(item) => `${item.sortOrder}. ${item.name} · ${item.active ? "Active" : "Inactive"}`}/>}
          {!loading && !loadError && section === "FAQs" && <JsonManager title="FAQs" endpoint="/admin/faqs" items={data.faqs} example={'{\n  "pageKey": "home",\n  "locale": "en",\n  "question": "",\n  "answer": "",\n  "sortOrder": 0,\n  "active": false,\n  "published": false\n}'} refresh={refresh} describe={(item) => `${item.pageKey} · ${item.question} · ${item.locale}`}/>}
          {!loading && !loadError && section === "Testimonials" && <Testimonials items={data.testimonials} mutate={mutate}/>}
          {!loading && !loadError && section === "Contact messages" && <Contacts items={data.contacts} mutate={mutate}/>}
          {!loading && !loadError && section === "Notifications" && <Notifications items={data.notifications} mutate={mutate}/>}
          {!loading && !loadError && section === "Admin users" && <UsersView items={data.users} mutate={mutate}/>}
          {!loading && !loadError && section === "Website content" && <SiteContentForm keyName={siteContentKey} setKeyName={setSiteContentKey} json={siteContentJson} setJson={setSiteContentJson} error={siteContentError} save={saveSiteContent}/>}
          {section === "Theme settings" && <ThemeSettingsPanel />}
        </div>
      </div>

      {selectedAppointment && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelectedAppointment(null); }}><section className="admin-modal" role="dialog" aria-modal="true" aria-labelledby="schedule-title"><header><h2 id="schedule-title">Approve and schedule request</h2><button className="admin-icon-btn" onClick={() => setSelectedAppointment(null)} aria-label="Close"><X size={18}/></button></header><form className="admin-form" onSubmit={(event) => void approveAppointment(event)}><p className="admin-muted">Reference {selectedAppointment.bookingReference}. This request remains pending until saved with an active healer and time.</p><label>Active healer<select required value={scheduleHealer} onChange={(event) => setScheduleHealer(event.target.value)}><option value="">Select a healer</option>{data.healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}</select></label><label>Scheduled time ({APP_TIME_ZONE_LABEL})<input type="datetime-local" required value={scheduleDate} onChange={(event) => setScheduleDate(event.target.value)}/></label>{data.healers.length === 0 && <p className="admin-error">No active healer is configured. Add a genuine healer profile and availability before approving bookings.</p>}{scheduleError && <p className="admin-error" role="alert">{scheduleError}</p>}<div className="admin-form-actions"><button className="admin-button secondary" type="button" onClick={() => setSelectedAppointment(null)}>Cancel</button><button className="admin-button primary" type="submit" disabled={!data.healers.length}>Approve and schedule</button></div></form></section></div>}
    </main>
  );
}

function Overview({ data, go }: { data: WorkspaceData; go: (section: SectionName) => void }) {
  const stats = [
    { title: "Customers", value: data.dashboard.customers, icon: Users, tone: "mint" },
    { title: "Pending requests", value: data.dashboard.pendingAppointments, icon: CalendarDays, tone: "amber" },
    { title: "Approved appointments", value: data.dashboard.confirmedAppointments, icon: Check, tone: "blue" },
    { title: "Completed sessions", value: data.dashboard.completedSessions, icon: HeartPulse, tone: "violet" },
  ];
  return <>
    <div className="admin-stat-grid">{stats.map(({ title, value, icon: Icon, tone }) => <article className="admin-stat-card" key={title}><div className="stat-top"><span>{title}</span><span className={`stat-icon ${tone}`}><Icon size={16}/></span></div><strong className="stat-value">{value}</strong><small className="stat-delta">Live database count</small></article>)}</div>
    <div className="dashboard-lower-grid"><Panel title="Recent appointment requests">{data.appointments.slice(0, 6).map((item) => <div className="admin-list-row" key={item.id}><span><strong>{item.customerName}</strong><small>{item.bookingReference} · {item.programSlug} · {displayDate(item.requestedStartAt)}</small></span><span className={`admin-pill ${statusTone(item.status)}`}>{statusLabel(item.status)}</span></div>)}{data.appointments.length === 0 && <p className="admin-muted">No appointment requests yet.</p>}<button className="admin-text-btn" onClick={() => go("Bookings")}>Open bookings <ChevronRight size={14}/></button></Panel><Panel title="Needs attention"><div className="admin-list-row"><span><strong>{data.dashboard.openContactMessages} open messages</strong><small>Review contact form submissions</small></span><button className="admin-button secondary tiny" onClick={() => go("Contact messages")}>Open</button></div><div className="admin-list-row"><span><strong>{data.dashboard.pendingAppointments} pending requests</strong><small>Review before scheduling</small></span><button className="admin-button secondary tiny" onClick={() => go("Bookings")}>Open</button></div></Panel></div>
  </>;
}

function Bookings({ data, schedule, mutate }: { data: WorkspaceData; schedule: (appointment: AdminAppointment) => void; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Appointment requests">
    <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>CUSTOMER</th><th>PROGRAM</th><th>REQUESTED TIME</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>
      {data.appointments.map((item) => <tr key={item.id}><td className="mono">{item.bookingReference}</td><td><strong>{item.customerName}</strong><small>{item.customerPhone}{item.customerEmail ? ` · ${item.customerEmail}` : ""}</small></td><td>{item.programSlug}<small>{item.sessionType}</small></td><td>{displayDate(item.requestedStartAt)}<small>{APP_TIME_ZONE_LABEL}</small></td><td><span className={`admin-pill ${statusTone(item.status)}`}>{statusLabel(item.status)}</span></td><td><div className="row-actions">{item.status === "PENDING" && <><button className="admin-button tiny primary" onClick={() => schedule(item)}>Approve</button><button className="admin-button tiny danger" onClick={() => void mutate(`/admin/appointments/${item.id}/status`, "PATCH", { status: "REJECTED" }, "Request rejected.")}>Reject</button></>}{["CONFIRMED", "RESCHEDULED"].includes(item.status) && <button className="admin-button tiny secondary" onClick={() => void mutate(`/admin/appointments/${item.id}/status`, "PATCH", { status: "COMPLETED" }, "Appointment marked complete.")}>Complete</button>}</div></td></tr>)}
    </tbody></table></div>{data.appointments.length === 0 && <p className="admin-muted">No appointment requests yet.</p>}
  </Panel>;
}

function Notifications({ items, mutate }: {
  items: AdminNotification[];
  mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean>;
}) {
  return <Panel title="Notification delivery history">
    <div className="admin-table-wrap"><table className="admin-table">
      <thead><tr><th>CHANNEL</th><th>EVENT</th><th>RECIPIENT</th><th>BOOKING</th><th>STATUS</th><th>ATTEMPTS</th><th>ACTIONS</th></tr></thead>
      <tbody>{items.map((item) => <tr key={item.id}>
        <td><strong>{item.channel}</strong><small>{item.createdAt ? displayDate(item.createdAt) : "—"}</small></td>
        <td>{item.eventType.replaceAll("_", " ")}</td>
        <td className="mono">{item.recipient}</td>
        <td>{item.bookingReference || "—"}</td>
        <td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span><small>{item.lastError || (item.sentAt ? `Sent ${displayDate(item.sentAt)}` : "")}</small></td>
        <td>{item.attempts}/{item.maxAttempts}</td>
        <td>{item.status !== "SENT" && item.status !== "SKIPPED" && <button className="admin-button tiny secondary" onClick={() => void mutate(`/admin/notifications/${item.id}/retry`, "POST", undefined, "Notification queued for retry.")}>Retry</button>}</td>
      </tr>)}</tbody>
    </table></div>
    {items.length === 0 && <p className="admin-muted">No notification deliveries yet.</p>}
  </Panel>;
}

function Customers({ items }: { items: AdminCustomer[] }) {
  return <Panel title="Customer records"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PHONE</th><th>EMAIL</th><th>APPOINTMENTS</th><th>CREATED</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.fullName}</td><td>{item.phoneE164}</td><td>{item.email || "—"}</td><td>{item.appointmentCount}</td><td>{displayDate(item.createdAt)}</td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No customer records yet.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Customer contact details are confidential. Health records are not collected in this workspace.</p></Panel>;
}

function Sessions({ items, mutate }: { items: AdminSession[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Wellness session records"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PROGRAM</th><th>STATUS</th><th>STARTED</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.customerName}</td><td>{item.programSlug}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status.replaceAll("_", " ")}</span></td><td>{item.actualStartAt ? displayDate(item.actualStartAt) : "—"}</td><td>{item.status === "SCHEDULED" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "IN_PROGRESS" }, "Session started.")}>Start</button>}{item.status === "IN_PROGRESS" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "COMPLETED" }, "Session completed.")}>Complete</button>}</td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No sessions exist. A session is created only after an appointment is approved.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Session status is administrative workflow data, not a medical assessment. Sensitive practitioner notes are not exposed by this view.</p></Panel>;
}

function Programs({ items, refresh, setDraft, draft, newOpen, setNewOpen, save }: {
  items: AdminProgram[];
  refresh: () => Promise<void>;
  setDraft: (value: string) => void;
  draft: string;
  newOpen: boolean;
  setNewOpen: (value: boolean) => void;
  save: (id?: string) => Promise<void>;
}) {
  const [error, setError] = useState("");
  return <Panel title="Wellness programs">
    <button className="admin-button primary" onClick={() => { setDraft('{\n  "slug": "",\n  "priceAmount": null,\n  "currency": null,\n  "sessionCount": null,\n  "sessionDurationMinutes": null,\n  "sessionTypes": ["ONLINE"],\n  "active": false,\n  "published": false,\n  "translations": {\n    "en": { "title": "", "description": "", "intendedAudience": null, "objectives": [], "sessionProcess": [] }\n  }\n}'); setNewOpen(!newOpen); }}>Add program</button>
    {newOpen && <form className="admin-json-editor" onSubmit={(event) => { event.preventDefault(); void save(); }}><label>Program configuration JSON<textarea rows={12} value={draft} onChange={(event) => setDraft(event.target.value)}/></label><button className="admin-button primary">Create program</button></form>}
    {error && <p className="admin-error" role="alert">{error}</p>}
    <div className="admin-resource-list">{items.map((program) => <ProgramEditor key={program.id} program={program} refresh={refresh} setError={setError}/>)}</div>
    {items.length === 0 && <p className="admin-muted">No wellness programs are available yet.</p>}
  </Panel>;
}

function ProgramEditor({ program, refresh, setError }: { program: AdminProgram; refresh: () => Promise<void>; setError: (message: string) => void }) {
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);
  async function save() {
    let body: unknown;
    try { body = JSON.parse(draft); } catch { setError("Program configuration must be valid JSON."); return; }
    setBusy(true);
    try {
      await adminRequest(`/admin/programs/${program.id}`, { method: "PUT", body: JSON.stringify(body) });
      setError("");
      await refresh();
    } catch (error) {
      setError(error instanceof Error ? error.message : "Program could not be updated.");
    } finally { setBusy(false); }
  }
  return <details className="admin-resource-item"><summary>{program.translations.en?.title ?? program.slug}<span className={`admin-pill ${statusTone(program.published ? "published" : "draft")}`}>{program.published ? "Published" : "Draft"} · {program.active ? "Active" : "Inactive"}</span></summary><p className="admin-muted">{program.slug} · {program.sessionCount ?? "—"} sessions · {program.sessionTypes.join(", ")}</p><button className="admin-button secondary tiny" onClick={() => setDraft(JSON.stringify({ slug: program.slug, priceAmount: program.priceAmount, currency: program.currency, sessionCount: program.sessionCount, sessionDurationMinutes: program.sessionDurationMinutes, sessionTypes: program.sessionTypes, active: program.active, published: program.published, translations: program.translations }, null, 2))}>Load editable JSON</button>{draft && <form className="admin-json-editor" onSubmit={(event) => { event.preventDefault(); void save(); }}><label>Full program replacement<textarea rows={14} value={draft} onChange={(event) => setDraft(event.target.value)}/></label><button className="admin-button primary" type="submit" disabled={busy}>Save program</button></form>}</details>;
}

function Testimonials({ items, mutate }: { items: AdminTestimonial[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Testimonials awaiting review and published stories"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>STORY</th><th>LOCALE</th><th>RATING</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td><strong>{item.displayName || "Anonymous"}</strong><small>{item.content}</small></td><td>{item.locale}</td><td>{item.rating ?? "—"}</td><td><span className={`admin-pill ${statusTone(item.published ? "published" : item.approved ? "approved" : "pending")}`}>{item.published ? "Published" : item.approved ? "Approved" : "Pending review"}</span></td><td><div className="row-actions">{!item.published && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/testimonials/${item.id}`, "PATCH", { approved: true, published: true }, "Testimonial approved and published.")}>Approve & publish</button>}<button className="admin-button tiny danger" onClick={() => void mutate(`/admin/testimonials/${item.id}`, "PATCH", { approved: false, published: false }, item.published ? "Testimonial unpublished." : "Testimonial withheld.")}>{item.published ? "Unpublish" : "Withhold"}</button></div></td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No submitted testimonials. No sample stories are shown.</p>}</Panel>;
}

function Contacts({ items, mutate }: { items: AdminContactMessage[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Contact messages"><div className="admin-resource-list">{items.map((item) => <article className="admin-panel" key={item.id}><div className="admin-panel-head"><h2>{item.senderName} · {item.senderEmail || "No email supplied"}</h2><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></div><p>{item.message}</p><small>{displayDate(item.createdAt)}</small>{item.status !== "CLOSED" && <div className="row-actions"><button className="admin-button tiny secondary" onClick={() => void mutate(`/admin/contact-messages/${item.id}/status`, "PATCH", { status: item.status === "NEW" ? "IN_REVIEW" : "CLOSED" }, "Message status updated.")}>{item.status === "NEW" ? "Mark in review" : "Close message"}</button></div>}</article>)}</div>{items.length === 0 && <p className="admin-muted">No contact messages yet.</p>}</Panel>;
}

function UsersView({ items, mutate }: { items: AdminUser[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Admin and account access"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>EMAIL</th><th>ROLES</th><th>STATUS</th><th>CREATED</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.email}</td><td>{item.roles.join(", ")}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td><td>{displayDate(item.createdAt)}</td><td>{item.status === "ACTIVE" ? <button className="admin-button tiny danger" onClick={() => void mutate(`/admin/users/${item.id}/status`, "PATCH", { status: "SUSPENDED" }, "Account suspended.")}>Suspend</button> : <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/users/${item.id}/status`, "PATCH", { status: "ACTIVE" }, "Account activated.")}>Activate</button>}</td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No user accounts.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Admin accounts are provisioned through the secured bootstrap process. Never share credentials.</p></Panel>;
}

function SiteContentForm({ keyName, setKeyName, json, setJson, error, save, compact = false }: {
  keyName: string;
  setKeyName: (value: string) => void;
  json: string;
  setJson: (value: string) => void;
  error: string;
  save: (event: FormEvent<HTMLFormElement>) => void | Promise<void>;
  compact?: boolean;
}) {
  return <Panel title="Website content settings"><form className="admin-json-editor" onSubmit={save}><label>Content key<input value={keyName} onChange={(event) => setKeyName(event.target.value)} placeholder="homepage.hero" required pattern="[a-z0-9._-]{1,100}"/></label><label>English content JSON<textarea value={json} onChange={(event) => setJson(event.target.value)} rows={compact ? 4 : 7} required/></label>{error && <p className="admin-error" role="alert">{error}</p>}<button className="admin-button primary" type="submit">Save published content</button></form></Panel>;
}
