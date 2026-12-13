"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  Activity, Bell, CalendarDays, Check, ChevronRight, FileText, Flower2,
  HeartPulse, LayoutDashboard, LogOut, Mail, Menu, MessageSquare, Package, ShieldCheck,
  SlidersHorizontal, Users, X, Search, Plus, Pencil, Upload,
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
  todayInIndia,
} from "../../lib/time";
import {
  adminRequest,
  adminDownload,
  type AdminAnalytics,
  initializeAuthSession,
  logout,
  type AdminAppointment,
  type AdminDailyAvailability,
  type AdminChakra,
  type AdminCondition,
  type AdminContactMessage,
  type AdminCustomer,
  type AdminDashboard,
  type AdminFaq,
  type AdminHealer,
  type AdminHealingPlan,
  type AdminHealingPlanPayment,
  type AdminHealingPlanSession,
  type AdminNotification,
  type AdminProgram,
  type AdminSession,
  type AdminTestimonial,
  type AdminUser,
  type CustomerProfileDetail,
  type HealingCampSettings,
  type ApiPage,
  type WellnessCategory,
  type WellnessSubcategory,
} from "../../lib/api";
import "./admin.css";

const sections = [
  { name: "Overview", icon: LayoutDashboard },
  { name: "Analytics", icon: Activity },
  { name: "Bookings", icon: CalendarDays },
  { name: "Availability", icon: CalendarDays },
  { name: "Practice settings", icon: SlidersHorizontal },
  { name: "Healing camp", icon: CalendarDays },
  { name: "Customers", icon: Users },
  { name: "Healing plans", icon: HeartPulse },
  { name: "Sessions", icon: HeartPulse },
  { name: "Programs", icon: Package },
  { name: "Wellness categories", icon: Package },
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
  analytics: AdminAnalytics;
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
  healingCamp: HealingCampSettings;
};

const emptyData: WorkspaceData = {
  dashboard: { customers: 0, pendingAppointments: 0, confirmedAppointments: 0, completedSessions: 0, openContactMessages: 0 },
  analytics: {
    revenue: { today: 0, thisWeek: 0, thisMonth: 0, activePackages: 0, maintenancePlans: 0, pendingBalance: 0 },
    journey: { trialAttendees: 0, activePackageConversions: 0, maintenanceTransitions: 0, newCaseEpisodes: 0 },
    healerWorkload: [],
    clinicalOutcomes: { averageReliefPercent: 0, feedbackCount: 0, checkpointTargetPercent: 50 },
  },
  appointments: [], healers: [], customers: [], sessions: [], programs: [], conditions: [], chakras: [],
  faqs: [], testimonials: [], contacts: [], users: [],
  notifications: [],
  healingCamp: {
    enabled: false, bookingAvailable: false, startTime: "10:00", endTime: "13:00",
    timings: "", address: "", mapsDestinationUrl: "", latitude: 0, longitude: 0,
    maxParticipants: 20, upcomingDates: [],
  },
};

function displayDate(value: string) {
  return value ? formatDateTimeInIndia(value) : "—";
}

function monthBounds(yearMonth: string) {
  const [year, month] = yearMonth.split("-").map(Number);
  const end = new Date(Date.UTC(year, month, 0)).toISOString().slice(0, 10);
  return { start: `${yearMonth}-01`, end };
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

function HealingCampSettingsPanel({
  settings,
  mutate,
}: {
  settings: HealingCampSettings;
  mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean>;
}) {
  const [draft, setDraft] = useState(settings);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    await mutate("/admin/healing-camp", "PUT", {
      enabled: draft.enabled,
      bookingAvailable: draft.bookingAvailable,
      startTime: draft.startTime,
      endTime: draft.endTime,
      address: draft.address,
      mapsDestinationUrl: draft.mapsDestinationUrl,
      latitude: draft.latitude,
      longitude: draft.longitude,
      maxParticipants: draft.maxParticipants,
    }, "Thursday Healing Camp settings saved.");
  }

  return (
    <Panel title="Thursday Free Healing Camp settings">
      <form className="admin-form" onSubmit={save}>
        <p className="admin-muted">These settings control the public camp section and camp booking availability.</p>
        <label><input type="checkbox" checked={draft.enabled} onChange={(event) => setDraft({ ...draft, enabled: event.target.checked })} /> Enable Thursday Free Healing Camp</label>
        <label><input type="checkbox" checked={draft.bookingAvailable} onChange={(event) => setDraft({ ...draft, bookingAvailable: event.target.checked })} /> Allow camp booking requests</label>
        <div className="admin-form-row">
          <label>Camp start time<input type="time" required value={draft.startTime} onChange={(event) => setDraft({ ...draft, startTime: event.target.value })} /></label>
          <label>Camp end time<input type="time" required value={draft.endTime} onChange={(event) => setDraft({ ...draft, endTime: event.target.value })} /></label>
          <label>Maximum participants per Thursday<input type="number" min={1} max={100} required value={draft.maxParticipants} onChange={(event) => setDraft({ ...draft, maxParticipants: Number(event.target.value) })} /></label>
          <label>Healing center latitude<input type="number" min={-90} max={90} step="0.000001" required value={draft.latitude} onChange={(event) => setDraft({ ...draft, latitude: Number(event.target.value) })} /></label>
          <label>Healing center longitude<input type="number" min={-180} max={180} step="0.000001" required value={draft.longitude} onChange={(event) => setDraft({ ...draft, longitude: Number(event.target.value) })} /></label>
        </div>
        <label>Healing center full address<textarea required maxLength={500} rows={3} value={draft.address} onChange={(event) => setDraft({ ...draft, address: event.target.value })} /></label>
        <label>Google Maps destination URL<input type="url" required maxLength={1000} value={draft.mapsDestinationUrl} onChange={(event) => setDraft({ ...draft, mapsDestinationUrl: event.target.value })} /></label>
        <div className="admin-form-actions"><button className="admin-button primary" type="submit">Save camp settings</button></div>
      </form>
    </Panel>
  );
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
      dashboard, analytics, appointmentPage, healers, customerPage, sessionPage, programs,
      conditions, chakras, faqs, testimonials, contactPage, users,
      notificationPage,
      healingCamp,
    ] = await Promise.all([
      adminRequest<AdminDashboard>("/admin/dashboard"),
      adminRequest<AdminAnalytics>("/admin/analytics"),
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
      adminRequest<HealingCampSettings>("/admin/healing-camp"),
    ]);
    setData({
      dashboard, analytics, appointments: appointmentPage.content, healers, customers: customerPage.content,
      sessions: sessionPage.content, programs, conditions, chakras, faqs, testimonials,
      contacts: contactPage.content, users,
      notifications: notificationPage.content,
      healingCamp,
    });
  }, []);

  useEffect(() => {
    let active = true;
    initializeAuthSession()
      .then((authenticated) => {
        if (!authenticated) {
          if (active) {
            setLoading(false);
            router.replace("/login");
          }
          return null;
        }
        return refresh();
      })
      .then(() => {
        if (!active) return;
        if (typeof document !== "undefined") {
          setLoadError("");
        }
        setLoading(false);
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
          {!loading && !loadError && section === "Analytics" && <AnalyticsPanel data={data.analytics}/>}
          {!loading && !loadError && section === "Bookings" && <Bookings data={data} schedule={(item) => { setSelectedAppointment(item); setScheduleHealer(data.healers[0]?.id ?? ""); setScheduleDate(item.requestedStartAt ? dateTimeInputInIndia(item.requestedStartAt) : ""); setScheduleError(""); }} mutate={mutate}/>}
          {!loading && !loadError && section === "Availability" && <AvailabilityPanel healers={data.healers}/>}
          {!loading && !loadError && section === "Practice settings" && <PracticeSettingsPanel/>}
          {!loading && !loadError && section === "Healing camp" && <HealingCampSettingsPanel settings={data.healingCamp} mutate={mutate}/>}
          {!loading && !loadError && section === "Customers" && <Customers items={data.customers} healers={data.healers} programs={data.programs}/>}
          {!loading && !loadError && section === "Healing plans" && <HealingPlansPanel customers={data.customers} healers={data.healers} programs={data.programs}/>}
          {!loading && !loadError && section === "Sessions" && <Sessions items={data.sessions} mutate={mutate}/>}
          {!loading && !loadError && section === "Programs" && <Programs items={data.programs} refresh={refresh} setDraft={setProgramDraft} draft={programDraft} newOpen={newProgramOpen} setNewOpen={setNewProgramOpen} save={saveProgram}/>}
          {!loading && !loadError && section === "Wellness categories" && <WellnessCategoryManager/>}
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

function PracticeSettingsPanel() {
  const [activeRate, setActiveRate] = useState(300);
  const [maintenanceRate, setMaintenanceRate] = useState(250);
  const [leadCapacity, setLeadCapacity] = useState(10);
  const [holidayDate, setHolidayDate] = useState("");
  const [holidayReason, setHolidayReason] = useState("Clinic holiday");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    void adminRequest<Record<string, number>>("/admin/practice-settings")
      .then((settings) => {
        setActiveRate(Number(settings.activeSessionRate));
        setMaintenanceRate(Number(settings.maintenanceSessionRate));
        setLeadCapacity(Number(settings.leadDailyCapacity));
      })
      .catch((cause) => setError(cause instanceof Error ? cause.message : "Practice settings could not be loaded."));
  }, []);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    try {
      await adminRequest("/admin/practice-settings", {
        method: "PUT",
        body: JSON.stringify({
          activeSessionRate: activeRate,
          maintenanceSessionRate: maintenanceRate,
          leadDailyCapacity: leadCapacity,
        }),
      });
      setNotice("Practice pricing and lead capacity saved.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Practice settings could not be saved.");
    }
  }

  async function addHoliday(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    try {
      await adminRequest(`/admin/holidays?date=${encodeURIComponent(holidayDate)}&reason=${encodeURIComponent(holidayReason)}`, {
        method: "POST",
      });
      setNotice("Clinic holiday added.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Holiday could not be saved.");
    }
  }

  return (
    <Panel title="Practice pricing, capacity and holidays">
      <form className="admin-form" onSubmit={save}>
        <div className="admin-form-row">
          <label>Active ₹ / session<input type="number" min="0" step="1" required value={activeRate} onChange={(event) => setActiveRate(Number(event.target.value))}/></label>
          <label>Maintenance ₹ / session<input type="number" min="0" step="1" required value={maintenanceRate} onChange={(event) => setMaintenanceRate(Number(event.target.value))}/></label>
          <label>Lead daily capacity<input type="number" min="10" max="15" required value={leadCapacity} onChange={(event) => setLeadCapacity(Number(event.target.value))}/></label>
        </div>
        <button className="admin-button primary" type="submit">Save practice settings</button>
      </form>
      <form className="admin-form" onSubmit={addHoliday}>
        <div className="admin-form-row">
          <label>Clinic holiday date<input type="date" required value={holidayDate} onChange={(event) => setHolidayDate(event.target.value)}/></label>
          <label>Reason<input maxLength={160} value={holidayReason} onChange={(event) => setHolidayReason(event.target.value)}/></label>
        </div>
        <button className="admin-button secondary" type="submit">Block holiday</button>
      </form>
      {notice && <p className="admin-success">{notice}</p>}
      {error && <p className="admin-error" role="alert">{error}</p>}
    </Panel>
  );
}

function AvailabilityPanel({ healers }: { healers: AdminHealer[] }) {
  const [healerId, setHealerId] = useState(healers[0]?.id ?? "");
  const [dates, setDates] = useState<AdminDailyAvailability[]>([]);
  const [date, setDate] = useState("");
  const [capacity, setCapacity] = useState(1);
  const [slots, setSlots] = useState("09:00");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const refresh = useCallback(async (selectedHealer: string) => {
    if (!selectedHealer) return;
    const fromText = todayInIndia();
    const to = new Date(`${fromText}T00:00:00Z`);
    to.setUTCDate(to.getUTCDate() + 90);
    const toText = to.toISOString().slice(0, 10);
    const nextDates = await adminRequest<AdminDailyAvailability[]>(
      `/admin/healers/${selectedHealer}/availability?from=${fromText}&to=${toText}`,
    );
    setDates(nextDates);
  }, []);

  useEffect(() => {
    if (!healerId) return;
    const timer = window.setTimeout(() => {
      void refresh(healerId).catch((refreshError: unknown) => {
        setError(refreshError instanceof Error ? refreshError.message : "Availability could not be loaded.");
      });
    }, 0);
    return () => window.clearTimeout(timer);
  }, [healerId, refresh]);

  async function saveDate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    const timeSlots = slots.split(",").map((slot) => slot.trim()).filter(Boolean);
    try {
      await adminRequest(`/admin/healers/${healerId}/availability/${date}`, {
        method: "PUT",
        body: JSON.stringify({ dailyCapacity: capacity, timeSlots }),
      });
      await refresh(healerId);
      setNotice("Available date and slots saved.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Availability could not be saved.");
    }
  }

  async function removeDate(value: string) {
    setError("");
    try {
      await adminRequest(`/admin/healers/${healerId}/availability/${value}`, { method: "DELETE" });
      await refresh(healerId);
      setNotice("Available date removed.");
    } catch (deleteError) {
      setError(deleteError instanceof Error ? deleteError.message : "Availability could not be removed.");
    }
  }

  return (
    <Panel title="Calendar availability">
      {healers.length === 0 && <p className="admin-error">No active healer is configured.</p>}
      {healers.length > 0 && (
        <>
          <label>Active healer
            <select value={healerId} onChange={(event) => setHealerId(event.target.value)}>
              {healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}
            </select>
          </label>
          <form className="admin-form" onSubmit={saveDate}>
            <label>Individual available date<input type="date" min={todayInIndia()} required value={date} onChange={(event) => setDate(event.target.value)}/></label>
            <label>Daily appointment capacity<input type="number" min={1} max={100} required value={capacity} onChange={(event) => setCapacity(Number(event.target.value))}/></label>
            <label>Available time slots (24-hour HH:mm, comma separated)<input required value={slots} onChange={(event) => setSlots(event.target.value)}/></label>
            <button className="admin-button primary" type="submit">Save date</button>
          </form>
          <div className="admin-resource-list">
            {dates.map((item) => (
              <div className="admin-resource-item" key={item.availableDate}>
                <strong>{item.availableDate}</strong>
                <small>{item.remainingCapacity}/{item.dailyCapacity} remaining · {item.timeSlots.join(", ")}</small>
                <button className="admin-button danger tiny" type="button" onClick={() => void removeDate(item.availableDate)}>Remove</button>
              </div>
            ))}
            {dates.length === 0 && <p className="admin-muted">No individual dates configured for the next 90 days.</p>}
          </div>
          {notice && <p className="admin-notice" role="status">{notice}</p>}
          {error && <p className="admin-error" role="alert">{error}</p>}
        </>
      )}
    </Panel>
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

function AnalyticsPanel({ data }: { data: AdminAnalytics }) {
  const rupees = (value: number) => `₹${Number(value || 0).toLocaleString("en-IN")}`;
  return <>
    <div className="dashboard-lower-grid">
      <Panel title="Practice revenue and dues">
        <div className="admin-stat-grid">
          <article className="admin-stat-card"><div className="stat-top"><span>Today</span></div><strong className="stat-value">{rupees(data.revenue.today)}</strong></article>
          <article className="admin-stat-card"><div className="stat-top"><span>This week</span></div><strong className="stat-value">{rupees(data.revenue.thisWeek)}</strong></article>
          <article className="admin-stat-card"><div className="stat-top"><span>This month</span></div><strong className="stat-value">{rupees(data.revenue.thisMonth)}</strong></article>
          <article className="admin-stat-card"><div className="stat-top"><span>Pending balance</span></div><strong className="stat-value">{rupees(data.revenue.pendingBalance)}</strong></article>
        </div>
        <p className="admin-muted">Active packages: {rupees(data.revenue.activePackages)} · Maintenance plans: {rupees(data.revenue.maintenancePlans)}</p>
      </Panel>
      <Panel title="Client journey and retention">
        <div className="admin-list-row"><span><strong>{data.journey.trialAttendees}</strong><small>Thursday Free Trial attendees</small></span></div>
        <div className="admin-list-row"><span><strong>{data.journey.activePackageConversions}</strong><small>Active package conversions</small></span></div>
        <div className="admin-list-row"><span><strong>{data.journey.maintenanceTransitions}</strong><small>Monthly maintenance transitions</small></span></div>
        <div className="admin-list-row"><span><strong>{data.journey.newCaseEpisodes}</strong><small>New case episodes in range</small></span></div>
      </Panel>
    </div>
    <div className="dashboard-lower-grid">
      <Panel title="Healer workload and payout">
        {data.healerWorkload.map((healer) => (
          <div className="admin-list-row" key={healer.healerName}>
            <span><strong>{healer.healerName}</strong><small>{healer.completedSessions} in range · {healer.lifetimeSessions} lifetime</small></span>
          </div>
        ))}
        {data.healerWorkload.length === 0 && <p className="admin-muted">No healer workload records.</p>}
      </Panel>
      <Panel title="Clinical healing outcomes">
        <div className="admin-stat-grid">
          <article className="admin-stat-card"><div className="stat-top"><span>Average score</span></div><strong className="stat-value">{Number(data.clinicalOutcomes.averageReliefPercent || 0).toFixed(1)}</strong><small className="stat-delta">{data.clinicalOutcomes.feedbackCount} feedback entries</small></article>
          <article className="admin-stat-card"><div className="stat-top"><span>Checkpoint benchmark</span></div><strong className="stat-value">{data.clinicalOutcomes.checkpointTargetPercent}%</strong></article>
        </div>
      </Panel>
    </div>
  </>;
}

function Bookings({ data, schedule, mutate }: { data: WorkspaceData; schedule: (appointment: AdminAppointment) => void; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Appointment requests">
    <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>CUSTOMER</th><th>PROGRAM</th><th>REQUESTED TIME</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>
      {data.appointments.map((item) => <tr key={item.id}><td className="mono">{item.bookingReference}</td><td><strong>{item.customerName}</strong><small>{item.customerPhone}{item.customerEmail ? ` · ${item.customerEmail}` : ""}</small></td><td>{item.bookingType === "THURSDAY_CAMP" ? "FREE Thursday Healing Camp" : item.programSlug}<small>{item.bookingType === "THURSDAY_CAMP" ? item.campDate : item.sessionType}</small></td><td>{displayDate(item.requestedStartAt)}<small>{APP_TIME_ZONE_LABEL}</small></td><td><span className={`admin-pill ${statusTone(item.status)}`}>{statusLabel(item.status)}</span></td><td><div className="row-actions">{item.status === "PENDING" && <><button className="admin-button tiny primary" onClick={() => schedule(item)}>Approve</button><button className="admin-button tiny danger" onClick={() => void mutate(`/admin/appointments/${item.id}/status`, "PATCH", { status: "REJECTED" }, "Request rejected.")}>Reject</button></>}{["CONFIRMED", "RESCHEDULED"].includes(item.status) && <><button className="admin-button tiny secondary" onClick={() => void mutate(`/admin/appointments/${item.id}/status`, "PATCH", { status: "COMPLETED" }, "Appointment marked complete.")}>Complete</button>{data.healers.length > 1 && <button className="admin-button tiny secondary" onClick={() => {
        const selected = window.prompt(`Reassign ${item.bookingReference} to healer ID:\n${data.healers.map((healer) => `${healer.displayName}: ${healer.id}`).join("\n")}`);
        if (!selected) return;
        const reason = window.prompt("Reassignment reason")?.trim();
        if (!reason) return;
        void mutate(`/admin/appointments/${item.id}/reassign`, "PATCH", { healerId: selected.trim(), reason }, "Appointment reassigned.");
      }}>Reassign</button>}</>}</div></td></tr>)}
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

function HealingPlansPanel({
  customers,
  healers,
  programs,
}: {
  customers: AdminCustomer[];
  healers: AdminHealer[];
  programs: AdminProgram[];
}) {
  const [plans, setPlans] = useState<AdminHealingPlan[]>([]);
  const [customerOptions, setCustomerOptions] = useState<AdminCustomer[]>(customers);
  const [customersLoading, setCustomersLoading] = useState(true);
  const [customerLoadError, setCustomerLoadError] = useState("");
  const [customerId, setCustomerId] = useState(customers[0]?.id ?? "");
  const [healerId, setHealerId] = useState(healers[0]?.id ?? "");
  const [programId, setProgramId] = useState(programs[0]?.id ?? "");
  const [monthlyFrequency, setMonthlyFrequency] = useState(7);
  const [sessionType, setSessionType] = useState<"ONLINE" | "DISTANCE" | "IN_PERSON">("ONLINE");
  const [startsOn, setStartsOn] = useState(todayInIndia());
  const [endsOn, setEndsOn] = useState("");
  const [amount, setAmount] = useState(0);
  const [currency, setCurrency] = useState("INR");
  const [paymentMethod, setPaymentMethod] = useState<"CASH" | "BANK_TRANSFER" | "MANUAL" | "OTHER">("MANUAL");
  const [paymentReference, setPaymentReference] = useState("");
  const [paymentId, setPaymentId] = useState("");
  const [transactionReference, setTransactionReference] = useState("");
  const [yearMonth, setYearMonth] = useState(todayInIndia().slice(0, 7));
  const [sessions, setSessions] = useState<AdminHealingPlanSession[]>([]);
  const [scheduleDrafts, setScheduleDrafts] = useState<Record<string, { date: string; time: string }>>({});
  const [availableDates, setAvailableDates] = useState<AdminDailyAvailability[]>([]);
  const [savingAll, setSavingAll] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let active = true;

    async function loadCustomers() {
      const pageSize = 100;
      const firstPage = await adminRequest<ApiPage<AdminCustomer>>(
        `/admin/customers?page=0&size=${pageSize}`,
      );
      const loaded = [...firstPage.content];

      for (let page = 1; page < firstPage.totalPages; page += 1) {
        const nextPage = await adminRequest<ApiPage<AdminCustomer>>(
          `/admin/customers?page=${page}&size=${pageSize}`,
        );
        loaded.push(...nextPage.content);
      }

      if (active) {
        setCustomerOptions(loaded);
        setCustomerId((current) => current || loaded[0]?.id || "");
      }
    }

    void loadCustomers()
      .catch((loadError: unknown) => {
        if (active) {
          setCustomerLoadError(loadError instanceof Error ? loadError.message : "Customers could not be loaded.");
        }
      })
      .finally(() => {
        if (active) setCustomersLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  const selectedPlan = plans.find((plan) => plan.customerId === customerId);
  const monthSessions = useMemo(
    () => sessions.filter((session) => session.periodMonth.slice(0, 7) === yearMonth),
    [sessions, yearMonth],
  );
  const bounds = useMemo(() => monthBounds(yearMonth), [yearMonth]);
  const currentMonth = todayInIndia().slice(0, 7);
  const dateMin = yearMonth === currentMonth ? todayInIndia() : bounds.start;

  const refreshPlans = useCallback(async () => {
    const nextPlans = await adminRequest<AdminHealingPlan[]>("/admin/healing-plans");
    setPlans(nextPlans);
  }, []);

  const refreshSessions = useCallback(async (planId: string) => {
    const nextSessions = await adminRequest<AdminHealingPlanSession[]>(`/admin/healing-plans/${planId}/sessions`);
    setSessions(nextSessions);
    setScheduleDrafts((current) => {
      const next = { ...current };
      nextSessions.forEach((session) => {
        if (next[session.id]) return;
        if (session.scheduledStartAt) {
          const [date, time] = dateTimeInputInIndia(session.scheduledStartAt).split("T");
          next[session.id] = { date, time: time.slice(0, 5) };
        } else {
          next[session.id] = { date: "", time: "" };
        }
      });
      return next;
    });
  }, []);

  const refreshAvailability = useCallback(async () => {
    if (!selectedPlan || selectedPlan.status !== "ACTIVE") {
      setAvailableDates([]);
      return;
    }
    const rows = await adminRequest<AdminDailyAvailability[]>(
      `/admin/healers/${selectedPlan.healerId}/availability?from=${bounds.start}&to=${bounds.end}`,
    );
    setAvailableDates(rows.filter((row) => row.active && row.remainingCapacity > 0));
  }, [bounds.end, bounds.start, selectedPlan]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void refreshPlans().catch((refreshError: unknown) => {
        setError(refreshError instanceof Error ? refreshError.message : "Healing plans could not be loaded.");
      });
    }, 0);
    return () => window.clearTimeout(timer);
  }, [refreshPlans]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (selectedPlan) {
        setHealerId(selectedPlan.healerId);
        setProgramId(selectedPlan.programId);
        setMonthlyFrequency(selectedPlan.monthlyFrequency);
        setSessionType(selectedPlan.sessionType);
        setStartsOn(selectedPlan.startsOn);
        setEndsOn(selectedPlan.endsOn ?? "");
        setPaymentId("");
        setTransactionReference("");
        void refreshSessions(selectedPlan.id).catch((refreshError: unknown) => {
          setError(refreshError instanceof Error ? refreshError.message : "Healing sessions could not be loaded.");
        });
      } else {
        setSessions([]);
      }
    }, 0);
    return () => window.clearTimeout(timer);
  }, [refreshSessions, selectedPlan]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (!selectedPlan || selectedPlan.status !== "ACTIVE") {
        setAvailableDates([]);
      } else {
        void refreshAvailability().catch((refreshError: unknown) => {
          setError(refreshError instanceof Error ? refreshError.message : "Available dates could not be loaded.");
        });
      }
    }, 0);
    return () => window.clearTimeout(timer);
  }, [refreshAvailability, selectedPlan]);

  async function savePlan(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlan>(`/admin/healing-plans/customers/${customerId}`, {
        method: "PUT",
        body: JSON.stringify({
          healerId,
          programId,
          monthlyFrequency,
          sessionType,
          startsOn,
          endsOn: endsOn || null,
        }),
      });
      setPlans((current) => [saved, ...current.filter((plan) => plan.id !== saved.id)]);
      if (saved.status === "ACTIVE") {
        await createMonthForPlan(saved.id, yearMonth);
      }
      setNotice("Customer healing plan saved.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Healing plan could not be saved.");
    }
  }

  async function updateFrequency() {
    if (!selectedPlan) return;
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlan>(`/admin/healing-plans/${selectedPlan.id}/frequency`, {
        method: "PATCH",
        body: JSON.stringify({ monthlyFrequency }),
      });
      setPlans((current) => current.map((plan) => plan.id === saved.id ? saved : plan));
      await createMonthForPlan(saved.id, yearMonth);
      setNotice("Customer frequency updated without changing existing sessions.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Frequency could not be updated.");
    }
  }

  async function createPayment() {
    if (!selectedPlan) return;
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlanPayment>(`/admin/healing-plans/${selectedPlan.id}/payments`, {
        method: "POST",
        body: JSON.stringify({
          amount,
          currency,
          paymentMethod,
          paymentReference: paymentReference || null,
        }),
      });
      setPaymentId(saved.id);
      setNotice("Payment record created. Verify it to activate the plan.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Payment could not be recorded.");
    }
  }

  async function verifyPayment() {
    if (!selectedPlan || !paymentId || !transactionReference.trim()) return;
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlan>(`/admin/healing-plans/${selectedPlan.id}/payments/${paymentId}/verify`, {
        method: "POST",
        body: JSON.stringify({ transactionReference: transactionReference.trim() }),
      });
      setPlans((current) => current.map((plan) => plan.id === saved.id ? saved : plan));
      await createMonthForPlan(saved.id, yearMonth);
      setNotice("Payment verified. Healing plan activated.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Payment could not be verified.");
    }
  }

  async function createMonth() {
    if (!selectedPlan) return;
    setError("");
    setNotice("");
    try {
      await createMonthForPlan(selectedPlan.id, yearMonth);
      setNotice("Pending monthly sessions created without duplicates.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Monthly sessions could not be created.");
    }
  }

  async function createMonthForPlan(planId: string, month: string) {
    const nextSessions = await adminRequest<AdminHealingPlanSession[]>(`/admin/healing-plans/${planId}/months`, {
      method: "POST",
      body: JSON.stringify({ yearMonth: month }),
    });
    setSessions((current) => [
      ...current.filter((session) => session.periodMonth.slice(0, 7) !== month),
      ...nextSessions,
    ]);
  }

  async function scheduleSession(session: AdminHealingPlanSession, reschedule: boolean) {
    if (!selectedPlan) return;
    setError("");
    setNotice("");
    try {
      const draft = scheduleDrafts[session.id];
      if (!draft?.date || !draft.time) {
        setError("Choose a date and time for this healing session.");
        return;
      }
      const saved = await adminRequest<AdminHealingPlanSession>(
        `/admin/healing-plans/${selectedPlan.id}/sessions/${session.id}/${reschedule ? "reschedule" : "schedule"}`,
        {
          method: "PATCH",
          body: JSON.stringify({
            scheduledStartAt: dateTimeLocalToIndiaIso(`${draft.date}T${draft.time}`),
          }),
        },
      );
      setSessions((current) => current.map((item) => item.id === saved.id ? saved : item));
      setNotice(reschedule ? "Healing session rescheduled." : "Healing session scheduled.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Healing session could not be scheduled.");
    }
  }

  async function saveAllSessions() {
    if (!selectedPlan) return;
    const targets = monthSessions.filter((session) =>
      ["PENDING", "SCHEDULED", "RESCHEDULED"].includes(session.status)
      && scheduleDrafts[session.id]?.date
      && scheduleDrafts[session.id]?.time
    );
    if (targets.length === 0) {
      setError("Choose a date and time for at least one unscheduled healing session.");
      return;
    }
    setSavingAll(true);
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlanSession[]>(
        `/admin/healing-plans/${selectedPlan.id}/sessions/schedule-all`,
        {
          method: "PATCH",
          body: JSON.stringify({
            sessions: targets.map((session) => {
              const draft = scheduleDrafts[session.id];
              return {
                sessionId: session.id,
                scheduledStartAt: dateTimeLocalToIndiaIso(`${draft.date}T${draft.time}`),
              };
            }),
          }),
        },
      );
      setSessions((current) => {
        const savedById = new Map(saved.map((session) => [session.id, session]));
        return current.map((session) => savedById.get(session.id) ?? session);
      });
      setNotice(`${saved.length} healing sessions saved independently.`);
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Healing sessions could not be saved.");
    } finally {
      setSavingAll(false);
    }
  }

  function updateScheduleDraft(
    sessionId: string,
    field: "date" | "time",
    value: string,
  ) {
    setScheduleDrafts((current) => ({
      ...current,
      [sessionId]: {
        date: current[sessionId]?.date ?? "",
        time: current[sessionId]?.time ?? "",
        [field]: value,
      },
    }));
  }

  async function updateSessionStatus(session: AdminHealingPlanSession, status: "COMPLETED" | "CANCELLED") {
    if (!selectedPlan) return;
    setError("");
    setNotice("");
    try {
      const saved = await adminRequest<AdminHealingPlanSession>(
        `/admin/healing-plans/${selectedPlan.id}/sessions/${session.id}/status`,
        {
          method: "PATCH",
          body: JSON.stringify({ status }),
        },
      );
      setSessions((current) => current.map((item) => item.id === saved.id ? saved : item));
      setNotice(status === "COMPLETED" ? "Healing session completed." : "Healing session cancelled.");
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Session status could not be updated.");
    }
  }

  return (
    <Panel title="Customer-specific healing plans">
      <label className="customer-picker">
        <span>Customer</span>
        <select
          aria-label="Customer"
          value={customerId}
          disabled={customersLoading && customerOptions.length === 0}
          onChange={(event) => setCustomerId(event.target.value)}
        >
          <option value="">Select a customer</option>
          {customerOptions.map((customer) => (
            <option key={customer.id} value={customer.id}>
              {customer.fullName} · {customer.phoneE164}
            </option>
          ))}
        </select>
      </label>
      {customersLoading && <p className="admin-muted">Loading customers...</p>}
      {customerLoadError && <p className="admin-error" role="alert">Customer loading failed: {customerLoadError}</p>}
      {!customersLoading && customerOptions.length === 0 && <p className="admin-error">No customer records are available.</p>}
      {customerId && (
        <>
          <form className="admin-form" onSubmit={savePlan}>
            <label>Active healer
              <select required value={healerId} onChange={(event) => setHealerId(event.target.value)}>
                {healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}
              </select>
            </label>
            <label>Wellness program
              <select required value={programId} onChange={(event) => setProgramId(event.target.value)}>
                {programs.map((program) => <option key={program.id} value={program.id}>{program.slug}</option>)}
              </select>
            </label>
            <label>Monthly healing frequency (positive, customer-specific)
              <input type="number" min={1} required value={monthlyFrequency} onChange={(event) => setMonthlyFrequency(Number(event.target.value))}/>
            </label>
            <label>Session type
              <select value={sessionType} onChange={(event) => setSessionType(event.target.value as typeof sessionType)}>
                <option value="ONLINE">Online</option>
                <option value="DISTANCE">Distance</option>
                <option value="IN_PERSON">In-person</option>
              </select>
            </label>
            <label>Plan starts
              <input type="date" required value={startsOn} onChange={(event) => setStartsOn(event.target.value)}/>
            </label>
            <label>Plan ends (optional; blank means indefinite)
              <input type="date" value={endsOn} onChange={(event) => setEndsOn(event.target.value)}/>
            </label>
            <button className="admin-button primary" type="submit">Save customer plan</button>
            {selectedPlan && <button className="admin-button secondary" type="button" onClick={() => void updateFrequency()}>Update only this customer&apos;s frequency</button>}
          </form>

          {selectedPlan && (
            <>
              <p className="admin-muted">Plan status: <span className={`admin-pill ${statusTone(selectedPlan.status)}`}>{selectedPlan.status.replaceAll("_", " ")}</span></p>
              <form className="admin-form" onSubmit={(event) => { event.preventDefault(); void createPayment(); }}>
                <label>Payment amount<input type="number" min={0.01} step="0.01" required value={amount} onChange={(event) => setAmount(Number(event.target.value))}/></label>
                <label>Currency<input type="text" minLength={3} maxLength={3} required value={currency} onChange={(event) => setCurrency(event.target.value.toUpperCase())}/></label>
                <label>Payment method
                  <select value={paymentMethod} onChange={(event) => setPaymentMethod(event.target.value as typeof paymentMethod)}>
                    <option value="MANUAL">Manual</option>
                    <option value="BANK_TRANSFER">Bank transfer</option>
                    <option value="CASH">Cash</option>
                    <option value="OTHER">Other</option>
                  </select>
                </label>
                <label>Payment reference (optional)<input value={paymentReference} onChange={(event) => setPaymentReference(event.target.value)}/></label>
                <button className="admin-button primary" type="submit">Create pending payment</button>
              </form>
              {paymentId && (
                <form className="admin-form" onSubmit={(event) => { event.preventDefault(); void verifyPayment(); }}>
                  <label>Verified transaction reference<input required value={transactionReference} onChange={(event) => setTransactionReference(event.target.value)}/></label>
                  <button className="admin-button primary" type="submit">Verify payment and activate plan</button>
                </form>
              )}
              {selectedPlan.status === "ACTIVE" && (
                <>
                  <form className="admin-form" onSubmit={(event) => { event.preventDefault(); void createMonth(); }}>
                    <label>Schedule month<input type="month" required value={yearMonth} onChange={(event) => setYearMonth(event.target.value)}/></label>
                    <button className="admin-button primary" type="submit">Create pending monthly sessions</button>
                  </form>
                  <p className="admin-muted">
                    {monthSessions.length} of {selectedPlan.monthlyFrequency} sessions shown for {yearMonth}.
                    Each session has its own date and time.
                  </p>
                  {availableDates.length > 0 && (
                    <p className="admin-muted">
                      Available dates: {availableDates.map((item) => item.availableDate).join(", ")}
                    </p>
                  )}
                  <div className="admin-resource-list">
                    {monthSessions.map((session) => {
                      const draft = scheduleDrafts[session.id] ?? { date: "", time: "" };
                      const availableRow = availableDates.find((item) => item.availableDate === draft.date);
                      const editable = ["PENDING", "SCHEDULED", "RESCHEDULED"].includes(session.status);
                      return (
                        <div className="admin-resource-item healing-plan-session" key={session.id}>
                          <div className="healing-plan-session-heading">
                            <strong>Session {session.slotIndex}</strong>
                            <span className={`admin-pill ${statusTone(session.status)}`}>
                              {session.status === "PENDING" ? "Unscheduled" : session.status.replaceAll("_", " ")}
                            </span>
                          </div>
                          <small>
                            {session.scheduledStartAt
                              ? formatDateTimeInIndia(session.scheduledStartAt)
                              : "Date/time not assigned"}
                          </small>
                          {editable && (
                            <div className="healing-plan-session-fields">
                              <label>Date
                                <input
                                  type="date"
                                  min={dateMin}
                                  max={bounds.end}
                                  value={draft.date}
                                  onChange={(event) => updateScheduleDraft(session.id, "date", event.target.value)}
                                />
                              </label>
                              <label>Time ({APP_TIME_ZONE_LABEL})
                                <input
                                  type="time"
                                  step={900}
                                  value={draft.time}
                                  list={`available-times-${session.id}`}
                                  onChange={(event) => updateScheduleDraft(session.id, "time", event.target.value)}
                                />
                                <datalist id={`available-times-${session.id}`}>
                                  {(availableRow?.timeSlots ?? []).map((time) => <option key={time} value={time}/>)}
                                </datalist>
                              </label>
                              <button
                                className="admin-button primary tiny"
                                type="button"
                                onClick={() => void scheduleSession(session, session.status !== "PENDING")}
                              >
                                {session.status === "PENDING" ? "Schedule session" : "Save changes"}
                              </button>
                            </div>
                          )}
                          {["SCHEDULED", "RESCHEDULED"].includes(session.status) && (
                            <div className="admin-resource-actions">
                              <button className="admin-button primary tiny" type="button" onClick={() => void updateSessionStatus(session, "COMPLETED")}>Complete</button>
                              <button className="admin-button danger tiny" type="button" onClick={() => void updateSessionStatus(session, "CANCELLED")}>Cancel</button>
                            </div>
                          )}
                        </div>
                      );
                    })}
                    {monthSessions.length === 0 && <p className="admin-muted">No monthly sessions yet.</p>}
                  </div>
                  {monthSessions.some((session) => ["PENDING", "SCHEDULED", "RESCHEDULED"].includes(session.status)) && (
                    <button
                      className="admin-button primary"
                      type="button"
                      disabled={savingAll}
                      onClick={() => void saveAllSessions()}
                    >
                      {savingAll ? "Saving all sessions…" : `Save all ${monthSessions.length} sessions`}
                    </button>
                  )}
                </>
              )}
            </>
          )}
          {notice && <p className="admin-notice" role="status">{notice}</p>}
          {error && <p className="admin-error" role="alert">{error}</p>}
        </>
      )}
    </Panel>
  );
}

function CasesPanel({ customers, healers, programs }: {
  customers: AdminCustomer[];
  healers: AdminHealer[];
  programs: AdminProgram[];
}) {
  type CaseItem = Record<string, unknown>;
  const [cases, setCases] = useState<CaseItem[]>([]);
  const [totals, setTotals] = useState<Record<string, number>>({});
  const [categories, setCategories] = useState<WellnessCategory[]>([]);
  const [subcategories, setSubcategories] = useState<WellnessSubcategory[]>([]);
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [selectedId, setSelectedId] = useState("");
  const [detail, setDetail] = useState<CaseItem | null>(null);
  const [tab, setTab] = useState("Overview");
  const [createOpen, setCreateOpen] = useState(false);
  const [error, setError] = useState("");
  const [draft, setDraft] = useState({
    title: "", customerId: "", categoryId: "", subcategoryId: "", programId: "",
    description: "", primaryConcern: "", goals: "", background: "",
    format: "DISTANCE", language: "English", instructions: "", notes: "",
    startDate: todayInIndia(), priority: "NORMAL", status: "DRAFT", healerId: "",
  });

  async function load() {
    try {
      const params = new URLSearchParams();
      if (search) params.set("search", search);
      if (status) params.set("status", status);
      if (customerId) params.set("customerId", customerId);
      const response = await adminRequest<{ totals: Record<string, number>; cases: CaseItem[] }>(`/admin/cases?${params}`);
      setCases(response.cases);
      setTotals(response.totals);
      setError("");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load cases.");
    }
  }

  async function openCase(id: string) {
    setSelectedId(id);
    try {
      const loaded = await adminRequest<CaseItem>(`/admin/cases/${id}`);
      setDetail(loaded);
      setError("");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load case.");
    }
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      adminRequest<{ totals: Record<string, number>; cases: CaseItem[] }>("/admin/cases"),
      adminRequest<WellnessCategory[]>("/admin/wellness/categories"),
      adminRequest<WellnessSubcategory[]>("/admin/wellness/subcategories"),
    ]).then(([caseData, cats, subs]) => {
      if (!active) return;
      setCases(caseData.cases);
      setTotals(caseData.totals);
      setCategories(cats);
      setSubcategories(subs);
    }).catch((e) => {
      if (active) setError(e instanceof Error ? e.message : "Could not load cases.");
    });
    return () => { active = false; };
  }, []);

  async function createCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    try {
      const created = await adminRequest<CaseItem>("/admin/cases", {
        method: "POST",
        body: JSON.stringify({
          customerId: draft.customerId,
          title: draft.title,
          wellnessCategoryId: draft.categoryId || null,
          wellnessSubcategoryId: draft.subcategoryId || null,
          programId: draft.programId || null,
          description: draft.description,
          primaryWellnessConcern: draft.primaryConcern,
          customerGoals: draft.goals,
          backgroundInformation: draft.background,
          preferredSessionFormat: draft.format,
          preferredLanguage: draft.language,
          specialInstructions: draft.instructions,
          additionalNotes: draft.notes,
          startDate: draft.startDate,
          priority: draft.priority,
          status: draft.status,
          healerId: draft.healerId || null,
        }),
      });
      setCreateOpen(false);
      await load();
      await openCase(String(created.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not create case.");
    }
  }

  async function updateStatus(nextStatus: string) {
    if (!selectedId) return;
    await adminRequest(`/admin/cases/${selectedId}/status`, {
      method: "PATCH",
      body: JSON.stringify({ status: nextStatus, reason: "Status changed from case workspace" }),
    });
    await load();
    await openCase(selectedId);
  }

  async function addProgress(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId) return;
    const form = event.currentTarget;
    const data = new FormData(form);
    await adminRequest(`/admin/cases/${selectedId}/progress`, {
      method: "POST",
      body: JSON.stringify({
        content: String(data.get("content") || ""),
        noteType: String(data.get("noteType") || "PROGRESS"),
        sharedWithCustomer: data.get("shared") === "on",
        sessionObservation: data.get("observation") === "on",
      }),
    });
    await openCase(selectedId);
    form.reset();
  }

  const filteredSubcategories = subcategories.filter((item) => item.categoryId === draft.categoryId);
  return <Panel title="Premium case / episode management">
    {error && <p className="admin-error" role="alert">{error}</p>}
    <div className="admin-stat-grid case-stat-grid">
      {[
        ["total", "Total cases"], ["active", "Active"], ["pending", "Pending review"],
        ["on_hold", "On hold"], ["completed", "Completed"], ["cancelled", "Cancelled"],
      ].map(([key, label]) => <div className="admin-stat-card" key={key}><span className="stat-top">{label}</span><strong className="stat-value">{totals[key] ?? 0}</strong></div>)}
    </div>
    <div className="customer-module-toolbar">
      <div className="toolbar-search"><Search size={14}/><input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search Customer, Customer ID or Case ID"/></div>
      <select className="admin-select" value={status} onChange={(e) => { setStatus(e.target.value); }}><option value="">All statuses</option>{["DRAFT","PENDING_REVIEW","ACTIVE","ON_HOLD","COMPLETED","CANCELLED"].map((item) => <option key={item}>{item}</option>)}</select>
      <select className="admin-select" value={customerId} onChange={(e) => setCustomerId(e.target.value)}><option value="">All customers</option>{customers.map((item) => <option key={item.id} value={item.id}>{item.fullName}</option>)}</select>
      <button className="admin-button secondary" onClick={() => void load()}>Apply filters</button>
      <button className="admin-button primary" onClick={() => setCreateOpen((value) => !value)}><Plus size={14}/> Create New Case / Episode</button>
    </div>
    {createOpen && <form className="admin-form premium-case-form" onSubmit={createCase}>
      <div className="admin-form-row"><label>Customer *<select required value={draft.customerId} onChange={(e) => setDraft({...draft, customerId: e.target.value})}><option value="">Select customer</option>{customers.map((item) => <option key={item.id} value={item.id}>{item.fullName} · {item.phoneE164}</option>)}</select></label><label>Case title *<input required maxLength={200} value={draft.title} onChange={(e) => setDraft({...draft, title: e.target.value})}/></label></div>
      <div className="admin-form-row"><label>Category<select value={draft.categoryId} onChange={(e) => setDraft({...draft, categoryId: e.target.value, subcategoryId: ""})}><option value="">Select category</option>{categories.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label><label>Subcategory<select value={draft.subcategoryId} onChange={(e) => setDraft({...draft, subcategoryId: e.target.value})}><option value="">Select subcategory</option>{filteredSubcategories.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label></div>
      <div className="admin-form-row"><label>Program<select value={draft.programId} onChange={(e) => setDraft({...draft, programId: e.target.value})}><option value="">Select program</option>{programs.map((item) => <option key={item.id} value={item.id}>{item.slug}</option>)}</select></label><label>Assigned healer<select value={draft.healerId} onChange={(e) => setDraft({...draft, healerId: e.target.value})}><option value="">Not assigned</option>{healers.map((item) => <option key={item.id} value={item.id}>{item.displayName}</option>)}</select></label></div>
      <div className="admin-form-row"><label>Start date<input type="date" value={draft.startDate} onChange={(e) => setDraft({...draft, startDate: e.target.value})}/></label><label>Priority<select value={draft.priority} onChange={(e) => setDraft({...draft, priority: e.target.value})}><option>NORMAL</option><option>HIGH</option><option>URGENT</option></select></label><label>Status<select value={draft.status} onChange={(e) => setDraft({...draft, status: e.target.value})}><option>DRAFT</option><option>PENDING_REVIEW</option><option>ACTIVE</option><option>ON_HOLD</option></select></label></div>
      <div className="admin-form-row"><label>Preferred session format<select value={draft.format} onChange={(e) => setDraft({...draft, format: e.target.value})}><option>DISTANCE</option><option>IN_PERSON</option></select></label><label>Preferred language<select value={draft.language} onChange={(e) => setDraft({...draft, language: e.target.value})}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label></div>
      <label>Primary wellness concern<textarea value={draft.primaryConcern} onChange={(e) => setDraft({...draft, primaryConcern: e.target.value})}/></label>
      <label>Customer goals and expectations<textarea value={draft.goals} onChange={(e) => setDraft({...draft, goals: e.target.value})}/></label>
      <label>Customer-provided background information<textarea value={draft.background} onChange={(e) => setDraft({...draft, background: e.target.value})}/></label>
      <label>Special instructions<textarea value={draft.instructions} onChange={(e) => setDraft({...draft, instructions: e.target.value})}/></label>
      <label>Additional notes<textarea value={draft.notes} onChange={(e) => setDraft({...draft, notes: e.target.value})}/></label>
      <div className="admin-toolbar"><button className="admin-button primary" type="submit">Create case</button><button className="admin-button secondary" type="button" onClick={() => setCreateOpen(false)}>Cancel</button></div>
    </form>}
    <div className="customer-module-layout case-module-layout">
      <div className="customer-list">
        {cases.map((item) => <button key={String(item.id)} className={selectedId === String(item.id) ? "customer-list-row active" : "customer-list-row"} onClick={() => void openCase(String(item.id))}>
          <span><strong>{String(item.title || item.caseRef)}</strong><small>{String(item.customerName)} · {String(item.category || "No category")}</small><small className="mono">{String(item.caseRef)}</small></span><span className={`admin-pill ${item.status === "ACTIVE" ? "green" : item.status === "ON_HOLD" ? "amber" : item.status === "CANCELLED" ? "rose" : "blue"}`}>{String(item.status).replaceAll("_"," ")}</span>
        </button>)}
        {cases.length === 0 && <p className="admin-muted">No matching cases.</p>}
      </div>
      <div className="customer-detail">
        {!detail && <div className="customer-empty"><HeartPulse size={28}/><strong>Select a case</strong><small>View independent case records and timeline.</small></div>}
        {detail && <>
          <div className="customer-profile-header"><div><strong>{String(detail.title)}</strong><small className="mono">{String(detail.caseRef)} · {String(detail.customerName)}</small></div><div className="row-actions"><select className="admin-select" value={String(detail.status)} onChange={(e) => void updateStatus(e.target.value)}>{["DRAFT","PENDING_REVIEW","ACTIVE","ON_HOLD","COMPLETED","CANCELLED"].map((item) => <option key={item}>{item}</option>)}</select></div></div>
          <div className="profile-tabs">{["Overview","Bookings","Sessions","Healers","Progress Notes","Documents","Billing","Timeline"].map((name) => <button key={name} className={tab === name ? "active" : ""} onClick={() => setTab(name)}>{name}</button>)}</div>
          <div className="profile-tab-content">
            {tab === "Overview" && <div className="profile-info-grid">
              <div className="info-field"><small>Customer</small><strong>{String(detail.customerName)}</strong></div><div className="info-field"><small>Category</small><strong>{String(detail.category || "—")}</strong></div><div className="info-field"><small>Subcategory</small><strong>{String(detail.subcategory || "—")}</strong></div><div className="info-field"><small>Program</small><strong>{String(detail.program || "—")}</strong></div><div className="info-field"><small>Assigned healer</small><strong>{String(detail.healerName || "Not assigned")}</strong></div><div className="info-field"><small>Start date</small><strong>{detail.startDate ? displayDate(String(detail.startDate)) : "—"}</strong></div><div className="info-field"><small>Priority</small><strong>{String(detail.priority)}</strong></div><div className="info-field"><small>Preferred format / language</small><strong>{String(detail.preferredSessionFormat)} · {String(detail.preferredLanguage)}</strong></div>
              <div className="info-field"><small>Primary wellness concern</small><strong>{String(detail.primaryConcern || "—")}</strong></div><div className="info-field"><small>Goals and expectations</small><strong>{String(detail.customerGoals || "—")}</strong></div><div className="info-field"><small>Background information</small><strong>{String(detail.backgroundInformation || "—")}</strong></div><div className="info-field"><small>Special instructions</small><strong>{String(detail.specialInstructions || "—")}</strong></div>
            </div>}
            {tab === "Progress Notes" && <>
              <form className="admin-form" onSubmit={addProgress}><label>Note type<select name="noteType"><option value="PROGRESS">Progress update</option><option value="OBSERVATION">Session observation</option><option value="CUSTOMER_FEEDBACK">Customer feedback</option></select></label><label>Content<textarea required name="content" maxLength={10000}/></label><label className="consent-check"><input type="checkbox" name="shared"/> Share explicitly with customer</label><label className="consent-check"><input type="checkbox" name="observation"/> Session observation</label><button className="admin-button primary" type="submit">Add progress note</button></form>
              <div className="case-notes-list">{((detail.notes as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <article key={String(item.id)}><div><strong>{String(item.noteType)}</strong><small>{item.createdAt ? displayDate(String(item.createdAt)) : ""}</small></div><p>{String(item.content)}</p><small>{item.sharedWithCustomer ? "Shared with customer" : "Internal healer note"}</small></article>)}</div>
            </>}
            {tab === "Bookings" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>STATUS</th><th>SCHEDULED</th></tr></thead><tbody>{((detail.bookings as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.status)}</td><td>{item.scheduledStartAt ? displayDate(String(item.scheduledStartAt)) : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Sessions" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>BOOKING</th><th>STATUS</th><th>ACTUAL START</th><th>DURATION</th></tr></thead><tbody>{((detail.sessions as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.status)}</td><td>{item.actualStartAt ? displayDate(String(item.actualStartAt)) : "—"}</td><td>{item.durationMinutes ? `${item.durationMinutes} min` : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Healers" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>HEALER</th><th>ASSIGNED</th><th>UNASSIGNED</th><th>REASON</th></tr></thead><tbody>{((detail.assignmentHistory as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td>{String(item.healerName)}</td><td>{item.assignedAt ? displayDate(String(item.assignedAt)) : "—"}</td><td>{item.unassignedAt ? displayDate(String(item.unassignedAt)) : "Current"}</td><td>{String(item.reason || "—")}</td></tr>)}</tbody></table></div>}
            {tab === "Documents" && <div className="document-list">{((detail.documents as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <div className="document-row" key={String(item.id)}><FileText size={15}/><span><strong>{String(item.fileName)}</strong><small>{item.sharedWithCustomer ? "Shared with customer" : "Internal document"}</small></span><button className="admin-text-btn" onClick={() => void adminDownload(`/admin/documents/${String(item.id)}`, String(item.fileName))}>View</button></div>)}</div>}
            {tab === "Billing" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>AMOUNT</th><th>METHOD</th><th>STATUS</th><th>PAID</th></tr></thead><tbody>{((detail.payments as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.paymentReference || "—")}</td><td>{String(item.currency)} {Number(item.amount).toFixed(2)}</td><td>{String(item.paymentMethod)}</td><td>{String(item.status)}</td><td>{item.paidAt ? displayDate(String(item.paidAt)) : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Timeline" && <div className="case-timeline">{((detail.timeline as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <article key={String(item.id)}><i/><div><strong>{String(item.title)}</strong><p>{String(item.description || "")}</p><small>{item.eventAt ? displayDate(String(item.eventAt)) : ""}</small></div></article>)}</div>}
          </div>
        </>}
      </div>
    </div>
  </Panel>;
}

function Customers({ items, healers, programs }: {
  items: AdminCustomer[];
  healers: AdminHealer[];
  programs: AdminProgram[];
}) {
  const [search, setSearch] = useState("");
  const [selectedId, setSelectedId] = useState("");
  const [detail, setDetail] = useState<CustomerProfileDetail | null>(null);
  const [tab, setTab] = useState("Profile");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [editing, setEditing] = useState(false);
  const [profileSection, setProfileSection] = useState("Personal");
  const [consentDraft, setConsentDraft] = useState({
    privacyService: true, termsService: true, whatsappService: false, smsService: false, emailService: false,
  });
  const [profileForm, setProfileForm] = useState({
    fullName: "", phoneE164: "", email: "", addressLine: "", city: "", country: "", postalCode: "",
    state: "", area: "", preferredName: "", dateOfBirth: "", gender: "", profilePhotoUrl: "",
    alternateMobileE164: "", whatsappE164: "", preferredContactMethod: "PHONE",
    preferredLanguage: "English", preferredSessionFormat: "DISTANCE",
    preferredCommunicationTime: "MORNING", preferredCommunicationChannel: "PHONE",
    communicationInstructions: "", emergencyContactName: "", emergencyRelationship: "",
    emergencyMobileE164: "", emergencyAlternateMobileE164: "",
    customerStatus: "ACTIVE", verificationStatus: "PENDING", consents: [] as Array<Record<string, unknown>>,
  });
  const [note, setNote] = useState("");
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [documentFile, setDocumentFile] = useState<File | null>(null);
  const [createCaseOpen, setCreateCaseOpen] = useState(false);
  const [caseDetail, setCaseDetail] = useState<Record<string, unknown> | null>(null);
  const [caseStatusFilter, setCaseStatusFilter] = useState("");
  const [categories, setCategories] = useState<WellnessCategory[]>([]);
  const [subcategories, setSubcategories] = useState<WellnessSubcategory[]>([]);
  const [caseDraft, setCaseDraft] = useState({
    title: "", categoryId: "", subcategoryId: "", programId: "", healerId: "",
    priority: "NORMAL", status: "DRAFT", startDate: todayInIndia(),
    format: "DISTANCE", language: "English", description: "",
    primaryConcern: "", goals: "", background: "", instructions: "", notes: "",
  });

  const filtered = useMemo(() => {
    const term = search.trim().toLocaleLowerCase();
    if (!term) return items;
    return items.filter((item) =>
      item.fullName.toLocaleLowerCase().includes(term)
      || item.phoneE164.includes(term)
      || item.id.toLocaleLowerCase().includes(term));
  }, [items, search]);

  function openCaseStatus(status: string) {
    setCaseEpisodeId("");
    setCaseDetail(null);
    setCaseStatusFilter(status);
    setTab("Cases");
  }

  function matchesCaseStatus(status: string) {
    if (!caseStatusFilter) return true;
    if (caseStatusFilter === "PENDING") {
      return status === "DRAFT" || status === "PENDING_REVIEW";
    }
    return status === caseStatusFilter;
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      adminRequest<WellnessCategory[]>("/admin/wellness/categories"),
      adminRequest<WellnessSubcategory[]>("/admin/wellness/subcategories"),
    ]).then(([cats, subs]) => {
      if (!active) return;
      setCategories(cats);
      setSubcategories(subs);
    }).catch((e) => {
      if (active) setError(e instanceof Error ? e.message : "Could not load wellness case options.");
    });
    return () => { active = false; };
  }, []);

  async function openCustomer(customerId: string) {
    setSelectedId(customerId);
    setCaseEpisodeId("");
    setCaseDetail(null);
    setCreateCaseOpen(false);
    setCaseStatusFilter("");
    setLoading(true);
    setError("");
    try {
      const loaded = await adminRequest<CustomerProfileDetail>(`/admin/customers/${customerId}`);
      setDetail(loaded);
      setProfileForm({
        fullName: loaded.profile.fullName,
        phoneE164: loaded.profile.phoneE164,
        email: loaded.profile.email || "",
        addressLine: loaded.profile.addressLine || "",
        city: loaded.profile.city || "",
        country: loaded.profile.country || "",
        postalCode: loaded.profile.postalCode || "",
        state: loaded.profile.state || "",
        area: loaded.profile.area || "",
        preferredName: loaded.profile.preferredName || "",
        dateOfBirth: loaded.profile.dateOfBirth || "",
        gender: loaded.profile.gender || "",
        profilePhotoUrl: loaded.profile.profilePhotoUrl || "",
        alternateMobileE164: loaded.profile.alternateMobileE164 || "",
        whatsappE164: loaded.profile.whatsappE164 || "",
        preferredContactMethod: loaded.profile.preferredContactMethod || "PHONE",
        preferredLanguage: loaded.profile.preferredLanguage || "English",
        preferredSessionFormat: loaded.profile.preferredSessionFormat || "DISTANCE",
        preferredCommunicationTime: loaded.profile.preferredCommunicationTime || "MORNING",
        preferredCommunicationChannel: loaded.profile.preferredCommunicationChannel || "PHONE",
        communicationInstructions: loaded.profile.communicationInstructions || "",
        emergencyContactName: loaded.profile.emergencyContactName || "",
        emergencyRelationship: loaded.profile.emergencyRelationship || "",
        emergencyMobileE164: loaded.profile.emergencyMobileE164 || "",
        emergencyAlternateMobileE164: loaded.profile.emergencyAlternateMobileE164 || "",
        customerStatus: loaded.profile.customerStatus || "ACTIVE",
        verificationStatus: loaded.profile.verificationStatus || "PENDING",
        consents: loaded.consents,
      });
      setTab("Profile");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load customer.");
    } finally {
      setLoading(false);
    }
  }

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId) return;
    try {
      const consents = [
        { consentPurpose: "SERVICE", channel: "PRIVACY_POLICY", accepted: consentDraft.privacyService, consentVersion: "1.0" },
        { consentPurpose: "SERVICE", channel: "TERMS", accepted: consentDraft.termsService, consentVersion: "1.0" },
        { consentPurpose: "SERVICE", channel: "WHATSAPP", accepted: consentDraft.whatsappService, consentVersion: "1.0" },
        { consentPurpose: "PROMOTIONAL", channel: "WHATSAPP", accepted: consentDraft.whatsappService, consentVersion: "1.0" },
        { consentPurpose: "SERVICE", channel: "SMS", accepted: consentDraft.smsService, consentVersion: "1.0" },
        { consentPurpose: "PROMOTIONAL", channel: "SMS", accepted: consentDraft.smsService, consentVersion: "1.0" },
        { consentPurpose: "SERVICE", channel: "EMAIL", accepted: consentDraft.emailService, consentVersion: "1.0" },
        { consentPurpose: "PROMOTIONAL", channel: "EMAIL", accepted: consentDraft.emailService, consentVersion: "1.0" },
      ];
      const saved = await adminRequest<CustomerProfileDetail>(`/admin/customers/${selectedId}`, {
        method: "PUT",
        body: JSON.stringify({ ...profileForm, consents }),
      });
      setDetail(saved);
      setEditing(false);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not update customer.");
    }
  }

  async function startCase() {
    if (!selectedId) return;
    setTab("Cases");
    setCreateCaseOpen(true);
  }

  async function openCase(caseId: string) {
    setCaseEpisodeId(caseId);
    try {
      const loaded = await adminRequest<Record<string, unknown>>(`/admin/cases/${caseId}`);
      setCaseDetail(loaded);
      setError("");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load case details.");
    }
  }

  async function createCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId) return;
    try {
      const created = await adminRequest<Record<string, unknown>>("/admin/cases", {
        method: "POST",
        body: JSON.stringify({
          customerId: selectedId,
          title: caseDraft.title,
          wellnessCategoryId: caseDraft.categoryId || null,
          wellnessSubcategoryId: caseDraft.subcategoryId || null,
          programId: caseDraft.programId || null,
          healerId: caseDraft.healerId || null,
          priority: caseDraft.priority,
          status: caseDraft.status,
          startDate: caseDraft.startDate,
          preferredSessionFormat: caseDraft.format,
          preferredLanguage: caseDraft.language,
          description: caseDraft.description,
          primaryWellnessConcern: caseDraft.primaryConcern,
          customerGoals: caseDraft.goals,
          backgroundInformation: caseDraft.background,
          specialInstructions: caseDraft.instructions,
          additionalNotes: caseDraft.notes,
        }),
      });
      setCreateCaseOpen(false);
      await openCustomer(selectedId);
      setTab("Cases");
      await openCase(String(created.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not create case.");
    }
  }

  async function addNote(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!caseEpisodeId || !note.trim()) return;
    try {
      await adminRequest(`/admin/cases/${caseEpisodeId}/notes`, {
        method: "POST",
        body: JSON.stringify({ noteType: "PROGRESS", content: note }),
      });
      setNote("");
      await openCustomer(selectedId);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not add note.");
    }
  }

  async function uploadDocument(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || !documentFile) return;
    const form = new FormData();
    form.append("file", documentFile);
    const query = caseEpisodeId ? `?caseEpisodeId=${encodeURIComponent(caseEpisodeId)}` : "";
    try {
      await adminRequest(`/admin/customers/${selectedId}/documents${query}`, { method: "POST", body: form });
      setDocumentFile(null);
      await openCustomer(selectedId);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not upload document.");
    }
  }

  const tabs = ["Profile", "Cases", "Bookings", "Sessions", "Healers", "Payments", "Notes", "Documents"];
  return <Panel title="Customer records">
    <div className="customer-module-toolbar">
      <div className="toolbar-search"><Search size={14}/><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search name, mobile or Customer ID"/></div>
      {selectedId && <button className="admin-button primary" onClick={() => void startCase()}><Plus size={14}/> Start New Case / Episode</button>}
    </div>
    {error && <p className="admin-error" role="alert">{error}</p>}
    <div className="customer-module-layout">
      <div className="customer-list">
        {filtered.map((item) => <button key={item.id} className={selectedId === item.id ? "customer-list-row active" : "customer-list-row"} onClick={() => void openCustomer(item.id)}>
          <span className="person-avatar">{item.fullName.split(" ").map((part) => part[0]).join("").slice(0, 2).toUpperCase()}</span>
          <span><strong>{item.fullName}</strong><small>{item.phoneE164}</small><small className="mono">{item.id}</small></span>
          <ChevronRight size={14}/>
        </button>)}
        {filtered.length === 0 && <p className="admin-muted">No matching customers.</p>}
      </div>
      <div className="customer-detail">
        {!detail && <div className="customer-empty"><Users size={28}/><strong>Select a customer</strong><small>View profile and complete case history.</small></div>}
        {loading && <p className="admin-muted">Loading customer profile...</p>}
        {detail && <>
          <div className="customer-profile-header">
            <div className="table-person"><span className="person-avatar large-person-avatar">{detail.profile.fullName.split(" ").map((part) => part[0]).join("").slice(0, 2).toUpperCase()}</span><span><strong>{detail.profile.fullName}</strong><small>{detail.profile.phoneE164}</small><small className="mono">Customer ID: {detail.profile.id}</small></span></div>
            <button className="admin-button secondary" onClick={() => setEditing((value) => !value)}><Pencil size={13}/> Edit profile</button>
          </div>
          <div className="profile-tabs">{tabs.map((name) => <button key={name} className={tab === name ? "active" : ""} onClick={() => setTab(name)}>{name}</button>)}</div>
          <div className="profile-tab-content">
            {tab === "Profile" && <>
              <div className="premium-profile-tabs">
                {["Personal","Contact","Address","Wellness","Emergency","Consent","Account"].map((section) =>
                  <button type="button" key={section} className={profileSection === section ? "active" : ""} onClick={() => setProfileSection(section)}>{section}</button>)}
              </div>
              {editing ? <form className="admin-form premium-profile-form" onSubmit={saveProfile}>
                {profileSection === "Personal" && <>
                  <div className="profile-section-heading"><div><h3>Personal information</h3><p>Core identity and profile details.</p></div><span className="required-note">* Required</span></div>
                  <div className="admin-form-row"><label><span>Full name <b>*</b></span><input required maxLength={160} value={profileForm.fullName} onChange={(event) => setProfileForm({...profileForm, fullName: event.target.value})}/></label><label>Preferred name<input maxLength={160} value={profileForm.preferredName} onChange={(event) => setProfileForm({...profileForm, preferredName: event.target.value})}/></label></div>
                  <div className="admin-form-row"><label>Date of birth<input type="date" max={todayInIndia()} value={profileForm.dateOfBirth} onChange={(event) => setProfileForm({...profileForm, dateOfBirth: event.target.value})}/></label><label>Gender<select value={profileForm.gender} onChange={(event) => setProfileForm({...profileForm, gender: event.target.value})}><option value="">Prefer not to say</option><option>Female</option><option>Male</option><option>Non-binary</option><option>Other</option></select></label></div>
                  <label>Profile photo URL<input type="url" maxLength={1000} value={profileForm.profilePhotoUrl} onChange={(event) => setProfileForm({...profileForm, profilePhotoUrl: event.target.value})} placeholder="https://"/></label>
                </>}
                {profileSection === "Contact" && <>
                  <div className="profile-section-heading"><div><h3>Contact information</h3><p>Validated mobile numbers and preferred contact channel.</p></div><span className="required-note">* Required</span></div>
                  <div className="admin-form-row"><label><span>Mobile number <b>*</b></span><input required maxLength={20} value={profileForm.phoneE164} onChange={(event) => setProfileForm({...profileForm, phoneE164: event.target.value})} placeholder="+919..." /></label><label>Alternate mobile<input maxLength={20} value={profileForm.alternateMobileE164} onChange={(event) => setProfileForm({...profileForm, alternateMobileE164: event.target.value})}/></label></div>
                  <div className="admin-form-row"><label>Email address<input type="email" maxLength={254} value={profileForm.email} onChange={(event) => setProfileForm({...profileForm, email: event.target.value})}/></label><label>WhatsApp number<input maxLength={20} value={profileForm.whatsappE164} onChange={(event) => setProfileForm({...profileForm, whatsappE164: event.target.value})}/></label></div>
                  <label>Preferred contact method<select value={profileForm.preferredContactMethod} onChange={(event) => setProfileForm({...profileForm, preferredContactMethod: event.target.value})}><option>WHATSAPP</option><option>SMS</option><option>EMAIL</option><option>PHONE</option></select></label>
                </>}
                {profileSection === "Address" && <>
                  <div className="profile-section-heading"><div><h3>Address information</h3><p>All address fields are optional.</p></div></div>
                  <div className="admin-form-row"><label>Country<input maxLength={120} value={profileForm.country} onChange={(event) => setProfileForm({...profileForm, country: event.target.value})}/></label><label>State<input maxLength={120} value={profileForm.state} onChange={(event) => setProfileForm({...profileForm, state: event.target.value})}/></label></div>
                  <div className="admin-form-row"><label>City<input maxLength={120} value={profileForm.city} onChange={(event) => setProfileForm({...profileForm, city: event.target.value})}/></label><label>Area / Locality<input maxLength={160} value={profileForm.area} onChange={(event) => setProfileForm({...profileForm, area: event.target.value})}/></label></div>
                  <div className="admin-form-row"><label>Postal code<input maxLength={24} value={profileForm.postalCode} onChange={(event) => setProfileForm({...profileForm, postalCode: event.target.value})}/></label><label>Full address<input maxLength={300} value={profileForm.addressLine} onChange={(event) => setProfileForm({...profileForm, addressLine: event.target.value})}/></label></div>
                </>}
                {profileSection === "Wellness" && <>
                  <div className="profile-section-heading"><div><h3>Wellness preferences</h3><p>Communication and session preferences.</p></div></div>
                  <div className="admin-form-row"><label>Preferred language<select value={profileForm.preferredLanguage} onChange={(event) => setProfileForm({...profileForm, preferredLanguage: event.target.value})}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label><label>Session format<select value={profileForm.preferredSessionFormat} onChange={(event) => setProfileForm({...profileForm, preferredSessionFormat: event.target.value})}><option>DISTANCE</option><option>IN_PERSON</option></select></label></div>
                  <div className="admin-form-row"><label>Communication time<select value={profileForm.preferredCommunicationTime} onChange={(event) => setProfileForm({...profileForm, preferredCommunicationTime: event.target.value})}><option>MORNING</option><option>AFTERNOON</option><option>EVENING</option></select></label><label>Communication channel<select value={profileForm.preferredCommunicationChannel} onChange={(event) => setProfileForm({...profileForm, preferredCommunicationChannel: event.target.value})}><option>WHATSAPP</option><option>SMS</option><option>EMAIL</option><option>PHONE</option></select></label></div>
                  <label>Special communication instructions<textarea maxLength={1000} value={profileForm.communicationInstructions} onChange={(event) => setProfileForm({...profileForm, communicationInstructions: event.target.value})}/></label>
                </>}
                {profileSection === "Emergency" && <>
                  <div className="profile-section-heading"><div><h3>Emergency contact</h3><p>Optional safety information.</p></div></div>
                  <div className="admin-form-row"><label>Contact person name<input maxLength={160} value={profileForm.emergencyContactName} onChange={(event) => setProfileForm({...profileForm, emergencyContactName: event.target.value})}/></label><label>Relationship<input maxLength={80} value={profileForm.emergencyRelationship} onChange={(event) => setProfileForm({...profileForm, emergencyRelationship: event.target.value})}/></label></div>
                  <div className="admin-form-row"><label>Emergency mobile<input maxLength={20} value={profileForm.emergencyMobileE164} onChange={(event) => setProfileForm({...profileForm, emergencyMobileE164: event.target.value})}/></label><label>Alternate contact number<input maxLength={20} value={profileForm.emergencyAlternateMobileE164} onChange={(event) => setProfileForm({...profileForm, emergencyAlternateMobileE164: event.target.value})}/></label></div>
                </>}
                {profileSection === "Consent" && <>
                  <div className="profile-section-heading"><div><h3>Consent & privacy</h3><p>Consent is recorded separately for service and promotional communications.</p></div></div>
                  <label className="consent-check"><input type="checkbox" checked={consentDraft.privacyService} onChange={(event) => setConsentDraft({...consentDraft, privacyService: event.target.checked})}/> Privacy Policy acceptance</label>
                  <label className="consent-check"><input type="checkbox" checked={consentDraft.termsService} onChange={(event) => setConsentDraft({...consentDraft, termsService: event.target.checked})}/> Terms & Conditions acceptance</label>
                  <label className="consent-check"><input type="checkbox" checked={consentDraft.whatsappService} onChange={(event) => setConsentDraft({...consentDraft, whatsappService: event.target.checked})}/> WhatsApp communication consent</label>
                  <label className="consent-check"><input type="checkbox" checked={consentDraft.smsService} onChange={(event) => setConsentDraft({...consentDraft, smsService: event.target.checked})}/> SMS communication consent</label>
                  <label className="consent-check"><input type="checkbox" checked={consentDraft.emailService} onChange={(event) => setConsentDraft({...consentDraft, emailService: event.target.checked})}/> Email communication consent</label>
                </>}
                {profileSection === "Account" && <>
                  <div className="profile-section-heading"><div><h3>Account information</h3><p>Administrative master-record details.</p></div></div>
                  <div className="admin-form-row"><label>Customer status<select value={profileForm.customerStatus} onChange={(event) => setProfileForm({...profileForm, customerStatus: event.target.value})}><option>ACTIVE</option><option>INACTIVE</option></select></label><label>Verification status<select value={profileForm.verificationStatus} onChange={(event) => setProfileForm({...profileForm, verificationStatus: event.target.value})}><option>PENDING</option><option>VERIFIED</option><option>UNVERIFIED</option></select></label></div>
                  <div className="profile-info-grid"><div className="info-field"><small>Registration date</small><strong>{displayDate(detail.profile.createdAt)}</strong></div><div className="info-field"><small>Last updated</small><strong>{displayDate(detail.profile.updatedAt)}</strong></div><div className="info-field"><small>Last login</small><strong>{detail.profile.lastLoginAt ? displayDate(detail.profile.lastLoginAt) : "Never"}</strong></div><div className="info-field"><small>Registration source</small><strong>{detail.profile.registrationSource || "WEBSITE"}</strong></div></div>
                </>}
                <div className="admin-toolbar"><button className="admin-button primary" type="submit">Save changes</button><button className="admin-button secondary" type="button" onClick={() => setEditing(false)}>Cancel</button></div>
              </form>
              : <div>
                <div className="premium-profile-view">
                  {profileSection === "Personal" && <div className="profile-info-grid"><div className="info-field"><small>Customer ID</small><strong className="mono">{detail.profile.id}</strong></div><div className="info-field"><small>Full name</small><strong>{detail.profile.fullName}</strong></div><div className="info-field"><small>Preferred name</small><strong>{detail.profile.preferredName || "—"}</strong></div><div className="info-field"><small>Date of birth</small><strong>{detail.profile.dateOfBirth || "—"} {detail.profile.age != null && `(${detail.profile.age} years)`}</strong></div><div className="info-field"><small>Gender</small><strong>{detail.profile.gender || "—"}</strong></div><div className="info-field"><small>Profile photo</small><strong>{detail.profile.profilePhotoUrl || "—"}</strong></div></div>}
                  {profileSection === "Contact" && <div className="profile-info-grid"><div className="info-field"><small>Mobile</small><strong>{detail.profile.phoneE164}</strong></div><div className="info-field"><small>Alternate mobile</small><strong>{detail.profile.alternateMobileE164 || "—"}</strong></div><div className="info-field"><small>Email</small><strong>{detail.profile.email || "—"}</strong></div><div className="info-field"><small>WhatsApp</small><strong>{detail.profile.whatsappE164 || "—"}</strong></div><div className="info-field"><small>Preferred method</small><strong>{detail.profile.preferredContactMethod || "—"}</strong></div></div>}
                  {profileSection === "Address" && <div className="profile-info-grid"><div className="info-field"><small>Country</small><strong>{detail.profile.country || "—"}</strong></div><div className="info-field"><small>State</small><strong>{detail.profile.state || "—"}</strong></div><div className="info-field"><small>City</small><strong>{detail.profile.city || "—"}</strong></div><div className="info-field"><small>Area / Locality</small><strong>{detail.profile.area || "—"}</strong></div><div className="info-field"><small>Postal code</small><strong>{detail.profile.postalCode || "—"}</strong></div><div className="info-field"><small>Full address</small><strong>{detail.profile.addressLine || "—"}</strong></div></div>}
                  {profileSection === "Wellness" && <div className="profile-info-grid"><div className="info-field"><small>Preferred language</small><strong>{detail.profile.preferredLanguage || "—"}</strong></div><div className="info-field"><small>Session format</small><strong>{detail.profile.preferredSessionFormat || "—"}</strong></div><div className="info-field"><small>Communication time</small><strong>{detail.profile.preferredCommunicationTime || "—"}</strong></div><div className="info-field"><small>Communication channel</small><strong>{detail.profile.preferredCommunicationChannel || "—"}</strong></div><div className="info-field"><small>Special instructions</small><strong>{detail.profile.communicationInstructions || "—"}</strong></div></div>}
                  {profileSection === "Emergency" && <div className="profile-info-grid"><div className="info-field"><small>Contact person</small><strong>{detail.profile.emergencyContactName || "—"}</strong></div><div className="info-field"><small>Relationship</small><strong>{detail.profile.emergencyRelationship || "—"}</strong></div><div className="info-field"><small>Emergency mobile</small><strong>{detail.profile.emergencyMobileE164 || "—"}</strong></div><div className="info-field"><small>Alternate contact</small><strong>{detail.profile.emergencyAlternateMobileE164 || "—"}</strong></div></div>}
                  {profileSection === "Consent" && <div className="profile-consents">{detail.consents.map((item) => <div className="consent-record" key={String(item.id)}><span className={`admin-pill ${item.accepted ? "green" : "rose"}`}>{item.accepted ? "Accepted" : "Not accepted"}</span><strong>{String(item.consentPurpose)} · {String(item.channel)}</strong><small>Version {String(item.consentVersion)} · {item.consentedAt ? displayDate(String(item.consentedAt)) : "—"}</small></div>)}</div>}
                  {profileSection === "Account" && <div className="profile-info-grid"><div className="info-field"><small>Customer ID</small><strong className="mono">{detail.profile.id}</strong></div><div className="info-field"><small>Registration date</small><strong>{displayDate(detail.profile.createdAt)}</strong></div><div className="info-field"><small>Registration source</small><strong>{detail.profile.registrationSource || "WEBSITE"}</strong></div><div className="info-field"><small>Customer status</small><strong>{detail.profile.customerStatus || "ACTIVE"}</strong></div><div className="info-field"><small>Verification status</small><strong>{detail.profile.verificationStatus || "PENDING"}</strong></div><div className="info-field"><small>Last login</small><strong>{detail.profile.lastLoginAt ? displayDate(detail.profile.lastLoginAt) : "Never"}</strong></div><div className="info-field"><small>Last updated</small><strong>{displayDate(detail.profile.updatedAt)}</strong></div></div>}
                </div>
              </div>}
            </>}
            {tab === "Cases" && <>
              <section className="customer-case-summary" aria-label="Case summary">
                <div className="customer-case-summary-head">
                  <div>
                    <span className="admin-eyebrow">CUSTOMER CASES</span>
                    <h3>Case Summary</h3>
                  </div>
                  <button type="button" className="admin-text-btn" onClick={() => openCaseStatus("")}>View all cases <ChevronRight size={14}/></button>
                </div>
                <div className="case-summary-grid">
                  {[
                    { title: "Total Cases", status: "", count: detail.cases.length, tone: "neutral" },
                    { title: "Active Cases", status: "ACTIVE", count: detail.cases.filter((item) => item.status === "ACTIVE").length, tone: "green" },
                    { title: "Pending Cases", status: "PENDING", count: detail.cases.filter((item) => item.status === "DRAFT" || item.status === "PENDING_REVIEW").length, tone: "amber" },
                    { title: "On Hold Cases", status: "ON_HOLD", count: detail.cases.filter((item) => item.status === "ON_HOLD").length, tone: "violet" },
                    { title: "Completed Cases", status: "COMPLETED", count: detail.cases.filter((item) => item.status === "COMPLETED").length, tone: "blue" },
                    { title: "Cancelled Cases", status: "CANCELLED", count: detail.cases.filter((item) => item.status === "CANCELLED").length, tone: "rose" },
                  ].map((card) => (
                    <button type="button" key={card.title} className={`case-summary-card ${card.tone}`} onClick={() => openCaseStatus(card.status)}>
                      <span className="case-summary-card-top"><strong>{card.title}</strong><i aria-hidden="true"/></span>
                      <b>{card.count}</b>
                      <small>{card.status === "" ? "All customer cases" : card.status === "PENDING" ? "Draft or pending review" : card.status.replaceAll("_", " ").toLocaleLowerCase()}</small>
                    </button>
                  ))}
                </div>
              </section>
              {detail.cases.length > 0 && <section className="recent-customer-cases" aria-label="Recent cases">
                <div className="recent-customer-cases-head">
                  <h3>Recent Cases</h3>
                  <button type="button" className="admin-text-btn" onClick={() => openCaseStatus("")}>View all <ChevronRight size={14}/></button>
                </div>
                <div className="recent-customer-cases-grid">
                  {[...detail.cases].sort((a, b) => String(b.updatedAt || b.createdAt).localeCompare(String(a.updatedAt || a.createdAt))).slice(0, 3).map((item) => (
                    <button type="button" key={item.id} className="recent-customer-case" onClick={() => void openCase(item.id)}>
                      <span><strong>{item.caseRef}</strong><small>{item.primaryAilment || "No primary concern recorded"}</small></span>
                      <span className={`admin-pill ${item.status === "ACTIVE" ? "green" : item.status === "ON_HOLD" ? "amber" : item.status === "CANCELLED" ? "rose" : "blue"}`}>{item.status.replaceAll("_", " ")}</span>
                    </button>
                  ))}
                </div>
              </section>}
              <div className="customer-module-toolbar">
                <strong>{detail.cases.filter((item) => matchesCaseStatus(item.status)).length} case{detail.cases.filter((item) => matchesCaseStatus(item.status)).length === 1 ? "" : "s"} for {detail.profile.fullName}</strong>
                <select className="admin-select" value={caseStatusFilter} onChange={(event) => { setCaseStatusFilter(event.target.value); setCaseEpisodeId(""); setCaseDetail(null); }} aria-label="Filter customer cases by status">
                  <option value="">All statuses</option>
                  <option value="ACTIVE">Active</option>
                  <option value="PENDING">Pending review / draft</option>
                  <option value="ON_HOLD">On hold</option>
                  <option value="COMPLETED">Completed</option>
                  <option value="CANCELLED">Cancelled</option>
                </select>
                <button className="admin-button primary" type="button" onClick={() => setCreateCaseOpen(true)}><Plus size={14}/> Start New Case / Episode</button>
              </div>
              {createCaseOpen && <form className="admin-form premium-case-form" onSubmit={createCase}>
                <div className="admin-form-row"><label>Case title *<input required maxLength={200} value={caseDraft.title} onChange={(event) => setCaseDraft({...caseDraft, title: event.target.value})}/></label><label>Case status<select value={caseDraft.status} onChange={(event) => setCaseDraft({...caseDraft, status: event.target.value})}><option>DRAFT</option><option>PENDING_REVIEW</option><option>ACTIVE</option><option>ON_HOLD</option></select></label></div>
                <div className="admin-form-row"><label>Category<select value={caseDraft.categoryId} onChange={(event) => setCaseDraft({...caseDraft, categoryId: event.target.value, subcategoryId: ""})}><option value="">Select category</option>{categories.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label><label>Subcategory<select value={caseDraft.subcategoryId} onChange={(event) => setCaseDraft({...caseDraft, subcategoryId: event.target.value})}><option value="">Select subcategory</option>{subcategories.filter((item) => item.categoryId === caseDraft.categoryId).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label></div>
                <div className="admin-form-row"><label>Program<select value={caseDraft.programId} onChange={(event) => setCaseDraft({...caseDraft, programId: event.target.value})}><option value="">Select program</option>{programs.map((item) => <option key={item.id} value={item.id}>{item.slug}</option>)}</select></label><label>Assigned healer<select value={caseDraft.healerId} onChange={(event) => setCaseDraft({...caseDraft, healerId: event.target.value})}><option value="">Not assigned</option>{healers.map((item) => <option key={item.id} value={item.id}>{item.displayName}</option>)}</select></label></div>
                <div className="admin-form-row"><label>Start date<input type="date" value={caseDraft.startDate} onChange={(event) => setCaseDraft({...caseDraft, startDate: event.target.value})}/></label><label>Priority<select value={caseDraft.priority} onChange={(event) => setCaseDraft({...caseDraft, priority: event.target.value})}><option>NORMAL</option><option>HIGH</option><option>URGENT</option></select></label></div>
                <div className="admin-form-row"><label>Session format<select value={caseDraft.format} onChange={(event) => setCaseDraft({...caseDraft, format: event.target.value})}><option>DISTANCE</option><option>IN_PERSON</option></select></label><label>Preferred language<select value={caseDraft.language} onChange={(event) => setCaseDraft({...caseDraft, language: event.target.value})}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label></div>
                <label>Primary wellness concern<textarea maxLength={5000} value={caseDraft.primaryConcern} onChange={(event) => setCaseDraft({...caseDraft, primaryConcern: event.target.value})}/></label>
                <label>Customer goals and expectations<textarea maxLength={5000} value={caseDraft.goals} onChange={(event) => setCaseDraft({...caseDraft, goals: event.target.value})}/></label>
                <label>Customer-provided background information<textarea maxLength={10000} value={caseDraft.background} onChange={(event) => setCaseDraft({...caseDraft, background: event.target.value})}/></label>
                <label>Special instructions<textarea maxLength={5000} value={caseDraft.instructions} onChange={(event) => setCaseDraft({...caseDraft, instructions: event.target.value})}/></label>
                <label>Additional notes<textarea maxLength={5000} value={caseDraft.notes} onChange={(event) => setCaseDraft({...caseDraft, notes: event.target.value})}/></label>
                <div className="admin-toolbar"><button className="admin-button primary" type="submit">Create case for this customer</button><button className="admin-button secondary" type="button" onClick={() => setCreateCaseOpen(false)}>Cancel</button></div>
              </form>}
              <div className="customer-module-layout case-module-layout">
                <div className="customer-list">
                  {detail.cases.filter((item) => matchesCaseStatus(item.status)).map((item) => <button type="button" className={caseEpisodeId === item.id ? "customer-list-row active" : "customer-list-row"} key={item.id} onClick={() => void openCase(item.id)}>
                    <span><strong>{item.caseRef}</strong><small>{item.primaryAilment || "No primary concern recorded"}</small><small>{displayDate(item.startDate)} · {item.complexityTag}</small></span><span className={`admin-pill ${item.status === "ACTIVE" ? "green" : item.status === "ON_HOLD" ? "amber" : item.status === "CANCELLED" ? "rose" : "blue"}`}>{item.status.replaceAll("_", " ")}</span>
                  </button>)}
                  {detail.cases.filter((item) => matchesCaseStatus(item.status)).length === 0 && <p className="admin-muted">No cases match this status.</p>}
                </div>
                <div className="customer-detail">
                  {!caseDetail && <div className="customer-empty"><HeartPulse size={28}/><strong>Select a case</strong><small>View this customer&apos;s complete case history.</small></div>}
                  {caseDetail && <>
                    <div className="customer-profile-header"><div><strong>{String(caseDetail.title || caseDetail.caseRef)}</strong><small className="mono">{String(caseDetail.caseRef)} · Customer ID: {detail.profile.id}</small></div><span className={`admin-pill ${String(caseDetail.status) === "ACTIVE" ? "green" : String(caseDetail.status) === "ON_HOLD" ? "amber" : "blue"}`}>{String(caseDetail.status).replaceAll("_", " ")}</span></div>
                    <div className="profile-info-grid" style={{marginTop:"16px"}}>
                      <div className="info-field"><small>Category</small><strong>{String(caseDetail.category || "—")}</strong></div><div className="info-field"><small>Subcategory</small><strong>{String(caseDetail.subcategory || "—")}</strong></div><div className="info-field"><small>Program</small><strong>{String(caseDetail.program || "—")}</strong></div><div className="info-field"><small>Assigned healer</small><strong>{String(caseDetail.healerName || "Not assigned")}</strong></div><div className="info-field"><small>Start date</small><strong>{caseDetail.startDate ? displayDate(String(caseDetail.startDate)) : "—"}</strong></div><div className="info-field"><small>Priority</small><strong>{String(caseDetail.priority)}</strong></div>
                      <div className="info-field"><small>Primary wellness concern</small><strong>{String(caseDetail.primaryConcern || "—")}</strong></div><div className="info-field"><small>Goals and expectations</small><strong>{String(caseDetail.customerGoals || "—")}</strong></div><div className="info-field"><small>Background information</small><strong>{String(caseDetail.backgroundInformation || "—")}</strong></div><div className="info-field"><small>Special instructions</small><strong>{String(caseDetail.specialInstructions || "—")}</strong></div>
                    </div>
                    <div className="profile-info-grid" style={{marginTop:"16px"}}>
                      <div className="info-field"><small>Bookings</small><strong>{((caseDetail.bookings as Array<Record<string, unknown>> | undefined) ?? []).length} linked booking(s)</strong></div>
                      <div className="info-field"><small>Sessions</small><strong>{((caseDetail.sessions as Array<Record<string, unknown>> | undefined) ?? []).length} independent session(s)</strong></div>
                      <div className="info-field"><small>Payments</small><strong>{((caseDetail.payments as Array<Record<string, unknown>> | undefined) ?? []).length} payment record(s)</strong></div>
                      <div className="info-field"><small>Internal notes</small><strong>{((caseDetail.notes as Array<Record<string, unknown>> | undefined) ?? []).length} progress/observation record(s)</strong></div>
                    </div>
                    <div className="case-timeline" style={{marginTop:"16px"}}>
                      {((caseDetail.timeline as Array<Record<string, unknown>> | undefined) ?? []).map((item) => <article key={String(item.id)}><i/><div><strong>{String(item.title)}</strong><p>{String(item.description || "")}</p><small>{item.eventAt ? displayDate(String(item.eventAt)) : ""}</small></div></article>)}
                    </div>
                  </>}
                </div>
              </div>
            </>}
            {tab === "Bookings" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>PROGRAM</th><th>DATE</th><th>STATUS</th></tr></thead><tbody>{detail.bookings.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.programSlug || "—")}</td><td>{item.scheduledStartAt ? displayDate(String(item.scheduledStartAt)) : item.requestedStartAt ? displayDate(String(item.requestedStartAt)) : "—"}</td><td>{String(item.status)}</td></tr>)}</tbody></table></div>}
            {tab === "Sessions" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>BOOKING</th><th>STATUS</th><th>STARTED</th><th>DURATION</th></tr></thead><tbody>{detail.sessions.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.status)}</td><td>{item.actualStartAt ? displayDate(String(item.actualStartAt)) : "—"}</td><td>{item.durationMinutes ? `${item.durationMinutes} min` : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Healers" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>HEALER</th><th>ASSIGNED</th><th>UNASSIGNED</th><th>REASON</th></tr></thead><tbody>{detail.healers.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <tr key={String(item.id)}><td>{String(item.healerName)}</td><td>{item.assignedAt ? displayDate(String(item.assignedAt)) : "—"}</td><td>{item.unassignedAt ? displayDate(String(item.unassignedAt)) : "Current"}</td><td>{String(item.reason || "—")}</td></tr>)}</tbody></table></div>}
            {tab === "Payments" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>AMOUNT</th><th>METHOD</th><th>STATUS</th><th>OUTSTANDING</th><th>PAID</th></tr></thead><tbody>{detail.payments.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <tr key={String(item.id)}><td className="mono">{String(item.paymentReference || "—")}</td><td>{String(item.currency)} {Number(item.amount).toFixed(2)}</td><td>{String(item.paymentMethod)}</td><td>{String(item.status)}</td><td>{item.outstandingBalance == null ? "—" : `${String(item.currency)} ${Number(item.outstandingBalance).toFixed(2)}`}</td><td>{item.paidAt ? displayDate(String(item.paidAt)) : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Notes" && <><form className="admin-form" onSubmit={addNote}><label>Case<select required value={caseEpisodeId} onChange={(event) => setCaseEpisodeId(event.target.value)}><option value="">Select case</option>{detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}</select></label><label>Progress or session note<textarea required value={note} onChange={(event) => setNote(event.target.value)}/></label><button className="admin-button primary" type="submit">Add note</button></form><div className="case-notes-list">{detail.notes.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <article key={String(item.id)}><div><strong>{String(item.noteType)}</strong><small>{item.createdAt ? displayDate(String(item.createdAt)) : ""}</small></div><p>{String(item.content)}</p></article>)}</div></>}
            {tab === "Documents" && <><form className="admin-form" onSubmit={uploadDocument}><label>Case (optional)<select value={caseEpisodeId} onChange={(event) => setCaseEpisodeId(event.target.value)}><option value="">Customer-wide document</option>{detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}</select></label><label>Document or photo<input type="file" accept=".pdf,.png,.jpg,.jpeg,.doc,.docx" onChange={(event) => setDocumentFile(event.target.files?.[0] || null)}/></label><button className="admin-button primary" type="submit" disabled={!documentFile}><Upload size={13}/> Upload</button></form><div className="document-list">{detail.documents.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId).map((item) => <div className="document-row" key={String(item.id)}><FileText size={15}/><span><strong>{String(item.fileName)}</strong><small>{item.createdAt ? displayDate(String(item.createdAt)) : ""}</small></span><button className="admin-text-btn" onClick={() => void adminDownload(`/admin/documents/${String(item.id)}`, String(item.fileName))}>View</button><button className="admin-text-btn danger-text" onClick={async () => { await adminRequest(`/admin/documents/${String(item.id)}`, { method: "DELETE" }); await openCustomer(selectedId); }}>Delete</button></div>)}</div></>}
          </div>
        </>}
    </div>
  </div>
  </Panel>;
}

function Sessions({ items, mutate }: { items: AdminSession[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  return <Panel title="Wellness session records"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PROGRAM</th><th>STATUS</th><th>STARTED</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.customerName}</td><td>{item.programSlug}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status.replaceAll("_", " ")}</span></td><td>{item.actualStartAt ? displayDate(item.actualStartAt) : "—"}</td><td>{item.status === "SCHEDULED" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "IN_PROGRESS" }, "Session started.")}>Start</button>}{item.status === "IN_PROGRESS" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "COMPLETED" }, "Session completed.")}>Complete</button>}</td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No sessions exist. A session is created only after an appointment is approved.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Session status is administrative workflow data, not a medical assessment. Sensitive practitioner notes are not exposed by this view.</p></Panel>;
}

function WellnessCategoryManager() {
  const [categories,setCategories]=useState<WellnessCategory[]>([]);
  const [subcategories,setSubcategories]=useState<WellnessSubcategory[]>([]);
  const [error,setError]=useState("");
  const [categoryDraft,setCategoryDraft]=useState({name:"",slug:"",description:"",displayOrder:"1",active:true});
  const [subcategoryDraft,setSubcategoryDraft]=useState({categoryId:"",name:"",slug:"",description:"",displayOrder:"1",active:true});

  async function refresh(){try{const [cats,subs]=await Promise.all([adminRequest<WellnessCategory[]>("/admin/wellness/categories"),adminRequest<WellnessSubcategory[]>("/admin/wellness/subcategories")]);setCategories(cats);setSubcategories(subs);setError("");}catch(e){setError(e instanceof Error?e.message:"Could not load wellness categories.");}}
  useEffect(()=>{
    let active=true;
    Promise.all([
      adminRequest<WellnessCategory[]>("/admin/wellness/categories"),
      adminRequest<WellnessSubcategory[]>("/admin/wellness/subcategories"),
    ]).then(([cats,subs])=>{
      if(active){setCategories(cats);setSubcategories(subs);setError("");}
    }).catch(e=>{
      if(active)setError(e instanceof Error?e.message:"Could not load wellness categories.");
    });
    return()=>{active=false;};
  },[]);

  async function saveCategory(event:FormEvent<HTMLFormElement>){
    event.preventDefault();
    try{await adminRequest("/admin/wellness/categories",{method:"POST",body:JSON.stringify({...categoryDraft,displayOrder:Number(categoryDraft.displayOrder),active:categoryDraft.active})});setCategoryDraft({name:"",slug:"",description:"",displayOrder:"1",active:true});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not save category.");}
  }
  async function saveSubcategory(event:FormEvent<HTMLFormElement>){
    event.preventDefault();
    try{await adminRequest("/admin/wellness/subcategories",{method:"POST",body:JSON.stringify({...subcategoryDraft,categoryId:subcategoryDraft.categoryId,displayOrder:Number(subcategoryDraft.displayOrder),active:subcategoryDraft.active})});setSubcategoryDraft({categoryId:"",name:"",slug:"",description:"",displayOrder:"1",active:true});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not save subcategory.");}
  }
  async function toggleCategory(category:WellnessCategory){try{await adminRequest(`/admin/wellness/categories/${category.id}/status?active=${!category.active}`,{method:"PATCH"});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not update category.");}}
  async function toggleSubcategory(subcategory:WellnessSubcategory){try{await adminRequest(`/admin/wellness/subcategories/${subcategory.id}/status?active=${!subcategory.active}`,{method:"PATCH"});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not update subcategory.");}}
  async function editCategory(category:WellnessCategory){
    const name=window.prompt("Category name",category.name)?.trim();
    if(!name)return;
    const description=window.prompt("Category description",category.description) ?? category.description;
    const displayOrder=Number(window.prompt("Display order",String(category.displayOrder)) ?? category.displayOrder);
    try{await adminRequest(`/admin/wellness/categories/${category.id}`,{method:"PUT",body:JSON.stringify({name,slug:category.slug,description,displayOrder,active:category.active})});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not edit category.");}
  }
  async function editSubcategory(subcategory:WellnessSubcategory){
    const name=window.prompt("Subcategory name",subcategory.name)?.trim();
    if(!name)return;
    const description=window.prompt("Subcategory description",subcategory.description) ?? subcategory.description;
    const displayOrder=Number(window.prompt("Display order",String(subcategory.displayOrder)) ?? subcategory.displayOrder);
    try{await adminRequest(`/admin/wellness/subcategories/${subcategory.id}`,{method:"PUT",body:JSON.stringify({categoryId:subcategory.categoryId,name,slug:subcategory.slug,description,displayOrder,active:subcategory.active})});await refresh();}catch(e){setError(e instanceof Error?e.message:"Could not edit subcategory.");}
  }

  return <Panel title="Wellness categories and subcategories">
    {error&&<p className="admin-error" role="alert">{error}</p>}
    <div className="admin-grid">
      <form className="panel" onSubmit={saveCategory}>
        <h3>Create category</h3>
        <label>Name<input required value={categoryDraft.name} onChange={e=>setCategoryDraft({...categoryDraft,name:e.target.value})}/></label>
        <label>Slug<input required pattern="[a-z0-9]+(?:-[a-z0-9]+)*" value={categoryDraft.slug} onChange={e=>setCategoryDraft({...categoryDraft,slug:e.target.value})}/></label>
        <label>Description<textarea rows={3} value={categoryDraft.description} onChange={e=>setCategoryDraft({...categoryDraft,description:e.target.value})}/></label>
        <label>Display order<input type="number" min="0" value={categoryDraft.displayOrder} onChange={e=>setCategoryDraft({...categoryDraft,displayOrder:e.target.value})}/></label>
        <label><input type="checkbox" checked={categoryDraft.active} onChange={e=>setCategoryDraft({...categoryDraft,active:e.target.checked})}/> Active</label>
        <button className="admin-button primary" type="submit">Add category</button>
      </form>
      <form className="panel" onSubmit={saveSubcategory}>
        <h3>Create subcategory</h3>
        <label>Category<select required value={subcategoryDraft.categoryId} onChange={e=>setSubcategoryDraft({...subcategoryDraft,categoryId:e.target.value})}><option value="">Select category</option>{categories.map(c=><option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
        <label>Name<input required value={subcategoryDraft.name} onChange={e=>setSubcategoryDraft({...subcategoryDraft,name:e.target.value})}/></label>
        <label>Slug<input required pattern="[a-z0-9]+(?:-[a-z0-9]+)*" value={subcategoryDraft.slug} onChange={e=>setSubcategoryDraft({...subcategoryDraft,slug:e.target.value})}/></label>
        <label>Description<textarea rows={3} value={subcategoryDraft.description} onChange={e=>setSubcategoryDraft({...subcategoryDraft,description:e.target.value})}/></label>
        <label>Display order<input type="number" min="0" value={subcategoryDraft.displayOrder} onChange={e=>setSubcategoryDraft({...subcategoryDraft,displayOrder:e.target.value})}/></label>
        <label><input type="checkbox" checked={subcategoryDraft.active} onChange={e=>setSubcategoryDraft({...subcategoryDraft,active:e.target.checked})}/> Active</label>
        <button className="admin-button primary" type="submit">Add subcategory</button>
      </form>
    </div>
    <div className="admin-resource-list">
      {categories.map(category=><details className="admin-resource-item" key={category.id}><summary><strong>{category.name}</strong><span>{category.active?"Active":"Inactive"} · Order {category.displayOrder}</span></summary><p>{category.description}</p><button className="admin-button tiny secondary" onClick={()=>void editCategory(category)}>Edit</button>{" "}<button className="admin-button tiny secondary" onClick={()=>void toggleCategory(category)}>{category.active?"Disable":"Enable"}</button></details>)}
    </div>
    <div className="admin-resource-list">
      {subcategories.map(subcategory=><details className="admin-resource-item" key={subcategory.id}><summary><strong>{subcategory.name}</strong><span>{subcategory.active?"Active":"Inactive"} · Order {subcategory.displayOrder}</span></summary><p>{subcategory.description}</p><button className="admin-button tiny secondary" onClick={()=>void editSubcategory(subcategory)}>Edit</button>{" "}<button className="admin-button tiny secondary" onClick={()=>void toggleSubcategory(subcategory)}>{subcategory.active?"Disable":"Enable"}</button></details>)}
    </div>
  </Panel>;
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
