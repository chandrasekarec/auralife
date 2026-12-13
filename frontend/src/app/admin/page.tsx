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
  todayInIndia,
} from "../../lib/time";
import {
  adminRequest,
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
          {!loading && !loadError && section === "Customers" && <Customers items={data.customers}/>}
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

function Customers({ items }: { items: AdminCustomer[] }) {
  return <Panel title="Customer records"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PHONE</th><th>EMAIL</th><th>APPOINTMENTS</th><th>CREATED</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.fullName}</td><td>{item.phoneE164}</td><td>{item.email || "—"}</td><td>{item.appointmentCount}</td><td>{displayDate(item.createdAt)}</td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No customer records yet.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Customer contact details are confidential. Health records are not collected in this workspace.</p></Panel>;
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
