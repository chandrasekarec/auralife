"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import Image from "next/image";
import {
  Activity, Archive, Bell, CalendarDays, Check, ChevronRight, Download, Eye, FileText, Flower2,
  HeartPulse, LayoutDashboard, LogOut, Mail, Menu, MessageSquare, Package, ShieldCheck,
  SlidersHorizontal, Users, X, Search, Plus, Pencil, Upload, Printer,
  Mic, Languages, IndianRupee,
} from "lucide-react";
import { LanguageSwitcher } from "../language-provider";
import { CalendarPanel } from "./calendar-panel";
import { HolidayManagementWorkspace } from "./holiday-management-workspace";
import { MissedRescheduleWorkspace } from "./missed-reschedule-workspace";
import { ApprovalsWorkspace } from "./approvals-workspace";
import { FinancialAnalyticsWorkspace } from "./financial-analytics-workspace";
import { AutomationWorkspace } from "../automation-workspace";
import { TranslationVerificationWorkspace } from "../translation-verification-workspace";
import { ReportsWorkspace } from "../reports-workspace";
import { ProgressPanel } from "../progress-panel";
import { BeforeAfterComparisonWorkspace } from "../before-after-comparison";
import { ClinicalAnalyticsWorkspace } from "../clinical-analytics-workspace";
import { SessionTimelinePanel } from "../session-timeline";
import CommunicationCentre from "./communication-centre";
import { PricingSettingsWorkspace } from "./pricing-settings-workspace";
import { MaintenancePackagesWorkspace } from "./maintenance-packages-workspace";
import { CustomerNotesTab } from "./customer-notes-tab";
import { HealerManagementWorkspace } from "./healer-management-workspace";
import { HealerAssignmentWorkspace } from "./healer-assignment-workspace";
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
  adminDocumentPreview,
  downloadVoiceFeedback,
  getBookingAvailability,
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
  type AvailableDate,
  type CustomerProfileDetail,
  type CustomerHealerAssignment,
  type CustomerDocument,
  type HealingCampSettings,
  type ApiPage,
  type WellnessCategory,
  type WellnessSubcategory,
} from "../../lib/api";
import "./admin.css";

const sections = [
  { name: "Overview", icon: LayoutDashboard },
  { name: "Analytics", icon: Activity },
  { name: "Healer Management", icon: Users },
  { name: "Healer Assignments", icon: Users },
  { name: "Calendar", icon: CalendarDays },
  { name: "Holiday Management", icon: CalendarDays },
  { name: "Missed / Rescheduling", icon: CalendarDays },
  { name: "Bookings", icon: CalendarDays },
  { name: "Availability", icon: CalendarDays },
  { name: "Practice settings", icon: SlidersHorizontal },
  { name: "Pricing settings", icon: IndianRupee },
  { name: "Maintenance packages", icon: Package },
  { name: "Healing camp", icon: CalendarDays },
  { name: "Customers", icon: Users },
  { name: "Healing plans", icon: HeartPulse },
  { name: "Revenue & financial analytics", icon: Activity },
  { name: "Billing & payment ledger", icon: IndianRupee },
  { name: "Payment receipts", icon: FileText },
  { name: "Sessions", icon: HeartPulse },
  { name: "Session reports", icon: FileText },
  { name: "Before & After Comparison", icon: Activity },
  { name: "Reports & Data Export", icon: FileText },
  { name: "Approvals", icon: ShieldCheck },
  { name: "Checkpoint automation", icon: Activity },
  { name: "Healer payouts", icon: Archive },
  { name: "Feedback management", icon: Mic },
  { name: "Programs", icon: Package },
  { name: "Wellness categories", icon: Package },
  { name: "Conditions", icon: Activity },
  { name: "Chakras", icon: Flower2 },
  { name: "FAQs", icon: MessageSquare },
  { name: "Testimonials", icon: ShieldCheck },
  { name: "Contact messages", icon: Mail },
  { name: "Notifications", icon: Bell },
  { name: "Website content", icon: FileText },
  { name: "Translation verification", icon: Languages },
  { name: "Theme settings", icon: SlidersHorizontal },
  { name: "Admin users", icon: ShieldCheck },
  { name: "Audit trail", icon: ShieldCheck },
] as const;

type SectionName = (typeof sections)[number]["name"];
const DOCUMENT_CATEGORIES = [
  ["IDENTITY", "Customer ID / Identity Documents"], ["CONSENT", "Consent Forms"],
  ["MEDICAL_WELLNESS", "Medical / Wellness Reports"], ["CASE_RELATED", "Case-Related Documents"],
  ["SESSION_REPORT", "Session Reports"], ["BEFORE_AFTER_PHOTO", "Before / After Photos"],
  ["PRESCRIPTION_SUPPORTING", "Prescriptions / Supporting Documents"],
  ["INVOICE_RECEIPT", "Invoices / Receipts"], ["FEEDBACK_RECORDING", "Feedback / Voice Recordings"],
  ["OTHER", "Other Documents"],
] as const;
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

type PdfVersion = {
  id: string;
  versionNumber: number;
  fileName: string;
  generatedAt: string;
  generatedByEmail: string | null;
  changeReason: string;
  status: "CURRENT" | "HISTORICAL";
  pdfSha256: string;
  storageReference: string;
  sourceSnapshot: Record<string, unknown>;
  restoredFromVersionId: string | null;
};

const emptyData: WorkspaceData = {
  dashboard: { customers: 0, pendingAppointments: 0, confirmedAppointments: 0, completedSessions: 0, openContactMessages: 0, totalCases: 0, activeCases: 0, completedCases: 0, totalBookings: 0, upcomingSessions: 0, revenueCollected: 0, pendingPayments: 0 },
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

function dateKeyInIndia(value: string) {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date(value));
  const part = (type: string) => parts.find((item) => item.type === type)?.value ?? "";
  return `${part("year")}-${part("month")}-${part("day")}`;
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
  if (["approved", "locked", "confirmed", "rescheduled", "completed", "active", "published"].includes(status)) return "green";
  if (["draft", "submitted", "pending", "pending activation", "pending review", "new", "in review", "scheduled", "in progress"].includes(status)) return "amber";
  if (["rejected", "cancelled", "inactive", "missed", "closed", "suspended", "disabled", "withheld", "failure", "failed"].includes(status)) return "rose";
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
  const [notice, setNotice] = useState("");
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

  useEffect(() => {
    if (!mobileNavOpen) return;
    const previousOverflow = document.body.style.overflow;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMobileNavOpen(false);
    };
    const closeOnDesktop = () => {
      if (window.innerWidth > 850) setMobileNavOpen(false);
    };
    document.body.style.overflow = "hidden";
    window.addEventListener("keydown", closeOnEscape);
    window.addEventListener("resize", closeOnDesktop);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener("keydown", closeOnEscape);
      window.removeEventListener("resize", closeOnDesktop);
    };
  }, [mobileNavOpen]);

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
        <nav className="admin-navigation" id="admin-navigation" aria-label="Admin sections">
          {sections.map(({ name, icon: Icon }) => <button key={name} onClick={() => changeSection(name)} className={`admin-nav-item ${section === name ? "selected" : ""}`}><Icon size={16}/>{name}{name === "Bookings" && pendingCount > 0 && <em>{pendingCount}</em>}</button>)}
        </nav>
        <div className="admin-sidebar-bottom"><span className="admin-avatar">AL</span><div><strong>Administrator</strong><small>Secure workspace</small></div></div>
      </aside>
      {mobileNavOpen && <button className="admin-mobile-scrim" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation" />}

      <div className="admin-workspace">
        <header className="admin-topbar">
          <div className="admin-top-left"><button className="admin-menu-toggle" onClick={() => setMobileNavOpen(true)} aria-label="Open navigation" aria-expanded={mobileNavOpen} aria-controls="admin-navigation"><Menu size={18}/></button><div className="admin-breadcrumb"><span>AuraLife</span><ChevronRight size={14}/><strong>{section}</strong></div></div>
          <div className="admin-top-actions"><ThemeSelector/><LanguageSwitcher/><button className="admin-button secondary" onClick={() => void signOut()}><LogOut size={15}/> Sign out</button></div>
        </header>

        <div className="admin-page-content">
          <div className="admin-section-heading"><div><span className="admin-eyebrow">AUTHENTICATED ADMIN WORKSPACE</span><h1>{section}</h1><p>Live records from the AuraLife backend. Appointment requests remain pending until explicitly approved and scheduled.</p></div><button className="admin-button secondary" onClick={() => setRefreshCounter((value) => value + 1)}>Refresh data</button></div>
          {notice && <p className="admin-notice" role="status">{notice}</p>}
          {loadError && section !== "Theme settings" && <p className="admin-error" role="alert">{loadError}</p>}
          {loading && section !== "Theme settings" && <p className="admin-muted">Loading secure workspace…</p>}
          {!loading && !loadError && section === "Overview" && <Overview data={data} go={changeSection}/>}
          {!loading && !loadError && section === "Analytics" && <AnalyticsPanel data={data.analytics}/>}
          {!loading && !loadError && section === "Healer Management" &&
            <HealerManagementWorkspace onNavigate={(target) => changeSection(target)} />}
          {!loading && !loadError && section === "Healer Assignments" &&
            <HealerAssignmentWorkspace customers={data.customers} healers={data.healers}
              refreshCounter={refreshCounter}/>}
          {!loading && !loadError && section === "Calendar" && <CalendarPanel
            healers={data.healers}
            programs={data.programs}
            refreshCounter={refreshCounter}
            mutate={mutate}
            onRefresh={() => setRefreshCounter((value) => value + 1)}
            onCreateTrial={() => changeSection("Customers")}
          />}
          {!loading && !loadError && section === "Holiday Management" && <HolidayManagementWorkspace
            healers={data.healers}
            onOpenCalendar={() => changeSection("Calendar")}
          />}
          {!loading && !loadError && section === "Missed / Rescheduling" && <MissedRescheduleWorkspace
            healers={data.healers}
            refreshCounter={refreshCounter}
            mutate={mutate}
            onRefresh={() => setRefreshCounter((value) => value + 1)}
          />}
          {!loading && !loadError && section === "Bookings" && <Bookings data={data} schedule={(item) => { setSelectedAppointment(item); setScheduleHealer(data.healers[0]?.id ?? ""); setScheduleDate(item.requestedStartAt ? dateTimeInputInIndia(item.requestedStartAt) : ""); setScheduleError(""); }} mutate={mutate}/>}
          {!loading && !loadError && section === "Availability" && <AvailabilityPanel healers={data.healers}/>}
          {!loading && !loadError && section === "Practice settings" && <PracticeSettingsPanel/>}
          {!loading && !loadError && section === "Pricing settings" && <PricingSettingsWorkspace/>}
          {!loading && !loadError && section === "Maintenance packages" && <MaintenancePackagesWorkspace/>}
          {!loading && !loadError && section === "Healing camp" && <HealingCampSettingsPanel settings={data.healingCamp} mutate={mutate}/>}
          {!loading && !loadError && section === "Customers" &&
            <Customers items={data.customers} healers={data.healers}/>}
          {!loading && !loadError && section === "Healing plans" && <HealingPlansPanel customers={data.customers} healers={data.healers} programs={data.programs}/>}
          {!loading && !loadError && section === "Revenue & financial analytics" && <FinancialAnalyticsWorkspace/>}
          {!loading && !loadError && section === "Billing & payment ledger" && <BillingPanel customers={data.customers}/>}
          {!loading && !loadError && section === "Payment receipts" && <ReceiptManagementPanel/>}
          {!loading && !loadError && section === "Sessions" && <Sessions items={data.sessions} mutate={mutate}/>}
          {!loading && !loadError && section === "Session reports" && <SessionReports healers={data.healers}/>}
          {!loading && !loadError && section === "Before & After Comparison" &&
            <BeforeAfterComparisonWorkspace basePath="/admin/comparisons"
              request={adminRequest} downloadReport={adminDownload}/>}
          {!loading && !loadError && section === "Reports & Data Export" && <ReportsWorkspace basePath="/admin/reports" role="ADMIN" allowCustom allowSchedules />}
          {!loading && !loadError && section === "Approvals" && <ApprovalsWorkspace />}
          {!loading && !loadError && section === "Checkpoint automation" && <AutomationWorkspace mode="admin"/>}
          {!loading && !loadError && section === "Healer payouts" && <HealerPayouts healers={data.healers}/>}
          {!loading && !loadError && section === "Feedback management" && <VoiceFeedbackPanel/>}
          {!loading && !loadError && section === "Programs" && <Programs items={data.programs} refresh={refresh} setDraft={setProgramDraft} draft={programDraft} newOpen={newProgramOpen} setNewOpen={setNewProgramOpen} save={saveProgram}/>}
          {!loading && !loadError && section === "Wellness categories" && <WellnessCategoryManager/>}
          {!loading && !loadError && section === "Conditions" && <JsonManager title="Conditions" endpoint="/admin/conditions" items={data.conditions} example={'{\n  "slug": "",\n  "category": "health",\n  "name": "",\n  "description": "",\n  "sortOrder": 0,\n  "published": false\n}'} refresh={refresh} describe={(item) => `${item.name} · ${item.category} · ${item.published ? "Published" : "Draft"}`}/>}
          {!loading && !loadError && section === "Chakras" && <JsonManager title="Chakra information" endpoint="/admin/chakras" items={data.chakras} example={'{\n  "slug": "",\n  "color": "#668877",\n  "sortOrder": 1,\n  "name": "",\n  "location": "",\n  "description": "",\n  "active": false\n}'} refresh={refresh} describe={(item) => `${item.sortOrder}. ${item.name} · ${item.active ? "Active" : "Inactive"}`}/>}
          {!loading && !loadError && section === "FAQs" && <JsonManager title="FAQs" endpoint="/admin/faqs" items={data.faqs} example={'{\n  "pageKey": "home",\n  "locale": "en",\n  "question": "",\n  "answer": "",\n  "sortOrder": 0,\n  "active": false,\n  "published": false\n}'} refresh={refresh} describe={(item) => `${item.pageKey} · ${item.question} · ${item.locale}`}/>}
          {!loading && !loadError && section === "Testimonials" && <Testimonials items={data.testimonials} mutate={mutate}/>}
          {!loading && !loadError && section === "Contact messages" && <Contacts items={data.contacts} mutate={mutate}/>}
          {!loading && !loadError && section === "Notifications" && <CommunicationCentre/>}
          {!loading && !loadError && section === "Admin users" && <UsersView items={data.users} mutate={mutate}/>}
          {!loading && !loadError && section === "Audit trail" && <AuditTrailPanel />}
          {!loading && !loadError && section === "Website content" && <SiteContentForm keyName={siteContentKey} setKeyName={setSiteContentKey} json={siteContentJson} setJson={setSiteContentJson} error={siteContentError} save={saveSiteContent}/>}
          {!loading && !loadError && section === "Translation verification" && <TranslationVerificationWorkspace />}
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

  return (
    <Panel title="Practice pricing and capacity">
      <form className="admin-form" onSubmit={save}>
        <div className="admin-form-row">
          <label>Active ₹ / session<input type="number" min="0" step="1" required value={activeRate} onChange={(event) => setActiveRate(Number(event.target.value))}/></label>
          <label>Maintenance ₹ / session<input type="number" min="0" step="1" required value={maintenanceRate} onChange={(event) => setMaintenanceRate(Number(event.target.value))}/></label>
          <label>Lead daily capacity<input type="number" min="10" max="15" required value={leadCapacity} onChange={(event) => setLeadCapacity(Number(event.target.value))}/></label>
        </div>
        <button className="admin-button primary" type="submit">Save practice settings</button>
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
  return <>
    <ExecutiveDashboardPanel go={go}/>
    <div className="dashboard-lower-grid"><Panel title="Recent appointment requests">{data.appointments.slice(0, 6).map((item) => <div className="admin-list-row" key={item.id}><span><strong>{item.customerName}</strong><small>{item.bookingReference} · {item.programSlug} · {displayDate(item.requestedStartAt)}</small></span><span className={`admin-pill ${statusTone(item.status)}`}>{statusLabel(item.status)}</span></div>)}{data.appointments.length === 0 && <p className="admin-muted">No appointment requests yet.</p>}<button className="admin-text-btn" onClick={() => go("Bookings")}>Open bookings <ChevronRight size={14}/></button></Panel><Panel title="Needs attention"><div className="admin-list-row"><span><strong>{data.dashboard.openContactMessages} open messages</strong><small>Review contact form submissions</small></span><button className="admin-button secondary tiny" onClick={() => go("Contact messages")}>Open</button></div><div className="admin-list-row"><span><strong>{data.dashboard.pendingAppointments} pending requests</strong><small>Review before scheduling</small></span><button className="admin-button secondary tiny" onClick={() => go("Bookings")}>Open</button></div></Panel></div>
  </>;
}

type ExecutiveData = Record<string, unknown> & { range: { from: string; to: string }; previousPeriod: Record<string, unknown>; changePercent: Record<string, number | null>; healerWorkload: Array<{ healerId: string; name: string; completedSessions: number; lifetimeSessions: number; upcomingSessions: number }> };
function ExecutiveDashboardPanel({ go }: { go: (section: SectionName) => void }) {
  const [preset, setPreset] = useState("LAST_30_DAYS");
  const [from, setFrom] = useState(() => { const d=new Date(`${todayInIndia()}T12:00:00`); d.setDate(d.getDate()-29); return d.toISOString().slice(0,10); });
  const [to, setTo] = useState(todayInIndia());
  const [data, setData] = useState<ExecutiveData | null>(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [refreshTick,setRefreshTick]=useState(0);
  useEffect(() => { if (!from || !to) return; let active=true; setLoading(true); setError(""); adminRequest<ExecutiveData>(`/admin/executive-dashboard?from=${from}&to=${to}`).then((value)=>{if(active)setData(value);}).catch((cause:unknown)=>{if(active)setError(cause instanceof Error?cause.message:"Executive metrics unavailable.");}).finally(()=>{if(active)setLoading(false);}); return ()=>{active=false;}; },[from,to,refreshTick]);
  function changePreset(value:string) {
    setPreset(value);
    const end=todayInIndia();
    const [year,month,day]=end.split("-").map(Number);
    const toIso=(date:Date)=>date.toISOString().slice(0,10);
    const cursor=new Date(Date.UTC(year,month-1,day));
    let start=new Date(cursor);
    let rangeEnd=new Date(cursor);
    if(value==="YESTERDAY"){start.setUTCDate(start.getUTCDate()-1);rangeEnd=new Date(start);}
    else if(value==="LAST_7_DAYS")start.setUTCDate(start.getUTCDate()-6);
    else if(value==="LAST_30_DAYS")start.setUTCDate(start.getUTCDate()-29);
    else if(value==="THIS_MONTH")start=new Date(Date.UTC(year,month-1,1));
    else if(value==="LAST_MONTH"){start=new Date(Date.UTC(year,month-2,1));rangeEnd=new Date(Date.UTC(year,month-1,0));}
    else if(value==="THIS_QUARTER"){start=new Date(Date.UTC(year,Math.floor((month-1)/3)*3,1));}
    else if(value==="LAST_QUARTER"){const quarterMonth=Math.floor((month-1)/3)*3;start=new Date(Date.UTC(year,quarterMonth-3,1));rangeEnd=new Date(Date.UTC(year,quarterMonth,0));}
    else if(value==="THIS_YEAR")start=new Date(Date.UTC(year,0,1));
    setFrom(toIso(start));setTo(toIso(rangeEnd));
  }
  const money=(value:unknown)=>`₹${Number(value||0).toLocaleString("en-IN")}`;
  const snapshot=(data?.todaySnapshot??{}) as Record<string, unknown>;
  const alerts=(data?.alerts??[]) as Array<{ type:string; priority:string; title:string; count:number; recommendedAction:string; target:SectionName }>;
  const trends=(data?.trends??[]) as Array<{ date:string; customers:number; bookings:number; completedSessions:number; collected:number }>;
  const bookingAnalytics=(data?.bookingAnalytics??{}) as Record<string, unknown>;
  const sessionAnalytics=(data?.sessionAnalytics??{}) as Record<string, unknown>;
  const caseAnalytics=(data?.caseAnalytics??{}) as Record<string, unknown>;
  const approvalAnalytics=(data?.approvalAnalytics??{}) as Record<string, unknown>;
  const communicationAnalytics=(data?.communicationAnalytics??{}) as Record<string, unknown>;
  const packageAnalytics=(data?.packageAnalytics??{}) as Record<string, unknown>;
  const items:[string,string,string,SectionName,string?][]=[
    ["Total customers",String(data?.customers ?? "—"),"Lifetime total","Customers"],
    ["New customers",String(data?.newCustomers ?? "—"),"new registrations","Customers","newCustomers"],
    ["Active customers",String(data?.activeCustomers ?? "—"),"completed a booking in range","Customers","activeCustomers"],
    ["Total healing cases",String(data?.totalCases ?? "—"),"Lifetime total","Customers"],
    ["New healing cases",String(data?.newCases ?? "—"),"created in range","Customers","newCases"],
    ["Active cases",String(data?.activeCases ?? "—"),"Current total","Customers"],
    ["Completed cases",String(data?.completedCases ?? "—"),"completed in range","Customers","completedCases"],
    ["Bookings",String(data?.bookings ?? "—"),"created in range","Bookings","bookings"],
    ["Completed sessions",String(data?.completedSessions ?? "—"),"in selected range","Sessions","completedSessions"],
    ["Upcoming sessions",String(data?.upcomingSessions ?? "—"),"scheduled from now","Sessions"],
    ["Revenue collected",money(data?.revenueCollected),"verified payments","Customers","revenueCollected"],
    ["Outstanding payments",money(data?.outstandingPayments),"pending payments","Customers"],
    ["Pending approvals",String(data?.pendingApprovals ?? "—"),"bookings and cases","Bookings"],
  ];
  const refreshedAt=typeof data?.refreshedAt==="string"?data.refreshedAt:null;
  const maxTrend=Math.max(1,...trends.map((point)=>Math.max(Number(point.customers||0),Number(point.bookings||0),Number(point.completedSessions||0))));
  return <section className="admin-resource-list executive-dashboard">
    <Panel title="Executive overview">
      <div className="executive-dashboard-heading">
        <div><span className="admin-eyebrow">AURALIFE COMMAND CENTER</span><h3>Good day, Administrator</h3><p>{todayInIndia()} · Asia/Kolkata</p></div>
        <div className="executive-refresh"><span>{loading?"Refreshing live metrics…":refreshedAt?`Last refreshed ${formatDateTimeInIndia(refreshedAt)}`:"Live database metrics"}</span><button className="admin-icon-btn" aria-label="Refresh dashboard" onClick={()=>setRefreshTick((value)=>value+1)}><Activity size={15}/></button></div>
      </div>
      <div className="admin-form-row"><label>Period<select value={preset} onChange={(e)=>changePreset(e.target.value)}><option value="TODAY">Today</option><option value="YESTERDAY">Yesterday</option><option value="LAST_7_DAYS">Last 7 days</option><option value="LAST_30_DAYS">Last 30 days</option><option value="THIS_MONTH">This month</option><option value="LAST_MONTH">Last month</option><option value="THIS_QUARTER">This quarter</option><option value="LAST_QUARTER">Last quarter</option><option value="THIS_YEAR">This year</option><option value="CUSTOM">Custom range</option></select></label><label>From<input type="date" value={from} onChange={(e)=>{setPreset("CUSTOM");setFrom(e.target.value);}}/></label><label>To<input type="date" value={to} onChange={(e)=>{setPreset("CUSTOM");setTo(e.target.value);}}/></label><span className="admin-muted">Comparison uses the previous equivalent period. Revenue is based on verified payment dates.</span></div>
      {error&&<p className="admin-error" role="alert">{error}</p>}{loading&&<p className="admin-muted" role="status">Refreshing selected period…</p>}
      <div className="admin-stat-grid">{items.map(([title,value,definition,section,key])=>{const change=key?data?.changePercent[key]:null;return <article className="admin-stat-card" key={title} title={definition}><div className="stat-top"><span>{title}</span></div><strong className="stat-value">{value}</strong><small className={change==null?"stat-delta":change>=0?"stat-delta positive":"stat-delta"}>{definition}{change==null?"":" · "}{change!=null&&`${change>0?"+":""}${change}% vs previous period`}</small><button className="admin-text-btn" onClick={()=>go(section)}>View details <ChevronRight size={13}/></button></article>;})}</div>
      <div className="dashboard-lower-grid">
        <Panel title="Today's executive snapshot">
          <div className="executive-snapshot-grid">
            {[["Bookings",snapshot.bookings],["Confirmed sessions",snapshot.confirmedSessions],["Completed today",snapshot.completedSessions],["Remaining",snapshot.remainingSessions],["Pending bookings",snapshot.pendingBookings],["Active healers",snapshot.activeHealers],["Pending reviews",snapshot.pendingReviews],["Urgent alerts",snapshot.urgentAlerts]].map(([label,value])=><div className="executive-snapshot-item" key={String(label)}><small>{String(label)}</small><strong>{String(value??0)}</strong></div>)}
          </div>
        </Panel>
        <Panel title="Operational action center">
          {alerts.length===0&&<p className="admin-muted">No urgent operational alerts.</p>}
          {alerts.slice(0,6).map((alert)=><div className="admin-list-row executive-alert" key={alert.type}><span><strong>{alert.title}</strong><small>{alert.recommendedAction}</small></span><span className={`admin-pill ${alert.priority==="HIGH"?"rose":"amber"}`}>{alert.count} · {alert.priority}</span><button className="admin-text-btn" onClick={()=>go(alert.target)}>Open <ChevronRight size={12}/></button></div>)}
        </Panel>
      </div>
      <div className="dashboard-lower-grid">
        <Panel title="Booking & session operations">
          <div className="executive-mini-grid">
            {[["Booking requests",bookingAnalytics.total],["Confirmed",bookingAnalytics.confirmed],["Pending",bookingAnalytics.pending],["Rescheduled",bookingAnalytics.rescheduled],["Cancelled",bookingAnalytics.cancelled],["Upcoming",bookingAnalytics.upcoming],["Sessions scheduled",sessionAnalytics.scheduled],["In progress",sessionAnalytics.inProgress],["Completed",sessionAnalytics.completed],["Missed",sessionAnalytics.missed],["Cancelled sessions",sessionAnalytics.cancelled],["Completion rate",sessionAnalytics.completionRate==null?"—":`${sessionAnalytics.completionRate}%`]].map(([label,value])=><div key={String(label)}><small>{String(label)}</small><strong>{String(value??0)}</strong></div>)}
          </div>
        </Panel>
        <Panel title="Case, approval & communication overview">
          <div className="executive-mini-grid">
            {[["Total cases",caseAnalytics.total],["Active cases",caseAnalytics.active],["Pending review",caseAnalytics.pendingReview],["On hold",caseAnalytics.onHold],["Urgent cases",caseAnalytics.urgentPriority],["Pending approvals",approvalAnalytics.pending],["Overdue reviews",approvalAnalytics.overdue],["Approved",approvalAnalytics.approved],["Messages sent",communicationAnalytics.sent],["Failed messages",communicationAnalytics.failed],["Delivery rate",communicationAnalytics.deliveryRate==null?"—":`${communicationAnalytics.deliveryRate}%`],["Packages nearing expiry",packageAnalytics.nearingExpiry]].map(([label,value])=><div key={String(label)}><small>{String(label)}</small><strong>{String(value??0)}</strong></div>)}
          </div>
        </Panel>
      </div>
      <div className="dashboard-lower-grid">
        <Panel title="Healer workload">
          {(data?.healerWorkload??[]).map((h)=><div className="admin-list-row" key={h.healerId}><span><strong>{h.name}</strong><small>{h.completedSessions} completed in period · {h.upcomingSessions} upcoming · {h.lifetimeSessions} lifetime</small></span></div>)}
          {!data?.healerWorkload?.length&&<p className="admin-muted">No healer workload records.</p>}
        </Panel>
        <Panel title="Selected-period trends">
          {trends.length>0?<div className="executive-trend-chart"><div className="chart-legend"><span><i className="legend-booked"/>Activity</span></div><div className="registration-chart">{trends.map((point)=><div className="registration-bar" key={point.date} title={`${point.date}: ${point.bookings} bookings, ${point.completedSessions} completed sessions`}><i style={{height:`${Math.max(8,Math.round(Math.max(point.customers,point.bookings,point.completedSessions)/maxTrend*100))}%`}}/><small>{point.date.slice(5)}</small></div>)}</div></div>:<p className="admin-muted">No trend data in this range.</p>}
        </Panel>
      </div>
    </Panel>
  </section>;
}

function AnalyticsPanel({ data }: { data: AdminAnalytics }) {
  return <>
    <PremiumAnalytics />
    <BaseAnalyticsPanel data={data}/>
  </>;
}

function PremiumAnalytics() {
  const [from,setFrom]=useState(()=>{const d=new Date();d.setDate(d.getDate()-29);return d.toISOString().slice(0,10);});
  const [to,setTo]=useState(todayInIndia());
  const [journey,setJourney]=useState<Record<string,any>|null>(null);
  const [error,setError]=useState("");
  const [timelineCustomer,setTimelineCustomer]=useState("");
  const [timeline,setTimeline]=useState<Array<Record<string,unknown>>>([]);
  useEffect(()=>{let alive=true;const q=`from=${from}&to=${to}`;void adminRequest<Record<string,any>>(`/admin/journey-analytics?${q}`)
    .then((j)=>{if(alive){setJourney(j);setError("");}})
    .catch(e=>{if(alive)setError(e instanceof Error?e.message:"Analytics could not be loaded.");});
    return()=>{alive=false;};},[from,to]);
  const js=journey?.engagement??{}, f=journey?.funnel??{};
  const packages=(journey?.packageUtilization??[]) as Array<Record<string,any>>;
  const followups=(journey?.followUpOpportunities??[]) as Array<Record<string,any>>;
  const lifecycle=journey?.lifecycleSummary??{};
  const retention=journey?.retention??{};
  const sessionEngagement=journey?.sessionEngagement??{};
  const episodes=journey?.episodeAnalytics??{};
  const segments=(journey?.customerSegments??[]) as Array<Record<string,any>>;
  const funnel=[["New customers",f.new_customers||0],["Bookings",f.customers_with_booking||0],["Trial attendees",f.trial_attendees||0],["Active packages",f.customers_with_active_package||0],["New cases",f.customers_with_new_case||0]] as Array<[string,number]>;
  const max=Math.max(1,...funnel.map(x=>x[1]));
  async function openCustomerTimeline(){if(!timelineCustomer)return;try{setTimeline(await adminRequest<Array<Record<string,unknown>>>(`/admin/customers/${timelineCustomer}/journey`));}catch(e){setError(e instanceof Error?e.message:"Customer timeline could not be loaded.");}}
  return <>
    <ClinicalAnalyticsWorkspace basePath="/admin"/>
    <Panel title="Client Journey & Retention Analytics">
      <div className="admin-form-row"><label>From<input type="date" value={from} onChange={e=>setFrom(e.target.value)}/></label><label>To<input type="date" value={to} onChange={e=>setTo(e.target.value)}/></label><span className="admin-muted">Inactive customers have had no completed session in at least 90 days.</span><button className="admin-button secondary" onClick={()=>void adminDownload(`/admin/journey-analytics/export?from=${from}&to=${to}`,"auralife-client-retention.csv")}>Export CSV</button></div>
      {error&&<p className="admin-error" role="alert">{error}</p>}
      <div className="admin-stat-grid">{[
        ["Total registered",lifecycle.total_registered_customers],
        ["New customers",lifecycle.new_customers],
        ["Active healing cases",lifecycle.active_cases],
        ["Customers in maintenance",lifecycle.customers_in_maintenance],
        ["Repeat customers",lifecycle.repeat_customers],
        ["Inactive customers",lifecycle.inactive_customers],
        ["Reactivated customers",lifecycle.reactivated_customers],
        ["Repeat booking rate",`${Number(retention.repeat_booking_rate||0).toFixed(1)}%`],
      ].map(([label,value])=><article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{String(value||0)}</strong></article>)}</div>
      <div className="dashboard-lower-grid">
        <Panel title="Session engagement"><div className="admin-list-row"><span><strong>{Number(sessionEngagement.completed_sessions||0)} completed</strong><small>{Number(sessionEngagement.attendance_rate||0).toFixed(1)}% attendance · {Number(sessionEngagement.session_completion_rate||0).toFixed(1)}% completion</small></span></div><div className="admin-list-row"><span><strong>{Number(sessionEngagement.missed_sessions||0)} missed</strong><small>{Number(sessionEngagement.cancelled_sessions||0)} cancelled · {Number(sessionEngagement.rescheduled_sessions||0)} rescheduled</small></span></div><div className="admin-list-row"><span><strong>{Number(sessionEngagement.average_gap_days||0).toFixed(1)} days</strong><small>Average gap between completed sessions</small></span></div></Panel>
        <Panel title="Episode analytics"><div className="admin-list-row"><span><strong>{Number(episodes.total_episodes||0)} total episodes</strong><small>{Number(episodes.active_episodes||0)} active · {Number(episodes.completed_episodes||0)} completed</small></span></div><div className="admin-list-row"><span><strong>{Number(episodes.average_episode_duration_days||0).toFixed(1)} days</strong><small>Average episode duration</small></span></div><div className="admin-list-row"><span><strong>{Number(episodes.average_completed_sessions_per_episode||0).toFixed(1)} sessions</strong><small>Completed per episode</small></span></div></Panel>
      </div>
      <div className="admin-stat-grid">{[["Customers with sessions",js.attended_customers],["Completed sessions",js.completed_sessions],["Missed sessions",js.missed_sessions],["Cancelled bookings",js.cancelled_bookings],["Inactive customers",js.inactive_customers]].map(([k,v])=><article className="admin-stat-card" key={String(k)}><div className="stat-top"><span>{k}</span></div><strong className="stat-value">{Number(v||0)}</strong></article>)}</div>
      <div className="admin-stat-grid">{[
        ["30-day retention",`${Number(retention.retention_30_day||0).toFixed(1)}%`],
        ["60-day retention",`${Number(retention.retention_60_day||0).toFixed(1)}%`],
        ["90-day retention",`${Number(retention.retention_90_day||0).toFixed(1)}%`],
        ["Maintenance conversion",`${Number(retention.maintenance_conversion_rate||0).toFixed(1)}%`],
        ["Reactivation rate",`${Number(retention.reactivation_rate||0).toFixed(1)}%`],
      ].map(([label,value])=><article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{String(value)}</strong></article>)}</div>
      <div className="dashboard-lower-grid"><Panel title="Customer journey funnel">{funnel.map(([label,value])=><div className="admin-list-row" key={label}><span><strong>{label}</strong><small>{value} customers</small><span style={{display:"block",height:7,width:`${Math.max(3,Math.round(value/max*100))}%`,background:"#4c9871",borderRadius:8,marginTop:7}}/></span></div>)}</Panel>
      <Panel title="Follow-up opportunities"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>LAST SESSION</th><th>ACTIVE CASES</th></tr></thead><tbody>{followups.slice(0,80).map(x=><tr key={String(x.customerId)}><td>{String(x.customerName)}</td><td>{x.lastSessionAt?new Date(String(x.lastSessionAt)).toLocaleDateString("en-IN"):"—"}</td><td>{String(x.activeCases)}</td></tr>)}</tbody></table></div>{followups.length===0&&<p className="admin-muted">No customers need follow-up under this rule.</p>}</Panel>
      <Panel title="Customer engagement segments"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>SEGMENT</th></tr></thead><tbody>{segments.slice(0,100).map(item=><tr key={String(item.customerId)}><td>{String(item.customerName)}</td><td>{String(item.segment)}</td></tr>)}</tbody></table></div>{segments.length===0&&<p className="admin-muted">No customer segments available.</p>}</Panel></div>
      <Panel title="Package session utilization"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PACKAGE</th><th>USED</th><th>REMAINING</th><th>STATUS</th><th>STAGE</th></tr></thead><tbody>{packages.slice(0,100).map(p=><tr key={String(p.packageId)}><td>{String(p.customerName)}</td><td>{String(p.packageName||"—")}</td><td>{String(p.sessionsUsed)} / {String(p.sessionsIncluded)}</td><td>{String(p.sessionsRemaining)}</td><td>{String(p.status)}</td><td>{String(p.lifecycleStage)}</td></tr>)}</tbody></table></div>{packages.length===0&&<p className="admin-muted">No packages found.</p>}</Panel>
      <Panel title="Case completion trends">{((journey?.caseCompletionTrends??[]) as Array<Record<string,any>>).map(point=><div className="admin-list-row" key={String(point.month)}><span>{point.month?new Date(`${String(point.month)}T00:00:00`).toLocaleDateString("en-IN",{month:"long",year:"numeric"}):""}</span><strong>{String(point.completedCases)} completed cases</strong></div>)}</Panel>
      <Panel title="Customer journey timeline"><div className="admin-form-row"><label>Customer<select value={timelineCustomer} onChange={e=>setTimelineCustomer(e.target.value)}><option value="">Choose follow-up customer</option>{followups.map(x=><option key={String(x.customerId)} value={String(x.customerId)}>{String(x.customerName)}</option>)}</select></label><button className="admin-button secondary" disabled={!timelineCustomer} onClick={()=>void openCustomerTimeline()}>Load timeline</button></div>{timeline.map((event,index)=><div className="admin-list-row" key={`${String(event.entityId)}-${index}`}><span><strong>{String(event.title)}</strong><small>{event.date?new Date(String(event.date)).toLocaleString("en-IN",{timeZone:"Asia/Kolkata"}):""} · {String(event.type)} · {String(event.description)}</small></span></div>)}{timelineCustomer&&timeline.length===0&&<p className="admin-muted">Choose Load timeline to view chronological customer events.</p>}</Panel>
    </Panel>
  </>;
}

function BaseAnalyticsPanel({ data }: { data: AdminAnalytics }) {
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
  const [sourceAppointmentId, setSourceAppointmentId] = useState("");
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [healingPlanId, setHealingPlanId] = useState("");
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
    let reason = "Status changed from case workspace";
    if (nextStatus === "CLOSED" || nextStatus === "REOPENED") {
      const suppliedReason = window.prompt(
        nextStatus === "CLOSED"
          ? "Enter a reason for closing this case:"
          : "Enter a reason for reopening this case:"
      );
      if (!suppliedReason?.trim()) return;
      reason = suppliedReason.trim();
    }
    await adminRequest(`/admin/cases/${selectedId}/status`, {
      method: "PATCH",
      body: JSON.stringify({ status: nextStatus, reason }),
    });
    await load();
    await openCase(selectedId);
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
      <select className="admin-select" value={status} onChange={(e) => { setStatus(e.target.value); }}><option value="">All statuses</option>{["DRAFT","PENDING_REVIEW","APPROVED","ACTIVE","ON_HOLD","COMPLETED","CLOSED","REOPENED","CANCELLED"].map((item) => <option key={item}>{item}</option>)}</select>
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
          <div className="customer-profile-header"><div><strong>{String(detail.title)}</strong><small className="mono">{String(detail.caseRef)} · {String(detail.customerName)}</small></div><div className="row-actions"><select className="admin-select" value={String(detail.status)} onChange={(e) => void updateStatus(e.target.value)}>{["DRAFT","PENDING_REVIEW","APPROVED","ACTIVE","ON_HOLD","COMPLETED","CLOSED","REOPENED","CANCELLED"].map((item) => <option key={item}>{item}</option>)}</select></div></div>
          <div className="profile-tabs">{["Overview","Bookings","Sessions","Healers","Progress","Documents","Billing","Timeline","History"].map((name) => <button key={name} className={tab === name ? "active" : ""} onClick={() => setTab(name)}>{name}</button>)}</div>
          <div className="profile-tab-content">
            {tab === "Overview" && <div className="profile-info-grid">
              <div className="info-field"><small>Customer</small><strong>{String(detail.customerName)}</strong></div><div className="info-field"><small>Category</small><strong>{String(detail.category || "—")}</strong></div><div className="info-field"><small>Subcategory</small><strong>{String(detail.subcategory || "—")}</strong></div><div className="info-field"><small>Program</small><strong>{String(detail.program || "—")}</strong></div><div className="info-field"><small>Assigned healer</small><strong>{String(detail.healerName || "Not assigned")}</strong></div><div className="info-field"><small>Start date</small><strong>{detail.startDate ? displayDate(String(detail.startDate)) : "—"}</strong></div><div className="info-field"><small>Priority</small><strong>{String(detail.priority)}</strong></div><div className="info-field"><small>Preferred format / language</small><strong>{String(detail.preferredSessionFormat)} · {String(detail.preferredLanguage)}</strong></div>
              <div className="info-field"><small>Primary wellness concern</small><strong>{String(detail.primaryConcern || "—")}</strong></div><div className="info-field"><small>Goals and expectations</small><strong>{String(detail.customerGoals || "—")}</strong></div><div className="info-field"><small>Background information</small><strong>{String(detail.backgroundInformation || "—")}</strong></div><div className="info-field"><small>Special instructions</small><strong>{String(detail.specialInstructions || "—")}</strong></div>
            </div>}
            {tab === "Progress" && <ProgressPanel caseId={selectedId}
              request={adminRequest} basePath="/admin/cases" canEdit
              downloadReport={adminDownload}/>}
            {tab === "Bookings" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>STATUS</th><th>SCHEDULED</th></tr></thead><tbody>{((detail.bookings as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.status)}</td><td>{item.scheduledStartAt ? displayDate(String(item.scheduledStartAt)) : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Sessions" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>BOOKING</th><th>STATUS</th><th>ACTUAL START</th><th>DURATION</th></tr></thead><tbody>{((detail.sessions as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.bookingReference)}</td><td>{String(item.status)}</td><td>{item.actualStartAt ? displayDate(String(item.actualStartAt)) : "—"}</td><td>{item.durationMinutes ? `${item.durationMinutes} min` : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Healers" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>HEALER</th><th>ASSIGNED</th><th>UNASSIGNED</th><th>REASON</th></tr></thead><tbody>{((detail.assignmentHistory as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td>{String(item.healerName)}</td><td>{item.assignedAt ? displayDate(String(item.assignedAt)) : "—"}</td><td>{item.unassignedAt ? displayDate(String(item.unassignedAt)) : "Current"}</td><td>{String(item.reason || "—")}</td></tr>)}</tbody></table></div>}
            {tab === "Documents" && <div className="document-list">{((detail.documents as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <div className="document-row" key={String(item.id)}><FileText size={15}/><span><strong>{String(item.fileName)}</strong><small>{item.sharedWithCustomer ? "Shared with customer" : "Internal document"}</small></span><button className="admin-text-btn" onClick={() => void adminDownload(`/admin/documents/${String(item.id)}`, String(item.fileName))}>View</button></div>)}</div>}
            {tab === "Billing" && <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>AMOUNT</th><th>METHOD</th><th>STATUS</th><th>PAID</th></tr></thead><tbody>{((detail.payments as CaseItem[] | undefined) ?? []).map((item: CaseItem) => <tr key={String(item.id)}><td className="mono">{String(item.paymentReference || "—")}</td><td>{String(item.currency)} {Number(item.amount).toFixed(2)}</td><td>{String(item.paymentMethod)}</td><td>{String(item.status)}</td><td>{item.paidAt ? displayDate(String(item.paidAt)) : "—"}</td></tr>)}</tbody></table></div>}
            {tab === "Timeline" && <SessionTimelinePanel
              caseId={selectedId}
              request={adminRequest}
              downloadReport={adminDownload}
              onOpenProgress={() => setTab("Progress")}
              onOpenSession={() => setTab("Sessions")}/>}
            {tab === "History" && <AuditHistoryTimeline caseEpisodeId={selectedId} title="Case activity history"/>}
          </div>
        </>}
      </div>
    </div>
  </Panel>;
}

function CustomerSessions({ detail, onRefresh }: {
  detail: CustomerProfileDetail;
  onRefresh: () => Promise<void>;
}) {
  const sessions = detail.sessions as Array<Record<string, unknown>>;
  const [caseFilter, setCaseFilter] = useState("");
  const [healerFilter, setHealerFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [fromDate, setFromDate] = useState("");
  const [toDate, setToDate] = useState("");
  const [selectedSession, setSelectedSession] = useState<Record<string, unknown> | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [bookingId, setBookingId] = useState("");
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [rescheduleDate, setRescheduleDate] = useState("");

  const sessionText = useCallback((item: Record<string, unknown>, key: string, fallback = "—") => {
    const value = item[key];
    return value === null || value === undefined || value === "" ? fallback : String(value);
  }, []);
  const sessionDate = useCallback((item: Record<string, unknown>) =>
    sessionText(item, "actualStartAt", sessionText(item, "scheduledStartAt",
      sessionText(item, "requestedStartAt", "—"))), [sessionText]);
  const statusOf = useCallback((item: Record<string, unknown>) =>
    sessionText(item, "status", "SCHEDULED"), [sessionText]);
  const caseRef = (caseId: string) =>
    detail.cases.find((item) => item.id === caseId)?.caseRef ?? caseId;

  const filteredSessions = useMemo(() => sessions.filter((item) => {
    const caseId = sessionText(item, "caseEpisodeId", "");
    const healer = sessionText(item, "healerName", "");
    const status = statusOf(item);
    const date = sessionDate(item);
    if (caseFilter && caseId !== caseFilter) return false;
    if (healerFilter && healer !== healerFilter) return false;
    if (statusFilter && status !== statusFilter) return false;
    if (fromDate && date && date.slice(0, 10) < fromDate) return false;
    if (toDate && date && date.slice(0, 10) > toDate) return false;
    return true;
  }).sort((a, b) => sessionDate(b).localeCompare(sessionDate(a))), [
    sessions, caseFilter, healerFilter, statusFilter, fromDate, toDate,
    sessionDate, sessionText, statusOf,
  ]);

  const summary = useMemo(() => {
    const completed = sessions.filter((item) => statusOf(item) === "COMPLETED").length;
    const remaining = detail.cases.reduce((total, item) => {
      const maintenanceRemaining = item.maintenancePackageType
        ? item.maintenanceRemaining : null;
      if (typeof maintenanceRemaining === "number") return total + maintenanceRemaining;
      const entitlement = item.sessionEntitlement ?? 18;
      const caseCompleted = item.completedSessions
        ?? sessions.filter((session) =>
          sessionText(session, "caseEpisodeId") === item.id
          && statusOf(session) === "COMPLETED"
          && sessionText(session, "bookingType") !== "FREE_TRIAL").length;
      return total + Math.max(0, entitlement - caseCompleted);
    }, 0);
    return {
      total: sessions.length,
      scheduled: sessions.filter((item) => statusOf(item) === "SCHEDULED").length,
      completed,
      pending: sessions.filter((item) =>
        ["SCHEDULED", "RESCHEDULED", "IN_PROGRESS"].includes(statusOf(item))).length,
      cancelled: sessions.filter((item) => statusOf(item) === "CANCELLED").length,
      missed: sessions.filter((item) => statusOf(item) === "MISSED").length,
      remaining,
    };
  }, [detail.cases, sessions, statusOf, sessionText]);

  const healerOptions = useMemo(() =>
    Array.from(new Set(sessions.map((item) => sessionText(item, "healerName", ""))))
      .filter(Boolean).sort(), [sessions, sessionText]);

  const availableBookings = useMemo(() =>
    (detail.bookings as Array<Record<string, unknown>>).filter((booking) =>
      sessionText(booking, "caseEpisodeId", "") !== ""
      && ["CONFIRMED", "RESCHEDULED"].includes(sessionText(booking, "status"))
      && !sessions.some((session) =>
        sessionText(session, "appointmentId") === sessionText(booking, "id"))), [
    detail.bookings, sessions, sessionText,
  ]);

  async function createSession() {
    if (!bookingId) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/customers/${detail.profile.id}/sessions`, {
        method: "POST",
        body: JSON.stringify({ appointmentId: bookingId }),
      });
      setBookingId("");
      setCreateOpen(false);
      await onRefresh();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not create the session.");
    } finally {
      setBusy(false);
    }
  }

  async function updateStatus(session: Record<string, unknown>, status: string) {
    setBusy(true);
    setError("");
    try {
      if (status === "RESCHEDULED") {
        await adminRequest(`/admin/appointments/${sessionText(session, "appointmentId")}/status`, {
          method: "PATCH",
          body: JSON.stringify({
            status,
            healerId: sessionText(session, "healerId", "") || null,
            scheduledStartAt: dateTimeLocalToIndiaIso(rescheduleDate),
            reason: "Rescheduled from Customer Profile Sessions",
          }),
        });
      } else if (status === "CANCELLED") {
        await adminRequest(`/admin/appointments/${sessionText(session, "appointmentId")}/status`, {
          method: "PATCH",
          body: JSON.stringify({
            status,
            reason: "Cancelled from Customer Profile Sessions",
          }),
        });
      } else {
        await adminRequest(`/admin/sessions/${sessionText(session, "id")}/status`, {
          method: "PATCH",
          body: JSON.stringify({ status }),
        });
      }
      setRescheduleOpen(false);
      await onRefresh();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not update the session.");
    } finally {
      setBusy(false);
    }
  }

  function openReschedule(session: Record<string, unknown>) {
    const scheduled = sessionText(session, "scheduledStartAt",
      sessionText(session, "requestedStartAt", ""));
    setRescheduleDate(scheduled === "—" ? "" : dateTimeInputInIndia(scheduled));
    setSelectedSession(session);
    setRescheduleOpen(true);
  }

  const summaryCards = [
    ["Total Sessions", summary.total, "neutral"],
    ["Scheduled Sessions", summary.scheduled, "green"],
    ["Completed Sessions", summary.completed, "green"],
    ["Pending Sessions", summary.pending, "amber"],
    ["Cancelled Sessions", summary.cancelled, "rose"],
    ["Missed / No-Show", summary.missed, "rose"],
    ["Remaining Sessions", summary.remaining, "blue"],
  ] as const;

  return <div className="premium-session-tab">
    <div className="premium-session-heading">
      <div><span className="admin-eyebrow">CUSTOMER PROFILE</span><h3>Sessions</h3><p>Case-wise session history, limits and status management.</p></div>
      <button type="button" className="admin-button primary" disabled={busy || !availableBookings.length}
        onClick={() => setCreateOpen((value) => !value)}><Plus size={14}/> Create session</button>
    </div>
    {error && <p className="admin-error" role="alert">{error}</p>}
    {createOpen && <div className="premium-session-create">
      <label>Confirmed booking<select value={bookingId} onChange={(event) => setBookingId(event.target.value)}>
        <option value="">Select a booking</option>
        {availableBookings.map((booking) => <option key={sessionText(booking, "id")} value={sessionText(booking, "id")}>
          {sessionText(booking, "bookingReference")} · {caseRef(sessionText(booking, "caseEpisodeId"))}
        </option>)}
      </select></label>
      <button type="button" className="admin-button primary" disabled={busy || !bookingId}
        onClick={() => void createSession()}>Create scheduled session</button>
    </div>}
    <section className="premium-session-summary" aria-label="Session summary">
      {summaryCards.map(([label, value, tone]) => <article className={`premium-session-card ${tone}`} key={label}>
        <span>{label}</span><strong>{value}</strong>
      </article>)}
    </section>
    <section className="premium-case-session-grid" aria-label="Case-wise session counts">
      {detail.cases.map((item) => {
        const caseSessions = sessions.filter((session) =>
          sessionText(session, "caseEpisodeId") === item.id);
        const completed = item.completedSessions
          ?? caseSessions.filter((session) => statusOf(session) === "COMPLETED").length;
        const remaining = item.maintenancePackageType
          ? item.maintenanceRemaining ?? 0
          : item.remainingSessions ?? Math.max(0, (item.sessionEntitlement ?? 18) - completed);
        return <article key={item.id}>
          <div><strong>{item.caseRef}</strong><small>{item.status}</small></div>
          <span>{completed} completed · {remaining} remaining</span>
          {item.maintenancePackageType && <small>{item.maintenancePackageType.replaceAll("_", " ")} maintenance</small>}
        </article>;
      })}
    </section>
    <section className="premium-session-filters">
      <label>Case<select value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}>
        <option value="">All cases</option>{detail.cases.map((item) =>
          <option key={item.id} value={item.id}>{item.caseRef}</option>)}
      </select></label>
      <label>Healer<select value={healerFilter} onChange={(event) => setHealerFilter(event.target.value)}>
        <option value="">All healers</option>{healerOptions.map((item) =>
          <option key={item}>{item}</option>)}
      </select></label>
      <label>From<input type="date" value={fromDate} onChange={(event) => setFromDate(event.target.value)}/></label>
      <label>To<input type="date" value={toDate} onChange={(event) => setToDate(event.target.value)}/></label>
      <label>Status<select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
        <option value="">All statuses</option>
        {["SCHEDULED","RESCHEDULED","IN_PROGRESS","COMPLETED","CANCELLED","MISSED"].map((item) =>
          <option key={item}>{item}</option>)}
      </select></label>
    </section>
    <div className="admin-table-wrap">
      <table className="admin-table">
        <thead><tr><th>SESSION</th><th>TYPE</th><th>DATE & TIME</th><th>CASE / PROGRAM</th><th>HEALER</th><th>FORMAT</th><th>DURATION</th><th>STATUS</th><th/></tr></thead>
        <tbody>{filteredSessions.map((session) => <tr key={sessionText(session, "id")} onClick={() => setSelectedSession(session)}>
          <td><strong>{sessionText(session, "bookingType") === "FREE_TRIAL" ? "Free Trial" : `Session ${sessionText(session, "sessionNumber")}`}</strong><small className="mono">{sessionText(session, "id").slice(0, 8)}</small></td>
          <td>{sessionText(session, "bookingType") === "FREE_TRIAL" ? "FREE_TRIAL" : "PAID / REGULAR"}</td>
          <td>{sessionDate(session) === "—" ? "—" : displayDate(sessionDate(session))}</td>
          <td>{caseRef(sessionText(session, "caseEpisodeId"))}<small>{sessionText(session, "program")}</small></td>
          <td>{sessionText(session, "healerName", "Unassigned")}</td>
          <td>{sessionText(session, "sessionFormat") === "IN_PERSON" ? "In-Person" : "Distance"}</td>
          <td>{sessionText(session, "durationMinutes") === "—" ? "—" : `${sessionText(session, "durationMinutes")} min`}</td>
          <td><span className={`admin-pill ${statusTone(statusOf(session))}`}>{statusOf(session).replaceAll("_", " ")}</span></td>
          <td><button type="button" className="admin-button secondary tiny" onClick={(event) => {
            event.stopPropagation(); setSelectedSession(session);
          }}>View</button></td>
        </tr>)}</tbody>
      </table>
      {!filteredSessions.length && <p className="admin-empty">No sessions match these filters.</p>}
    </div>
    {selectedSession && <section className="premium-session-detail">
      <div className="premium-session-detail-head">
        <div><span className="admin-eyebrow">SESSION DETAILS</span><h3>Session {sessionText(selectedSession, "sessionNumber")}</h3></div>
        <button type="button" className="admin-button secondary tiny" onClick={() => setSelectedSession(null)}><X size={13}/> Close</button>
      </div>
      <div className="premium-session-detail-grid">
        {[
          ["Session ID", sessionText(selectedSession, "id")],
          ["Customer ID", sessionText(selectedSession, "customerId")],
          ["Case ID", sessionText(selectedSession, "caseEpisodeId")],
          ["Booking Reference", sessionText(selectedSession, "bookingReference")],
          ["Booking Type", sessionText(selectedSession, "bookingType")],
          ["Session Number", sessionText(selectedSession, "sessionNumber")],
          ["Session Date", sessionDate(selectedSession) === "—" ? "—" : displayDate(sessionDate(selectedSession))],
          ["Start Time", selectedSession.actualStartAt ? displayDate(String(selectedSession.actualStartAt)) : "—"],
          ["End Time", selectedSession.actualEndAt ? displayDate(String(selectedSession.actualEndAt)) : "—"],
          ["Duration", selectedSession.durationMinutes ? `${String(selectedSession.durationMinutes)} min` : "—"],
          ["Session Format", sessionText(selectedSession, "sessionFormat") === "IN_PERSON" ? "In-Person" : "Distance"],
          ["Assigned Healer", sessionText(selectedSession, "healerName", "Unassigned")],
          ["Status", statusOf(selectedSession)],
          ["Created", selectedSession.createdAt ? displayDate(String(selectedSession.createdAt)) : "—"],
          ["Last Updated", selectedSession.updatedAt ? displayDate(String(selectedSession.updatedAt)) : "—"],
        ].map(([label, value]) => <div className="info-field" key={label}><small>{label}</small><strong>{value}</strong></div>)}
      </div>
      <div className="premium-session-actions">
        {["SCHEDULED", "RESCHEDULED"].includes(statusOf(selectedSession)) &&
          <button type="button" className="admin-button secondary" disabled={busy}
            onClick={() => void updateStatus(selectedSession, "IN_PROGRESS")}>Start session</button>}
        {["SCHEDULED", "RESCHEDULED", "IN_PROGRESS"].includes(statusOf(selectedSession)) &&
          <button type="button" className="admin-button secondary" disabled={busy}
            onClick={() => openReschedule(selectedSession)}>Reschedule</button>}
        {["SCHEDULED", "RESCHEDULED", "IN_PROGRESS"].includes(statusOf(selectedSession)) &&
          <button type="button" className="admin-button danger" disabled={busy}
            onClick={() => {
              if (window.confirm("Cancel this scheduled session?")) void updateStatus(selectedSession, "CANCELLED");
            }}>Cancel session</button>}
        {["SCHEDULED", "RESCHEDULED"].includes(statusOf(selectedSession)) &&
          <button type="button" className="admin-button secondary" disabled={busy}
            onClick={() => void updateStatus(selectedSession, "MISSED")}>Mark no-show</button>}
      </div>
      {rescheduleOpen && <div className="premium-session-reschedule">
        <label>New date & time<input type="datetime-local" value={rescheduleDate}
          onChange={(event) => setRescheduleDate(event.target.value)}/></label>
        <button type="button" className="admin-button primary" disabled={busy || !rescheduleDate}
          onClick={() => void updateStatus(selectedSession, "RESCHEDULED")}>Save reschedule</button>
      </div>}
      <div className="premium-session-notes">
        <h4>Session observations & progress notes</h4>
        {selectedSession.sessionNotes && !(selectedSession.sessionNotes as Record<string, unknown>).error
          ? <div>{Object.entries(selectedSession.sessionNotes as Record<string, unknown>).map(([key, value]) =>
            <div className="info-field" key={key}><small>{key.replaceAll(/([A-Z])/g, " $1").trim()}</small><strong>{String(value || "—")}</strong></div>)}</div>
          : <p>{selectedSession.sessionNotes
            ? String((selectedSession.sessionNotes as Record<string, unknown>).error)
            : "No internal session documentation is available."}</p>}
      </div>
      <div className="premium-session-history">
        <h4>Status history</h4>
        {((selectedSession.statusHistory ?? []) as Array<Record<string, unknown>>).map((item) =>
          <div key={sessionText(item, "id")}><span className={`admin-pill ${statusTone(sessionText(item, "status"))}`}>
            {sessionText(item, "status").replaceAll("_", " ")}</span>
          <strong>{sessionText(item, "actorEmail", "System")}</strong>
          <small>{item.createdAt ? displayDate(String(item.createdAt)) : "—"} · {sessionText(item, "actorRole", "SYSTEM")}</small></div>)}
        {!((selectedSession.statusHistory ?? []) as Array<Record<string, unknown>>).length &&
          <p>No status history has been recorded.</p>}
      </div>
      <AuditHistoryTimeline sessionId={sessionText(selectedSession, "id")}
        title={`Session ${sessionText(selectedSession, "sessionNumber")} audit history`}/>
    </section>}
  </div>;
}

type HealerAssignmentCandidate = {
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

function CustomerHealersTab({
  detail,
  onRefresh,
}: {
  detail: CustomerProfileDetail;
  healers: AdminHealer[];
  onRefresh: () => Promise<void>;
}) {
  const [caseFilter, setCaseFilter] = useState("");
  const [view, setView] = useState<"CURRENT" | "PREVIOUS">("CURRENT");
  const [assignmentOpen, setAssignmentOpen] = useState(false);
  const [selectedCaseId, setSelectedCaseId] = useState("");
  const [selectedHealerIds, setSelectedHealerIds] = useState<string[]>([]);
  const [assignmentType, setAssignmentType] = useState<"PRIMARY" | "SUPPORTING">("PRIMARY");
  const [replacementAssignment, setReplacementAssignment] = useState<CustomerHealerAssignment | null>(null);
  const [candidates, setCandidates] = useState<HealerAssignmentCandidate[]>([]);
  const [candidateLoading, setCandidateLoading] = useState(false);
  const [startDate, setStartDate] = useState(todayInIndia());
  const [endDate, setEndDate] = useState("");
  const [reason, setReason] = useState("");
  const [assignmentNotes, setAssignmentNotes] = useState("");
  const [availabilityMessage, setAvailabilityMessage] = useState("");
  const [historyOpen, setHistoryOpen] = useState(false);
  const [removeTarget, setRemoveTarget] = useState<CustomerHealerAssignment | null>(null);
  const [removeReason, setRemoveReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const assignments = detail.healers;
  const currentAssignments = assignments.filter((item) =>
    ["ACTIVE", "PENDING", "ON_HOLD", "REASSIGNMENT_REQUESTED"].includes(item.status));
  const previousAssignments = assignments.filter((item) =>
    ["COMPLETED", "REASSIGNED", "CANCELLED", "REMOVED"].includes(item.status));
  const visibleAssignments = (view === "CURRENT" ? currentAssignments : previousAssignments)
    .filter((item) => !caseFilter || item.caseEpisodeId === caseFilter);
  const summary = {
    total: new Set(assignments.map((item) => item.healerId)).size,
    active: currentAssignments.filter((item) => item.status === "ACTIVE").length,
    completed: assignments.filter((item) => item.status === "COMPLETED").length,
    pending: currentAssignments.filter((item) => item.status === "PENDING").length,
    reassigned: assignments.filter((item) =>
      Boolean(item.reassignedFromAssignmentId)
      || (item.status === "REASSIGNED" && !item.reassignedFromAssignmentId)).length,
  };

  function openAssignment(
    caseId = "",
    type: "PRIMARY" | "SUPPORTING" = "PRIMARY",
    replacement: CustomerHealerAssignment | null = null,
  ) {
    setSelectedCaseId(caseId || detail.cases[0]?.id || "");
    setSelectedHealerIds([]);
    setAssignmentType(type);
    setReplacementAssignment(replacement);
    setCandidates([]);
    setCandidateLoading(Boolean(caseId || detail.cases[0]?.id));
    setStartDate(todayInIndia());
    setEndDate("");
    setReason("");
    setAssignmentNotes("");
    setAvailabilityMessage("");
    setError("");
    setAssignmentOpen(true);
  }

  function toggleHealer(healerId: string) {
    setSelectedHealerIds((ids) => ids[0] === healerId ? [] : [healerId]);
  }

  useEffect(() => {
    if (!assignmentOpen || !selectedCaseId || !startDate) return;
    let active = true;
    adminRequest<HealerAssignmentCandidate[]>(
      `/admin/healer-assignments/candidates?caseId=${encodeURIComponent(selectedCaseId)}&startDate=${encodeURIComponent(startDate)}`,
    ).then((items) => {
      if (active) setCandidates(items);
    }).catch((candidateError) => {
      if (active) setError(candidateError instanceof Error
        ? candidateError.message : "Eligible healers could not be loaded.");
    }).finally(() => {
      if (active) setCandidateLoading(false);
    });
    return () => { active = false; };
  }, [assignmentOpen, selectedCaseId, startDate]);

  async function checkAvailability() {
    if (!selectedCaseId || selectedHealerIds.length === 0 || !startDate) {
      setError("Select a case, at least one healer and a start date.");
      return;
    }
    const candidate = candidates.find((item) => item.healerId === selectedHealerIds[0]);
    setAvailabilityMessage(candidate?.eligible
      ? "Eligibility and availability are confirmed for the assignment start date."
      : candidate?.ineligibilityReasons.join(" ") || "Refresh healer eligibility before saving.");
  }

  async function saveAssignment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedCaseId || selectedHealerIds.length === 0) {
      setError("Select a case and at least one healer.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/cases/${selectedCaseId}/healers`, {
        method: "PATCH",
        body: JSON.stringify({
          healerIds: selectedHealerIds,
          assignmentType,
          replacesAssignmentId: replacementAssignment?.id ?? null,
          reason: reason.trim(),
          startDate,
          endDate: endDate || null,
          assignmentNotes: assignmentNotes.trim() || null,
        }),
      });
      setAssignmentOpen(false);
      await onRefresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not save the healer assignment.");
    } finally {
      setBusy(false);
    }
  }

  async function removeAssignment() {
    if (!removeTarget || !removeReason.trim()) {
      setError("A removal reason is required.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/cases/${removeTarget.caseEpisodeId}/healers/${removeTarget.id}`, {
        method: "DELETE",
        body: JSON.stringify({ reason: removeReason.trim() }),
      });
      setRemoveTarget(null);
      setRemoveReason("");
      await onRefresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not remove the healer assignment.");
    } finally {
      setBusy(false);
    }
  }

  const summaryCards = [
    ["Healers assigned", summary.total],
    ["Currently active", summary.active],
    ["Completed", summary.completed],
    ["Pending", summary.pending],
    ["Reassigned", summary.reassigned],
  ] as const;

  return <section className="premium-healers">
    <div className="healer-summary-grid">
      {summaryCards.map(([label, value]) => <article key={label}>
        <small>{label}</small><strong>{value}</strong>
      </article>)}
    </div>
    <div className="healer-toolbar">
      <div>
        <h3>Case-wise healer allocation</h3>
        <p>Current and previous assignments remain independent for every case.</p>
      </div>
      <div>
        <label>Case filter<select value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}>
          <option value="">All cases</option>
          {detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}
        </select></label>
        <button className="admin-button primary" type="button" onClick={() => openAssignment()}>
          <Plus size={13}/> Assign healer
        </button>
      </div>
    </div>
    {error && <p className="admin-error" role="alert">{error}</p>}
    <div className="healer-view-switch">
      <button className={view === "CURRENT" ? "active" : ""} onClick={() => setView("CURRENT")}>
        Current assignments <span>{currentAssignments.length}</span>
      </button>
      <button className={view === "PREVIOUS" ? "active" : ""} onClick={() => setView("PREVIOUS")}>
        Previous assignments <span>{previousAssignments.length}</span>
      </button>
      <button className="history-toggle" onClick={() => setHistoryOpen((open) => !open)}>
        {historyOpen ? "Hide" : "View"} assignment history
      </button>
    </div>
    {visibleAssignments.length === 0
      ? <div className="healer-empty"><Users size={24}/><strong>No {view.toLocaleLowerCase()} assignments</strong><small>Use Assign healer to create a case-specific allocation.</small></div>
      : <div className="healer-card-grid">
          {visibleAssignments.map((item) => <article className="healer-profile-card" key={item.id}>
            <header>
              {item.profilePhotoUrl
                ? <Image src={item.profilePhotoUrl} alt={item.healerName} width={64} height={64} unoptimized/>
                : <span className="healer-avatar">{item.healerName.split(" ").map((part) => part[0]).join("").slice(0, 2)}</span>}
              <div><strong>{item.healerName}</strong><small>{item.professionalDesignation || "AuraLife healer"}</small><span className={`admin-pill ${item.healerActive ? "green" : "rose"}`}>{item.healerActive ? "Active" : "Inactive"}</span></div>
              <span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span>
            </header>
            <div className="healer-profile-grid">
              <div><small>Healer ID</small><strong className="mono">{item.healerId}</strong></div>
              <div><small>Case ID / reference</small><strong>{item.caseRef}<span>{item.caseEpisodeId}</span></strong></div>
              <div><small>Assignment type</small><strong>{item.assignmentType === "PRIMARY" ? "Primary healer" : "Supporting healer"}</strong></div>
              <div><small>Assignment date</small><strong>{displayDate(item.assignedAt)}</strong></div>
              <div><small>Start / end</small><strong>{item.startDate || "—"} · {item.endDate || "Open"}</strong></div>
              <div><small>Session format</small><strong>{item.assignedSessionFormat.replaceAll("_", " ")}</strong></div>
              <div><small>Availability</small><strong>{item.availabilitySummary || "On request"}</strong></div>
              <div><small>Languages</small><strong>{item.languagesSupported.join(", ") || "Not listed"}</strong></div>
              <div><small>Contact (authorized)</small><strong>{item.contactEmail || "Not listed"}</strong></div>
            </div>
            {item.qualificationsVerified && item.approvedQualifications.length > 0 &&
              <div className="healer-qualifications"><small>Verified qualifications</small><strong>{item.approvedQualifications.join(", ")}</strong></div>}
            {item.assignmentNotes && <p className="healer-note"><small>Internal assignment notes</small>{item.assignmentNotes}</p>}
            {item.previousHealerName && <p className="healer-reassignment">Previously assigned: {item.previousHealerName}</p>}
            {historyOpen && item.statusHistory.map((event, index) => <p className="healer-reassignment" key={`${event.changedAt}-${index}`}>
              {event.fromStatus ? `${event.fromStatus} → ` : ""}{event.toStatus} · {displayDate(event.changedAt)} · {event.changedByName || "Administrator"} · {event.reason}
            </p>)}
            {view === "CURRENT" && <div className="healer-card-actions">
              <button className="admin-button secondary" onClick={() => openAssignment(
                item.caseEpisodeId, item.assignmentType, item)}>Reassign healer</button>
              <button className="admin-button danger" onClick={() => { setRemoveTarget(item); setRemoveReason(""); }}>Remove</button>
            </div>}
          </article>)}
        </div>}
    {historyOpen && <div className="healer-history">
      <h3>Chronological assignment history</h3>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>ASSIGNMENT</th><th>CASE</th><th>HEALER CHANGE</th><th>DATE / END</th><th>REASON</th><th>RESPONSIBLE USER</th></tr></thead><tbody>
        {assignments.filter((item) => !caseFilter || item.caseEpisodeId === caseFilter).map((item) =>
          <tr key={item.id}>
            <td className="mono">{item.id}<small>{item.status}</small></td>
            <td>{item.caseRef}<small>{item.caseEpisodeId}</small></td>
            <td>{item.previousHealerName ? `${item.previousHealerName} → ` : "Original → "}{item.healerName}<small>{item.assignmentType}</small></td>
            <td>{displayDate(item.assignedAt)}<small>{item.endDate ? `Ended ${item.endDate}` : item.unassignedAt ? displayDate(item.unassignedAt) : "Current"}</small></td>
            <td>{item.reason || "—"}</td>
            <td>{item.assignedByName || item.assignedBy || "System"}</td>
          </tr>)}
      </tbody></table></div>
    </div>}
    {assignmentOpen && <div className="healer-assignment-form">
      <h3>{replacementAssignment ? "Reassign healer" : "Assign healer to case"}</h3>
      <form className="admin-form" onSubmit={saveAssignment}>
        <label>Case<select required value={selectedCaseId} onChange={(event) => {
          setSelectedCaseId(event.target.value); setCandidates([]); setCandidateLoading(true);
        }}>
          <option value="">Select case</option>
          {detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}
        </select></label>
        <div className="admin-form-row">
          <label>Assignment type<select value={assignmentType} onChange={(event) => setAssignmentType(event.target.value as "PRIMARY" | "SUPPORTING")}>
            <option value="PRIMARY">Primary healer</option><option value="SUPPORTING">Supporting healer</option>
          </select></label>
          <label>Start date<input required type="date" value={startDate} onChange={(event) => {
            setStartDate(event.target.value); setCandidates([]); setCandidateLoading(true);
          }}/></label>
          <label>End date (optional)<input type="date" value={endDate} min={startDate} onChange={(event) => setEndDate(event.target.value)}/></label>
        </div>
        {replacementAssignment && <p className="admin-muted">
          Replacing {replacementAssignment.healerName} · {replacementAssignment.assignmentType.toLowerCase()} ·
          {replacementAssignment.startDate || "Start date not recorded"} – {replacementAssignment.endDate || "Current"}
        </p>}
        <fieldset className="healer-checkboxes"><legend>Eligible healer comparison · select one</legend>
          {candidateLoading && <p className="admin-muted">Checking verification, case fit and availability…</p>}
          {candidates.map((item) => <label key={item.healerId} className={!item.eligible ? "ineligible" : ""}>
            <input type="radio" name="assignment-healer" checked={selectedHealerIds.includes(item.healerId)}
              disabled={!item.eligible} onChange={() => toggleHealer(item.healerId)}/>
            {item.profilePhotoUrl
              ? <Image src={item.profilePhotoUrl} alt="" width={42} height={42} unoptimized/>
              : <span className="healer-avatar">{item.healerName.split(" ").map((part) => part[0]).join("").slice(0, 2)}</span>}
            <span><strong>{item.healerName}</strong><small>{item.designation || "AuraLife healer"} · {item.experienceYears} years</small>
              <small>{item.qualificationsVerified ? item.qualifications.join(", ") || "Verified" : "Unverified"} · {item.sessionFormat.replaceAll("_", " ")} · {item.languages.join(", ") || "Languages not listed"}</small>
              <small>{item.available ? "Available on start date" : "Unavailable"} · {item.currentWorkload} active assignment(s)</small>
              {!item.eligible && <small>{item.ineligibilityReasons.join(" ")}</small>}
            </span>
          </label>)}
          {!candidateLoading && candidates.length === 0 && <p className="admin-muted">No healer profiles are available.</p>}
        </fieldset>
        <label>Reason for assignment / change<textarea required maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)}/></label>
        <label>Assignment notes<textarea maxLength={2000} value={assignmentNotes} onChange={(event) => setAssignmentNotes(event.target.value)}/></label>
        <div className="healer-form-actions">
          <button type="button" className="admin-button secondary" disabled={busy} onClick={() => void checkAvailability()}>Check availability</button>
          {availabilityMessage && <small>{availabilityMessage}</small>}
          <div><button type="button" className="admin-button secondary" onClick={() => setAssignmentOpen(false)}>Cancel</button><button className="admin-button primary" disabled={busy || candidateLoading || !candidates.some((item) => item.healerId === selectedHealerIds[0] && item.eligible)}>{busy ? "Saving…" : "Confirm assignment"}</button></div>
        </div>
      </form>
    </div>}
    {removeTarget && <div className="healer-removal-form">
      <h3>Remove {removeTarget.healerName} from {removeTarget.caseRef}</h3>
      <label>Recorded removal reason<textarea required maxLength={500} value={removeReason} onChange={(event) => setRemoveReason(event.target.value)}/></label>
      <div><button className="admin-button secondary" onClick={() => setRemoveTarget(null)}>Cancel</button><button className="admin-button danger" disabled={busy} onClick={() => void removeAssignment()}>{busy ? "Removing…" : "Remove assignment"}</button></div>
    </div>}
  </section>;
}

type CustomerBookingRecord = Record<string, unknown>;

function CustomerBookingsTab({
  detail,
  healers,
  onRefresh,
  onStartCase,
}: {
  detail: CustomerProfileDetail;
  healers: AdminHealer[];
  onRefresh: () => Promise<void>;
  onStartCase: () => void;
}) {
  const [workflowOpen, setWorkflowOpen] = useState(false);
  const [trialWorkflowOpen, setTrialWorkflowOpen] = useState(false);
  const [historyBookingId, setHistoryBookingId] = useState("");
  return <section className="customer-bookings-tab">
    <div className="customer-bookings-heading">
      <div><h3>Booking requests</h3><p>New requests remain pending until an authorized administrator confirms them.</p></div>
      <div className="row-actions">
        <button type="button" className="admin-button secondary booking-new-button" onClick={() => setTrialWorkflowOpen(true)}><Plus size={15}/> Free Trial Booking</button>
        <button type="button" className="admin-button primary booking-new-button" onClick={() => setWorkflowOpen(true)}><Plus size={15}/> New Booking</button>
      </div>
    </div>
    <div className="admin-table-wrap">
      <table className="admin-table">
        <thead><tr><th>REFERENCE</th><th>TYPE</th><th>CASE</th><th>DATE / TIME</th><th>STATUS</th><th>AMOUNT</th><th>ACTIONS</th></tr></thead>
        <tbody>{detail.bookings.map((item) => {
          const booking = item as CustomerBookingRecord;
          const start = booking.scheduledStartAt || booking.requestedStartAt;
          const freeTrial = booking.bookingType === "FREE_TRIAL";
          return <tr key={String(booking.id)}>
            <td className="mono">{String(booking.bookingReference)}</td>
            <td><span className={`admin-pill ${freeTrial ? "blue" : "neutral"}`}>{freeTrial ? "FREE TRIAL" : String(booking.bookingType || "PAID")}</span></td>
            <td>{String(booking.caseEpisodeId || "—")}</td>
            <td>{start ? displayDate(String(start)) : "—"}</td>
            <td><span className={`admin-pill ${bookingStatusTone(String(booking.status))}`}>{String(booking.status)}</span></td>
            <td>{freeTrial ? "₹0" : "—"}</td>
            <td><div className="row-actions">
              <BookingStatusControls booking={booking} healers={healers} onRefresh={onRefresh}/>
              <button type="button" className="admin-button secondary tiny"
                aria-expanded={historyBookingId === String(booking.id)}
                onClick={() => setHistoryBookingId((current) =>
                  current === String(booking.id) ? "" : String(booking.id))}>
                {historyBookingId === String(booking.id) ? "Hide history" : "History"}
              </button>
            </div></td>
          </tr>;
        })}</tbody>
      </table>
    </div>
    {historyBookingId && <AuditHistoryTimeline bookingId={historyBookingId}
      title={`Booking ${historyBookingId} audit history`}/>}
    {detail.bookings.length === 0 && <p className="admin-muted">No booking requests are linked to this customer.</p>}
    <FreeTrialAnalytics bookings={detail.bookings}/>
    {workflowOpen && <CustomerBookingWorkflow detail={detail} healers={healers} onClose={() => setWorkflowOpen(false)} onRefresh={onRefresh}/>}
    {trialWorkflowOpen && <FreeTrialBookingWorkflow detail={detail} healers={healers}
      onClose={() => setTrialWorkflowOpen(false)} onRefresh={onRefresh}
      onStartCase={() => { setTrialWorkflowOpen(false); onStartCase(); }}/>}
  </section>;
}

function bookingStatusTone(status: string) {
  if (status === "CONFIRMED") return "green";
  if (status === "PENDING") return "amber";
  if (status === "COMPLETED") return "blue";
  if (status === "CANCELLED" || status === "REJECTED" || status === "NO_SHOW") return "rose";
  return "blue";
}

function BookingStatusControls({
  booking,
  healers,
  onRefresh,
}: {
  booking: CustomerBookingRecord;
  healers: AdminHealer[];
  onRefresh: () => Promise<void>;
}) {
  const status = String(booking.status || "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [reason, setReason] = useState("");
  const [selectedHealer, setSelectedHealer] = useState(String(booking.healerId || ""));
  const [date, setDate] = useState("");
  const [time, setTime] = useState("");

  async function updateStatus(nextStatus: string, schedule = false) {
    setBusy(true);
    setError("");
    try {
      const body: Record<string, unknown> = { status: nextStatus };
      if (schedule) {
        if (!selectedHealer) throw new Error("Select an eligible healer.");
        if (!date || !time) throw new Error("Choose a reschedule date and time.");
        if (!reason.trim()) throw new Error("Provide a reason for rescheduling.");
        body.healerId = selectedHealer;
        body.scheduledStartAt = dateTimeLocalToIndiaIso(`${date}T${time}`);
        body.reason = reason.trim();
      }
      await adminRequest(`/admin/appointments/${String(booking.id)}/status`, {
        method: "PATCH",
        body: JSON.stringify(body),
      });
      setRescheduleOpen(false);
      await onRefresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not update booking status.");
    } finally {
      setBusy(false);
    }
  }

  async function confirmBooking() {
    if (!selectedHealer) {
      setError("Select an eligible healer before confirmation.");
      return;
    }
    const requested = booking.requestedStartAt ? String(booking.requestedStartAt) : "";
    if (!requested) {
      setError("This booking has no requested time.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/appointments/${String(booking.id)}/status`, {
        method: "PATCH",
        body: JSON.stringify({
          status: "CONFIRMED",
          healerId: selectedHealer,
          scheduledStartAt: dateTimeLocalToIndiaIso(dateTimeInputInIndia(requested)),
        }),
      });
      await onRefresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not confirm booking.");
    } finally {
      setBusy(false);
    }
  }

  if (status === "COMPLETED" || status === "CANCELLED" || status === "REJECTED" || status === "NO_SHOW") {
    return <span className="booking-history-note">History retained</span>;
  }
  const format = String(booking.sessionType || "");
  const eligibleHealers = healers.filter((healer) =>
    healer.active && (healer.sessionFormat === "BOTH" || healer.sessionFormat === format));
  return <div className="booking-status-actions">
    {status === "PENDING" && <>
      <select aria-label="Confirming healer" value={selectedHealer} onChange={(event) => setSelectedHealer(event.target.value)}>
        <option value="">Select healer</option>
        {eligibleHealers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}
      </select>
      <button type="button" className="admin-button primary tiny" disabled={busy} onClick={() => void confirmBooking()}>{busy ? "Confirming…" : "Confirm"}</button>
      <button type="button" className="admin-button secondary tiny" disabled={busy} onClick={() => void updateStatus("REJECTED")}>Reject</button>
      <button type="button" className="admin-button secondary tiny" disabled={busy} onClick={() => void updateStatus("CANCELLED")}>Cancel</button>
    </>}
    {(status === "CONFIRMED" || status === "RESCHEDULED") && <>
      {booking.bookingType !== "FREE_TRIAL" && <button type="button" className="admin-button primary tiny" disabled={busy} onClick={() => void updateStatus("COMPLETED")}>Complete</button>}
      {booking.bookingType === "FREE_TRIAL" && <span className="booking-history-note">Record the actual session in Sessions</span>}
      <button type="button" className="admin-button secondary tiny" disabled={busy} onClick={() => void updateStatus("NO_SHOW")}>No-show</button>
      <button type="button" className="admin-button secondary tiny" disabled={busy} onClick={() => void updateStatus("CANCELLED")}>Cancel</button>
      <button type="button" className="admin-button secondary tiny" disabled={busy} onClick={() => setRescheduleOpen((value) => !value)}>Reschedule</button>
    </>}
    {rescheduleOpen && <div className="booking-reschedule-form">
      <select value={selectedHealer} onChange={(event) => setSelectedHealer(event.target.value)}>
        <option value="">Select healer</option>
        {eligibleHealers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}</option>)}
      </select>
      <input type="date" min={todayInIndia()} value={date} onChange={(event) => setDate(event.target.value)}/>
      <input type="time" value={time} onChange={(event) => setTime(event.target.value)}/>
      <input value={reason} maxLength={1000} onChange={(event) => setReason(event.target.value)} placeholder="Reason for rescheduling"/>
      <button type="button" className="admin-button primary tiny" disabled={busy} onClick={() => void updateStatus("RESCHEDULED", true)}>Save reschedule</button>
    </div>}
    {error && <small className="admin-error" role="alert">{error}</small>}
  </div>;
}

function CustomerBookingWorkflow({
  detail,
  healers,
  onClose,
  onRefresh,
}: {
  detail: CustomerProfileDetail;
  healers: AdminHealer[];
  onClose: () => void;
  onRefresh: () => Promise<void>;
}) {
  const activeCases = detail.cases.filter((item) => item.status === "ACTIVE");
  const [step, setStep] = useState<"form" | "confirm" | "success">("form");
  const [caseId, setCaseId] = useState("");
  const [format, setFormat] = useState<"DISTANCE" | "IN_PERSON">("DISTANCE");
  const [date, setDate] = useState("");
  const [selectedTime, setSelectedTime] = useState("");
  const [manualTime, setManualTime] = useState("");
  const [duration, setDuration] = useState(60);
  const [language, setLanguage] = useState(detail.profile.preferredLanguage || "English");
  const [instructions, setInstructions] = useState("");
  const [healerId, setHealerId] = useState("");
  const [overrideConfirmed, setOverrideConfirmed] = useState(false);
  const [files, setFiles] = useState<File[]>([]);
  const [availability, setAvailability] = useState<AvailableDate[]>([]);
  const [availabilityLoading, setAvailabilityLoading] = useState(false);
  const [reservationId, setReservationId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState<AdminAppointment | null>(null);
  const [uploadWarning, setUploadWarning] = useState("");

  const selectedCase = activeCases.find((item) => item.id === caseId);
  const eligibleHealers = healers.filter((healer) =>
    healer.active && (healer.sessionFormat === "BOTH" || healer.sessionFormat === format));
  const assignmentDate = date;
  const caseAssignments = detail.healers.filter((assignment) =>
    assignment.caseEpisodeId === caseId
    && ["ACTIVE", "PENDING"].includes(assignment.status)
    && (!assignmentDate || !assignment.startDate || assignment.startDate <= assignmentDate)
    && (!assignmentDate || !assignment.endDate || assignment.endDate >= assignmentDate));
  const selectedHealerAssigned = caseAssignments.some((assignment) => assignment.healerId === healerId);
  const assignmentOverrideRequired = Boolean(healerId && healerId !== "ASSIGN_LATER" && !selectedHealerAssigned);
  const requestedTime = healerId === "ASSIGN_LATER" ? manualTime : selectedTime;
  const requestedStartAt = date && requestedTime
    ? dateTimeLocalToIndiaIso(`${date}T${requestedTime}`)
    : "";

  useEffect(() => {
    if (!date || !healerId || healerId === "ASSIGN_LATER") {
      return;
    }
    let active = true;
    getBookingAvailability(date, date, healerId, duration)
      .then((rows) => { if (active) setAvailability(rows); })
      .catch((e) => { if (active) setError(e instanceof Error ? e.message : "Could not load available slots."); })
      .finally(() => { if (active) setAvailabilityLoading(false); });
    return () => { active = false; };
  }, [date, healerId, duration]);

  async function cancelReservation() {
    if (!reservationId) return;
    try {
      await adminRequest(`/admin/appointments/reservations/${reservationId}`, { method: "DELETE" });
    } finally {
      setReservationId("");
    }
  }

  async function selectSlot(time: string) {
    setError("");
    if (reservationId) await cancelReservation();
    setSelectedTime(time);
    try {
      const response = await adminRequest<{ reservationId: string }>(
        "/admin/appointments/reservations",
        {
          method: "POST",
          body: JSON.stringify({
            healerId,
            requestedStartAt: dateTimeLocalToIndiaIso(`${date}T${time}`),
            durationMinutes: duration,
            sessionFormat: format,
          }),
        },
      );
      setReservationId(response.reservationId);
    } catch (e) {
      setSelectedTime("");
      setError(e instanceof Error ? e.message : "This slot is no longer available.");
    }
  }

  function confirmForm() {
    setError("");
    if (!selectedCase) {
      setError("Select an existing active healing case.");
      return;
    }
    if (!date || !requestedTime) {
      setError("Choose an available booking date and time.");
      return;
    }
    if (healerId !== "ASSIGN_LATER" && !reservationId) {
      setError("Reserve one of the available slots before continuing.");
      return;
    }
    if (assignmentOverrideRequired && !overrideConfirmed) {
      setError("Confirm the authorized healer override before continuing.");
      return;
    }
    setStep("confirm");
  }

  async function submitBooking() {
    if (!selectedCase) return;
    setBusy(true);
    setError("");
    setUploadWarning("");
    try {
      const response = await adminRequest<AdminAppointment>("/admin/appointments/customer-profile", {
        method: "POST",
        headers: { "Idempotency-Key": crypto.randomUUID() },
        body: JSON.stringify({
          customerId: detail.profile.id,
          caseEpisodeId: selectedCase.id,
          sessionFormat: format,
          requestedStartAt,
          timezone: "Asia/Kolkata",
          durationMinutes: duration,
          preferredLanguage: language,
          specialInstructions: instructions.trim() || null,
          healerId: healerId === "ASSIGN_LATER" ? null : healerId,
          overrideAssignment: assignmentOverrideRequired && overrideConfirmed,
          reservationId: healerId === "ASSIGN_LATER" ? null : reservationId,
          supportingDocumentNames: files.map((file) => file.name),
        }),
      });
      for (const file of files) {
        try {
          const form = new FormData();
          form.append("file", file);
          form.append("title", file.name.replace(/\.[^.]+$/, ""));
          form.append("category", "OTHER");
          form.append("description", "Supporting document uploaded with a new booking request.");
          form.append("sharedWithCustomer", "false");
          form.append("caseEpisodeId", selectedCase.id);
          await adminRequest(`/admin/customers/${detail.profile.id}/documents`, { method: "POST", body: form });
        } catch {
          setUploadWarning("The booking was created, but one or more supporting documents could not be uploaded.");
        }
      }
      setSuccess(response);
      setStep("success");
      setReservationId("");
      await onRefresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not create the booking request.");
    } finally {
      setBusy(false);
    }
  }

  async function close() {
    await cancelReservation();
    onClose();
  }

  const availableSlots = availability.flatMap((item) => item.slots);
  return <div className="admin-modal-backdrop" role="dialog" aria-modal="true" aria-label="New Booking">
    <section className="admin-modal wide booking-workflow-modal">
      <header><div><h2>{step === "success" ? "Booking request created" : "New Booking"}</h2><small>Customer Profile · Bookings</small></div><button type="button" className="admin-icon-button" onClick={() => void close()} aria-label="Close"><X size={17}/></button></header>
      <div className="admin-modal-content">
        {error && <p className="admin-error" role="alert">{error}</p>}
        {step === "form" && <form className="booking-workflow-form" onSubmit={(event) => { event.preventDefault(); confirmForm(); }}>
          <div className="booking-customer-card"><span className="person-avatar large-person-avatar">{detail.profile.fullName.split(" ").map((part) => part[0]).join("").slice(0,2).toUpperCase()}</span><div><small>Customer</small><strong>{detail.profile.fullName}</strong><span className="mono">Customer ID: {detail.profile.id}</span></div></div>
          <div className="admin-form-row">
            <label>Healing Case<select required value={caseId} onChange={(event) => {
              const nextCaseId = event.target.value;
              const assignmentDate = date;
              const assignedPrimary = detail.healers.find((assignment) =>
                assignment.caseEpisodeId === nextCaseId
                && assignment.assignmentType === "PRIMARY"
                && ["ACTIVE", "PENDING"].includes(assignment.status)
                && (!assignmentDate || !assignment.startDate || assignment.startDate <= assignmentDate)
                && (!assignmentDate || !assignment.endDate || assignment.endDate >= assignmentDate));
              setCaseId(nextCaseId);
              setHealerId(assignedPrimary?.healerId ?? "");
              setOverrideConfirmed(false);
              setSelectedTime("");
              setAvailability([]);
              setReservationId("");
            }}><option value="">Select active healing case</option>{activeCases.map((item) => <option key={item.id} value={item.id}>{item.caseRef} · {item.title || item.primaryAilment || "Healing Case"}</option>)}</select></label>
            <label>Preferred session format<select value={format} onChange={(event) => { setFormat(event.target.value as "DISTANCE" | "IN_PERSON"); setHealerId(""); setSelectedTime(""); setAvailability([]); setAvailabilityLoading(false); }}><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-Person</option></select></label>
          </div>
          {selectedCase && <div className="booking-case-summary"><span><small>Case ID</small><strong className="mono">{selectedCase.id}</strong></span><span><small>Case Name</small><strong>{selectedCase.title || selectedCase.caseRef}</strong></span></div>}
          <div className="admin-form-row">
            <label>Preferred booking date<input required type="date" min={todayInIndia()} value={date} onChange={(event) => { setDate(event.target.value); setSelectedTime(""); setAvailability([]); setAvailabilityLoading(Boolean(event.target.value && healerId && healerId !== "ASSIGN_LATER")); setReservationId(""); }}/></label>
            <label>Session duration<select value={duration} onChange={(event) => { setDuration(Number(event.target.value)); setSelectedTime(""); setAvailability([]); setAvailabilityLoading(Boolean(date && healerId && healerId !== "ASSIGN_LATER")); setReservationId(""); }}><option value={30}>30 minutes</option><option value={45}>45 minutes</option><option value={60}>60 minutes</option><option value={90}>90 minutes</option></select></label>
          </div>
          <div className="admin-form-row">
            <label>Healer<select value={healerId} onChange={(event) => { setHealerId(event.target.value); setOverrideConfirmed(false); setSelectedTime(""); setAvailability([]); setAvailabilityLoading(Boolean(date && event.target.value && event.target.value !== "ASSIGN_LATER")); setReservationId(""); }}><option value="">Select eligible healer</option>{eligibleHealers.map((healer) => <option key={healer.id} value={healer.id}>{healer.displayName}{caseAssignments.some((assignment) => assignment.healerId === healer.id) ? " · Assigned to case" : ""}</option>)}<option value="ASSIGN_LATER">Assign later</option></select></label>
            <label>Preferred language<select value={language} onChange={(event) => setLanguage(event.target.value)}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label>
          </div>
          {assignmentOverrideRequired && <label className="booking-assignment-override">
            <input type="checkbox" checked={overrideConfirmed} onChange={(event) => setOverrideConfirmed(event.target.checked)}/>
            Confirm authorized booking override: use a healer who is not assigned to this case.
          </label>}
          {healerId && healerId !== "ASSIGN_LATER" && <div className="booking-slot-section"><div><strong>Available time slots</strong><small>Asia/Kolkata · {date || "Select date"}</small></div>{availabilityLoading && <p className="admin-muted">Checking live availability…</p>}{!availabilityLoading && availableSlots.length === 0 && <p className="admin-muted">No available slots for this date.</p>}<div className="booking-slot-grid">{availableSlots.map((slot) => <button type="button" key={`${slot.time}-${healerId}`} className={selectedTime === slot.time ? "active" : ""} onClick={() => void selectSlot(slot.time)}>{slot.time}</button>)}</div></div>}
          {healerId === "ASSIGN_LATER" && <label>Preferred time<input required type="time" value={manualTime} onChange={(event) => setManualTime(event.target.value)}/></label>}
          <label>Special instructions<textarea maxLength={1000} value={instructions} onChange={(event) => setInstructions(event.target.value)} placeholder="Any preferences or important notes for the healer"/></label>
          <label>Supporting documents (optional)<input type="file" multiple accept=".pdf,.jpg,.jpeg,.png,.doc,.docx" onChange={(event) => { const nextFiles = Array.from(event.target.files || []); if (nextFiles.some((file) => file.size > 8 * 1024 * 1024)) { setError("Each supporting document must be 8 MB or smaller."); setFiles([]); return; } setError(""); setFiles(nextFiles); }}/><small>PDF, JPG, PNG, DOC or DOCX · 8 MB per file</small></label>
          <div className="booking-workflow-actions"><button type="button" className="admin-button secondary" onClick={() => void close()}>Cancel</button><button type="submit" className="admin-button primary">Review booking</button></div>
        </form>}
        {step === "confirm" && selectedCase && <div className="booking-confirmation">
          <div className="booking-confirmation-heading"><Check size={18}/><div><h3>Review and confirm</h3><p>Confirm the details before creating the pending booking request.</p></div></div>
          <div className="booking-review-grid">
            <div><small>Customer</small><strong>{detail.profile.fullName}</strong><span>{detail.profile.id}</span></div>
            <div><small>Healing case</small><strong>{selectedCase.title || selectedCase.caseRef}</strong><span>{selectedCase.id}</span></div>
            <div><small>Date & time</small><strong>{formatDateTimeInIndia(requestedStartAt)}</strong><span>Asia/Kolkata</span></div>
            <div><small>Session format</small><strong>{format === "DISTANCE" ? "Distance" : "In-Person"}</strong><span>{duration} minutes</span></div>
            <div><small>Preferred language</small><strong>{language}</strong></div>
            <div><small>Healer</small><strong>{healerId === "ASSIGN_LATER" ? "Assign later" : healers.find((item) => item.id === healerId)?.displayName || "Not assigned"}</strong></div>
          </div>
          <div className="booking-workflow-actions"><button type="button" className="admin-button secondary" disabled={busy} onClick={() => setStep("form")}>Back</button><button type="button" className="admin-button secondary" disabled={busy} onClick={() => void close()}>Cancel</button><button type="button" className="admin-button primary" disabled={busy} onClick={() => void submitBooking()}>{busy ? "Creating request…" : "Confirm Booking Request"}</button></div>
        </div>}
        {step === "success" && success && <div className="booking-success">
          <div className="booking-success-icon"><Check size={28}/></div><h3>Booking request created</h3><p>The request is Pending and will remain pending until an authorized administrator confirms it.</p>
          <div className="booking-success-grid"><div><small>Booking Reference</small><strong className="mono">{success.bookingReference}</strong></div><div><small>Case ID</small><strong className="mono">{success.caseEpisodeId || selectedCase?.id}</strong></div><div><small>Date & time</small><strong>{formatDateTimeInIndia(success.requestedStartAt)}</strong></div><div><small>Current status</small><strong><span className="admin-pill amber">{success.status}</span></strong></div></div>
          {uploadWarning && <p className="admin-error">{uploadWarning}</p>}
          <button type="button" className="admin-button primary" onClick={() => void close()}>Done</button>
        </div>}
      </div>
    </section>
  </div>;
}

function Customers({ items, healers }: { items: AdminCustomer[]; healers: AdminHealer[] }) {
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
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [documentFiles, setDocumentFiles] = useState<File[]>([]);
  const [documentTitle, setDocumentTitle] = useState("");
  const [documentCategory, setDocumentCategory] = useState("OTHER");
  const [documentDescription, setDocumentDescription] = useState("");
  const [documentDate, setDocumentDate] = useState("");
  const [documentSessionId, setDocumentSessionId] = useState("");
  const [documentShared, setDocumentShared] = useState(false);
  const [versionOfDocument, setVersionOfDocument] = useState("");
  const [editingDocument, setEditingDocument] = useState<CustomerDocument | null>(null);
  const [documentSearch, setDocumentSearch] = useState("");
  const [documentCategoryFilter, setDocumentCategoryFilter] = useState("");
  const [documentTypeFilter, setDocumentTypeFilter] = useState("");
  const [documentDateFilter, setDocumentDateFilter] = useState("");
  const [documentView, setDocumentView] = useState<"ALL" | "CUSTOMER" | "CASE">("ALL");
  const [documentSort, setDocumentSort] = useState<"newest" | "oldest" | "title" | "category">("newest");
  const [documentUploadCaseId, setDocumentUploadCaseId] = useState("");
  const [documentCaseFilter, setDocumentCaseFilter] = useState("");
  const [documentPage, setDocumentPage] = useState(0);
  const [documentBusy, setDocumentBusy] = useState(false);
  const [documentProgress, setDocumentProgress] = useState("");
  const [documentNotice, setDocumentNotice] = useState("");
  const [preview, setPreview] = useState<{ url: string; title: string; contentType: string } | null>(null);
  const [createCaseOpen, setCreateCaseOpen] = useState(false);
  const [caseStep, setCaseStep] = useState(1);
  const [caseBusy, setCaseBusy] = useState(false);
  const [caseConsent, setCaseConsent] = useState(false);
  const [caseFiles, setCaseFiles] = useState<File[]>([]);
  const [caseSuccess, setCaseSuccess] = useState<{ id: string; caseRef: string; title: string; uploadWarning?: string } | null>(null);
  const createCaseInFlight = useRef(false);
  const [caseDetail, setCaseDetail] = useState<Record<string, unknown> | null>(null);
  const [caseStatusFilter, setCaseStatusFilter] = useState("");
  const [categories, setCategories] = useState<WellnessCategory[]>([]);
  const [subcategories, setSubcategories] = useState<WellnessSubcategory[]>([]);
  const [caseDraft, setCaseDraft] = useState({
    title: "", categoryId: "", subcategoryId: "",
    priority: "NORMAL", concernStartedDate: todayInIndia(),
    format: "DISTANCE", language: "English", description: "",
    primaryConcern: "", affectedBodyArea: "", previousTreatments: "",
    goals: "", background: "", instructions: "", notes: "",
    preferredDays: "", preferredTime: "",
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

  async function openCustomer(customerId: string, preserveTab = tab === "Documents", preserveCreateModal = false) {
    setSelectedId(customerId);
    setCaseEpisodeId("");
    setCaseDetail(null);
    if (!preserveCreateModal) setCreateCaseOpen(false);
    setCaseStatusFilter("");
    setEditingDocument(null);
    setVersionOfDocument("");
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
      if (!preserveTab) setTab("Profile");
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
    setCaseStep(1);
    setCaseBusy(false);
    setCaseConsent(false);
    setCaseFiles([]);
    setCaseSuccess(null);
    setCaseDraft({
      title: "", categoryId: "", subcategoryId: "",
      priority: "NORMAL", concernStartedDate: todayInIndia(),
      format: "DISTANCE", language: detail?.profile.preferredLanguage || "English",
      description: "", primaryConcern: "", affectedBodyArea: "", previousTreatments: "",
      goals: "", background: "", instructions: "", notes: "",
      preferredDays: "", preferredTime: "",
    });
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

  function nextCaseStep() {
    if (caseStep === 1 && (!caseDraft.title.trim() || !caseDraft.primaryConcern.trim())) {
      setError("Case name and primary wellness concern are required.");
      return;
    }
    if (caseStep === 3 && !caseConsent) {
      setError("Consent confirmation is required before creating this case.");
      return;
    }
    setError("");
    setCaseStep((step) => Math.min(4, step + 1));
  }

  function closeCaseWorkflow() {
    if (caseBusy) return;
    setCreateCaseOpen(false);
    setCaseSuccess(null);
    setCaseStep(1);
  }

  async function createCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || createCaseInFlight.current) return;
    if (!caseDraft.title.trim() || !caseDraft.primaryConcern.trim()) {
      setCaseStep(1);
      setError("Case name and primary wellness concern are required.");
      return;
    }
    if (!caseConsent) {
      setCaseStep(3);
      setError("Consent confirmation is required before creating this case.");
      return;
    }
    const oversizedFile = caseFiles.find((file) => file.size > 8 * 1024 * 1024);
    if (oversizedFile) {
      setCaseStep(3);
      setError(`${oversizedFile.name} is larger than the 8 MB upload limit.`);
      return;
    }
    createCaseInFlight.current = true;
    setCaseBusy(true);
    setError("");
    let created: Record<string, unknown>;
    try {
      created = await adminRequest<Record<string, unknown>>("/admin/cases", {
        method: "POST",
        body: JSON.stringify({
          customerId: selectedId,
          title: caseDraft.title,
          wellnessCategoryId: caseDraft.categoryId || null,
          wellnessSubcategoryId: caseDraft.subcategoryId || null,
          priority: caseDraft.priority,
          status: "PENDING_REVIEW",
          startDate: caseDraft.concernStartedDate || null,
          concernStartedDate: caseDraft.concernStartedDate || null,
          preferredSessionFormat: caseDraft.format,
          preferredLanguage: caseDraft.language,
          preferredDays: caseDraft.preferredDays,
          preferredTime: caseDraft.preferredTime,
          description: caseDraft.description,
          primaryWellnessConcern: caseDraft.primaryConcern,
          affectedBodyArea: caseDraft.affectedBodyArea,
          previousTreatments: caseDraft.previousTreatments,
          customerGoals: caseDraft.goals,
          backgroundInformation: caseDraft.background,
          specialInstructions: caseDraft.instructions,
          additionalNotes: caseDraft.notes,
          consentConfirmed: caseConsent,
        }),
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not create case.");
      createCaseInFlight.current = false;
      setCaseBusy(false);
      return;
    }
    let uploadWarning = "";
    for (const file of caseFiles) {
      try {
        const form = new FormData();
        form.append("file", file);
        form.append("title", file.name.replace(/\.[^.]+$/, ""));
        form.append("category", "OTHER");
        form.append("description", "Supporting document uploaded during new healing case creation.");
        form.append("sharedWithCustomer", "false");
        form.append("caseEpisodeId", String(created.id));
        await adminRequest(`/admin/customers/${selectedId}/documents`, { method: "POST", body: form });
      } catch {
        uploadWarning = "The case was created, but one or more supporting documents could not be uploaded.";
      }
    }
    await openCustomer(selectedId, true, true);
    setCaseSuccess({
      id: String(created.id),
      caseRef: String(created.caseRef),
      title: String(created.title),
      uploadWarning,
    });
    setCaseBusy(false);
    createCaseInFlight.current = false;
  }

  async function uploadDocument(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId) return;
    const wasEditing = Boolean(editingDocument);
    const wasVersion = Boolean(versionOfDocument);
    try {
      setDocumentBusy(true);
      setError("");
      setDocumentNotice("");
      if (editingDocument) {
        await adminRequest(`/admin/documents/${editingDocument.id}`, {
          method: "PATCH",
          body: JSON.stringify({ title: documentTitle, category: documentCategory, description: documentDescription,
            documentDate: documentDate || null, sharedWithCustomer: documentShared }),
        });
        setEditingDocument(null);
      } else {
        if (documentFiles.length === 0) return;
        for (let index = 0; index < documentFiles.length; index++) {
          const file = documentFiles[index];
          setDocumentProgress(`Uploading file ${index + 1} of ${documentFiles.length}…`);
          const form = new FormData();
          form.append("file", file);
          form.append("title", documentTitle || file.name.replace(/\.[^.]+$/, ""));
          form.append("category", documentCategory);
          form.append("description", documentDescription);
          form.append("documentDate", documentDate);
          form.append("sharedWithCustomer", String(documentShared));
          if (documentUploadCaseId) form.append("caseEpisodeId", documentUploadCaseId);
          if (documentSessionId) form.append("therapySessionId", documentSessionId);
          if (versionOfDocument) form.append("previousDocumentId", versionOfDocument);
          await adminRequest(`/admin/customers/${selectedId}/documents`, { method: "POST", body: form });
        }
        setDocumentFiles([]);
        setVersionOfDocument("");
        setDocumentTitle("");
        setDocumentDescription("");
        setDocumentDate("");
        setDocumentSessionId("");
      }
      setDocumentNotice(wasEditing ? "Document details updated." : wasVersion ? "A new document version was uploaded." : "Document uploaded successfully.");
      await openCustomer(selectedId, true);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not upload document.");
    } finally {
      setDocumentBusy(false);
      setDocumentProgress("");
    }
  }

  async function startDocumentPreview(item: CustomerDocument) {
    try {
      const url = await adminDocumentPreview(`/admin/documents/${item.id}?preview=true`);
      setPreview({ url, title: item.title, contentType: item.contentType });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not preview the document.");
    }
  }

  function editDocument(item: CustomerDocument) {
    setEditingDocument(item);
    setVersionOfDocument("");
    setDocumentTitle(item.title);
    setDocumentCategory(item.category);
    setDocumentDescription(item.description || "");
    setDocumentDate(item.documentDate || "");
    setDocumentShared(item.sharedWithCustomer);
  }

  function startDocumentVersion(item: CustomerDocument) {
    setEditingDocument(null);
    setVersionOfDocument(item.id);
    setDocumentUploadCaseId(item.caseEpisodeId || "");
    setDocumentSessionId(item.therapySessionId || "");
    setDocumentTitle(item.title);
    setDocumentCategory(item.category);
    setDocumentDescription(item.description || "");
    setDocumentDate(item.documentDate || "");
    setDocumentShared(item.sharedWithCustomer);
    setDocumentFiles([]);
  }

  const filteredDocuments = useMemo(() => {
    const term = documentSearch.trim().toLocaleLowerCase();
    const documents = (detail?.documents ?? []).filter((item) => {
      if (documentView === "CUSTOMER" && item.caseEpisodeId) return false;
      if (documentView === "CASE" && !item.caseEpisodeId) return false;
      if (documentCaseFilter && item.caseEpisodeId !== documentCaseFilter) return false;
      if (documentCategoryFilter && item.category !== documentCategoryFilter) return false;
      if (documentTypeFilter && item.contentType !== documentTypeFilter) return false;
      if (documentDateFilter && !item.createdAt.startsWith(documentDateFilter)) return false;
      if (term && !`${item.title} ${item.fileName} ${item.category} ${item.caseRef ?? ""} ${item.caseName ?? ""}`.toLocaleLowerCase().includes(term)) return false;
      return true;
    });
    return documents.sort((a, b) => {
      if (documentSort === "title") return a.title.localeCompare(b.title);
      if (documentSort === "category") return a.category.localeCompare(b.category) || a.title.localeCompare(b.title);
      return documentSort === "oldest"
        ? a.createdAt.localeCompare(b.createdAt)
        : b.createdAt.localeCompare(a.createdAt);
    });
  }, [detail?.documents, documentSearch, documentView, documentCaseFilter, documentCategoryFilter, documentTypeFilter, documentDateFilter, documentSort]);
  const documentPageSize = 8;
  const visibleDocuments = filteredDocuments.slice(documentPage * documentPageSize, (documentPage + 1) * documentPageSize);
  const documentSessions = (detail?.sessions ?? []) as Array<Record<string, unknown>>;

  const tabs = ["Profile", "Cases", "Bookings", "Sessions", "Healers", "Healing Packages", "Payments", "Notes", "Documents", "Progress", "History"];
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
                    { title: "Closed Cases", status: "CLOSED", count: detail.cases.filter((item) => item.status === "CLOSED").length, tone: "rose" },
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
                <button className="admin-button primary" type="button" onClick={() => void startCase()}><Plus size={14}/> + Start New Healing Case</button>
              </div>
              {createCaseOpen && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) closeCaseWorkflow(); }}>
                <section className="admin-modal wide case-workflow-modal" role="dialog" aria-modal="true" aria-labelledby="new-healing-case-title">
                  <header>
                    <div><span className="admin-eyebrow">START NEW HEALING CASE</span><h2 id="new-healing-case-title">{caseSuccess ? "Healing case created" : "Create a new healing episode"}</h2></div>
                    <button type="button" className="admin-icon-btn" onClick={closeCaseWorkflow} aria-label="Close" disabled={caseBusy}><X size={18}/></button>
                  </header>
                  {caseSuccess ? <div className="case-workflow-success">
                    <span className="case-success-icon"><Check size={28}/></span>
                    <h3>{caseSuccess.title}</h3>
                    <p>Your independent healing case is ready for review and future case-linked activity.</p>
                    <div className="case-success-id"><small>CASE ID</small><strong className="mono">{caseSuccess.caseRef}</strong></div>
                    {caseSuccess.uploadWarning && <p className="admin-error">{caseSuccess.uploadWarning}</p>}
                    <div className="admin-form-actions">
                      <button type="button" className="admin-button secondary" onClick={closeCaseWorkflow}>Close</button>
                      <button type="button" className="admin-button primary" onClick={() => { closeCaseWorkflow(); setCaseEpisodeId(caseSuccess.id); void openCase(caseSuccess.id); }}>View new case</button>
                    </div>
                  </div> : <form onSubmit={createCase}>
                    <div className="case-workflow-stepper" aria-label="Healing case creation progress">
                      {["Case information", "Customer information", "Healing preferences", "Review & create"].map((label, index) => <button type="button" key={label} className={caseStep === index + 1 ? "active" : caseStep > index + 1 ? "complete" : ""} onClick={() => { if (index + 1 < caseStep) setCaseStep(index + 1); }}><span>{index + 1}</span><small>{label}</small></button>)}
                    </div>
                    <div className="admin-modal-content case-workflow-content">
                      {error && <p className="admin-error" role="alert">{error}</p>}
                      {caseStep === 1 && <div className="case-workflow-fields">
                        <div className="case-workflow-intro"><h3>Case information</h3><p>Capture only this concern. Existing case history will remain independent.</p></div>
                        <div className="admin-form-row"><label>Case name / title *<input required maxLength={200} value={caseDraft.title} onChange={(event) => setCaseDraft({...caseDraft, title: event.target.value})} placeholder="e.g. Chronic back discomfort"/></label><label>Case priority<select value={caseDraft.priority} onChange={(event) => setCaseDraft({...caseDraft, priority: event.target.value})}><option>NORMAL</option><option>HIGH</option><option>URGENT</option></select></label></div>
                        <label>Primary health / wellness concern *<textarea required maxLength={5000} value={caseDraft.primaryConcern} onChange={(event) => setCaseDraft({...caseDraft, primaryConcern: event.target.value})} placeholder="Describe the main concern for this new case"/></label>
                        <label>Detailed description<textarea maxLength={5000} value={caseDraft.description} onChange={(event) => setCaseDraft({...caseDraft, description: event.target.value})}/></label>
                        <div className="admin-form-row"><label>Concern category<select value={caseDraft.categoryId} onChange={(event) => setCaseDraft({...caseDraft, categoryId: event.target.value, subcategoryId: ""})}><option value="">Select category</option>{categories.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label><label>Subcategory<select value={caseDraft.subcategoryId} onChange={(event) => setCaseDraft({...caseDraft, subcategoryId: event.target.value})}><option value="">Select subcategory</option>{subcategories.filter((item) => item.categoryId === caseDraft.categoryId).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label></div>
                        <div className="admin-form-row"><label>Affected body area<input maxLength={160} value={caseDraft.affectedBodyArea} onChange={(event) => setCaseDraft({...caseDraft, affectedBodyArea: event.target.value})} placeholder="e.g. Lower back"/></label><label>Date concern started<input type="date" value={caseDraft.concernStartedDate} onChange={(event) => setCaseDraft({...caseDraft, concernStartedDate: event.target.value})}/></label></div>
                        <label>Previous treatments / healing history<textarea maxLength={5000} value={caseDraft.previousTreatments} onChange={(event) => setCaseDraft({...caseDraft, previousTreatments: event.target.value})}/></label>
                        <label>Relevant notes<textarea maxLength={5000} value={caseDraft.notes} onChange={(event) => setCaseDraft({...caseDraft, notes: event.target.value})}/></label>
                      </div>}
                      {caseStep === 2 && <div className="case-workflow-fields">
                        <div className="case-workflow-intro"><h3>Existing customer information</h3><p>This case will be linked to the existing Customer ID. No duplicate customer record is created.</p></div>
                        <div className="profile-info-grid">
                          <div className="info-field"><small>Customer name</small><strong>{detail.profile.fullName}</strong></div><div className="info-field"><small>Customer ID</small><strong className="mono">{detail.profile.id}</strong></div><div className="info-field"><small>Mobile number</small><strong>{detail.profile.phoneE164}</strong></div><div className="info-field"><small>Email</small><strong>{detail.profile.email || "Not provided"}</strong></div><div className="info-field"><small>Preferred language</small><strong>{detail.profile.preferredLanguage || "English"}</strong></div><div className="info-field"><small>Customer status</small><strong>{detail.profile.customerStatus || "ACTIVE"}</strong></div>
                        </div>
                        <button type="button" className="admin-button secondary" onClick={() => { closeCaseWorkflow(); setTab("Profile"); }}>Update contact information in existing profile</button>
                      </div>}
                      {caseStep === 3 && <div className="case-workflow-fields">
                        <div className="case-workflow-intro"><h3>Healing preferences</h3><p>Set preferences for this case only. They will not change previous case records.</p></div>
                        <div className="admin-form-row"><label>Preferred session format<select value={caseDraft.format} onChange={(event) => setCaseDraft({...caseDraft, format: event.target.value})}><option>DISTANCE</option><option>IN_PERSON</option></select></label><label>Preferred language<select value={caseDraft.language} onChange={(event) => setCaseDraft({...caseDraft, language: event.target.value})}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label></div>
                        <div className="admin-form-row"><label>Preferred days<input maxLength={160} value={caseDraft.preferredDays} onChange={(event) => setCaseDraft({...caseDraft, preferredDays: event.target.value})} placeholder="e.g. Monday, Wednesday"/></label><label>Preferred time<input maxLength={160} value={caseDraft.preferredTime} onChange={(event) => setCaseDraft({...caseDraft, preferredTime: event.target.value})} placeholder="e.g. 6 PM - 8 PM"/></label></div>
                        <label>Special instructions<textarea maxLength={5000} value={caseDraft.instructions} onChange={(event) => setCaseDraft({...caseDraft, instructions: event.target.value})}/></label>
                        <label>Relevant photos / supporting documents<input type="file" multiple accept=".pdf,.jpg,.jpeg,.png,.doc,.docx" onChange={(event) => setCaseFiles(Array.from(event.target.files ?? []))}/><small>Maximum 8 MB per file. Files will be linked to this new case.</small></label>
                        {caseFiles.length > 0 && <div className="case-file-list">{caseFiles.map((file) => <span key={`${file.name}-${file.size}`}><FileText size={14}/>{file.name}<small>{Math.ceil(file.size / 1024)} KB</small></span>)}</div>}
                        <label className="consent-check"><input type="checkbox" checked={caseConsent} onChange={(event) => setCaseConsent(event.target.checked)}/> I confirm that the customer has consented to the requested healing case and document processing where required.</label>
                      </div>}
                      {caseStep === 4 && <div className="case-workflow-fields">
                        <div className="case-workflow-intro"><h3>Review & create</h3><p>Review every detail before creating this independent healing case.</p></div>
                        <section className="case-review-section"><h4>Customer details</h4><div className="profile-info-grid"><div className="info-field"><small>Customer</small><strong>{detail.profile.fullName}</strong></div><div className="info-field"><small>Customer ID</small><strong className="mono">{detail.profile.id}</strong></div><div className="info-field"><small>Mobile / email</small><strong>{detail.profile.phoneE164} · {detail.profile.email || "No email"}</strong></div><div className="info-field"><small>Preferred language</small><strong>{detail.profile.preferredLanguage || "English"}</strong></div></div></section>
                        <section className="case-review-section"><h4>New case information</h4><div className="profile-info-grid"><div className="info-field"><small>Case name</small><strong>{caseDraft.title}</strong></div><div className="info-field"><small>Priority / initial status</small><strong>{caseDraft.priority} / PENDING REVIEW</strong></div><div className="info-field"><small>Primary concern</small><strong>{caseDraft.primaryConcern}</strong></div><div className="info-field"><small>Detailed description</small><strong>{caseDraft.description || "Not provided"}</strong></div><div className="info-field"><small>Category / subcategory</small><strong>{categories.find((item) => item.id === caseDraft.categoryId)?.name || "Not specified"} / {subcategories.find((item) => item.id === caseDraft.subcategoryId)?.name || "Not specified"}</strong></div><div className="info-field"><small>Affected area / concern started</small><strong>{caseDraft.affectedBodyArea || "Not specified"} · {caseDraft.concernStartedDate || "Not specified"}</strong></div><div className="info-field"><small>Previous treatments</small><strong>{caseDraft.previousTreatments || "Not provided"}</strong></div><div className="info-field"><small>Relevant notes</small><strong>{caseDraft.notes || "Not provided"}</strong></div></div></section>
                        <section className="case-review-section"><h4>Healing preferences</h4><div className="profile-info-grid"><div className="info-field"><small>Format / language</small><strong>{caseDraft.format === "IN_PERSON" ? "In-Person" : "Distance"} · {caseDraft.language}</strong></div><div className="info-field"><small>Preferred days / time</small><strong>{caseDraft.preferredDays || "Flexible"} · {caseDraft.preferredTime || "Flexible"}</strong></div><div className="info-field"><small>Special instructions</small><strong>{caseDraft.instructions || "None"}</strong></div><div className="info-field"><small>Consent</small><strong>{caseConsent ? "Confirmed" : "Not confirmed"}</strong></div></div></section>
                        <section className="case-review-section"><h4>Uploaded documents</h4>{caseFiles.length ? <div className="case-file-list">{caseFiles.map((file) => <span key={`${file.name}-${file.size}`}><FileText size={14}/>{file.name}</span>)}</div> : <p className="admin-muted">No supporting documents attached.</p>}</section>
                      </div>}
                    </div>
                    <footer className="case-workflow-actions">
                      <button type="button" className="admin-button secondary" onClick={closeCaseWorkflow} disabled={caseBusy}>Cancel</button>
                      <div>{caseStep > 1 && <button type="button" className="admin-button secondary" onClick={() => setCaseStep((step) => step - 1)} disabled={caseBusy}>Back</button>}{caseStep < 4 ? <button type="button" className="admin-button primary" onClick={nextCaseStep}>Continue</button> : <button type="submit" className="admin-button primary" disabled={caseBusy}>{caseBusy ? "Creating case…" : "Create Healing Case"}</button>}</div>
                    </footer>
                  </form>}
                </section>
              </div>}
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
            {tab === "Bookings" && <CustomerBookingsTab detail={{
              ...detail,
              bookings: detail.bookings.filter((item) => !caseEpisodeId || String(item.caseEpisodeId) === caseEpisodeId),
            }} healers={healers} onRefresh={() => openCustomer(selectedId, true)}
              onStartCase={() => void startCase()}/>}
            {tab === "Sessions" && <CustomerSessions detail={detail}
              onRefresh={() => openCustomer(selectedId, true)}/>}
            {tab === "Healers" && <CustomerHealersTab detail={detail} healers={healers}
              onRefresh={() => openCustomer(selectedId, true)}/>}
            {tab === "Healing Packages" && <MaintenancePackagesWorkspace
              customerId={selectedId} customerName={detail.profile.fullName}/>}
            {tab === "Payments" && <CustomerPaymentsTab customerId={selectedId} cases={detail.cases}/>}
            {tab === "Notes" && <CustomerNotesTab detail={detail}/>}
            {tab === "History" && <AuditHistoryTimeline customerId={selectedId} title="Customer activity history"/>}
            {tab === "Progress" && (caseEpisodeId
              ? <ProgressPanel caseId={caseEpisodeId} request={adminRequest}
                  basePath="/admin/cases" canEdit downloadReport={adminDownload}/>
              : <p className="admin-muted">Select a case to view its progress.</p>)}
            {tab === "Documents" && <section className="customer-documents">
              <div className="document-heading"><div><h3>Secure document library</h3><p>Customer and case files are stored with access controls. Files are versioned and archived for retention.</p></div><span className="document-count">{detail.documents.length} file{detail.documents.length === 1 ? "" : "s"}</span></div>
              {documentNotice && <p className="document-success" role="status"><Check size={14}/>{documentNotice}</p>}
              <form className="document-upload-form" onSubmit={uploadDocument}>
                <div className="document-form-grid">
                  <label>Title<input required maxLength={200} value={documentTitle} onChange={(event) => setDocumentTitle(event.target.value)} placeholder="Document title"/></label>
                  <label>Category<select value={documentCategory} onChange={(event) => setDocumentCategory(event.target.value)}>{DOCUMENT_CATEGORIES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select></label>
                  <label>Association<select disabled={Boolean(versionOfDocument)} value={documentUploadCaseId} onChange={(event) => setDocumentUploadCaseId(event.target.value)}><option value="">Customer documents</option>{detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}</select></label>
                  <label>Related session (optional)<select disabled={Boolean(versionOfDocument)} value={documentSessionId} onChange={(event) => setDocumentSessionId(event.target.value)}><option value="">No session association</option>{documentSessions.filter((session) => !documentUploadCaseId || String(session.caseEpisodeId || "") === documentUploadCaseId).map((session) => <option key={String(session.id)} value={String(session.id)}>{String(session.bookingReference || session.id)} · {String(session.status || "Session")}</option>)}</select></label>
                  <label>Document date<input type="date" value={documentDate} onChange={(event) => setDocumentDate(event.target.value)}/></label>
                  <label className="document-file-label">{versionOfDocument ? "Upload next version" : "Files (PDF, JPG, PNG, DOC, DOCX, max 8 MB each)"}<input required={!editingDocument} multiple={!versionOfDocument && !editingDocument} type="file" accept=".pdf,.jpg,.jpeg,.png,.doc,.docx" disabled={Boolean(editingDocument)} onChange={(event) => { const files = Array.from(event.target.files || []); if (files.some((file) => file.size > 8 * 1024 * 1024)) { setError("Each document must be 8 MB or smaller."); setDocumentFiles([]); return; } setError(""); setDocumentFiles(files); if (files.length === 1 && !documentTitle) setDocumentTitle(files[0].name.replace(/\.[^.]+$/, "")); }}/></label>
                  <label className="document-description">Description / remarks<textarea maxLength={1000} value={documentDescription} onChange={(event) => setDocumentDescription(event.target.value)} placeholder="Optional context for authorized staff"/></label>
                </div>
                <label className="document-share-check"><input type="checkbox" checked={documentShared} onChange={(event) => setDocumentShared(event.target.checked)}/> Approved for customer viewing</label>
                <div className="document-upload-actions"><small>{documentBusy ? (documentProgress || "Saving document securely…") : editingDocument ? "Editing document details" : versionOfDocument ? "A new version will be added; previous files remain in history." : "Internal by default. Customer access requires explicit approval."}</small><div>{(editingDocument || versionOfDocument) && <button type="button" className="admin-button secondary" onClick={() => { setEditingDocument(null); setVersionOfDocument(""); setDocumentFiles([]); }}>Cancel</button>}<button className="admin-button primary" type="submit" disabled={documentBusy || (!editingDocument && documentFiles.length === 0)}>{documentBusy ? "Saving…" : editingDocument ? "Save details" : versionOfDocument ? "Upload new version" : <><Upload size={13}/> Upload document</>}</button></div></div>
              </form>
              <div className="document-toolbar">
                <div className="document-view-switch"><button className={documentView === "ALL" ? "active" : ""} onClick={() => { setDocumentView("ALL"); setDocumentPage(0); }}>All documents</button><button className={documentView === "CUSTOMER" ? "active" : ""} onClick={() => { setDocumentView("CUSTOMER"); setDocumentPage(0); }}>Customer documents</button><button className={documentView === "CASE" ? "active" : ""} onClick={() => { setDocumentView("CASE"); setDocumentPage(0); }}>Case documents</button></div>
                <div className="document-filters"><input aria-label="Search documents" value={documentSearch} onChange={(event) => { setDocumentSearch(event.target.value); setDocumentPage(0); }} placeholder="Search documents"/><select aria-label="Filter by category" value={documentCategoryFilter} onChange={(event) => { setDocumentCategoryFilter(event.target.value); setDocumentPage(0); }}><option value="">All categories</option>{DOCUMENT_CATEGORIES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select><select aria-label="Filter by case" value={documentCaseFilter} onChange={(event) => { setDocumentCaseFilter(event.target.value); setDocumentPage(0); }}><option value="">All cases</option>{detail.cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}</select><select aria-label="Filter by file type" value={documentTypeFilter} onChange={(event) => { setDocumentTypeFilter(event.target.value); setDocumentPage(0); }}><option value="">All file types</option>{Array.from(new Set(detail.documents.map((item) => item.contentType))).map((type) => <option key={type} value={type}>{type.replace("application/", "").replace("image/", "").toUpperCase()}</option>)}</select><input aria-label="Filter by upload date" type="date" value={documentDateFilter} onChange={(event) => { setDocumentDateFilter(event.target.value); setDocumentPage(0); }}/><select aria-label="Sort documents" value={documentSort} onChange={(event) => { setDocumentSort(event.target.value as typeof documentSort); setDocumentPage(0); }}><option value="newest">Newest first</option><option value="oldest">Oldest first</option><option value="title">Title A–Z</option><option value="category">Category</option></select></div>
              </div>
              {filteredDocuments.length === 0 ? <div className="document-empty"><FileText size={24}/><strong>{detail.documents.length ? "No documents match these filters" : "No customer documents yet"}</strong><small>Upload a document to start the secure record.</small></div> : <>
                {documentView === "CASE" ? Array.from(new Set(visibleDocuments.map((item) => item.caseEpisodeId))).map((caseId) => { const group = visibleDocuments.filter((item) => item.caseEpisodeId === caseId); return <div className="document-case-group" key={caseId}><h4>{group[0]?.caseName ? `${group[0].caseRef} · ${group[0].caseName}` : group[0]?.caseRef || "Case documents"}<small>{group.length} file{group.length === 1 ? "" : "s"}</small></h4>{group.map((item) => <DocumentRow key={item.id} item={item} allDocuments={detail.documents} onPreview={startDocumentPreview} onDownload={() => void adminDownload(`/admin/documents/${item.id}`, item.fileName)} onEdit={() => editDocument(item)} onVersion={() => startDocumentVersion(item)} onArchive={async () => { if (!window.confirm(`Archive “${item.title}”? It will be retained and hidden from active records.`)) return; try { await adminRequest(`/admin/documents/${item.id}`, { method: "DELETE" }); await openCustomer(selectedId); } catch (e) { setError(e instanceof Error ? e.message : "Could not archive document."); } }}/>)}</div>; }) : <div className="document-list">{visibleDocuments.map((item) => <DocumentRow key={item.id} item={item} allDocuments={detail.documents} onPreview={startDocumentPreview} onDownload={() => void adminDownload(`/admin/documents/${item.id}`, item.fileName)} onEdit={() => editDocument(item)} onVersion={() => startDocumentVersion(item)} onArchive={async () => { if (!window.confirm(`Archive “${item.title}”? It will be retained and hidden from active records.`)) return; try { await adminRequest(`/admin/documents/${item.id}`, { method: "DELETE" }); await openCustomer(selectedId); } catch (e) { setError(e instanceof Error ? e.message : "Could not archive document."); } }}/>)}</div>}
                <div className="document-pagination"><small>Showing {documentPage * documentPageSize + 1}–{Math.min((documentPage + 1) * documentPageSize, filteredDocuments.length)} of {filteredDocuments.length}</small><div><button className="admin-button secondary" disabled={documentPage === 0} onClick={() => setDocumentPage((page) => page - 1)}>Previous</button><button className="admin-button secondary" disabled={(documentPage + 1) * documentPageSize >= filteredDocuments.length} onClick={() => setDocumentPage((page) => page + 1)}>Next</button></div></div>
              </>}
              {preview && <div className="document-preview-backdrop" role="presentation" onClick={() => { URL.revokeObjectURL(preview.url); setPreview(null); }}><section className="document-preview-dialog" role="dialog" aria-modal="true" aria-label={`Preview ${preview.title}`} onClick={(event) => event.stopPropagation()}><header><strong>{preview.title}</strong><button className="admin-text-btn" onClick={() => { URL.revokeObjectURL(preview.url); setPreview(null); }}>Close</button></header>{preview.contentType.startsWith("image/") ? <Image src={preview.url} alt={preview.title} width={1400} height={1000} unoptimized/> : <iframe src={preview.url} title={preview.title}/>}</section></div>}
            </section>}
          </div>
        </>}
    </div>
  </div>
  </Panel>;
}

function DocumentRow({ item, allDocuments, onPreview, onDownload, onEdit, onVersion, onArchive }: {
  item: CustomerDocument;
  allDocuments: CustomerDocument[];
  onPreview: (item: CustomerDocument) => void;
  onDownload: () => void;
  onEdit: () => void;
  onVersion: () => void;
  onArchive: () => void;
}) {
  const versions = allDocuments.filter((document) => document.versionGroupId === item.versionGroupId);
  const [historyOpen, setHistoryOpen] = useState(false);
  const [history, setHistory] = useState<PdfVersion[]>([]);
  const [historyError, setHistoryError] = useState("");
  const [historyBusy, setHistoryBusy] = useState(false);
  const previewable = item.contentType === "application/pdf" || item.contentType.startsWith("image/");
  const fileSize = item.fileSize < 1024 * 1024 ? `${Math.max(1, Math.round(item.fileSize / 1024))} KB` : `${(item.fileSize / (1024 * 1024)).toFixed(1)} MB`;
  const categoryLabel = DOCUMENT_CATEGORIES.find(([value]) => value === item.category)?.[1] || item.category;
  const loadHistory = useCallback(async () => {
    setHistoryBusy(true);
    setHistoryError("");
    try {
      setHistory(await adminRequest<PdfVersion[]>(
        `/admin/pdf-versions/CASE_DOCUMENT/${item.id}`
      ));
    } catch (cause) {
      setHistoryError(cause instanceof Error
        ? cause.message
        : "PDF version history could not be loaded.");
    } finally {
      setHistoryBusy(false);
    }
  }, [item.id]);
  const toggleHistory = () => {
    setHistoryOpen((open) => !open);
    if (!historyOpen && history.length === 0) void loadHistory();
  };
  const previewVersion = async (version: PdfVersion) => {
    try {
      const url = await adminDocumentPreview(
        `/admin/pdf-versions/CASE_DOCUMENT/${item.id}/${version.id}/preview`
      );
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (cause) {
      setHistoryError(cause instanceof Error
        ? cause.message
        : "The PDF version could not be previewed.");
    }
  };
  const restoreVersion = async (version: PdfVersion) => {
    const reason = window.prompt("Enter a mandatory restoration reason:");
    if (!reason?.trim()) return;
    setHistoryBusy(true);
    setHistoryError("");
    try {
      await adminRequest(
        `/admin/pdf-versions/CASE_DOCUMENT/${item.id}/${version.id}/restore`,
        { method: "POST", body: JSON.stringify({ reason: reason.trim() }) }
      );
      await loadHistory();
    } catch (cause) {
      setHistoryError(cause instanceof Error
        ? cause.message
        : "The PDF version could not be restored.");
    } finally {
      setHistoryBusy(false);
    }
  };
  return <article className="document-row premium-document-row">
    <div className="document-type-icon"><FileText size={18}/><small>{item.fileName.split(".").pop()?.toUpperCase()}</small></div>
    <div className="document-row-main"><div className="document-title-line"><strong>{item.title}</strong><span className="document-version">v{item.versionNumber}{versions.length > 1 ? ` · ${versions.length} versions` : ""}</span></div><div className="document-meta"><span>{categoryLabel}</span><span>{item.caseRef ? `Case ${item.caseRef}${item.caseName ? ` · ${item.caseName}` : ""}` : "Customer-wide"}</span><span>Uploaded {displayDate(item.createdAt)}</span>{item.documentDate && <span>Document date {displayDate(item.documentDate)}</span>}<span>{fileSize}</span><span>{item.sharedWithCustomer ? "Customer approved" : "Internal"}</span><span>{item.uploadedByEmail ? `By ${item.uploadedByEmail}` : "Uploaded by authorized staff"}</span></div>{item.description && <p>{item.description}</p>}</div>
    <div className="document-row-actions">{previewable && <button title="Preview" aria-label={`Preview ${item.title}`} className="admin-text-btn" onClick={() => onPreview(item)}><Eye size={14}/></button>}<button title="Download" aria-label={`Download ${item.title}`} className="admin-text-btn" onClick={onDownload}><Download size={14}/></button>{item.contentType === "application/pdf" && <button title="Version history" aria-label={`View version history for ${item.title}`} className="admin-text-btn" onClick={toggleHistory}>History</button>}<button title="Edit details" aria-label={`Edit ${item.title}`} className="admin-text-btn" onClick={onEdit}><Pencil size={14}/></button><button title="Upload new version" aria-label={`Upload a new version of ${item.title}`} className="admin-text-btn" onClick={onVersion}><Upload size={14}/></button><button title="Archive" aria-label={`Archive ${item.title}`} className="admin-text-btn danger-text" onClick={onArchive}><Archive size={14}/></button></div>
    {historyOpen && <section className="pdf-version-history" aria-label="PDF version history">
      <div className="pdf-version-history-heading"><strong>PDF Version History</strong><small>Immutable PDF bytes with SHA-256 verification</small></div>
      {historyBusy && <small>Loading version history...</small>}
      {historyError && <p className="admin-error">{historyError}</p>}
      {!historyBusy && history.length === 0 && !historyError && <small>No PDF versions are available.</small>}
      {history.map((version) => <article className="pdf-version-row" key={version.id}>
        <div><strong>V{version.versionNumber}</strong><span className={`pdf-version-status ${version.status.toLowerCase()}`}>{version.status}</span></div>
        <div><small>{formatDateTimeInIndia(version.generatedAt)}</small><small>{version.generatedByEmail || "Authorized staff"}</small></div>
        <p>{version.changeReason}</p>
        <div className="pdf-version-actions">
          <button className="admin-text-btn" onClick={() => void previewVersion(version)}>Preview</button>
          <button className="admin-text-btn" onClick={() => void adminDownload(`/admin/pdf-versions/CASE_DOCUMENT/${item.id}/${version.id}/download`, version.fileName)}>Download</button>
          {version.status === "HISTORICAL" && <button className="admin-text-btn" disabled={historyBusy} onClick={() => void restoreVersion(version)}>Restore</button>}
        </div>
        <details><summary>Version details</summary><dl><dt>Checksum</dt><dd>{version.pdfSha256}</dd><dt>Storage reference</dt><dd>{version.storageReference}</dd><dt>Source snapshot</dt><dd>{JSON.stringify(version.sourceSnapshot)}</dd>{version.restoredFromVersionId && <><dt>Restored from</dt><dd>{version.restoredFromVersionId}</dd></>}</dl></details>
      </article>)}
    </section>}
  </article>;
}

type SessionReportRow = {
  session_id: string; appointment_id: string; booking_reference: string; case_episode_id: string | null; case_ref: string | null; case_title: string | null;
  customer_id: string; customer_name: string; healer_id: string | null; healer_name: string | null;
  session_format: string; session_status: string; actual_start_at: string | null; actual_end_at: string | null;
  scheduled_start_at: string | null; completion_date: string | null; submitted_at: string | null;
  session_number: number; case_session_count: number;
  approval_status: string | null; approval_submission_id: string | null; approval_version: number | null;
  lifecycle_status?: "DRAFT" | "SUBMITTED" | "LOCKED" | null;
};

type ManagedFeedback = {
  id: string; feedback_type: "VOICE" | "TEXT"; customer_id: string; customer_name: string;
  case_episode_id: string | null; case_ref: string | null; booking_reference: string | null;
  therapy_session_id: string | null; checkpoint_session: number | null; healer_name: string | null;
  language: string; transcription_status: string; feedback_status: string; submitted_at: string;
  audio_available: boolean;
  content_original: string | null; content_corrected: string | null; correction_version: number;
  last_modified_at: string; last_modified_by_user_id: string | null; last_modified_by: string | null;
};
type FeedbackCorrectionHistory = {
  id: string; feedback_id: string; original_content: string; previous_corrected_content: string | null;
  new_corrected_content: string; reason: string; corrected_by_user_id: string; corrected_by: string;
  corrected_at: string; version: number;
};

function VoiceFeedbackPanel() {
  const [items,setItems]=useState<ManagedFeedback[]>([]);
  const [filters,setFilters]=useState({search:"",language:"",status:"",from:"",to:""});
  const [selected,setSelected]=useState<ManagedFeedback|null>(null);
  const [correction,setCorrection]=useState("");
  const [reason,setReason]=useState("");
  const [audioUrl,setAudioUrl]=useState("");
  const [history,setHistory]=useState<FeedbackCorrectionHistory[]>([]);
  const [showHistory,setShowHistory]=useState(false);
  const [preview,setPreview]=useState(false);
  const [error,setError]=useState("");
  const [notice,setNotice]=useState("");
  const [busy,setBusy]=useState(false);
  const load=useCallback(()=>adminRequest<ManagedFeedback[]>("/admin/voice-feedback"),[]);
  useEffect(()=>{
    let active=true;
    load().then((rows)=>{if(active)setItems(rows);})
      .catch((cause)=>{if(active)setError(cause instanceof Error?cause.message:"Feedback could not be loaded.");});
    return ()=>{active=false;};
  },[load]);
  const filtered=items.filter((item)=>{
    const term=filters.search.toLowerCase();
    const date=dateKeyInIndia(item.submitted_at);
    return (!term||`${item.customer_name} ${item.customer_id} ${item.case_ref||""} ${item.healer_name||""} ${item.therapy_session_id||""}`.toLowerCase().includes(term))
      &&(!filters.language||item.language===filters.language)&&(!filters.status||item.transcription_status===filters.status)
      &&(!filters.from||date>=filters.from)&&(!filters.to||date<=filters.to);
  });
  function openFeedback(item:ManagedFeedback){
    setSelected(item);setCorrection(item.content_corrected??item.content_original??"");setReason("");
    setHistory([]);setShowHistory(false);setPreview(false);setError("");
    if(audioUrl){URL.revokeObjectURL(audioUrl);setAudioUrl("");}
    if(item.feedback_type==="VOICE"&&item.audio_available)void play(item);
  }
  async function play(item:ManagedFeedback){
    try{const blob=await downloadVoiceFeedback(`/api/v1/admin/voice-feedback/${item.id}/audio`);setAudioUrl(URL.createObjectURL(blob));}
    catch(cause){setError(cause instanceof Error?cause.message:"The recording could not be loaded.");}
  }
  async function loadHistory(){
    if(!selected)return;
    setBusy(true);setError("");
    try{setHistory(await adminRequest<FeedbackCorrectionHistory[]>(`/admin/voice-feedback/${selected.id}/history?type=${selected.feedback_type}`));setShowHistory(true);}
    catch(cause){setError(cause instanceof Error?cause.message:"Correction history could not be loaded.");}
    finally{setBusy(false);}
  }
  async function saveCorrection(){
    if(!selected||!reason.trim()||!correction.trim())return;
    setBusy(true);setError("");
    try{
      await adminRequest(`/admin/voice-feedback/${selected.id}/correction`,{method:"PATCH",body:JSON.stringify({feedbackType:selected.feedback_type,correction,reason,expectedVersion:selected.correction_version})});
      setNotice("Correction saved. The original feedback and recording remain unchanged.");
      setSelected({...selected,content_corrected:correction,correction_version:selected.correction_version+1});
      setPreview(false);setHistory([]);
      try{
        const rows=await load();setItems(rows);
        setSelected(rows.find((item)=>item.id===selected.id&&item.feedback_type===selected.feedback_type)??{...selected,content_corrected:correction,correction_version:selected.correction_version+1});
      }catch{setError("Correction was saved, but the feedback list could not be refreshed.");}
    }catch(cause){setError(cause instanceof Error?cause.message:"Correction could not be saved.");}
    finally{setBusy(false);}
  }
  async function restoreVersion(version:FeedbackCorrectionHistory){
    if(!selected||!reason.trim())return;
    setBusy(true);setError("");
    try{
      await adminRequest(`/admin/voice-feedback/${selected.id}/restore`,{method:"POST",body:JSON.stringify({feedbackType:selected.feedback_type,version:version.version,reason,expectedVersion:selected.correction_version})});
      setCorrection(version.new_corrected_content);setNotice(`Version ${version.version} restored as a new correction version.`);
      setSelected({...selected,content_corrected:version.new_corrected_content,correction_version:selected.correction_version+1});
      setPreview(false);await loadHistory();
      try{
        const rows=await load();setItems(rows);
        setSelected(rows.find((item)=>item.id===selected.id&&item.feedback_type===selected.feedback_type)??{...selected,content_corrected:version.new_corrected_content,correction_version:selected.correction_version+1});
      }catch{setError("The version was restored, but the feedback list could not be refreshed.");}
    }catch(cause){setError(cause instanceof Error?cause.message:"The earlier correction could not be restored.");}
    finally{setBusy(false);}
  }
  async function deleteSelected(){
    if(!selected||selected.feedback_type!=="VOICE"||!window.confirm("Remove this voice feedback from active history? Audio will follow the configured retention policy."))return;
    setBusy(true);setError("");
    try{
      await adminRequest(`/admin/voice-feedback/${selected.id}`,{method:"DELETE"});
      setNotice("Voice feedback was removed from active history.");
      closeFeedback();
      const rows=await load();setItems(rows);
    }catch(cause){setError(cause instanceof Error?cause.message:"Voice feedback could not be removed.");}
    finally{setBusy(false);}
  }
  function closeFeedback(){
    if(audioUrl)URL.revokeObjectURL(audioUrl);
    setAudioUrl("");setSelected(null);setHistory([]);setShowHistory(false);setPreview(false);
  }
  const count=(language:string)=>items.filter((item)=>item.language===language).length;
  return <div className="admin-report-stack">{error&&<p className="admin-error" role="alert">{error}</p>}{notice&&<p className="admin-notice" role="status">{notice}</p>}
    <Panel title="Feedback dashboard"><div className="admin-stat-grid">{[["Total feedback",items.length],["English",count("EN")],["Tamil",count("TA")],["Hindi",count("HI")],["Pending transcription",items.filter((x)=>["PENDING","PROCESSING"].includes(x.transcription_status)).length],["Processed",items.filter((x)=>x.transcription_status==="SUCCEEDED").length],["Failed",items.filter((x)=>x.transcription_status==="FAILED").length]].map(([label,value])=><article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{String(value)}</strong></article>)}</div></Panel>
    <Panel title="Feedback records and filters"><div className="admin-form-row"><label>Customer, case, healer or session<input value={filters.search} onChange={(event)=>setFilters({...filters,search:event.target.value})}/></label><label>Language<select value={filters.language} onChange={(event)=>setFilters({...filters,language:event.target.value})}><option value="">All languages</option><option value="EN">English</option><option value="TA">Tamil</option><option value="HI">Hindi</option></select></label><label>Transcription status<select value={filters.status} onChange={(event)=>setFilters({...filters,status:event.target.value})}><option value="">All statuses</option>{["PENDING","PROCESSING","SUCCEEDED","FAILED","NOT_APPLICABLE"].map((x)=><option key={x}>{x}</option>)}</select></label><label>From<input type="date" value={filters.from} onChange={(event)=>setFilters({...filters,from:event.target.value})}/></label><label>To<input type="date" value={filters.to} onChange={(event)=>setFilters({...filters,to:event.target.value})}/></label></div>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Customer</th><th>ID</th><th>Case / Booking / Session</th><th>Healer</th><th>Language</th><th>Feedback date</th><th>Type / status</th><th>Correction</th><th/></tr></thead><tbody>{filtered.map((item)=><tr key={`${item.feedback_type}-${item.id}`}><td>{item.customer_name}</td><td>{item.customer_id.slice(0,8)}</td><td>{item.case_ref||"General"} · {item.booking_reference||"—"} · {item.checkpoint_session??"—"}</td><td>{item.healer_name||"—"}</td><td>{{EN:"English",TA:"Tamil",HI:"Hindi"}[item.language]||item.language}</td><td>{displayDate(item.submitted_at)}</td><td>{item.feedback_type} · {item.transcription_status}</td><td>{item.content_corrected!==null&&<span className="admin-pill green">Corrected</span>}</td><td><button className="admin-button secondary tiny" onClick={()=>openFeedback(item)}>View / correct</button></td></tr>)}{!filtered.length&&<tr><td colSpan={9} className="admin-empty">No feedback matches these filters.</td></tr>}</tbody></table></div>
    </Panel>
    {selected&&<Panel title={`Feedback · ${selected.customer_name}`}><div className="info-grid"><div className="info-field"><small>Customer / Case</small><strong>{selected.customer_id} · {selected.case_ref||"General feedback"}</strong></div><div className="info-field"><small>Booking / Session / Healer</small><strong>{selected.booking_reference||"—"} · {selected.checkpoint_session??"—"} · {selected.healer_name||"Unassigned"}</strong></div><div className="info-field"><small>Language / status</small><strong>{selected.language} · {selected.feedback_status} · {selected.transcription_status}</strong></div><div className="info-field"><small>Submitted</small><strong>{displayDate(selected.submitted_at)}</strong></div><div className="info-field"><small>Last modified</small><strong>{selected.last_modified_by||"Not modified"} · {displayDate(selected.last_modified_at)}</strong></div></div>
      <AuditHistoryTimeline entityId={selected.id} title="Feedback activity history"/>
      {audioUrl&&<><audio controls src={audioUrl} style={{width:"100%"}}/><a className="admin-button secondary" href={audioUrl} download={`voice-feedback-${selected.id}`}>Download original audio</a></>}{selected.feedback_type==="VOICE"&&!selected.audio_available&&<p className="admin-muted">Original audio is no longer available under the retention policy.</p>}
      <div className="info-grid"><div className="info-field"><small>Original feedback</small><p className="admin-muted" style={{whiteSpace:"pre-wrap"}}>{selected.content_original||"Transcription is not available yet."}</p></div><div className="info-field"><small>Current corrected feedback</small><p style={{whiteSpace:"pre-wrap"}}>{selected.content_corrected||"No correction saved."}</p></div></div>
      <form className="admin-form" onSubmit={(event)=>{event.preventDefault();setPreview(true);}}>
        <label>Edit / correct feedback<textarea rows={4} maxLength={selected.feedback_type==="TEXT"?4000:undefined} value={correction} onChange={(event)=>{setCorrection(event.target.value);setPreview(false);}}/></label>
        <label>Correction reason (required)<textarea required maxLength={1000} rows={2} value={reason} onChange={(event)=>{setReason(event.target.value);setPreview(false);}}/></label>
        <div className="admin-form-actions"><button className="admin-button secondary" type="submit" disabled={!correction.trim()||!reason.trim()}>Preview changes</button><button className="admin-button secondary" type="button" onClick={closeFeedback} disabled={busy}>Cancel</button><button className="admin-button secondary" type="button" onClick={()=>void loadHistory()} disabled={busy}>View correction history</button>{selected.feedback_type==="VOICE"&&<button className="admin-button danger" type="button" onClick={()=>void deleteSelected()} disabled={busy}>Delete feedback</button>}</div>
      </form>
      {preview&&<section className="admin-panel"><h3>Preview changes</h3><div className="info-grid"><div className="info-field"><small>Original feedback (preserved)</small><p style={{whiteSpace:"pre-wrap"}}>{selected.content_original||"—"}</p></div><div className="info-field"><small>New corrected feedback</small><p style={{whiteSpace:"pre-wrap"}}>{correction}</p></div></div><p><strong>Reason:</strong> {reason}</p><button className="admin-button primary" disabled={busy||!reason.trim()} onClick={()=>void saveCorrection()}>{busy?"Saving…":"Save correction"}</button></section>}
      {showHistory&&<section className="admin-panel"><div className="admin-section-heading"><div><h3>Correction history</h3><p className="admin-muted">Versions are retained and cannot be edited or deleted.</p></div><button className="admin-button secondary tiny" onClick={()=>setShowHistory(false)}>Close history</button></div>{history.length?history.map((entry)=><article className="admin-list-row" key={entry.id}><strong>Version {entry.version} · {displayDate(entry.corrected_at)}</strong><small>{entry.corrected_by} · {entry.corrected_by_user_id}</small><p><strong>Previous:</strong> {entry.previous_corrected_content||entry.original_content}</p><p><strong>Corrected:</strong> {entry.new_corrected_content}</p><p><strong>Reason:</strong> {entry.reason}</p>{entry.version<selected.correction_version&&<button className="admin-button secondary tiny" disabled={busy||!reason.trim()} onClick={()=>void restoreVersion(entry)}>Restore this version</button>}</article>):<p className="admin-muted">No correction history is available for this feedback.</p>}</section>}
    </Panel>}
  </div>;
}

type PayoutRecord = { id: string; payout_ref: string; healer_id: string; healer_name: string; period_start: string; period_end: string; gross_amount: number; adjustments: number; deductions: number; net_amount: number; status: string; lifecycle_status?: "DRAFT" | "SUBMITTED" | "LOCKED" | null; payment_date: string | null; payment_reference: string | null; eligible_sessions?: number };

function HealerPayouts({ healers }: { healers: AdminHealer[] }) {
  const [totals, setTotals] = useState<Record<string, number>>({});
  const [payouts, setPayouts] = useState<PayoutRecord[]>([]);
  const [rates, setRates] = useState<Array<Record<string, unknown>>>([]);
  const [clarifications, setClarifications] = useState<Array<Record<string, unknown>>>([]);
  const [selected, setSelected] = useState<Record<string, unknown> | null>(null);
  const [performance, setPerformance] = useState<Record<string, unknown> | null>(null);
  const [payoutPageIndex, setPayoutPageIndex] = useState(0);
  const [payoutPage, setPayoutPage] = useState({ page: 0, size: 50, totalElements: 0, totalPages: 0 });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [paymentReference, setPaymentReference] = useState("");
  const [adjustmentDraft, setAdjustmentDraft] = useState({ amount: "", type: "ADJUSTMENT", reason: "", notes: "" });
  const [filters, setFilters] = useState({
    from: todayInIndia().slice(0, 7) + "-01",
    to: todayInIndia(),
    healerId: "",
    sessionType: "",
    sessionStatus: "",
  });
  const [period, setPeriod] = useState({ healerId: healers[0]?.id || "", from: todayInIndia().slice(0, 7) + "-01", to: todayInIndia() });
  const [rateDraft, setRateDraft] = useState({ healerId: healers[0]?.id || "", compensationModel: "FIXED", sessionType: "DISTANCE", rateAmount: "", effectiveFrom: todayInIndia(), effectiveTo: "" });

  const load = useCallback(async () => {
    try {
      const query = new URLSearchParams(
        Object.entries(filters).filter(([, value]) => value.length > 0),
      ).toString();
      const [dashboard, payoutsResult, ratesResult, clarificationResult] = await Promise.all([
        adminRequest<Record<string, number>>(`/admin/healer-payouts/dashboard${query ? `?${query}` : ""}`),
        adminRequest<{content:PayoutRecord[];page:number;size:number;totalElements:number;totalPages:number}>(`/admin/healer-payouts?page=${payoutPageIndex}&size=50`),
        adminRequest<Array<Record<string, unknown>>>("/admin/healer-payouts/rates"),
        adminRequest<Array<Record<string, unknown>>>("/admin/healer-payouts/clarifications"),
      ]);
      setTotals(dashboard); setPayouts(payoutsResult.content); setPayoutPage(payoutsResult); setRates(ratesResult); setClarifications(clarificationResult);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Healer payout information could not be loaded."); }
  }, [filters, payoutPageIndex]);
  // The payout dashboard is loaded when this administrative view mounts.
  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => { void load(); }, [load]);

  async function generate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(""); setMessage("");
    try {
      const result = await adminRequest<Record<string, unknown>>("/admin/healer-payouts/generate", { method: "POST", body: JSON.stringify(period) });
      setSelected(result); setMessage("Payout draft generated from eligible completed sessions."); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Payout could not be generated."); }
    finally { setBusy(false); }
  }
  async function saveRate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      await adminRequest("/admin/healer-payouts/rates", { method: "POST", body: JSON.stringify({ ...rateDraft, rateAmount: Number(rateDraft.rateAmount), effectiveTo: rateDraft.effectiveTo || null, active: true }) });
      setMessage("Compensation rate saved with its effective dates."); setRateDraft({ ...rateDraft, rateAmount: "", effectiveTo: "" }); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Compensation rate could not be saved."); }
    finally { setBusy(false); }
  }
  async function view(id: string) {
    try { setSelected(await adminRequest<Record<string, unknown>>(`/admin/healer-payouts/${id}`)); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Payout details could not be loaded."); }
  }
  async function loadPerformance() {
    if (!filters.healerId) {
      setError("Select a healer to view an individual performance profile.");
      return;
    }
    const query = new URLSearchParams({ from: filters.from, to: filters.to });
    setError("");
    try {
      setPerformance(await adminRequest<Record<string, unknown>>(
        `/admin/healer-payouts/healers/${filters.healerId}/performance?${query}`,
      ));
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Healer performance could not be loaded."); }
  }
  async function transition(status: string) {
    if (!selected) return;
    if (status === "PENDING_APPROVAL" && !window.confirm("Submit this payout statement for review? Editing will be disabled until it is returned.")) return;
    if (status === "APPROVED" && !window.confirm("Approve and lock this payout statement? The approved financial record will become read-only.")) return;
    if (status === "REJECTED" && !window.confirm("Reject this payout statement?")) return;
    const reason = status === "DRAFT"
      ? window.prompt("Reason for returning this payout for correction:")
      : ["REJECTED", "ON_HOLD"].includes(status) ? window.prompt(`${status === "ON_HOLD" ? "Reason for placing" : "Reason for rejecting"} this payout:`)
        : status === "APPROVED" ? window.prompt("Approval comments (optional):")
          : null;
    if (["DRAFT", "REJECTED", "ON_HOLD"].includes(status) && (!reason || !reason.trim())) return;
    setBusy(true); setError("");
    try {
      const id = String(selected.id);
      const result = await adminRequest<Record<string, unknown>>(`/admin/healer-payouts/${id}/status`, { method: "PATCH", body: JSON.stringify({ status, reason: reason?.trim() ?? null, paymentReference: status === "PAID" ? paymentReference : null }) });
      setSelected(result); setPaymentReference(""); setMessage(`Payout updated to ${status.replaceAll("_", " ")}.`); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Payout status could not be updated."); }
    finally { setBusy(false); }
  }
  async function addAdjustment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) return;
    setBusy(true); setError(""); setMessage("");
    try {
      const updated = await adminRequest<Record<string, unknown>>(
        `/admin/healer-payouts/${String(selected.id)}/adjustments`,
        { method: "POST", body: JSON.stringify({ ...adjustmentDraft, amount: Number(adjustmentDraft.amount) }) },
      );
      setSelected(updated);
      setAdjustmentDraft({ amount: "", type: "ADJUSTMENT", reason: "", notes: "" });
      setMessage("Adjustment saved to the payout draft and recorded in its history.");
      await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The adjustment could not be saved."); }
    finally { setBusy(false); }
  }
  async function updateClarification(item: Record<string, unknown>, status: string) {
    const response = status === "RESOLVED" || status === "CLOSED"
      ? window.prompt("Response to the healer (required):")
      : null;
    if (["RESOLVED", "CLOSED"].includes(status) && (!response || !response.trim())) return;
    setBusy(true); setError("");
    try {
      await adminRequest(`/admin/healer-payouts/clarifications/${String(item.id)}`, {
        method: "PATCH",
        body: JSON.stringify({ status, response: response?.trim() ?? null }),
      });
      setMessage(`Clarification updated to ${status.replaceAll("_", " ")}.`);
      await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The clarification could not be updated."); }
    finally { setBusy(false); }
  }

  const lines = (selected?.lines as Array<Record<string, unknown>> | undefined) || [];
  const adjustmentLines = (selected?.adjustmentLines as Array<Record<string, unknown>> | undefined) || [];
  const selectedStatus = String(selected?.status || "");
  return <div className="admin-report-stack">
    {error && <p className="admin-error" role="alert">{error}</p>}{message && <p className="admin-notice" role="status">{message}</p>}
    <Panel title="Performance dashboard filters"><div className="admin-form-row">
      <label>Date from<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })}/></label>
      <label>Date to<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })}/></label>
      <label>Healer<select value={filters.healerId} onChange={(event) => setFilters({ ...filters, healerId: event.target.value })}><option value="">All healers</option>{healers.map((h) => <option key={h.id} value={h.id}>{h.displayName}</option>)}</select></label>
      <label>Session type<select value={filters.sessionType} onChange={(event) => setFilters({ ...filters, sessionType: event.target.value })}><option value="">All types</option><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-person</option><option value="ONLINE">Online</option></select></label>
      <label>Session status<select value={filters.sessionStatus} onChange={(event) => setFilters({ ...filters, sessionStatus: event.target.value })}><option value="">All statuses</option><option value="SCHEDULED">Pending</option><option value="IN_PROGRESS">In progress</option><option value="COMPLETED">Completed</option><option value="MISSED">Missed</option><option value="CANCELLED">Cancelled</option><option value="RESCHEDULED">Rescheduled</option></select></label>
    </div></Panel>
    <Panel title="Healer performance and payout dashboard"><div className="admin-stat-grid">
      {[["Total healers", totals.total_healers], ["Active healers", totals.active_healers], ["Sessions assigned", totals.assigned_sessions], ["Sessions completed", totals.completed_sessions], ["Pending sessions", totals.pending_sessions], ["Missed sessions", totals.missed_sessions], ["Cancelled sessions", totals.cancelled_sessions], ["Rescheduled sessions", totals.rescheduled_sessions], ["Pending payout", `₹${Number(totals.pending_payout || 0).toLocaleString("en-IN")}`], ["Paid amount", `₹${Number(totals.paid_amount || 0).toLocaleString("en-IN")}`], ["Upcoming payout", `₹${Number(totals.upcoming_payout || 0).toLocaleString("en-IN")}`]].map(([label, value]) => <article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{String(value ?? 0)}</strong></article>)}
    </div></Panel>
    <Panel title="Individual healer performance"><div className="admin-form-actions"><button className="admin-button secondary" disabled={busy || !filters.healerId} onClick={() => void loadPerformance()}>Load profile</button></div>
      {performance && <><div className="admin-stat-grid">{[
        ["Assigned", performance.assignedSessions], ["Completed", performance.completedSessions],
        ["Pending", performance.pendingSessions], ["Missed", performance.missedSessions],
        ["Rescheduled", performance.rescheduledSessions], ["Active customers", performance.activeCustomers],
        ["Active cases", performance.activeCases], ["Completion rate", performance.completionRate == null ? "—" : `${performance.completionRate}%`],
        ["On-time completion", performance.onTimeCompletionRate == null ? "—" : `${performance.onTimeCompletionRate}%`],
        ["Report submission", performance.reportSubmissionRate == null ? "—" : `${performance.reportSubmissionRate}%`],
        ["Pending documentation", performance.pendingDocumentation], ["Feedback records", performance.feedbackCount],
        ["Average rating", performance.averageFeedbackRating == null ? "No ratings" : String(performance.averageFeedbackRating)],
      ].map(([label, value]) => <article className="admin-stat-card" key={String(label)}><div className="stat-top"><span>{String(label)}</span></div><strong className="stat-value">{String(value ?? 0)}</strong></article>)}</div>
        <p className="admin-muted">Performance for {String(performance.periodStart)} to {String(performance.periodEnd)}. Feedback rating appears only when actual rating records exist.</p>
        <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Month</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(performance.monthlyPerformance as Array<Record<string, unknown>> || []).map((row) => <tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div>
        <details><summary>Daily activity</summary><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Date</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(performance.dailyActivity as Array<Record<string, unknown>> || []).map((row)=><tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div></details>
        <details><summary>Weekly performance</summary><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Week</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(performance.weeklyPerformance as Array<Record<string, unknown>> || []).map((row)=><tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div></details>
        <AuditHistoryTimeline entityId={filters.healerId} title="Healer activity history"/>
      </>}
    </Panel>
    <Panel title="Compensation configuration"><form className="admin-form" onSubmit={(event) => void saveRate(event)}><div className="admin-form-row">
      <label>Healer<select required value={rateDraft.healerId} onChange={(event) => setRateDraft({ ...rateDraft, healerId: event.target.value })}><option value="">Select healer</option>{healers.map((h) => <option key={h.id} value={h.id}>{h.displayName}</option>)}</select></label>
      <label>Compensation model<select value={rateDraft.compensationModel} onChange={(event) => setRateDraft({ ...rateDraft, compensationModel: event.target.value })}>{["FIXED", "DISTANCE", "IN_PERSON", "PACKAGE", "CUSTOM"].map((x) => <option key={x}>{x}</option>)}</select></label>
      <label>Session type<select value={rateDraft.sessionType} onChange={(event) => setRateDraft({ ...rateDraft, sessionType: event.target.value })}><option>DISTANCE</option><option>IN_PERSON</option></select></label>
      <label>Rate per completed session (₹)<input type="number" min="0" step="0.01" required value={rateDraft.rateAmount} onChange={(event) => setRateDraft({ ...rateDraft, rateAmount: event.target.value })}/></label>
      <label>Effective from<input type="date" required value={rateDraft.effectiveFrom} onChange={(event) => setRateDraft({ ...rateDraft, effectiveFrom: event.target.value })}/></label>
      <label>Effective to (optional)<input type="date" value={rateDraft.effectiveTo} onChange={(event) => setRateDraft({ ...rateDraft, effectiveTo: event.target.value })}/></label>
    </div><div className="admin-form-actions"><button className="admin-button primary" disabled={busy} type="submit">Save compensation rate</button></div></form>
    <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Healer</th><th>Model</th><th>Session type</th><th>Rate</th><th>Effective period</th><th>Status</th></tr></thead><tbody>{rates.map((rate) => <tr key={String(rate.id)}><td>{String(rate.healer_name)}</td><td>{String(rate.compensation_model)}</td><td>{String(rate.session_type || "All")}</td><td>₹{Number(rate.rate_amount).toLocaleString("en-IN")}</td><td>{String(rate.effective_from)} – {String(rate.effective_to || "Open")}</td><td>{rate.active ? "Active" : "Inactive"}</td></tr>)}{!rates.length && <tr><td colSpan={6} className="admin-empty">No compensation rates configured.</td></tr>}</tbody></table></div>
    </Panel>
    <Panel title="Generate a payout"><form className="admin-form" onSubmit={(event) => void generate(event)}><div className="admin-form-row">
      <label>Healer<select required value={period.healerId} onChange={(event) => setPeriod({ ...period, healerId: event.target.value })}><option value="">Select healer</option>{healers.map((h) => <option key={h.id} value={h.id}>{h.displayName}</option>)}</select></label><label>Period starts<input type="date" required value={period.from} onChange={(event) => setPeriod({ ...period, from: event.target.value })}/></label><label>Period ends<input type="date" required value={period.to} onChange={(event) => setPeriod({ ...period, to: event.target.value })}/></label>
    </div><div className="admin-form-actions"><button className="admin-button primary" disabled={busy} type="submit">Generate payout draft</button></div></form></Panel>
    <Panel title="Payout management"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Payout ID</th><th>Healer</th><th>Period</th><th>Sessions</th><th>Gross</th><th>Net payable</th><th>Status</th><th/></tr></thead><tbody>{payouts.map((row) => <tr key={row.id}><td>{row.payout_ref}</td><td>{row.healer_name}</td><td>{row.period_start} – {row.period_end}</td><td>{row.eligible_sessions}</td><td>₹{Number(row.gross_amount).toLocaleString("en-IN")}</td><td>₹{Number(row.net_amount).toLocaleString("en-IN")}</td><td><span className={`admin-pill ${statusTone(row.lifecycle_status || row.status)}`}>{(row.lifecycle_status || row.status).replaceAll("_", " ")}</span><small>{row.status.replaceAll("_", " ")}</small></td><td><button className="admin-button secondary tiny" onClick={() => void view(row.id)}>Review</button></td></tr>)}{!payouts.length && <tr><td colSpan={8} className="admin-empty">No payouts generated yet.</td></tr>}</tbody></table></div><div className="admin-form-actions"><button className="admin-button secondary" disabled={payoutPageIndex===0} onClick={()=>setPayoutPageIndex((page)=>Math.max(0,page-1))}>Previous</button><span>Page {payoutPage.totalPages===0?0:payoutPageIndex+1} of {payoutPage.totalPages} · {payoutPage.totalElements} payouts</span><button className="admin-button secondary" disabled={payoutPage.totalPages===0||payoutPageIndex+1>=payoutPage.totalPages} onClick={()=>setPayoutPageIndex((page)=>page+1)}>Next</button></div></Panel>
    <Panel title="Healer payout clarifications">{clarifications.map((item)=><article className="admin-list-row" key={String(item.id)}><span><strong>{String(item.healer_name)} · {String(item.payout_ref)} · {String(item.status).replaceAll("_"," ")}</strong><small>{String(item.message)}</small>{Boolean(item.response)&&<small>Response: {String(item.response)}</small>}</span><div className="row-actions">{item.status==="OPEN"&&<button className="admin-button secondary tiny" disabled={busy} onClick={()=>void updateClarification(item,"IN_REVIEW")}>Review</button>}{["OPEN","IN_REVIEW"].includes(String(item.status))&&<button className="admin-button primary tiny" disabled={busy} onClick={()=>void updateClarification(item,"RESOLVED")}>Resolve</button>}</div></article>)}{!clarifications.length&&<p className="admin-muted">No payout clarification requests.</p>}</Panel>
    {selected && <Panel title={`Payout detail · ${String(selected.payoutRef || "")}`}><div className="info-grid"><div className="info-field"><small>Healer</small><strong>{String(selected.healerName)}</strong></div><div className="info-field"><small>Period</small><strong>{String(selected.periodStart)} – {String(selected.periodEnd)}</strong></div><div className="info-field"><small>Gross earnings</small><strong>₹{Number(selected.grossAmount).toLocaleString("en-IN")}</strong></div><div className="info-field"><small>Adjustments</small><strong>₹{Number(selected.adjustments).toLocaleString("en-IN")}</strong></div><div className="info-field"><small>Net payable</small><strong>₹{Number(selected.netAmount).toLocaleString("en-IN")}</strong></div><div className="info-field"><small>Lifecycle status</small><strong>{String((selected.lifecycle as Record<string, unknown> | undefined)?.status || selected.lifecycleStatus || "DRAFT")}</strong></div><div className="info-field"><small>Payout status</small><strong>{selectedStatus}</strong></div></div><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Session date</th><th>Session</th><th>Customer ref</th><th>Booking</th><th>Format</th><th>Rate</th></tr></thead><tbody>{lines.map((line) => <tr key={String(line.id)}><td>{String(line.session_date)}</td><td>{String(line.therapy_session_id).slice(0, 8)}</td><td>{String(line.customer_id).slice(0, 8)}</td><td>{String(line.booking_reference)}</td><td>{String(line.session_type)}</td><td>₹{Number(line.rate_amount).toLocaleString("en-IN")}</td></tr>)}</tbody></table></div>
      <AuditHistoryTimeline entityId={String(selected.id)} title="Payout activity history"/>
      {Boolean(selected.lifecycle) && (() => {
        const lifecycle = selected.lifecycle as Record<string, unknown>;
        const history = (lifecycle.history ?? []) as Array<Record<string, unknown>>;
        return <section className="admin-panel"><h3>Lifecycle &amp; status history</h3><div className="info-grid">{[["Created by", lifecycle.createdByEmail], ["Created date", lifecycle.createdAt], ["Submitted by", lifecycle.submittedByEmail], ["Submitted date", lifecycle.submittedAt], ["Reviewed by", lifecycle.reviewedByEmail], ["Review date", lifecycle.reviewedAt], ["Locked by", lifecycle.lockedByEmail], ["Locked date", lifecycle.lockedAt], ["Return reason", lifecycle.returnReason], ["Approval comments", lifecycle.approvalComments]].map(([label, value]) => <div className="info-field" key={String(label)}><small>{String(label)}</small><strong>{value ? String(label).endsWith("date") ? displayDate(String(value)) : String(value) : "—"}</strong></div>)}</div>{history.map((event) => <article className="admin-list-row" key={String(event.id)}><strong>{String(event.oldStatus || "Created")} → {String(event.newStatus)}</strong><small>{String(event.actor || "Unknown")} · {displayDate(String(event.timestamp || ""))}</small>{Boolean(event.reason) && <p>Reason: {String(event.reason)}</p>}{Boolean(event.comments) && <p>{String(event.comments)}</p>}</article>)}</section>;
      })()}
      <section className="admin-panel"><div className="admin-section-heading"><div><h3>Adjustment history</h3><p className="admin-muted">Each entry retains its reason, creator and approval details.</p></div></div>{adjustmentLines.map((item)=><article className="admin-list-row" key={String(item.id)}><span><strong>{String(item.adjustment_type).replaceAll("_"," ")} · ₹{Number(item.amount).toLocaleString("en-IN")}</strong><small>{String(item.reason)}{item.notes ? ` · ${String(item.notes)}` : ""}</small><small>Created by {String(item.created_by_email || "—")} · Approved by {String(item.approved_by_email || "Pending payout approval")}</small></span></article>)}{!adjustmentLines.length&&<p className="admin-muted">No adjustments recorded.</p>}</section>
      {selectedStatus === "DRAFT" && <form className="admin-form" onSubmit={(event)=>void addAdjustment(event)}><h3>Record an adjustment</h3><div className="admin-form-row"><label>Type<select value={adjustmentDraft.type} onChange={(event)=>setAdjustmentDraft({...adjustmentDraft,type:event.target.value})}>{["BONUS","INCENTIVE","ADJUSTMENT","DEDUCTION","REVERSAL","CORRECTION"].map((type)=><option key={type}>{type}</option>)}</select></label><label>Amount (₹)<input type="number" step="0.01" required value={adjustmentDraft.amount} onChange={(event)=>setAdjustmentDraft({...adjustmentDraft,amount:event.target.value})}/></label><label>Reason<input required maxLength={500} value={adjustmentDraft.reason} onChange={(event)=>setAdjustmentDraft({...adjustmentDraft,reason:event.target.value})}/></label><label>Supporting notes<input value={adjustmentDraft.notes} onChange={(event)=>setAdjustmentDraft({...adjustmentDraft,notes:event.target.value})}/></label></div><div className="admin-form-actions"><button className="admin-button secondary" disabled={busy}>Add adjustment to draft</button></div></form>}
      <div className="admin-form-actions"><button className="admin-button secondary" onClick={() => void adminDownload(`/api/v1/admin/healer-payouts/${String(selected.id)}/statement?format=PDF`, `healer-payout-${String(selected.payoutRef)}.pdf`)}>Download PDF</button><button className="admin-button secondary" onClick={() => void adminDownload(`/api/v1/admin/healer-payouts/${String(selected.id)}/statement?format=XLSX`, `healer-payout-${String(selected.payoutRef)}.xlsx`)}>Download Excel</button>{selectedStatus === "DRAFT" && <button className="admin-button secondary" disabled={busy} onClick={() => void transition("PENDING_APPROVAL")}>Submit for Review</button>}{selectedStatus === "PENDING_APPROVAL" && <><button className="admin-button secondary" disabled={busy} onClick={() => void transition("DRAFT")}>Return for Correction</button><button className="admin-button secondary" disabled={busy} onClick={() => void transition("ON_HOLD")}>Place on hold</button><button className="admin-button secondary" disabled={busy} onClick={() => void transition("REJECTED")}>Reject</button><button className="admin-button primary" disabled={busy} onClick={() => void transition("APPROVED")}>Approve &amp; Lock</button></>}{selectedStatus === "ON_HOLD" && <button className="admin-button primary" disabled={busy} onClick={() => void transition("APPROVED")}>Resume and approve</button>}{selectedStatus === "APPROVED" && <button className="admin-button secondary" disabled={busy} onClick={() => void transition("PROCESSING")}>Mark processing</button>}{["APPROVED", "PROCESSING"].includes(selectedStatus) && <><input aria-label="Payment reference" required placeholder="Payment reference" value={paymentReference} onChange={(event) => setPaymentReference(event.target.value)}/><button className="admin-button primary" disabled={busy || !paymentReference.trim()} onClick={() => void transition("PAID")}>Record payment</button></>}</div>
    </Panel>}
  </div>;
}

type FreeTrialAnalyticsSummary = {
  total: number; pending: number; confirmed: number; rescheduled: number; completed: number;
  cancelled: number; rejected: number; noShow: number; converted: number;
};

function FreeTrialAnalytics({ bookings }: { bookings: CustomerProfileDetail["bookings"] }) {
  const [summary, setSummary] = useState<FreeTrialAnalyticsSummary | null>(null);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    adminRequest<FreeTrialAnalyticsSummary>("/admin/free-trials/analytics")
      .then((value) => { if (active) { setSummary(value); setError(""); } })
      .catch((cause) => { if (active) setError(cause instanceof Error ? cause.message : "Free trial analytics could not be loaded."); });
    return () => { active = false; };
  }, [bookings]);
  if (error) return <p className="admin-error" role="alert">{error}</p>;
  if (!summary) return <p className="admin-muted">Loading free trial analytics…</p>;
  const conversionRate = summary.total ? Math.round((summary.converted / summary.total) * 100) : 0;
  return <section className="premium-session-summary" aria-label="Free trial analytics">
    {[
      ["Total free trials", summary.total],
      ["Pending", summary.pending],
      ["Confirmed / rescheduled", summary.confirmed + summary.rescheduled],
      ["Completed", summary.completed],
      ["Cancelled", summary.cancelled],
      ["No-show", summary.noShow],
      ["Rejected", summary.rejected],
      ["Converted to paid", `${summary.converted} · ${conversionRate}%`],
    ].map(([label, value]) => <article className="premium-session-card neutral" key={String(label)}>
      <span>{label}</span><strong>{value}</strong>
    </article>)}
  </section>;
}

function FreeTrialBookingWorkflow({
  detail,
  healers,
  onClose,
  onRefresh,
  onStartCase,
}: {
  detail: CustomerProfileDetail;
  healers: AdminHealer[];
  onClose: () => void;
  onRefresh: () => Promise<void>;
  onStartCase: () => void;
}) {
  const [step, setStep] = useState<"form" | "review" | "success">("form");
  const [caseId, setCaseId] = useState("");
  const [date, setDate] = useState("");
  const [format, setFormat] = useState<"DISTANCE" | "IN_PERSON">("DISTANCE");
  const [language, setLanguage] = useState(detail.profile.preferredLanguage || "English");
  const [healerId, setHealerId] = useState("");
  const [concern, setConcern] = useState("");
  const [instructions, setInstructions] = useState("");
  const [overrideReason, setOverrideReason] = useState("");
  const [duration, setDuration] = useState<number | null>(null);
  const [eligibilityUsed, setEligibilityUsed] = useState(false);
  const [eligibilityLoaded, setEligibilityLoaded] = useState(false);
  const [availability, setAvailability] = useState<AvailableDate[]>([]);
  const [selectedSlot, setSelectedSlot] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [confirmation, setConfirmation] = useState<Record<string, unknown> | null>(null);
  const activeCases = detail.cases.filter((item) => !["COMPLETED", "CANCELLED", "ARCHIVED"].includes(item.status));
  const selectedCase = activeCases.find((item) => item.id === caseId);
  const availableHealers = healers.filter((item) => item.active
    && (item.sessionFormat === "BOTH" || item.sessionFormat === format));
  const slotOptions = (!date || duration === null ? [] : availability)
    .filter((row) => !healerId || row.healerId === healerId)
    .filter((row) => availableHealers.some((item) => item.id === row.healerId))
    .flatMap((row) => row.slots.map((slot) => ({
      value: `${row.healerId}|${slot.time}`,
      healerId: row.healerId,
      time: slot.time,
      healerName: availableHealers.find((item) => item.id === row.healerId)?.displayName || "Available healer",
    })));
  const selected = slotOptions.find((item) => item.value === selectedSlot);

  useEffect(() => {
    let active = true;
    Promise.all([
      adminRequest<{ durationMinutes: number }>("/admin/free-trials/settings"),
      adminRequest<boolean>(`/admin/free-trials/eligibility?customerId=${detail.profile.id}`),
    ]).then(([settings, used]) => {
      if (!active) return;
      setDuration(settings.durationMinutes);
      setEligibilityUsed(used);
      setEligibilityLoaded(true);
    }).catch((cause) => {
      if (active) setError(cause instanceof Error ? cause.message : "Trial eligibility and settings could not be loaded.");
    });
    return () => { active = false; };
  }, [detail.profile.id]);

  useEffect(() => {
    if (!date || duration === null) {
      return;
    }
    let active = true;
    const healerFilter = healerId ? `&healerId=${encodeURIComponent(healerId)}` : "";
    adminRequest<AvailableDate[]>(`/admin/free-trials/availability?from=${date}&to=${date}${healerFilter}`)
      .then((rows) => { if (active) setAvailability(rows); })
      .catch((cause) => { if (active) setError(cause instanceof Error ? cause.message : "Availability could not be loaded."); });
    return () => { active = false; };
  }, [date, duration, healerId]);

  function reviewBooking() {
    setError("");
    if (!selectedCase) {
      setError("Select an existing healing case before booking.");
      return;
    }
    if (!date || !selected) {
      setError("Choose a date and a genuinely available trial slot.");
      return;
    }
    if (!language.trim() || !concern.trim()) {
      setError("Enter the customer's preferred language and primary wellness concern.");
      return;
    }
    if (!eligibilityLoaded || (eligibilityUsed && !overrideReason.trim())) {
      setError("A previous trial requires an Admin override reason before booking.");
      return;
    }
    setStep("review");
  }

  async function createBooking() {
    if (!selected || !selectedCase) return;
    setBusy(true);
    setError("");
    try {
      const result = await adminRequest<Record<string, unknown>>("/admin/free-trials", {
        method: "POST",
        headers: { "Idempotency-Key": crypto.randomUUID() },
        body: JSON.stringify({
          customerId: detail.profile.id,
          caseId: selectedCase.id,
          scheduledStartAt: dateTimeLocalToIndiaIso(`${date}T${selected.time}`),
          sessionFormat: format,
          healerId: selected.healerId,
          language,
          primaryConcern: concern,
          specialInstructions: instructions,
          overrideReason,
        }),
      });
      setConfirmation(result);
      setStep("success");
      await onRefresh();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The free trial booking could not be created.");
      setStep("form");
    } finally {
      setBusy(false);
    }
  }

  return <div className="admin-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="trial-title">
    <section className="admin-modal wide booking-workflow-modal">
      <header><div><h2 id="trial-title">{step === "success" ? "Free trial confirmed" : "Free Trial Booking"}</h2><small>Customer Profile · Bookings</small></div>
        <button type="button" className="admin-icon-button" onClick={onClose} aria-label="Close"><X size={17}/></button></header>
      <div className="admin-modal-content">
        {error && <p className="admin-error" role="alert">{error}</p>}
        {step === "form" && <>
          <div className="booking-customer-card">
            <span className="person-avatar large-person-avatar">{detail.profile.fullName.split(" ").map((part) => part[0]).join("").slice(0, 2).toUpperCase()}</span>
            <div><small>Customer</small><strong>{detail.profile.fullName}</strong><span className="mono">Customer ID: {detail.profile.id}</span></div>
            <a className="admin-button secondary tiny" href="/register" target="_blank" rel="noopener noreferrer">Register new customer</a>
          </div>
          <p className="admin-muted">Free trials cost ₹0, use the configured {duration ?? "—"}-minute duration, and do not count toward the regular 18-session limit.</p>
          {eligibilityUsed && <div className="booking-assignment-override">
            <p className="admin-error">This customer has a previous free trial booking or session. An Admin override requires a reason.</p>
            <label>Mandatory override reason<textarea required maxLength={500} value={overrideReason} onChange={(event) => setOverrideReason(event.target.value)}/></label>
          </div>}
          <div className="admin-form-row">
            <label>Healing case<select required value={caseId} onChange={(event) => {
              const next = activeCases.find((item) => item.id === event.target.value);
              setCaseId(event.target.value);
              setConcern(next?.primaryAilment || "");
            }}><option value="">Select an existing case</option>{activeCases.map((item) => <option key={item.id} value={item.id}>{item.caseRef} · {item.title || item.primaryAilment || "Healing case"} ({item.status})</option>)}</select></label>
            <label>Session format<select value={format} onChange={(event) => { setFormat(event.target.value as "DISTANCE" | "IN_PERSON"); setHealerId(""); setSelectedSlot(""); }}><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-Person</option></select></label>
          </div>
          {!activeCases.length && <div className="booking-slot-section"><p className="admin-muted">Create a healing case before booking this trial.</p><button className="admin-button secondary" type="button" onClick={onStartCase}>Create healing case</button></div>}
          {selectedCase && <div className="booking-case-summary"><span><small>Healing Case ID</small><strong className="mono">{selectedCase.id}</strong></span><span><small>Case name</small><strong>{selectedCase.title || selectedCase.caseRef}</strong></span></div>}
          <div className="admin-form-row">
            <label>Preferred date<input type="date" min={todayInIndia()} required value={date} onChange={(event) => { setDate(event.target.value); setAvailability([]); setSelectedSlot(""); }}/></label>
            <label>Available time slot<select required value={selectedSlot} onChange={(event) => setSelectedSlot(event.target.value)}><option value="">Select an available slot</option>{slotOptions.map((item) => <option key={item.value} value={item.value}>{item.time} · {item.healerName}</option>)}</select></label>
          </div>
          <div className="admin-form-row">
            <label>Preferred language<select value={language} onChange={(event) => setLanguage(event.target.value)}><option>English</option><option>Tamil</option><option>Hindi</option><option>Others</option></select></label>
            <label>Assigned healer (optional)<select value={healerId} onChange={(event) => { setHealerId(event.target.value); setSelectedSlot(""); }}><option value="">Any available healer</option>{availableHealers.map((item) => <option key={item.id} value={item.id}>{item.displayName}</option>)}</select></label>
          </div>
          <label>Customer&apos;s primary wellness concern *<textarea required rows={2} maxLength={2000} value={concern} onChange={(event) => setConcern(event.target.value)}/></label>
          <label>Special instructions<textarea rows={2} maxLength={4000} value={instructions} onChange={(event) => setInstructions(event.target.value)}/></label>
          {date && duration !== null && !slotOptions.length && <p className="admin-muted">No genuinely available slots match this date, session format, healer and trial duration.</p>}
          <div className="booking-workflow-actions"><button type="button" className="admin-button secondary" onClick={onClose}>Cancel</button>
            <button type="button" className="admin-button primary" disabled={!selected || !selectedCase || duration === null || !eligibilityLoaded} onClick={reviewBooking}>Review free trial</button></div>
        </>}
        {step === "review" && selectedCase && selected && <div className="booking-confirmation">
          <div className="booking-confirmation-heading"><Check size={18}/><div><h3>Review free trial details</h3><p>Confirm the appointment before creating the booking.</p></div></div>
          <div className="booking-review-grid">
            <div><small>Customer details</small><strong>{detail.profile.fullName}</strong><span>Customer ID: {detail.profile.id}</span></div>
            <div><small>Healing case details</small><strong>{selectedCase.title || selectedCase.caseRef}</strong><span>Case ID: {selectedCase.id}</span></div>
            <div><small>Free trial date and time</small><strong>{formatDateTimeInIndia(dateTimeLocalToIndiaIso(`${date}T${selected.time}`))}</strong><span>Asia/Kolkata</span></div>
            <div><small>Session format / duration</small><strong>{format === "DISTANCE" ? "Distance" : "In-Person"}</strong><span>{duration} minutes</span></div>
            <div><small>Healer</small><strong>{selected.healerName}</strong></div>
            <div><small>Preferred language</small><strong>{language}</strong></div>
            <div><small>Primary wellness concern</small><strong>{concern}</strong></div>
            <div><small>Booking type / total amount</small><strong>FREE_TRIAL · ₹0</strong><span>Amount payable: ₹0</span></div>
          </div>
          <div className="booking-workflow-actions"><button type="button" className="admin-button secondary" disabled={busy} onClick={() => setStep("form")}>Back</button>
            <button type="button" className="admin-button secondary" disabled={busy} onClick={onClose}>Cancel</button>
            <button type="button" className="admin-button primary" disabled={busy} onClick={() => void createBooking()}>{busy ? "Booking…" : "Confirm Free Trial Booking"}</button></div>
        </div>}
        {step === "success" && confirmation && <div className="booking-success">
          <div className="booking-success-icon"><Check size={28}/></div><h3>Free trial booking confirmed</h3>
          <p>The customer will receive notifications according to their consent and the configured notification settings.</p>
          <div className="booking-success-grid">
            <div><small>Booking Reference</small><strong className="mono">{String(confirmation.bookingReference)}</strong></div>
            <div><small>Booking type / amount</small><strong>FREE_TRIAL · ₹0</strong></div>
            <div><small>Status</small><strong>{String(confirmation.status)}</strong></div>
            <div><small>Appointment</small><strong>{formatDateTimeInIndia(String(confirmation.scheduledStartAt))}</strong></div>
            <div><small>Duration</small><strong>{String(confirmation.durationMinutes)} minutes</strong></div>
            <div><small>Healer</small><strong>{healers.find((item) => item.id === confirmation.healerId)?.displayName || "Assigned"}</strong></div>
          </div>
          <button type="button" className="admin-button primary" onClick={onClose}>Done</button>
        </div>}
      </div>
    </section>
  </div>;
}
type SessionReportDetail = SessionReportRow & {
  report_id: string | null; phone_e164: string; guest_email: string | null; objectives: string | null;
  healer_observations: string | null; activities_performed: string | null; customer_feedback: string | null;
  outcome: string | null; follow_up_recommendations: string | null; next_session_at: string | null;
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

function SessionReports({ healers }: { healers: AdminHealer[] }) {
  const [items, setItems] = useState<SessionReportRow[]>([]);
  const [selected, setSelected] = useState<SessionReportDetail | null>(null);
  const [filters, setFilters] = useState({ search: "", status: "", format: "", from: "", to: "", customerId: "", episodeId: "", healerId: "", sessionNumber: "" });
  const [reportType, setReportType] = useState("SESSION_HISTORY");
  const [draft, setDraft] = useState({ objectives: "", healerObservations: "", activitiesPerformed: "", customerFeedback: "", outcome: "", followUpRecommendations: "", nextSessionAt: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const lifecycleStatus = selected?.lifecycle?.status || selected?.lifecycle_status
    || (selected?.approval_status === "APPROVED" ? "LOCKED"
      : ["PENDING_REVIEW", "UNDER_REVIEW"].includes(selected?.approval_status || "")
        ? "SUBMITTED" : "DRAFT");

  const load = useCallback(async () => {
    setBusy(true);
    setError("");
    try {
      const query = new URLSearchParams();
      Object.entries(filters).forEach(([key, value]) => { if (value) query.set(key, value); });
      const result = await adminRequest<SessionReportRow[]>(`/admin/session-reports?${query.toString()}`);
      setItems(result);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Session reports could not be loaded.");
    } finally { setBusy(false); }
  }, [filters]);

  // Loading a selected customer's ledger is intentionally effect-driven.
  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => { void load(); }, [load]);

  async function open(sessionId: string) {
    setError("");
    try {
      const row = await adminRequest<SessionReportDetail>(`/admin/session-reports/${sessionId}`);
      setSelected(row);
      setDraft({
        objectives: row.objectives || "", healerObservations: row.healer_observations || "",
        activitiesPerformed: row.activities_performed || "", customerFeedback: row.customer_feedback || "",
        outcome: row.outcome || "", followUpRecommendations: row.follow_up_recommendations || "",
        nextSessionAt: row.next_session_at ? dateTimeInputInIndia(row.next_session_at) : "",
      });
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The report could not be opened."); }
  }

  async function saveDraft() {
    if (!selected) return;
    setBusy(true);
    setError("");
    try {
      const updated = await adminRequest<SessionReportDetail>(`/admin/session-reports/${selected.session_id}`, {
        method: "PUT", body: JSON.stringify({ ...draft, nextSessionAt: draft.nextSessionAt ? dateTimeLocalToIndiaIso(draft.nextSessionAt) : null }),
      });
      setSelected(updated);
      await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The report draft could not be saved."); }
    finally { setBusy(false); }
  }

  async function submitForReview() {
    if (!selected || !window.confirm("Submit this report for review? Editing will be disabled while it is under review.")) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest<SessionReportDetail>(`/admin/session-reports/${selected.session_id}`, {
        method: "PUT", body: JSON.stringify({ ...draft, nextSessionAt: draft.nextSessionAt ? dateTimeLocalToIndiaIso(draft.nextSessionAt) : null }),
      });
      const updated = await adminRequest<SessionReportDetail>(`/admin/session-reports/${selected.session_id}/submit`, { method: "POST" });
      setSelected(updated);
      await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The report could not be submitted for review."); }
    finally { setBusy(false); }
  }

  async function exportReport(format: "EXCEL" | "PDF", sessionId?: string) {
    setError("");
    try {
      const query = new URLSearchParams();
      Object.entries(filters).forEach(([key, value]) => { if (value) query.set(key, value); });
      query.set("format", format);
      query.set("reportType", sessionId ? "SESSION" : reportType);
      if (sessionId) query.set("sessionId", sessionId);
      const suffix = format === "EXCEL" ? "xlsx" : "pdf";
      await adminDownload(`/admin/session-reports/export?${query.toString()}`, `auralife-session-report.${suffix}`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The session report could not be exported.");
    }
  }

  const dateInIndia = (value: string | null) => value
    ? new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(value))
    : "";
  const today = todayInIndia();
  const todayUtc = new Date(`${today}T00:00:00Z`);
  const tomorrowUtc = new Date(todayUtc);
  tomorrowUtc.setUTCDate(tomorrowUtc.getUTCDate() + 1);
  const tomorrow = tomorrowUtc.toISOString().slice(0, 10);
  const dayOffset = (todayUtc.getUTCDay() + 6) % 7;
  const weekStart = new Date(todayUtc);
  weekStart.setUTCDate(weekStart.getUTCDate() - dayOffset);
  const weekEnd = new Date(weekStart);
  weekEnd.setUTCDate(weekEnd.getUTCDate() + 7);
  const weekStartDate = weekStart.toISOString().slice(0, 10);
  const weekEndDate = weekEnd.toISOString().slice(0, 10);
  const sessionIsInDateRange = (row: SessionReportRow, start: string, end: string) => {
    const date = dateInIndia(row.scheduled_start_at);
    return date >= start && date < end;
  };
  const metrics: Array<[string, number]> = [
    ["Total sessions", items.length],
    ["Completed", items.filter((row) => row.session_status === "COMPLETED").length],
    ["Pending", items.filter((row) => ["SCHEDULED", "IN_PROGRESS"].includes(row.session_status)).length],
    ["Cancelled", items.filter((row) => row.session_status === "CANCELLED").length],
    ["Missed", items.filter((row) => row.session_status === "MISSED").length],
    ["Rescheduled", items.filter((row) => row.session_status === "RESCHEDULED").length],
    ["Today", items.filter((row) => sessionIsInDateRange(row, today, tomorrow)).length],
    ["This week", items.filter((row) => sessionIsInDateRange(row, weekStartDate, weekEndDate)).length],
    ["This month", items.filter((row) => dateInIndia(row.scheduled_start_at).startsWith(today.slice(0, 7))).length],
  ];

  function printReport() {
    const printClass = selected ? "print-session-report" : "print-session-register";
    document.body.classList.add(printClass);
    const cleanup = () => document.body.classList.remove("print-session-report", "print-session-register");
    window.addEventListener("afterprint", cleanup, { once: true });
    window.print();
    window.setTimeout(cleanup, 1000);
  }

  return <div className="admin-report-stack">
    <Panel title="Session report overview"><div className="admin-stat-grid">
      {metrics.map(([label, value]) => <article className="admin-stat-card" key={label}><div className="stat-top"><span>{label}</span></div><strong className="stat-value">{value}</strong></article>)}
    </div></Panel>
    <Panel title="Search and filter sessions"><div className="admin-form-row">
      <label>Customer, ID or case<input value={filters.search} onChange={(event) => setFilters({ ...filters, search: event.target.value })} placeholder="Name, customer ID or case ID"/></label>
      <label>Customer ID<input value={filters.customerId} onChange={(event) => setFilters({ ...filters, customerId: event.target.value })} placeholder="Customer UUID"/></label>
      <label>Case / Episode ID<input value={filters.episodeId} onChange={(event) => setFilters({ ...filters, episodeId: event.target.value })} placeholder="Episode UUID"/></label>
      <label>Healer<select value={filters.healerId} onChange={(event) => setFilters({ ...filters, healerId: event.target.value })}><option value="">All healers</option>{healers.map((h) => <option key={h.id} value={h.id}>{h.displayName}</option>)}</select></label>
      <label>Status<select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}><option value="">All statuses</option>{["SCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "CANCELLED", "RESCHEDULED"].map((s) => <option key={s}>{s}</option>)}</select></label>
      <label>Format<select value={filters.format} onChange={(event) => setFilters({ ...filters, format: event.target.value })}><option value="">All formats</option><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-Person</option><option value="ONLINE">Online</option></select></label>
      <label>From<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })}/></label>
      <label>To<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })}/></label>
      <label>Session number<input type="number" min="1" value={filters.sessionNumber} onChange={(event) => setFilters({ ...filters, sessionNumber: event.target.value })}/></label>
    </div><div className="admin-form-actions">
      <button className="admin-button secondary" onClick={() => void load()}>Apply filters</button>
      <label>Report type<select value={reportType} onChange={(event) => setReportType(event.target.value)}><option value="SESSION_HISTORY">Session history</option><option value="CUSTOMER_HISTORY">Customer-wise history</option><option value="HEALER_SESSIONS">Healer-wise sessions</option><option value="DATE_SUMMARY">Date-wise summary</option></select></label>
      <button className="admin-button secondary" onClick={() => void exportReport("EXCEL")}>Export Excel</button>
      <button className="admin-button secondary" onClick={() => void exportReport("PDF")}>Export PDF</button>
      <button className="admin-button secondary" onClick={printReport}>{selected ? "Print report" : "Print register"}</button>
    </div></Panel>
    {error && <p className="admin-error" role="alert">{error}</p>}
    <Panel title="Session register"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>Session ID / No.</th><th>Customer / ID</th><th>Case / Episode</th><th>Assigned healer</th><th>Session date &amp; time</th><th>Format</th><th>Status</th><th>Completion date</th><th>Report status</th><th>Actions</th></tr></thead><tbody>
      {items.map((row) => <tr key={row.session_id}><td><strong>{row.session_id.slice(0, 8).toUpperCase()}</strong><small>{row.session_number} of {row.case_session_count}</small></td><td>{row.customer_name}<small>{row.customer_id}</small></td><td>{row.case_ref || "—"}<small>{row.case_episode_id || "No episode ID"}</small></td><td>{row.healer_name || "Unassigned"}</td><td>{row.scheduled_start_at ? displayDate(row.scheduled_start_at) : "—"}</td><td>{row.session_format === "IN_PERSON" ? "In-Person" : row.session_format === "DISTANCE" ? "Distance" : row.session_format === "ONLINE" ? "Online" : row.session_format}</td><td><span className={`admin-pill ${statusTone(row.session_status)}`}>{row.session_status.replaceAll("_", " ")}</span></td><td>{row.completion_date ? displayDate(row.completion_date) : "—"}</td><td><span className={`admin-pill ${statusTone(row.lifecycle_status || row.approval_status || "DRAFT")}`}>{(row.lifecycle_status || row.approval_status || "DRAFT").replaceAll("_", " ")}</span></td><td><button className="admin-button secondary tiny" onClick={() => void open(row.session_id)}>View report</button></td></tr>)}
      {!items.length && <tr><td colSpan={10} className="admin-empty">{busy ? "Loading sessions…" : "No sessions match these filters."}</td></tr>}
    </tbody></table></div></Panel>
    {selected && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null); }}><section className="admin-modal admin-report-modal" role="dialog" aria-modal="true" aria-labelledby="session-report-title"><header><div><h2 id="session-report-title">Session report</h2><small>{selected.customer_name} · {selected.case_ref || "No case reference"} · {selected.healer_name || "Unassigned healer"}</small><span className={`admin-pill ${statusTone(lifecycleStatus)}`}>{lifecycleStatus}</span></div><button className="admin-icon-btn" onClick={() => setSelected(null)} aria-label="Close"><X size={18}/></button></header>
      <div className="info-grid"><div className="info-field"><small>Customer</small><strong>{selected.customer_name}</strong></div><div className="info-field"><small>Customer ID</small><strong>{selected.customer_id}</strong></div><div className="info-field"><small>Contact</small><strong>{selected.phone_e164 || selected.guest_email || "—"}</strong></div><div className="info-field"><small>Case / Episode</small><strong>{selected.case_title || selected.case_ref || "—"}</strong></div><div className="info-field"><small>Case / Episode ID</small><strong>{selected.case_episode_id || "—"}</strong></div><div className="info-field"><small>Booking</small><strong>{selected.booking_reference}</strong></div><div className="info-field"><small>Session number</small><strong>{selected.session_number} of {selected.case_session_count}</strong></div><div className="info-field"><small>Assigned healer</small><strong>{selected.healer_name || "Unassigned"}</strong></div><div className="info-field"><small>Format / status</small><strong>{selected.session_format} · {selected.session_status}</strong></div><div className="info-field"><small>Scheduled</small><strong>{selected.scheduled_start_at ? displayDate(selected.scheduled_start_at) : "—"}</strong></div><div className="info-field"><small>Completed</small><strong>{selected.completion_date ? displayDate(selected.completion_date) : "—"}</strong></div><div className="info-field"><small>Report submitted</small><strong>{selected.submitted_at ? displayDate(selected.submitted_at) : "Not submitted"}</strong></div><div className="info-field"><small>Lifecycle status</small><strong>{lifecycleStatus}</strong></div><div className="info-field"><small>Approval version</small><strong>{selected.approval_version ?? "—"}</strong></div></div>
      <form className="admin-form" onSubmit={(event) => { event.preventDefault(); void saveDraft(); }}><fieldset disabled={busy || lifecycleStatus !== "DRAFT"} style={{ border: 0, padding: 0, margin: 0, display: "grid", gap: "inherit" }}><label>Session objectives<textarea rows={2} value={draft.objectives} onChange={(event) => setDraft({ ...draft, objectives: event.target.value })}/></label><label>Healer observations<textarea rows={3} value={draft.healerObservations} onChange={(event) => setDraft({ ...draft, healerObservations: event.target.value })}/></label><label>Healing activities performed<textarea rows={3} value={draft.activitiesPerformed} onChange={(event) => setDraft({ ...draft, activitiesPerformed: event.target.value })}/></label><label>Customer feedback<textarea rows={2} value={draft.customerFeedback} onChange={(event) => setDraft({ ...draft, customerFeedback: event.target.value })}/></label><label>Session outcome<textarea rows={2} value={draft.outcome} onChange={(event) => setDraft({ ...draft, outcome: event.target.value })}/></label><label>Follow-up recommendations<textarea rows={2} value={draft.followUpRecommendations} onChange={(event) => setDraft({ ...draft, followUpRecommendations: event.target.value })}/></label><label>Next session date and time ({APP_TIME_ZONE_LABEL})<input type="datetime-local" value={draft.nextSessionAt} onChange={(event) => setDraft({ ...draft, nextSessionAt: event.target.value })}/></label></fieldset><div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={printReport}>Print report</button><button type="button" className="admin-button secondary" onClick={() => void exportReport("PDF", selected.session_id)}>Download PDF</button><button type="button" className="admin-button secondary" onClick={() => void exportReport("EXCEL", selected.session_id)}>Download Excel</button>{lifecycleStatus !== "LOCKED" && <><button className="admin-button secondary" disabled={busy || lifecycleStatus !== "DRAFT"} type="submit">Save as Draft</button><button className="admin-button primary" disabled={busy || lifecycleStatus !== "DRAFT"} type="button" onClick={() => void submitForReview()}>Submit for Review</button></>}</div></form>
      {selected.lifecycle && <section className="admin-panel"><h3>Lifecycle history</h3><div className="admin-resource-list">{selected.lifecycle.history.map((event) => <article className="admin-list-row" key={event.id}><strong>{event.oldStatus || "Created"} → {event.newStatus}</strong><small>{event.actor} · {displayDate(event.timestamp)}</small>{event.reason && <p>Reason: {event.reason}</p>}{event.comments && <p>{event.comments}</p>}</article>)}</div><div className="info-grid">{[["Created by", selected.lifecycle.createdByEmail], ["Created date", selected.lifecycle.createdAt], ["Submitted by", selected.lifecycle.submittedByEmail], ["Submitted date", selected.lifecycle.submittedAt], ["Reviewed by", selected.lifecycle.reviewedByEmail], ["Review date", selected.lifecycle.reviewedAt], ["Locked by", selected.lifecycle.lockedByEmail], ["Locked date", selected.lifecycle.lockedAt], ["Return reason", selected.lifecycle.returnReason], ["Approval comments", selected.lifecycle.approvalComments]].map(([label, value]) => <div className="info-field" key={String(label)}><small>{label}</small><strong>{value ? String(label).endsWith("date") ? displayDate(String(value)) : String(value) : "—"}</strong></div>)}</div><h4>Saved record versions</h4>{selected.lifecycle.versions.map((version) => <details className="admin-list-row" key={version.version}><summary>v{version.version} · {version.actor} · {displayDate(version.capturedAt)}</summary>{version.reason && <p>{version.reason}</p>}<pre>{JSON.stringify(version.payload, null, 2)}</pre></details>)}</section>}
    </section></div>}
  </div>;
}

function Sessions({ items, mutate }: { items: AdminSession[]; mutate: (path: string, method: string, body?: unknown, success?: string) => Promise<boolean> }) {
  type EntryFields = {
    conditionBefore:string; feedbackDuring:string; techniquesPerformed:string; areasAddressed:string;
    observationsDuring:string; conditionAfter:string; healerNotes:string;
    nextSessionRecommendations:string; followUpRequired:boolean;
  };
  const emptyEntry:EntryFields={conditionBefore:"",feedbackDuring:"",techniquesPerformed:"",areasAddressed:"",
    observationsDuring:"",conditionAfter:"",healerNotes:"",nextSessionRecommendations:"",followUpRequired:false};
  const [selectedId,setSelectedId]=useState("");
  const [selectedStatus,setSelectedStatus]=useState("");
  const [entry,setEntry]=useState<EntryFields>(emptyEntry);
  const [reason,setReason]=useState("");
  const [entryBusy,setEntryBusy]=useState(false);
  const [entryError,setEntryError]=useState("");
  async function review(sessionId:string) {
    setEntryBusy(true);setEntryError("");
    try {
      const result=await adminRequest<{entry?:Partial<EntryFields>;status:string}>(
        `/admin/sessions/${sessionId}/entry`);
      setSelectedId(sessionId);setSelectedStatus(result.status);setEntry({...emptyEntry,...result.entry});setReason("");
    } catch(error) {
      setEntryError(error instanceof Error?error.message:"Session documentation could not be loaded.");
    } finally {setEntryBusy(false);}
  }
  async function correct() {
    if(!selectedId||!reason.trim()) {setEntryError("Provide a correction reason to continue.");return;}
    setEntryBusy(true);setEntryError("");
    const saved=await mutate(`/admin/sessions/${selectedId}/entry`,"PUT",{...entry,reason},"Session documentation corrected and audited.");
    setEntryBusy(false);if(saved){setSelectedId("");setSelectedStatus("");}
  }
  async function reopen() {
    if(!selectedId||!reason.trim()) {setEntryError("Provide a reason before reopening this session.");return;}
    if(!window.confirm("Reopen this completed session? Its completed count will be removed until it is completed again."))return;
    setEntryBusy(true);setEntryError("");
    const saved=await mutate(`/admin/sessions/${selectedId}/reopen`,"POST",{reason},"Session reopened and audited.");
    setEntryBusy(false);if(saved){setSelectedId("");setSelectedStatus("");}
  }
  return <Panel title="Wellness session records">
    <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PROGRAM</th><th>STATUS</th><th>STARTED</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.customerName}</td><td>{item.programSlug}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status.replaceAll("_", " ")}</span></td><td>{item.actualStartAt ? displayDate(item.actualStartAt) : "—"}</td><td><div className="admin-actions">{item.status === "SCHEDULED" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "IN_PROGRESS" }, "Session started.")}>Start</button>}{item.status === "IN_PROGRESS" && <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/sessions/${item.id}/status`, "PATCH", { status: "COMPLETED" }, "Session completed.")}>Complete</button>}<button className="admin-button tiny secondary" disabled={entryBusy} onClick={()=>void review(item.id)}>Review entry</button></div></td></tr>)}</tbody></table></div>
    {items.length === 0 && <p className="admin-muted">No sessions exist. A session is created only after an appointment is approved.</p>}
    {entryError&&<p className="admin-error" role="alert">{entryError}</p>}
    {selectedId&&<section className="admin-panel session-entry-review"><div className="admin-section-heading"><div><h3>Session documentation review</h3><p className="admin-muted">Completed session content is encrypted. Corrections and reopening require a reason and are audited.</p></div><button className="admin-button secondary tiny" onClick={()=>{setSelectedId("");setSelectedStatus("");}}>Close</button></div>
      {selectedStatus==="COMPLETED"?<><div className="session-entry-review-grid">{([
        ["conditionBefore","Client's condition before session"],["feedbackDuring","Client's feedback during session"],
        ["techniquesPerformed","Healing techniques performed"],["areasAddressed","Areas addressed"],
        ["observationsDuring","Observations during healing"],["conditionAfter","Client's condition after session"],
        ["healerNotes","Healer's notes"],["nextSessionRecommendations","Recommendations for next session"],
      ] as const).map(([field,label])=><label key={field}>{label}<textarea rows={3} value={entry[field]} onChange={(event)=>setEntry({...entry,[field]:event.target.value})}/></label>)}
      <label className="session-entry-review-checkbox"><input type="checkbox" checked={entry.followUpRequired} onChange={(event)=>setEntry({...entry,followUpRequired:event.target.checked})}/> Follow-up required</label>
      <label>Reason for correction or reopening<textarea required rows={2} maxLength={1000} value={reason} onChange={(event)=>setReason(event.target.value)}/></label></div>
      <div className="session-entry-review-actions"><button className="admin-button primary" disabled={entryBusy||!reason.trim()} onClick={()=>void correct()}>{entryBusy?"Saving…":"Save correction"}</button><button className="admin-button secondary" disabled={entryBusy||!reason.trim()} onClick={()=>void reopen()}>Reopen completed session</button></div></>:<p className="admin-muted">Only completed sessions can be corrected or reopened. Current status: {selectedStatus.replaceAll("_"," ")}.</p>}
    </section>}
    <p className="wellness-note"><ShieldCheck size={15}/> Session status is administrative workflow data, not a medical assessment. Only authorized administrators can view or correct practitioner notes.</p>
  </Panel>;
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
  return <Panel title="Admin and account access"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>EMAIL</th><th>ROLES</th><th>STATUS</th><th>CREATED</th><th>ACTIONS</th></tr></thead><tbody>{items.map((item) => <tr key={item.id}><td>{item.email}</td><td>{item.roles.join(", ")}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td><td>{displayDate(item.createdAt)}</td><td><div className="row-actions">{item.status === "ACTIVE" ? <button className="admin-button tiny danger" onClick={() => void mutate(`/admin/users/${item.id}/status`, "PATCH", { status: "SUSPENDED" }, "Account suspended.")}>Suspend</button> : <button className="admin-button tiny primary" onClick={() => void mutate(`/admin/users/${item.id}/status`, "PATCH", { status: "ACTIVE" }, "Account activated.")}>Activate</button>}<button className="admin-button tiny secondary" onClick={() => {const enabled=!item.roles.includes("LEAD_PRACTITIONER");if(window.confirm(`${enabled?"Grant":"Remove"} Lead Practitioner access for ${item.email}?`))void mutate(`/admin/users/${item.id}/lead-practitioner`,"PATCH",{enabled},`Lead Practitioner access ${enabled?"granted":"removed"}.`);}}>{item.roles.includes("LEAD_PRACTITIONER")?"Remove Lead access":"Grant Lead access"}</button></div></td></tr>)}</tbody></table></div>{items.length === 0 && <p className="admin-muted">No user accounts.</p>}<p className="wellness-note"><ShieldCheck size={15}/> Lead Practitioner access is operational only and does not grant Admin financial reports or settings.</p></Panel>;
}

type AuditEvent = {
  id: string;
  actorName: string | null;
  actorEmail: string | null;
  actorRole: string | null;
  action: string;
  actionType: string;
  description: string;
  module: string;
  recordId: string | null;
  customerId: string | null;
  caseEpisodeId: string | null;
  sessionId: string | null;
  bookingId: string | null;
  result: string;
  reason: string | null;
  correlationId: string | null;
  createdAt: string;
  previousValue: string | null;
  newValue: string | null;
};
type AuditPage = { content: AuditEvent[]; page: number; size: number; totalElements: number; totalPages: number };
type AuditSummary = {
  total_events: number;
  today_events: number;
  failed_events: number;
  security_events: number;
  operations?: { creates: number; updates: number; deletes: number; logins: number; logouts: number; failed_actions: number };
  recentActivities?: Array<Record<string, unknown>>;
  modules: Array<{ module: string; events: number }>;
  users: Array<{ userId: string | null; email: string | null; events: number }>;
};

function auditValue(value: unknown) {
  if (value === null || value === undefined || value === "") return "—";
  return typeof value === "string" ? value : JSON.stringify(value);
}

function auditDifferences(event: AuditEvent) {
  try {
    const before = JSON.parse(event.previousValue ?? "null") as unknown;
    const after = JSON.parse(event.newValue ?? "null") as unknown;
    if (!before || !after || typeof before !== "object" || typeof after !== "object"
      || Array.isArray(before) || Array.isArray(after)) return [];
    const oldValues = before as Record<string, unknown>;
    const newValues = after as Record<string, unknown>;
    return [...new Set([...Object.keys(oldValues), ...Object.keys(newValues)])]
      .filter((key) => JSON.stringify(oldValues[key]) !== JSON.stringify(newValues[key]))
      .map((field) => ({ field, before: oldValues[field], after: newValues[field] }));
  } catch {
    return [];
  }
}

function AuditTrailPanel() {
  const [rows, setRows] = useState<AuditPage | null>(null);
  const [summary, setSummary] = useState<AuditSummary|null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [module, setModule] = useState("");
  const [action, setAction] = useState("");
  const [role, setRole] = useState("");
  const [result, setResult] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [actionType, setActionType] = useState("");
  const [userName, setUserName] = useState("");
  const [auditId, setAuditId] = useState("");
  const [entityId, setEntityId] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [bookingId, setBookingId] = useState("");
  const [sortBy, setSortBy] = useState("createdAt");
  const [sortDirection, setSortDirection] = useState("DESC");
  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search), 250);
    return () => window.clearTimeout(timer);
  }, [search]);
  const query = useMemo(() => {
    const params = new URLSearchParams({ page: String(page), size: "25" });
    for (const [key, value] of Object.entries({
      search: debouncedSearch, module, action, role, result, from, to, actionType, userName,
      auditId, entityId, customerId, caseEpisodeId, sessionId, bookingId, sortBy, sortDirection,
    })) if (value) params.set(key, value.trim());
    return params.toString();
  }, [page, debouncedSearch, module, action, role, result, from, to, actionType, userName,
    auditId, entityId, customerId, caseEpisodeId, sessionId, bookingId, sortBy, sortDirection]);
  const refresh = useCallback(async () => {
    setBusy(true); setError("");
    try {
      const [pageData, summaryData] = await Promise.all([
        adminRequest<AuditPage>(`/admin/audit-logs?${query}`),
        adminRequest<AuditSummary>("/admin/audit-logs/summary"),
      ]);
      setRows(pageData);
      setSummary(summaryData);
    }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Audit records could not be loaded."); }
    finally { setBusy(false); }
  }, [query]);
  useEffect(() => {
    const timer = window.setTimeout(() => { void refresh(); }, 0);
    return () => window.clearTimeout(timer);
  }, [refresh]);
  async function exportAudit(format: "CSV" | "EXCEL" | "PDF") {
    const params = new URLSearchParams(query);
    params.delete("page");
    params.delete("size");
    params.set("format", format);
    const extension = format === "EXCEL" ? "xlsx" : format.toLowerCase();
    try { await adminDownload(`/admin/audit-logs/export?${params.toString()}`, `auralife-audit.${extension}`); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Audit export failed."); }
  }
  function printAudit() {
    document.body.classList.add("print-audit-report");
    window.addEventListener("afterprint", () => document.body.classList.remove("print-audit-report"), { once: true });
    window.print();
  }
  const updateFilter = (setValue: (value: string) => void) => (value: string) => {
    setPage(0);
    setValue(value);
  };
  return <Panel title="Central audit trail">
    <div className="admin-stat-grid">
      {[
        ["Total audit events", summary?.total_events],
        ["Today's activities", summary?.today_events],
        ["Create operations", summary?.operations?.creates],
        ["Update operations", summary?.operations?.updates],
        ["Delete operations", summary?.operations?.deletes],
        ["Login / logout", `${summary?.operations?.logins ?? 0} / ${summary?.operations?.logouts ?? 0}`],
        ["Failed actions", summary?.failed_events],
        ["Security events", summary?.security_events],
      ].map(([label, value]) => <article className="admin-stat-card" key={String(label)}>
        <div className="stat-top"><span>{label}</span></div>
        <strong className="stat-value">{String(value ?? "—")}</strong>
      </article>)}
    </div>
    <div className="dashboard-lower-grid">
      <div>
        <h3>Recent changes</h3>
        {summary?.recentActivities?.slice(0, 8).map((item) => <div className="admin-list-row" key={String(item.auditId)}>
          <span><strong>{String(item.description ?? item.action)} · {String(item.module)}</strong>
            <small>{displayDate(String(item.createdAt))} · {String(item.actorName ?? "System")} · {String(item.actorRole ?? "—")}</small></span>
          <span className={`admin-pill ${statusTone(String(item.result))}`}>{String(item.result)}</span>
        </div>)}
        {!summary?.recentActivities?.length && <p className="admin-muted">No recent changes.</p>}
      </div>
      <div>
        <h3>Activity by module</h3>
        {summary?.modules.map((item) => <div className="admin-list-row" key={item.module}>
          <strong>{item.module}</strong><span>{item.events}</span>
        </div>)}
      </div>
      <div>
        <h3>Activity by user</h3>
        {summary?.users.map((item) => <div className="admin-list-row" key={item.userId ?? "system"}>
          <strong>{item.email || "System"}</strong><span>{item.events}</span>
        </div>)}
      </div>
    </div>
    <div className="audit-filter-grid">
      <label>Global search<input value={search} onChange={(event) => updateFilter(setSearch)(event.target.value)} placeholder="Audit ID, entity ID, actor or action" /></label>
      <label>User name<input value={userName} onChange={(event) => updateFilter(setUserName)(event.target.value)} /></label>
      <label>User role<select value={role} onChange={(event) => updateFilter(setRole)(event.target.value)}><option value="">All roles</option><option>ADMIN</option><option>LEAD_PRACTITIONER</option><option>HEALER</option><option>CUSTOMER</option></select></label>
      <label>Module<select value={module} onChange={(event) => updateFilter(setModule)(event.target.value)}><option value="">All modules</option>{summary?.modules.map((item) => <option key={item.module}>{item.module}</option>)}</select></label>
      <label>Action type<select value={actionType} onChange={(event) => updateFilter(setActionType)(event.target.value)}><option value="">All action types</option>{["CREATE", "UPDATE", "DELETE", "STATUS_CHANGE", "APPROVE", "REJECT", "ASSIGN", "UNASSIGN", "SUBMIT", "LOCK", "UNLOCK", "LOGIN", "LOGOUT", "EXPORT", "VIEW"].map((item) => <option key={item}>{item}</option>)}</select></label>
      <label>Action<input value={action} onChange={(event) => updateFilter(setAction)(event.target.value)} placeholder="Exact action name" /></label>
      <label>Sort by<select value={sortBy} onChange={(event) => updateFilter(setSortBy)(event.target.value)}><option value="createdAt">Timestamp</option><option value="actionType">Action type</option><option value="action">Action</option><option value="module">Module</option><option value="actor">User</option><option value="result">Result</option></select></label>
      <label>Sort direction<select value={sortDirection} onChange={(event) => updateFilter(setSortDirection)(event.target.value)}><option value="DESC">Descending</option><option value="ASC">Ascending</option></select></label>
      <label>Event status<select value={result} onChange={(event) => updateFilter(setResult)(event.target.value)}><option value="">All results</option><option>SUCCESS</option><option>FAILURE</option></select></label>
      <label>From<input type="date" value={from} onChange={(event) => updateFilter(setFrom)(event.target.value)} /></label>
      <label>To<input type="date" value={to} onChange={(event) => updateFilter(setTo)(event.target.value)} /></label>
      <label>Audit ID<input value={auditId} onChange={(event) => updateFilter(setAuditId)(event.target.value)} /></label>
      <label>Entity ID<input value={entityId} onChange={(event) => updateFilter(setEntityId)(event.target.value)} /></label>
      <label>Customer ID<input value={customerId} onChange={(event) => updateFilter(setCustomerId)(event.target.value)} /></label>
      <label>Case / episode ID<input value={caseEpisodeId} onChange={(event) => updateFilter(setCaseEpisodeId)(event.target.value)} /></label>
      <label>Session ID<input value={sessionId} onChange={(event) => updateFilter(setSessionId)(event.target.value)} /></label>
      <label>Booking ID<input value={bookingId} onChange={(event) => updateFilter(setBookingId)(event.target.value)} /></label>
    </div>
    {error && <p className="admin-error" role="alert">{error}</p>}
    <div className="admin-panel-head audit-toolbar">
      <p className="admin-muted">{rows?.totalElements ?? 0} matching events · timestamps shown in Asia/Kolkata</p>
      <div className="row-actions">
        <button className="admin-button secondary" disabled={busy} onClick={() => void exportAudit("CSV")}><Download size={14} /> CSV</button>
        <button className="admin-button secondary" disabled={busy} onClick={() => void exportAudit("EXCEL")}><Download size={14} /> Excel</button>
        <button className="admin-button secondary" disabled={busy} onClick={() => void exportAudit("PDF")}><Download size={14} /> PDF</button>
        <button className="admin-button secondary" disabled={busy} onClick={printAudit}><Printer size={14} /> Print</button>
      </div>
    </div>
    <div className="admin-table-wrap">
      <table className="admin-table audit-table">
        <thead><tr><th>TIME</th><th>USER</th><th>MODULE / ENTITY</th><th>ACTIVITY / BEFORE &amp; AFTER</th><th>RESULT</th></tr></thead>
        <tbody>{rows?.content.map((item) => {
          const differences = auditDifferences(item);
          return <tr key={item.id}>
            <td>{displayDate(item.createdAt)}</td>
            <td>{item.actorName || item.actorEmail || "System"}<small>{item.actorRole || "—"}</small></td>
            <td>{item.module}<small className="mono">Entity: {item.recordId || "—"}</small>
              <small className="mono">Customer: {item.customerId || "—"}</small></td>
            <td><strong>{item.description || item.action}</strong><small>{item.actionType} · {item.action}</small>
              <details className="audit-change-details">
                <summary>View event details</summary>
                <small>Modified by: {item.actorName || item.actorEmail || "System"} · {displayDate(item.createdAt)}</small>
                {differences.length > 0
                  ? <div className="admin-table-wrap"><table className="admin-table audit-diff-table">
                    <thead><tr><th>FIELD</th><th>PREVIOUS VALUE</th><th>UPDATED VALUE</th></tr></thead>
                    <tbody>{differences.map((change) => <tr key={change.field}>
                      <td>{change.field}</td><td>{auditValue(change.before)}</td><td>{auditValue(change.after)}</td>
                    </tr>)}</tbody>
                  </table></div>
                  : <><small>Previous values: {item.previousValue || "—"}</small><small>Updated values: {item.newValue || "—"}</small></>}
                <small>Case: {item.caseEpisodeId || "—"} · Session: {item.sessionId || "—"} · Booking: {item.bookingId || "—"}</small>
                <small>Correlation ID: {item.correlationId || "—"}</small>
              </details>
            </td>
            <td><span className={`admin-pill ${statusTone(item.result)}`}>{item.result}</span></td>
          </tr>;
        })}</tbody>
      </table>
    </div>
    {busy && <p className="admin-muted" role="status">Loading audit events…</p>}
    {!busy && !rows?.content.length && <p className="admin-muted">No audit events match these filters.</p>}
    <div className="row-actions audit-pagination"><button className="admin-button secondary tiny" disabled={page <= 0 || busy} onClick={() => setPage((value) => value - 1)}>Previous</button>
      <span className="admin-muted">Page {(rows?.page ?? 0) + 1} of {Math.max(1, rows?.totalPages ?? 0)}</span>
      <button className="admin-button secondary tiny" disabled={!rows || page + 1 >= rows.totalPages || busy} onClick={() => setPage((value) => value + 1)}>Next</button></div>
  </Panel>;
}

function AuditHistoryTimeline({
  customerId,
  caseEpisodeId,
  bookingId,
  sessionId,
  entityId,
  title,
}: {
  customerId?: string;
  caseEpisodeId?: string;
  bookingId?: string;
  sessionId?: string;
  entityId?: string;
  title: string;
}) {
  const [history, setHistory] = useState<AuditPage | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    const timer = window.setTimeout(() => {
      const params = new URLSearchParams({ page: "0", size: "100" });
      if (customerId) params.set("customerId", customerId);
      if (caseEpisodeId) params.set("caseEpisodeId", caseEpisodeId);
      if (bookingId) params.set("bookingId", bookingId);
      if (sessionId) params.set("sessionId", sessionId);
      if (entityId) params.set("entityId", entityId);
      setBusy(true);
      setError("");
      void adminRequest<AuditPage>(`/admin/audit-logs?${params.toString()}`)
        .then((result) => { if (active) setHistory(result); })
        .catch((cause) => {
          if (active) setError(cause instanceof Error ? cause.message : "Activity history could not be loaded.");
        })
        .finally(() => { if (active) setBusy(false); });
    }, 0);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [customerId, caseEpisodeId, bookingId, sessionId, entityId]);

  const events = [...(history?.content ?? [])].reverse();
  return <section className="audit-history-timeline" aria-label={title}>
    <div className="audit-history-heading">
      <div><span className="admin-eyebrow">APPEND-ONLY ACTIVITY</span><h3>{title}</h3>
        <p>Changes are shown oldest to newest; timestamps use Asia/Kolkata.</p></div>
      <span className="admin-pill">{history?.totalElements ?? 0} events</span>
    </div>
    {error && <p className="admin-error" role="alert">{error}</p>}
    {busy && <p className="admin-muted" role="status">Loading activity history…</p>}
    {!busy && events.length === 0 && <p className="admin-muted">No activity has been recorded for this record.</p>}
    <div className="audit-history-list">
      {events.map((event) => {
        const differences = auditDifferences(event);
        return <article className="audit-history-event" key={event.id}>
          <span className="audit-history-marker" aria-hidden="true"/>
          <div className="audit-history-body">
            <div className="audit-history-event-heading">
              <span className={`admin-pill ${statusTone(event.result)}`}>{event.actionType}</span>
              <strong>{event.description || event.action}</strong>
              <time>{displayDate(event.createdAt)}</time>
            </div>
            <p>{event.action} · {event.module} · {event.result}</p>
            <small>Modified by {event.actorName || event.actorEmail || "System"} · {event.actorRole || "—"}</small>
            <details className="audit-change-details">
              <summary>View recorded details</summary>
              {differences.length > 0
                ? <div className="admin-table-wrap"><table className="admin-table audit-diff-table">
                  <thead><tr><th>FIELD</th><th>PREVIOUS VALUE</th><th>UPDATED VALUE</th></tr></thead>
                  <tbody>{differences.map((change) => <tr key={change.field}>
                    <td>{change.field}</td><td>{auditValue(change.before)}</td><td>{auditValue(change.after)}</td>
                  </tr>)}</tbody>
                </table></div>
                : <><small>Previous values: {event.previousValue || "—"}</small>
                  <small>Updated values: {event.newValue || "—"}</small></>}
              <small>Entity: {event.recordId || "—"} · Customer: {event.customerId || "—"} · Case: {event.caseEpisodeId || "—"}</small>
              <small>Session: {event.sessionId || "—"} · Booking: {event.bookingId || "—"} · Correlation: {event.correlationId || "—"}</small>
            </details>
          </div>
        </article>;
      })}
    </div>
    {(history?.totalElements ?? 0) > events.length && <p className="admin-muted">
      Showing the latest {events.length} events. Use the central Audit trail for complete filtered history.
    </p>}
  </section>;
}

type BillingInvoice = { id: string; invoiceNumber: string; customerId: string; customerName: string; mobile: string; caseEpisodeId: string | null; caseName: string | null; programName: string | null; invoiceDate: string; dueDate: string | null; description: string; currency: string; totalAmount: number; paidAmount: number; outstandingAmount: number; status: string };
type BillingPayment = { id: string; customerId: string; customerName: string; invoiceId: string | null; invoiceNumber: string | null; caseEpisodeId: string | null; paymentReference: string; receiptNumber: string | null; receivedBy: string | null; remarks: string | null; amount: number; currency: string; method: string; status: string; paidAt: string | null; createdAt: string };
type BillingRefund = { id: string; paymentId: string; customerId: string; caseEpisodeId: string | null; customerName: string; invoiceNumber: string | null; paymentReference: string; amount: number; reason: string; method: string; status: string; refundReference: string | null; requestedAt: string; completedAt: string | null };
type CustomerBillingLedger = {
  invoiced: number; paid: number; refundTotal: number; pending: number; outstanding: number; overdue: number;
  lastPaymentDate: string | null;
  invoices: BillingInvoice[]; payments: BillingPayment[]; refunds: BillingRefund[];
  caseSummaries: Array<{ caseEpisodeId: string; caseRef: string; caseName: string; billed: number; paid: number; outstanding: number }>;
};

function CustomerPaymentsTab({ customerId, cases }: {
  customerId: string;
  cases: Array<{ id: string; caseRef: string; primaryAilment: string | null }>;
}) {
  const [ledger, setLedger] = useState<CustomerBillingLedger | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [caseFilter, setCaseFilter] = useState("");
  const [methodFilter, setMethodFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [dateFrom, setDateFrom] = useState("");
  const [dateTo, setDateTo] = useState("");
  const [invoiceCaseId, setInvoiceCaseId] = useState("");
  const [invoiceDescription, setInvoiceDescription] = useState("");
  const [invoiceAmount, setInvoiceAmount] = useState("");
  const [invoiceDueDate, setInvoiceDueDate] = useState("");
  const [paymentInvoiceId, setPaymentInvoiceId] = useState("");
  const [paymentAmount, setPaymentAmount] = useState("");
  const [paymentMethod, setPaymentMethod] = useState("UPI");
  const [refundPaymentId, setRefundPaymentId] = useState("");
  const [refundAmount, setRefundAmount] = useState("");
  const [refundReason, setRefundReason] = useState("");
  const [adjustmentInvoiceId, setAdjustmentInvoiceId] = useState("");
  const [adjustmentAmount, setAdjustmentAmount] = useState("");
  const [adjustmentReason, setAdjustmentReason] = useState("");
  const [invoiceDetail, setInvoiceDetail] = useState<Record<string, unknown> | null>(null);
  const rupees = (value: unknown) => `₹${Number(value || 0).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  const load = useCallback(async () => {
    try {
      setLedger(await adminRequest<CustomerBillingLedger>(`/admin/billing/customers/${customerId}`));
      setError("");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Customer billing records could not be loaded.");
    }
  }, [customerId]);
  useEffect(() => {
    const timeout = window.setTimeout(() => { void load(); }, 0);
    return () => window.clearTimeout(timeout);
  }, [load]);
  const filteredPayments = useMemo(() => (ledger?.payments ?? []).filter((item) => {
    if (caseFilter && item.caseEpisodeId !== caseFilter) return false;
    if (methodFilter && item.method !== methodFilter) return false;
    if (statusFilter && item.status !== statusFilter) return false;
    const date = item.paidAt || item.createdAt;
    if (dateFrom && date.slice(0,10) < dateFrom) return false;
    if (dateTo && date.slice(0,10) > dateTo) return false;
    return true;
  }), [ledger?.payments, caseFilter, methodFilter, statusFilter, dateFrom, dateTo]);
  async function save(action: () => Promise<unknown>, message: string) {
    setBusy(true); setError(""); setNotice("");
    try {
      await action(); await load(); setNotice(message);
      setInvoiceDescription(""); setInvoiceAmount(""); setInvoiceDueDate("");
      setPaymentAmount(""); setRefundAmount(""); setRefundReason("");
      setAdjustmentAmount(""); setAdjustmentReason("");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Billing action failed.");
    } finally { setBusy(false); }
  }
  async function createInvoice(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!invoiceCaseId || !invoiceDescription.trim() || !invoiceAmount) return;
    await save(() => adminRequest("/admin/billing/invoices", {
      method: "POST",
      body: JSON.stringify({
        customerId, caseEpisodeId: invoiceCaseId || null, invoiceDate: todayInIndia(),
        dueDate: invoiceDueDate || null, description: invoiceDescription.trim(),
        discountAmount: 0, taxAmount: 0,
        items: [{ description: invoiceDescription.trim(), quantity: 1, unitPrice: Number(invoiceAmount), discountAmount: 0, taxAmount: 0 }],
      }),
    }), "Invoice created.");
  }
  async function recordPayment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!paymentInvoiceId || !paymentAmount) return;
    const key = typeof crypto !== "undefined" && "randomUUID" in crypto ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`;
    await save(() => adminRequest("/admin/billing/payments", {
      method: "POST", headers: { "Idempotency-Key": key },
      body: JSON.stringify({
        customerId, invoiceId: paymentInvoiceId || null, amount: Number(paymentAmount),
        currency: "INR", paymentMethod, remarks: "Admin recorded payment",
      }),
    }), "Payment recorded as pending verification.");
  }
  async function verify(payment: BillingPayment) {
    const reference = window.prompt(`Enter verified transaction reference for ${payment.paymentReference}`);
    if (!reference?.trim()) return;
    await save(() => adminRequest(`/admin/billing/payments/${payment.id}/verify`, {
      method: "POST", body: JSON.stringify({ transactionReference: reference.trim() }),
    }), "Payment verified.");
  }
  async function submitRefund(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!refundPaymentId || !refundAmount || !refundReason.trim()) return;
    await save(() => adminRequest("/admin/billing/refunds", {
      method: "POST",
      body: JSON.stringify({ paymentId: refundPaymentId, amount: Number(refundAmount), reason: refundReason.trim(), refundMethod: "ORIGINAL_METHOD" }),
    }), "Refund request submitted.");
  }
  async function changeRefund(refund: BillingRefund, status: string) {
    const reference = status === "COMPLETED" ? window.prompt("Enter the verified refund reference") : null;
    if (status === "COMPLETED" && !reference?.trim()) return;
    await save(() => adminRequest(`/admin/billing/refunds/${refund.id}`, {
      method: "PATCH", body: JSON.stringify({ status, refundReference: reference }),
    }), `Refund marked ${status.toLowerCase()}.`);
  }
  async function recordAdjustment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!adjustmentInvoiceId || !adjustmentAmount || !adjustmentReason.trim()) return;
    await save(() => adminRequest("/admin/billing/invoices/adjustments", {
      method: "POST",
      body: JSON.stringify({ invoiceId: adjustmentInvoiceId, amount: Number(adjustmentAmount), reason: adjustmentReason.trim() }),
    }), "Audited invoice adjustment recorded.");
  }
  async function viewInvoice(invoice: BillingInvoice) {
    try {
      setInvoiceDetail(await adminRequest<Record<string, unknown>>(`/admin/billing/invoices/${invoice.id}`));
      setError("");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Invoice details could not be loaded.");
    }
  }
  async function downloadInvoice(invoice: BillingInvoice) {
    try {
      await adminDownload(`/admin/billing/invoices/${invoice.id}/pdf`, `invoice-${invoice.invoiceNumber}.pdf`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Invoice PDF could not be downloaded.");
    }
  }
  async function downloadReceipt(payment: BillingPayment) {
    try {
      await adminDownload(`/admin/billing/payments/${payment.id}/receipt.pdf`,
        `receipt-${payment.receiptNumber || payment.id}.pdf`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Receipt PDF could not be downloaded.");
    }
  }
  async function cancelInvoice(invoice: BillingInvoice) {
    const reason = window.prompt(`Reason for cancelling invoice ${invoice.invoiceNumber}`);
    if (!reason?.trim()) return;
    if (!window.confirm(`Cancel invoice ${invoice.invoiceNumber}? This cannot be reversed.`)) return;
    await save(() => adminRequest(`/admin/billing/invoices/${invoice.id}/cancel`, {
      method: "PATCH", body: JSON.stringify({ reason: reason.trim() }),
    }), "Invoice cancelled.");
  }
  const summary = [
    ["Total billing amount", ledger?.invoiced], ["Total amount paid", ledger?.paid],
    ["Outstanding balance", ledger?.outstanding], ["Total refunds", ledger?.refundTotal],
    ["Pending payments", ledger?.pending], ["Overdue payments", ledger?.overdue],
  ];
  return <div className="admin-resource-list">
    {error && <p className="admin-error" role="alert">{error}</p>}
    {notice && <p className="wellness-note" role="status">{notice}</p>}
    <div className="admin-stat-grid">{summary.map(([label,value]) => <article className="admin-stat-card" key={String(label)}><span>{label}</span><strong className="stat-value">{rupees(value)}</strong></article>)}</div>
    <article className="admin-stat-card"><span>Last payment date</span><strong className="stat-value">{ledger?.lastPaymentDate ? new Date(ledger.lastPaymentDate).toLocaleDateString("en-IN", { timeZone: "Asia/Kolkata" }) : "—"}</strong></article>
    <Panel title="Case-wise billing"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CASE</th><th>BILLED</th><th>PAID</th><th>OUTSTANDING</th></tr></thead><tbody>{(ledger?.caseSummaries ?? []).map((item) => <tr key={item.caseEpisodeId}><td>{item.caseName}<small>{item.caseRef}</small></td><td>{rupees(item.billed)}</td><td>{rupees(item.paid)}</td><td>{rupees(item.outstanding)}</td></tr>)}</tbody></table></div>{!ledger?.caseSummaries.length && <p className="admin-muted">No case billing history.</p>}</Panel>
    <div className="dashboard-lower-grid">
      <Panel title="Create invoice"><form className="admin-form" onSubmit={createInvoice}><label>Case<select required value={invoiceCaseId} onChange={(event) => setInvoiceCaseId(event.target.value)}><option value="">Select case</option>{cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef} · {item.primaryAilment || "Healing case"}</option>)}</select></label><label>Service / description<input required value={invoiceDescription} onChange={(event) => setInvoiceDescription(event.target.value)} maxLength={300}/></label><div className="admin-form-row"><label>Amount (INR)<input required type="number" min="0.01" step="0.01" value={invoiceAmount} onChange={(event) => setInvoiceAmount(event.target.value)}/></label><label>Due date<input type="date" value={invoiceDueDate} onChange={(event) => setInvoiceDueDate(event.target.value)}/></label></div><button className="admin-button primary" disabled={busy}>Create invoice</button></form></Panel>
      <Panel title="Record payment"><form className="admin-form" onSubmit={recordPayment}><label>Invoice<select required value={paymentInvoiceId} onChange={(event) => setPaymentInvoiceId(event.target.value)}><option value="">Select invoice</option>{(ledger?.invoices ?? []).filter((item) => item.outstandingAmount > 0).map((item) => <option key={item.id} value={item.id}>{item.invoiceNumber} · {rupees(item.outstandingAmount)} due</option>)}</select></label><div className="admin-form-row"><label>Amount<input required type="number" min="0.01" step="0.01" value={paymentAmount} onChange={(event) => setPaymentAmount(event.target.value)}/></label><label>Method<select value={paymentMethod} onChange={(event) => setPaymentMethod(event.target.value)}>{["UPI","BANK_TRANSFER","CASH","CARD","PAYMENT_GATEWAY","OTHER"].map((method) => <option key={method}>{method}</option>)}</select></label></div><button className="admin-button primary" disabled={busy}>Record pending payment</button><small className="admin-muted">Payment remains pending until an administrator verifies the reference.</small></form></Panel>
    </div>
    <Panel title="Invoice history"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>INVOICE</th><th>CASE / PROGRAM</th><th>DATE / DUE</th><th>TOTAL</th><th>PAID</th><th>OUTSTANDING</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{(ledger?.invoices ?? []).map((item) => <tr key={item.id}><td>{item.invoiceNumber}<small>{item.description}</small></td><td>{item.caseName || "General"}<small>{item.programName || "—"}</small></td><td>{item.invoiceDate}<small>{item.dueDate || "No due date"}</small></td><td>{rupees(item.totalAmount)}</td><td>{rupees(item.paidAmount)}</td><td>{rupees(item.outstandingAmount)}</td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td><td><div className="row-actions"><button className="admin-button tiny secondary" onClick={() => void viewInvoice(item)}>View</button><button className="admin-button tiny secondary" onClick={() => void downloadInvoice(item)}><Download size={12}/> PDF</button>{["UNPAID","OVERDUE"].includes(item.status) && <button className="admin-button tiny danger" onClick={() => void cancelInvoice(item)}>Cancel</button>}</div></td></tr>)}</tbody></table></div>{!ledger?.invoices.length && <p className="admin-muted">No invoices.</p>}</Panel>
    {invoiceDetail && <Panel title={`Invoice details · ${String(invoiceDetail.invoiceNumber)}`}>
      <div className="profile-info-grid">
        <div className="info-field"><small>Customer</small><strong>{String(invoiceDetail.customerName)}</strong></div>
        <div className="info-field"><small>Customer ID</small><strong className="mono">{String(invoiceDetail.customerId)}</strong></div>
        <div className="info-field"><small>Case / program</small><strong>{String(invoiceDetail.caseName || "General")} · {String(invoiceDetail.programName || "—")}</strong></div>
        <div className="info-field"><small>Case ID</small><strong className="mono">{String(invoiceDetail.caseEpisodeId || "—")}</strong></div>
        <div className="info-field"><small>Invoice date</small><strong>{String(invoiceDetail.invoiceDate)}</strong></div>
        <div className="info-field"><small>Due date</small><strong>{String(invoiceDetail.dueDate || "On receipt")}</strong></div>
        <div className="info-field"><small>Subtotal / discount / tax</small><strong>{rupees(invoiceDetail.subtotal)} / {rupees(invoiceDetail.discountAmount)} / {rupees(invoiceDetail.taxAmount)}</strong></div>
        <div className="info-field"><small>Total / paid / outstanding</small><strong>{rupees(invoiceDetail.totalAmount)} / {rupees(invoiceDetail.paidAmount)} / {rupees(invoiceDetail.outstandingAmount)}</strong></div>
      </div>
      <p>{String(invoiceDetail.description)}</p>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>SERVICE / PACKAGE</th><th>QUANTITY</th><th>UNIT PRICE</th><th>DISCOUNT</th><th>TAX</th><th>LINE TOTAL</th></tr></thead><tbody>{((invoiceDetail.items as Array<Record<string, unknown>>) ?? []).map((item,index) => <tr key={String(item.id || index)}><td>{String(item.description)}</td><td>{String(item.quantity)}</td><td>{rupees(item.unitPrice)}</td><td>{rupees(item.discountAmount)}</td><td>{rupees(item.taxAmount)}</td><td>{rupees(item.lineTotal)}</td></tr>)}</tbody></table></div>
      <AuditHistoryTimeline entityId={String(invoiceDetail.id)} title="Invoice activity history"/>
      <div className="row-actions"><button className="admin-button secondary" onClick={() => setInvoiceDetail(null)}>Close details</button><button className="admin-button primary" onClick={() => void downloadInvoice({ id: String(invoiceDetail.id), invoiceNumber: String(invoiceDetail.invoiceNumber) } as BillingInvoice)}><Download size={14}/> Download PDF</button></div>
    </Panel>}
    <Panel title="Payment transactions"><div className="admin-form-row"><label>Case<select value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}><option value="">All cases</option>{cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef}</option>)}</select></label><label>Method<select value={methodFilter} onChange={(event) => setMethodFilter(event.target.value)}><option value="">All methods</option>{["UPI","BANK_TRANSFER","CASH","CARD","PAYMENT_GATEWAY","OTHER"].map((method) => <option key={method}>{method}</option>)}</select></label><label>Status<select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}><option value="">All statuses</option>{["PENDING","PAID","FAILED","REFUNDED","CANCELLED"].map((status) => <option key={status}>{status}</option>)}</select></label><label>From<input type="date" value={dateFrom} onChange={(event) => setDateFrom(event.target.value)}/></label><label>To<input type="date" value={dateTo} onChange={(event) => setDateTo(event.target.value)}/></label></div><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>TRANSACTION</th><th>INVOICE / CASE</th><th>DATE</th><th>AMOUNT</th><th>METHOD</th><th>REFERENCE</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{filteredPayments.map((item) => <tr key={item.id}><td className="mono">{item.id}<small>{item.receiptNumber || "No receipt number"}</small></td><td>{item.invoiceNumber || "Advance"}<small>{item.caseEpisodeId || "No case"}</small></td><td>{item.paidAt ? displayDate(item.paidAt) : displayDate(item.createdAt)}</td><td>{rupees(item.amount)}</td><td>{item.method}</td><td>{item.paymentReference}<small>{item.receivedBy || "Pending receiver"}</small></td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td><td><div className="row-actions">{item.status === "PENDING" && <button className="admin-button tiny primary" onClick={() => void verify(item)}>Verify</button>}<details><summary>Details</summary><small>{item.remarks || "No payment notes"}</small></details>{["PAID","REFUNDED"].includes(item.status) && <button className="admin-button tiny secondary" onClick={() => void downloadReceipt(item)}><Download size={12}/> Receipt</button>}</div></td></tr>)}</tbody></table></div>{!filteredPayments.length && <p className="admin-muted">No payment transactions match these filters.</p>}</Panel>
    <div className="dashboard-lower-grid">
      <Panel title="Request refund"><form className="admin-form" onSubmit={submitRefund}><label>Verified payment<select required value={refundPaymentId} onChange={(event) => setRefundPaymentId(event.target.value)}><option value="">Select payment</option>{(ledger?.payments ?? []).filter((item) => item.status === "PAID").map((item) => <option key={item.id} value={item.id}>{item.paymentReference} · {rupees(item.amount)}</option>)}</select></label><label>Refund amount<input required type="number" min="0.01" step="0.01" value={refundAmount} onChange={(event) => setRefundAmount(event.target.value)}/></label><label>Reason<textarea required value={refundReason} onChange={(event) => setRefundReason(event.target.value)} maxLength={1000}/></label><button className="admin-button primary" disabled={busy}>Submit refund</button></form></Panel>
      <Panel title="Refund history"><div className="admin-resource-list">{(ledger?.refunds ?? []).map((item) => <article className="admin-list-row" key={item.id}><span><strong>{rupees(item.amount)} · {item.status}</strong><small>{item.invoiceNumber || item.paymentReference} · {item.reason}</small><small>Requested {displayDate(item.requestedAt)}{item.completedAt ? ` · Completed ${displayDate(item.completedAt)}` : ""}</small></span><div className="row-actions">{item.status === "PENDING_APPROVAL" && <><button className="admin-button tiny primary" onClick={() => void changeRefund(item,"PROCESSING")}>Approve</button><button className="admin-button tiny danger" onClick={() => void changeRefund(item,"REJECTED")}>Reject</button></>}{item.status === "PROCESSING" && <button className="admin-button tiny primary" onClick={() => void changeRefund(item,"COMPLETED")}>Confirm</button>}</div></article>)}</div>{!ledger?.refunds.length && <p className="admin-muted">No refund history.</p>}</Panel>
    </div>
    <Panel title="Audited invoice adjustment"><form className="admin-form" onSubmit={recordAdjustment}><label>Invoice<select required value={adjustmentInvoiceId} onChange={(event) => setAdjustmentInvoiceId(event.target.value)}><option value="">Select invoice</option>{(ledger?.invoices ?? []).map((item) => <option key={item.id} value={item.id}>{item.invoiceNumber} · {rupees(item.totalAmount)}</option>)}</select></label><div className="admin-form-row"><label>Signed amount (+/-)<input required type="number" step="0.01" value={adjustmentAmount} onChange={(event) => setAdjustmentAmount(event.target.value)}/></label><label>Reason<textarea required value={adjustmentReason} onChange={(event) => setAdjustmentReason(event.target.value)} maxLength={1000}/></label></div><button className="admin-button secondary" disabled={busy}>Record audited adjustment</button></form></Panel>
  </div>;
}

function ReceiptManagementPanel() {
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [settings, setSettings] = useState<Record<string, unknown>>({});
  const [search, setSearch] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const rupees=(value:unknown)=>`₹${Number(value||0).toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}`;
  const load=useCallback(async()=>{
    try{
      const [dashboard, configured]=await Promise.all([
        adminRequest<Record<string,unknown>>(`/admin/receipts?search=${encodeURIComponent(search)}`),
        adminRequest<Record<string,unknown>>("/admin/receipts/settings"),
      ]);
      setData(dashboard);setSettings(configured);setError("");
    }catch(cause){setError(cause instanceof Error?cause.message:"Receipts could not be loaded.");}
  },[search]);
  useEffect(()=>{void load();},[load]);
  async function resend(paymentId:string){
    try{await adminRequest(`/admin/receipts/payments/${paymentId}/resend`,{method:"POST"});setNotice("Receipt resend queued.");await load();}
    catch(cause){setError(cause instanceof Error?cause.message:"Receipt resend failed.");}
  }
  async function saveSettings(){
    try{
      await adminRequest("/admin/receipts/settings",{method:"PUT",body:JSON.stringify({
        businessName:settings.business_name||"AuraLife",address:settings.address||"",
        contactNumber:settings.contact_number||"",email:settings.email||"",
        gstin:settings.gstin||"",receiptPrefix:settings.receipt_prefix||"AURA",
        footerMessage:settings.footer_message||"Thank you for choosing AuraLife.",
        refundPolicy:settings.refund_policy||"",
      })});setNotice("Receipt settings saved.");await load();
    }catch(cause){setError(cause instanceof Error?cause.message:"Receipt settings could not be saved.");}
  }
  const receipts=(data?.receipts as Array<Record<string,unknown>>) || [];
  return <div className="admin-resource-list">
    {error&&<p className="admin-error" role="alert">{error}</p>}
    {notice&&<p className="wellness-note" role="status">{notice}</p>}
    <div className="admin-stat-grid">
      {([
        ["Total receipts",data?.total_receipts],
        ["Today's receipts",data?.today_receipts],
        ["Amount received",data?.amount_received],
        ["Pending payments",data?.pending_payments],
        ["Refunded payments",data?.refunded_payments],
      ] as Array<[string, unknown]>).map(([label,value]) =>
        <article className="admin-stat-card" key={String(label)}><span>{label}</span>
          <strong className="stat-value">{String(label).includes("receipts")?String(value||0):rupees(value)}</strong></article>)}
    </div>
    <Panel title="Payment receipts">
      <div className="admin-panel-head"><input placeholder="Search receipt, customer or reference" value={search} onChange={(e)=>setSearch(e.target.value)}/>
        <span className="admin-muted">{receipts.length} shown</span></div>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>RECEIPT</th><th>CUSTOMER</th><th>PAYMENT DATE</th><th>AMOUNT</th><th>METHOD</th><th>STATUS</th><th>DELIVERY</th><th>ACTIONS</th></tr></thead>
      <tbody>{receipts.map((receipt)=><tr key={String(receipt.id)}>
        <td className="mono">{String(receipt.receiptNumber)}</td><td>{String(receipt.customerName)}<small>{String(receipt.mobile||"")}</small></td>
        <td>{receipt.paidAt?new Date(String(receipt.paidAt)).toLocaleString("en-IN",{timeZone:"Asia/Kolkata"}):"—"}</td>
        <td>{rupees(receipt.amount)}</td><td>{String(receipt.method)}</td>
        <td><span className={`admin-pill ${String(receipt.paymentStatus)==="PAID"?"green":"amber"}`}>{String(receipt.receiptStatus)}</span></td>
        <td>{String(receipt.deliveryStatus).replaceAll(","," · ")}</td>
        <td><div className="row-actions"><button className="admin-button tiny secondary" onClick={()=>void adminDownload(`/admin/receipts/payments/${String(receipt.paymentId)}/pdf`,`${String(receipt.receiptNumber)}.pdf`)}>Download / Print</button><button className="admin-button tiny secondary" onClick={()=>void resend(String(receipt.paymentId))}>Resend</button></div></td>
      </tr>)}</tbody></table></div>
      {!receipts.length&&<p className="admin-muted">No payment receipts found.</p>}
    </Panel>
    <Panel title="Receipt settings">
      <div className="dashboard-lower-grid">
        <div className="admin-form">
          <label>Business name<input value={String(settings.business_name||"")} onChange={(e)=>setSettings({...settings,business_name:e.target.value})}/></label>
          <label>Address<textarea value={String(settings.address||"")} onChange={(e)=>setSettings({...settings,address:e.target.value})}/></label>
          <label>Contact number<input value={String(settings.contact_number||"")} onChange={(e)=>setSettings({...settings,contact_number:e.target.value})}/></label>
          <label>Email<input value={String(settings.email||"")} onChange={(e)=>setSettings({...settings,email:e.target.value})}/></label>
        </div>
        <div className="admin-form">
          <label>GSTIN<input value={String(settings.gstin||"")} onChange={(e)=>setSettings({...settings,gstin:e.target.value})}/></label>
          <label>Receipt prefix<input value={String(settings.receipt_prefix||"AURA")} onChange={(e)=>setSettings({...settings,receipt_prefix:e.target.value})}/></label>
          <label>Footer message<textarea value={String(settings.footer_message||"")} onChange={(e)=>setSettings({...settings,footer_message:e.target.value})}/></label>
          <label>Refund policy<textarea value={String(settings.refund_policy||"")} onChange={(e)=>setSettings({...settings,refund_policy:e.target.value})}/></label>
          <button className="admin-button primary" onClick={()=>void saveSettings()}>Save receipt settings</button>
        </div>
      </div>
    </Panel>
  </div>;
}

function BillingPanel({ customers }: { customers: AdminCustomer[] }) {
  const [summary, setSummary] = useState<Record<string, number> | null>(null);
  const [invoices, setInvoices] = useState<BillingInvoice[]>([]);
  const [payments, setPayments] = useState<BillingPayment[]>([]);
  const [refunds, setRefunds] = useState<BillingRefund[]>([]);
  const [ledgerRows, setLedgerRows] = useState<Array<Record<string,unknown>>>([]);
  const [periodPreset, setPeriodPreset] = useState<"today" | "week" | "month" | "last-month" | "custom">("month");
  const [periodFrom, setPeriodFrom] = useState(() => `${todayInIndia().slice(0, 7)}-01`);
  const [periodTo, setPeriodTo] = useState(todayInIndia());
  const [sourceAppointmentId, setSourceAppointmentId] = useState("");
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [healingPlanId, setHealingPlanId] = useState("");
  const [ledgerSearch, setLedgerSearch] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [invoiceId, setInvoiceId] = useState("");
  const [invoiceAmount, setInvoiceAmount] = useState("");
  const [paymentAmount, setPaymentAmount] = useState("");
  const [description, setDescription] = useState("");
  const [dueDate, setDueDate] = useState("");
  const [paymentMethod, setPaymentMethod] = useState("UPI");
  const [refundPaymentId, setRefundPaymentId] = useState("");
  const [refundReason, setRefundReason] = useState("");
  const [refundAmount, setRefundAmount] = useState("");
  const [search, setSearch] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const rupees = (value: unknown) => `₹${Number(value || 0).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  function choosePeriod(value: typeof periodPreset) {
    setPeriodPreset(value);
    if (value === "custom") return;
    const today = new Date(`${todayInIndia()}T00:00:00Z`);
    const start = new Date(today);
    let end = new Date(today);
    if (value === "week") {
      start.setUTCDate(start.getUTCDate() - ((start.getUTCDay() + 6) % 7));
    } else if (value === "month") {
      start.setUTCDate(1);
    } else if (value === "last-month") {
      start.setUTCDate(1);
      start.setUTCMonth(start.getUTCMonth() - 1);
      end.setUTCDate(0);
    }
    setPeriodFrom(start.toISOString().slice(0, 10));
    setPeriodTo(end.toISOString().slice(0, 10));
  }
  const load = useCallback(async () => {
    try {
      const periodParams=new URLSearchParams();if(periodFrom)periodParams.set("from",periodFrom);if(periodTo)periodParams.set("to",periodTo);
      const periodQuery=periodParams.toString();
      const [totals, invoicePage, paymentsList, refundList] = await Promise.all([
        adminRequest<Record<string, number>>(`/admin/billing/summary${periodQuery?`?${periodQuery}`:""}`),
        adminRequest<ApiPage<BillingInvoice>>(`/admin/billing/invoices?page=0&size=50&search=${encodeURIComponent(search)}`),
        adminRequest<BillingPayment[]>("/admin/billing/payments"),
        adminRequest<BillingRefund[]>("/admin/billing/refunds"),
      ]);
      setSummary(totals); setInvoices(invoicePage.content); setPayments(paymentsList); setRefunds(refundList);
      const ledgerParams=new URLSearchParams({page:"0",size:"50",search:ledgerSearch});if(periodFrom)ledgerParams.set("from",periodFrom);if(periodTo)ledgerParams.set("to",periodTo);
      setLedgerRows((await adminRequest<ApiPage<Record<string,unknown>>>(`/admin/billing/ledger?${ledgerParams.toString()}`)).content);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Billing data could not be loaded."); }
  }, [search,periodFrom,periodTo,ledgerSearch]);
  useEffect(() => {
    const timeout = window.setTimeout(() => { void load(); }, 0);
    return () => window.clearTimeout(timeout);
  }, [load]);
  async function save(action: () => Promise<unknown>, message: string) {
    setBusy(true); setError(""); setNotice("");
    try { await action(); await load(); setDescription(""); setInvoiceAmount(""); setPaymentAmount(""); setRefundAmount(""); setRefundReason(""); setNotice(message); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "Billing action failed."); }
    finally { setBusy(false); }
  }
  async function createInvoice(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (!customerId || !description.trim() || !invoiceAmount) return;
    const invoiceValue = Number(invoiceAmount);
    await save(() => adminRequest("/admin/billing/invoices", { method: "POST", body: JSON.stringify({
      customerId, sourceAppointmentId:sourceAppointmentId||null, caseEpisodeId:caseEpisodeId||null, healingPlanId:healingPlanId||null,
      invoiceDate: todayInIndia(), dueDate: dueDate || null, description: description.trim(),
      discountAmount: 0, taxAmount: 0, items: [{ description: description.trim(), quantity: 1, unitPrice: invoiceValue, discountAmount: 0, taxAmount: 0 }],
    }) }), "Invoice created.");
  }
  async function recordPayment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (!customerId || !paymentAmount) return;
    const key = typeof crypto !== "undefined" && "randomUUID" in crypto ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`;
    await save(() => adminRequest("/admin/billing/payments", { method: "POST", headers: { "Idempotency-Key": key }, body: JSON.stringify({
      customerId, invoiceId: invoiceId || null, amount: Number(paymentAmount), currency: "INR", paymentMethod, remarks: "Admin recorded payment",
    }) }), "Payment recorded as pending verification.");
  }
  async function submitRefund(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (!refundPaymentId || !refundReason.trim() || !refundAmount) return;
    await save(() => adminRequest("/admin/billing/refunds", { method: "POST", body: JSON.stringify({
      paymentId: refundPaymentId, amount: Number(refundAmount), reason: refundReason.trim(), refundMethod: "ORIGINAL_METHOD",
    }) }), "Refund request submitted for approval.");
  }
  async function verify(payment: BillingPayment) {
    const reference = window.prompt(`Enter verified transaction reference for ${payment.paymentReference}`);
    if (!reference?.trim()) return;
    await save(() => adminRequest(`/admin/billing/payments/${payment.id}/verify`, { method: "POST", body: JSON.stringify({ transactionReference: reference.trim() }) }), "Payment verified.");
  }
  async function changeRefund(refund: BillingRefund, status: string) {
    const refundReference = status === "COMPLETED" ? window.prompt("Enter the verified refund reference") : null;
    if (status === "COMPLETED" && !refundReference?.trim()) return;
    if (!window.confirm(`Change refund ${refund.id.slice(0, 8)} to ${status.toLowerCase()}?`)) return;
    await save(() => adminRequest(`/admin/billing/refunds/${refund.id}`, { method: "PATCH", body: JSON.stringify({ status, refundReference }) }), `Refund marked ${status.toLowerCase()}.`);
  }
  async function exportLedger(){try{await adminDownload(`/admin/billing/ledger/export?from=${periodFrom}&to=${periodTo}&search=${encodeURIComponent(ledgerSearch)}`,"auralife-ledger.csv");}catch(cause){setError(cause instanceof Error?cause.message:"Ledger export failed.");}}
  async function printInvoice(invoice:BillingInvoice){
    try {
      await adminDownload(`/admin/billing/invoices/${invoice.id}/pdf`, `invoice-${invoice.invoiceNumber}.pdf`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Invoice PDF could not be downloaded.");
    }
  }
  return <div className="admin-resource-list">
    {error && <p className="admin-error" role="alert">{error}</p>}{notice&&<p className="wellness-note" role="status">{notice}</p>}
    <div className="row-actions" aria-label="Financial date range">
      {(["today", "week", "month", "last-month", "custom"] as const).map((value) => (
        <button key={value} className={`admin-button ${periodPreset === value ? "primary" : "secondary"}`}
          onClick={() => choosePeriod(value)}>
          {value === "last-month" ? "Last Month" : value === "today" ? "Today" :
            value === "week" ? "This Week" : value === "month" ? "This Month" : "Custom Range"}
        </button>
      ))}
    </div>
    {periodPreset === "custom" && <div className="admin-form-row">
      <label>From<input type="date" value={periodFrom} onChange={(e)=>setPeriodFrom(e.target.value)}/></label>
      <label>Through<input type="date" value={periodTo} onChange={(e)=>setPeriodTo(e.target.value)}/></label>
    </div>}
    <div className="admin-stat-grid">{[
      ["Total revenue collected", summary?.collected], ["Total invoiced", summary?.invoiced], ["Outstanding", summary?.outstanding],
      ["Total payments received", summary?.payment_count], ["Pending payments", summary?.pending_payments],
      ["Overdue payments", summary?.overdue_payments], ["Refunds", summary?.refunds], ["Net revenue", summary?.net_revenue],
    ].map(([title, value]) => <article className="admin-stat-card" key={String(title)}><div className="stat-top"><span>{title}</span></div><strong className="stat-value">{title === "Total payments received" ? Number(value || 0).toLocaleString("en-IN") : rupees(value)}</strong></article>)}</div>
    <div className="dashboard-lower-grid">
      <Panel title="Create invoice"><form className="admin-form" onSubmit={(e) => void createInvoice(e)}><label>Customer<select required value={customerId} onChange={(e) => setCustomerId(e.target.value)}><option value="">Select customer</option>{customers.map((c) => <option key={c.id} value={c.id}>{c.fullName}</option>)}</select></label><label>Service / description<input required value={description} onChange={(e) => setDescription(e.target.value)} maxLength={300}/></label><div className="admin-form-row"><label>Amount (INR)<input required type="number" min="0.01" step="0.01" value={invoiceAmount} onChange={(e) => setInvoiceAmount(e.target.value)}/></label><label>Due date<input type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)}/></label></div><label>Booking ID (optional; unique per booking)<input value={sourceAppointmentId} onChange={(e)=>setSourceAppointmentId(e.target.value)} placeholder="UUID"/></label><div className="admin-form-row"><label>Case ID (optional)<input value={caseEpisodeId} onChange={(e)=>setCaseEpisodeId(e.target.value)} placeholder="UUID"/></label><label>Package ID (optional)<input value={healingPlanId} onChange={(e)=>setHealingPlanId(e.target.value)} placeholder="UUID"/></label></div><button className="admin-button primary" disabled={busy}>Create invoice</button></form></Panel>
      <Panel title="Record payment"><form className="admin-form" onSubmit={(e) => void recordPayment(e)}><label>Customer<select required value={customerId} onChange={(e) => { setCustomerId(e.target.value); setInvoiceId(""); }}><option value="">Select customer</option>{customers.map((c) => <option key={c.id} value={c.id}>{c.fullName}</option>)}</select></label><label>Invoice<select value={invoiceId} onChange={(e) => setInvoiceId(e.target.value)}><option value="">Advance / unallocated</option>{invoices.filter((i) => i.customerId === customerId && i.outstandingAmount > 0).map((i) => <option key={i.id} value={i.id}>{i.invoiceNumber} · {rupees(i.outstandingAmount)} due</option>)}</select></label><div className="admin-form-row"><label>Amount<input required type="number" min="0.01" step="0.01" value={paymentAmount} onChange={(e) => setPaymentAmount(e.target.value)}/></label><label>Method<select value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value)}>{["UPI","BANK_TRANSFER","CASH","CARD","PAYMENT_GATEWAY","OTHER"].map((m) => <option key={m}>{m}</option>)}</select></label></div><button className="admin-button primary" disabled={busy}>Record pending payment</button><small className="admin-muted">A payment stays pending until an administrator confirms the transaction.</small></form></Panel>
    </div>
    <Panel title="Invoices"><div className="admin-panel-head"><input placeholder="Search invoice or customer" value={search} onChange={(e) => setSearch(e.target.value)}/><span className="admin-muted">{summary?.overdue_count ?? 0} overdue · {summary?.pending_invoice_count ?? 0} unpaid</span></div><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>INVOICE</th><th>CUSTOMER</th><th>DATE / DUE</th><th>TOTAL</th><th>PAID</th><th>OUTSTANDING</th><th>STATUS</th><th>DOCUMENT</th></tr></thead><tbody>{invoices.map((i) => <tr key={i.id}><td>{i.invoiceNumber}<small>{i.description}</small></td><td>{i.customerName}<small>{i.mobile}</small></td><td>{i.invoiceDate}<small>{i.dueDate || "No due date"}</small></td><td>{rupees(i.totalAmount)}</td><td>{rupees(i.paidAmount)}</td><td>{rupees(i.outstandingAmount)}</td><td><span className={`admin-pill ${statusTone(i.status)}`}>{i.status}</span></td><td><button className="admin-button tiny secondary" onClick={()=>void printInvoice(i)}>Print / PDF</button></td></tr>)}</tbody></table></div>{!invoices.length && <p className="admin-muted">No invoices found.</p>}</Panel>
    <Panel title="Pending payment verification"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>INVOICE</th><th>REFERENCE</th><th>AMOUNT</th><th>METHOD</th><th>ACTION</th></tr></thead><tbody>{payments.filter((p) => p.status === "PENDING").map((p) => <tr key={p.id}><td>{p.customerName}</td><td>{p.invoiceNumber || "Advance"}</td><td>{p.paymentReference}</td><td>{rupees(p.amount)}</td><td>{p.method}</td><td><button className="admin-button tiny primary" onClick={() => void verify(p)}>Verify payment</button></td></tr>)}</tbody></table></div>{!payments.some((p) => p.status === "PENDING") && <p className="admin-muted">No payments are awaiting verification.</p>}</Panel>
    <Panel title="Immutable payment and refund ledger"><div className="admin-panel-head"><input placeholder="Search customer, invoice, transaction or reference" value={ledgerSearch} onChange={(e)=>setLedgerSearch(e.target.value)}/><button className="admin-button secondary" onClick={()=>void exportLedger()}><Download size={14}/> Export CSV</button></div><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>DATE</th><th>TRANSACTION ID</th><th>CUSTOMER</th><th>INVOICE</th><th>TYPE</th><th>DEBIT</th><th>CREDIT</th><th>RUNNING BALANCE</th><th>REFERENCE / STATUS</th></tr></thead><tbody>{ledgerRows.map((r,index)=><tr key={`${String(r.transactionId)}-${index}`}><td>{r.date?new Date(String(r.date)).toLocaleString("en-IN",{timeZone:"Asia/Kolkata"}):"—"}</td><td className="mono">{String(r.transactionId||"—")}</td><td>{String(r.customerName)}</td><td>{String(r.invoiceNumber||"—")}</td><td>{String(r.type)}</td><td>{rupees(r.debit)}</td><td>{rupees(r.credit)}</td><td>{rupees(r.balance)}</td><td>{String(r.reference||"—")}<small>{String(r.status)}</small></td></tr>)}</tbody></table></div>{!ledgerRows.length&&<p className="admin-muted">No ledger transactions match these filters.</p>}</Panel>
    <div className="dashboard-lower-grid"><Panel title="Request refund"><form className="admin-form" onSubmit={(e) => void submitRefund(e)}><label>Verified payment<select required value={refundPaymentId} onChange={(e) => setRefundPaymentId(e.target.value)}><option value="">Select payment</option>{payments.filter((p) => p.status === "PAID").map((p) => <option key={p.id} value={p.id}>{p.customerName} · {p.paymentReference} · {rupees(p.amount)}</option>)}</select></label><label>Refund amount<input required type="number" min="0.01" step="0.01" value={refundAmount} onChange={(e) => setRefundAmount(e.target.value)}/></label><label>Reason<textarea required value={refundReason} onChange={(e) => setRefundReason(e.target.value)} maxLength={1000}/></label><button className="admin-button primary" disabled={busy}>Submit refund request</button></form></Panel>
      <Panel title="Refund approvals"><div className="admin-resource-list">{refunds.map((r) => <article className="admin-list-row" key={r.id}><span><strong>{r.customerName} · {rupees(r.amount)}</strong><small>{r.invoiceNumber || r.paymentReference} · {r.reason} · {r.status}</small></span><div className="row-actions">{r.status === "PENDING_APPROVAL" && <><button className="admin-button tiny primary" onClick={() => void changeRefund(r,"PROCESSING")}>Approve</button><button className="admin-button tiny danger" onClick={() => void changeRefund(r,"REJECTED")}>Reject</button></>}{r.status === "PROCESSING" && <button className="admin-button tiny primary" onClick={() => void changeRefund(r,"COMPLETED")}>Confirm refund</button>}</div></article>)}{!refunds.length && <p className="admin-muted">No refund requests.</p>}</div></Panel></div>
  </div>;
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
