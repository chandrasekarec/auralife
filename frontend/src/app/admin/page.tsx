"use client";

import { useMemo, useState, type FormEvent, type ReactNode } from "react";
import {
  Activity, ArrowDown, ArrowUp, Bell, CalendarDays, ChartNoAxesCombined, Check, CheckCheck, ChevronDown,
  ChevronLeft, ChevronRight, CircleCheck, CircleDollarSign, CircleHelp, ClipboardList,
  Clock3, Download, Eye, FileText, Filter, Flower2, Globe2, HeartPulse, LayoutDashboard,
  List, Menu, MessageSquare, MoreHorizontal, Package, Pencil, Plus, Printer, Search,
  Settings, ShieldCheck, SlidersHorizontal, Sparkles, Star, Stethoscope, Trash2, TrendingUp,
  UserPlus, Users, X, type LucideIcon,
} from "lucide-react";
import { LanguageSwitcher, useLanguage } from "../language-provider";
import {
  appointmentChart, assessmentLocations, chakraStates, initialAppointments, initialClients,
  initialAdminUsers, initialFeedback, initialNotifications, initialPayments, initialPrograms,
  initialRegistrations, initialTestimonials, initialTherapists, packages as initialPackages,
  registrationChart, type Appointment, type Client, type Payment, type Registration,
} from "./mock-data";
import "./admin.css";

const modules = [
  { label: "Dashboard", icon: LayoutDashboard },
  { label: "Client Management", icon: Users },
  { label: "New Registrations", icon: UserPlus },
  { label: "Appointments", icon: CalendarDays },
  { label: "Therapy Sessions", icon: HeartPulse },
  { label: "Healing Session Management", icon: HeartPulse },
  { label: "Chakra Assessment", icon: Activity },
  { label: "Progress Tracking", icon: TrendingUp },
  { label: "Feedback Management", icon: MessageSquare },
  { label: "Healing Reports", icon: FileText },
  { label: "Reports & Analytics", icon: TrendingUp },
  { label: "Package Management", icon: Package },
  { label: "Healing Program Management", icon: Flower2 },
  { label: "Payment Management", icon: CircleDollarSign },
  { label: "Free Sample Control", icon: Sparkles },
  { label: "Notifications", icon: Bell },
  { label: "Testimonials", icon: ShieldCheck },
  { label: "Therapist Management", icon: Stethoscope },
  { label: "Admin Profile & Settings", icon: Settings },
  { label: "Admin Users & Roles", icon: ShieldCheck },
  { label: "Audit Logs", icon: ClipboardList },
] as const;

type ModuleName = (typeof modules)[number]["label"];
type BeforeAfter = { before: string; after: string };
type TherapySession = { id: string; client: string; package: string; session: number; date: string; status: string; followUp: string; before: string; after: string; notes: string };

const initialSessions: TherapySession[] = [
  { id: "TS-301", client: "Meera Subramanian", package: "Arthritis / Knee Pain", session: 3, date: "Dec 6, 2026", status: "In progress", followUp: "Due in 24 hours", before: "Congestion · 4 locations", after: "Balanced · 3 locations", notes: "Gentle cleansing protocol; client requested focus on knee comfort." },
  { id: "TS-300", client: "Rajesh Kumar", package: "Diabetes Support", session: 1, date: "Dec 6, 2026", status: "Scheduled", followUp: "Not due", before: "Not recorded", after: "Not recorded", notes: "" },
  { id: "TS-298", client: "Lakshmi Narayanan", package: "Parental Care – Couple", session: 5, date: "Dec 5, 2026", status: "Completed", followUp: "Received", before: "Depletion · 3 locations", after: "Balanced · 2 locations", notes: "Separate parent record; check-in received." },
  { id: "TS-294", client: "Arun Prakash", package: "Cardiac / Bypass Support", session: 7, date: "Dec 4, 2026", status: "Review needed", followUp: "Final review pending", before: "Congestion · 2 locations", after: "Balanced · 2 locations", notes: "Final client review requested." },
];

const initialReports = [
  { id: "RPT-210", client: "Arun Prakash", age: 36, package: "Cardiac Support", sessions: "7 / 7", date: "Dec 5, 2026", baseline: "Cardiac support · Stress", status: "Ready" },
  { id: "RPT-207", client: "Lakshmi Narayanan", age: 67, package: "Parental Care – Couple", sessions: "5 / 7", date: "Dec 3, 2026", baseline: "Joint pain · Insomnia", status: "Draft" },
  { id: "RPT-201", client: "Meera Subramanian", age: 58, package: "Arthritis / Knee Pain", sessions: "3 / 7", date: "Dec 1, 2026", baseline: "Knee pain · Leg swelling · Hypertension", status: "Ready" },
];

const auditEntries = [
  ["10:42 AM", "Ananya Raman", "Client profile viewed", "AL-48219", "Complete"],
  ["10:18 AM", "Ananya Raman", "Booking updated", "APT-102", "Complete"],
  ["Yesterday", "Vikram Suresh", "Session completed", "TS-298", "Complete"],
  ["Yesterday", "Ananya Raman", "Assessment saved", "AL-48212", "Complete"],
  ["Dec 4", "Ananya Raman", "Report generated", "RPT-210", "Complete"],
  ["Dec 3", "Vikram Suresh", "Testimonial approved", "TM-101", "Complete"],
  ["Dec 2", "Ananya Raman", "Package updated", "PKG-04", "Complete"],
];

function createAssessmentValues(): Record<string, BeforeAfter> {
  return Object.fromEntries(assessmentLocations.map((location) => [location, { before: "Congestion", after: "Balanced / Normal" }]));
}

function labelFor(module: ModuleName, t: ReturnType<typeof useLanguage>["t"]): string {
  const known: Partial<Record<ModuleName, string>> = {
    Dashboard: t.dashboard,
    "Client Management": t.clients,
    "Chakra Assessment": t.chakraDiagnostics,
    "Healing Reports": t.reports,
    "Admin Profile & Settings": t.settings,
  };
  return known[module] || module;
}

function Pill({ children, tone = "neutral" }: { children: ReactNode; tone?: string }) {
  return <span className={`admin-pill ${tone}`}>{children}</span>;
}

function Panel({ title, action, children, className = "" }: { title: string; action?: ReactNode; children: ReactNode; className?: string }) {
  return <section className={`admin-panel ${className}`}><div className="admin-panel-head"><h2>{title}</h2>{action}</div>{children}</section>;
}

function SectionHeading({ eyebrow, title, description, action }: { eyebrow?: string; title: string; description?: string; action?: ReactNode }) {
  return <div className="admin-section-heading"><div>{eyebrow && <span className="admin-eyebrow">{eyebrow}</span>}<h2>{title}</h2>{description && <p>{description}</p>}</div>{action}</div>;
}

function Modal({ title, onClose, children, wide = false }: { title: string; onClose: () => void; children: ReactNode; wide?: boolean }) {
  return <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
    <section className={`admin-modal ${wide ? "wide" : ""}`} role="dialog" aria-modal="true" aria-label={title}>
      <header><h2>{title}</h2><button className="admin-icon-btn" onClick={onClose} aria-label="Close dialog"><X size={19}/></button></header>
      <div className="admin-modal-content">{children}</div>
    </section>
  </div>;
}

function statusTone(value: string) {
  if (/complete|approved|active|ready|confirmed|published|received/i.test(value)) return "green";
  if (/pending|review|progress|draft|hold/i.test(value)) return "amber";
  if (/reject|cancel|inactive/i.test(value)) return "rose";
  return "neutral";
}

export default function AdminPage() {
  const { t } = useLanguage();
  const [activeModule, setActiveModule] = useState<ModuleName>("Dashboard");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [search, setSearch] = useState("");
  const [clients, setClients] = useState(initialClients);
  const [registrations, setRegistrations] = useState(initialRegistrations);
  const [appointments, setAppointments] = useState(initialAppointments);
  const [sessions, setSessions] = useState(initialSessions);
  const [feedback, setFeedback] = useState(initialFeedback);
  const [reports, setReports] = useState(initialReports);
  const [packageList, setPackageList] = useState(initialPackages);
  const [programList, setProgramList] = useState(initialPrograms);
  const [payments, setPayments] = useState(initialPayments);
  const [adminUsers, setAdminUsers] = useState(initialAdminUsers);
  const [notifications, setNotifications] = useState(initialNotifications);
  const [testimonials, setTestimonials] = useState(initialTestimonials);
  const [therapists, setTherapists] = useState(initialTherapists);
  const [toast, setToast] = useState("");
  const [formModal, setFormModal] = useState<{ title: string; body: ReactNode } | null>(null);
  const [profileClient, setProfileClient] = useState<Client | null>(null);
  const [profileTab, setProfileTab] = useState("Personal Information");
  const [notificationsOpen, setNotificationsOpen] = useState(false);
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const [clientStatus, setClientStatus] = useState("All statuses");
  const [clientPage, setClientPage] = useState(1);
  const [sortAscending, setSortAscending] = useState(true);
  const [appointmentView, setAppointmentView] = useState<"List" | "Calendar">("List");
  const [assessmentPerson, setAssessmentPerson] = useState("Parent 1");
  const [assessmentSession, setAssessmentSession] = useState("1");
  const [assessmentDate, setAssessmentDate] = useState("2026-12-06");
  const [assessmentNotes, setAssessmentNotes] = useState("");
  const [assessmentValuesByPerson, setAssessmentValuesByPerson] = useState<Record<string, Record<string, BeforeAfter>>>(() => ({
    "Parent 1": createAssessmentValues(),
    "Parent 2": createAssessmentValues(),
    Self: createAssessmentValues(),
    Child: createAssessmentValues(),
  }));
  const [sampleEnabled, setSampleEnabled] = useState(true);
  const [samplePrice, setSamplePrice] = useState(0);
  const [sampleMinimum, setSampleMinimum] = useState(1);
  const [soundEnabled, setSoundEnabled] = useState(false);
  const [notificationFilter, setNotificationFilter] = useState("All");
  const [reportPreview, setReportPreview] = useState<typeof initialReports[number] | null>(null);
  const [testimonialPreview, setTestimonialPreview] = useState<typeof initialTestimonials[number] | null>(null);
  const [settingsSaved, setSettingsSaved] = useState(false);
  const [settingsTimezone, setSettingsTimezone] = useState("Asia/Kolkata (IST)");
  const [calendarMonth, setCalendarMonth] = useState("December 2026");

  const unreadCount = notifications.filter((item) => !item.read).length;
  const assessmentValues = assessmentValuesByPerson[assessmentPerson];
  const filteredClients = useMemo(() => {
    const result = clients.filter((client) => {
      const matchesSearch = `${client.name} ${client.id} ${client.email} ${client.package}`.toLowerCase().includes(search.toLowerCase());
      const matchesStatus = clientStatus === "All statuses" || client.status === clientStatus;
      return matchesSearch && matchesStatus;
    }).sort((a, b) => sortAscending ? a.name.localeCompare(b.name) : b.name.localeCompare(a.name));
    return result;
  }, [clients, clientStatus, search, sortAscending]);
  const pageSize = 5;
  const pageCount = Math.max(1, Math.ceil(filteredClients.length / pageSize));
  const visibleClients = filteredClients.slice((clientPage - 1) * pageSize, clientPage * pageSize);

  function notify(message: string) {
    setToast(message);
    window.setTimeout(() => setToast(""), 3000);
  }

  function changeModule(module: ModuleName) {
    setActiveModule(module);
    setMobileNavOpen(false);
    setSearch("");
  }

  function updateRegistration(id: string, status: Registration["status"]) {
    setRegistrations((items) => items.map((item) => item.id === id ? { ...item, status } : item));
    notify(`Registration ${status.toLowerCase()}.`);
  }

  function updateAppointment(id: string, status: Appointment["status"]) {
    setAppointments((items) => items.map((item) => item.id === id ? { ...item, status } : item));
    notify(`Appointment ${status.toLowerCase()}.`);
  }

  function openAppointmentForm() {
    const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      const data = new FormData(event.currentTarget);
      const record: Appointment = {
        id: `APT-${Date.now().toString().slice(-3)}`,
        name: String(data.get("client")),
        date: String(data.get("date")),
        time: String(data.get("time")),
        timezone: String(data.get("timezone")),
        package: String(data.get("package")),
        status: "Pending",
      };
      setAppointments((items) => [record, ...items]);
      setFormModal(null);
      notify("Appointment added to the demo schedule.");
    };
    setFormModal({
      title: "Add appointment",
      body: <form className="admin-form" onSubmit={handleSubmit}>
        <label>Client<select name="client">{clients.map((client) => <option key={client.id}>{client.name}</option>)}</select></label>
        <label>Package<select name="package">{packageList.filter((item) => item.active).map((item) => <option key={item.name}>{item.name}</option>)}</select></label>
        <div className="admin-form-row"><label>Date<input name="date" type="date" required defaultValue="2026-12-07"/></label><label>Time<input name="time" required defaultValue="10:00 AM"/></label></div>
        <label>Client timezone<select name="timezone"><option>Asia/Kolkata (IST)</option><option>Europe/London (GMT)</option><option>Asia/Dubai (GST)</option><option>America/New_York (EST)</option></select></label>
        <div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={() => setFormModal(null)}>Cancel</button><button className="admin-button primary"><Check size={16}/> Save appointment</button></div>
      </form>,
    });
  }

  function openPackageForm() {
    const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      const data = new FormData(event.currentTarget);
      const record = {
        name: String(data.get("name")),
        description: String(data.get("description")),
        price: Number(data.get("price")),
        sessions: Number(data.get("sessions")),
        duration: String(data.get("duration")),
        active: true,
      };
      setPackageList((items) => [record, ...items]);
      setFormModal(null);
      notify("Package added to the demo catalog.");
    };
    setFormModal({
      title: "Add package",
      body: <form className="admin-form" onSubmit={handleSubmit}>
        <label>Package name<input name="name" required/></label>
        <label>Description<textarea name="description" rows={3} required/></label>
        <div className="admin-form-row"><label>Price (INR)<input name="price" type="number" min="0" required defaultValue="0"/></label><label>Minimum sessions<input name="sessions" type="number" min="1" required defaultValue="7"/></label></div>
        <label>Package duration<input name="duration" required defaultValue="4 weeks"/></label>
        <div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={() => setFormModal(null)}>Cancel</button><button className="admin-button primary"><Check size={16}/> Add package</button></div>
      </form>,
    });
  }

  function openRegistrationDetails(registration: Registration) {
    setFormModal({
      title: `Registration · ${registration.id}`,
      body: <div className="registration-detail-modal">
        <div className="profile-info-grid"><InfoField label="Client name" value={registration.name}/><InfoField label="Age" value={String(registration.age)}/><InfoField label="Package" value={registration.package}/><InfoField label="Submitted" value={registration.submitted}/><InfoField label="Review status" value={registration.status}/></div>
        <p className="admin-muted">Fictional registration data for UI demonstration. Review the submitted details and update the status.</p>
        <div className="admin-form-actions"><button className="admin-button secondary" onClick={() => setFormModal(null)}>Close</button>{registration.status === "Pending" && <><button className="admin-button danger" onClick={() => { updateRegistration(registration.id, "Rejected"); setFormModal(null); }}>Reject</button><button className="admin-button primary" onClick={() => { updateRegistration(registration.id, "Approved"); setFormModal(null); }}><Check size={15}/> Approve</button></>}</div>
      </div>,
    });
  }

  function updateSession(id: string, status: string) {
    setSessions((items) => items.map((item) => item.id === id ? { ...item, status } : item));
    notify(`Session marked ${status.toLowerCase()}.`);
  }

  function updateSessionNotes(id: string, notes: string) {
    setSessions((items) => items.map((item) => item.id === id ? { ...item, notes } : item));
  }

  function openClientForm(existing?: Client) {
    const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      const data = new FormData(event.currentTarget);
      const record: Client = {
        id: existing?.id || `AL-${Date.now().toString().slice(-5)}`,
        name: String(data.get("name")),
        age: Number(data.get("age")),
        gender: String(data.get("gender")),
        phone: String(data.get("phone")),
        email: String(data.get("email")),
        package: String(data.get("package")),
        registered: existing?.registered || "2026-12-06",
        sessions: existing?.sessions || "0 / 7",
        status: existing?.status || "New",
        conditions: existing?.conditions || [],
      };
      setClients((items) => existing ? items.map((item) => item.id === existing.id ? record : item) : [record, ...items]);
      setFormModal(null);
      notify(existing ? "Client details updated." : "Client added.");
    };
    setFormModal({
      title: existing ? "Edit client" : "Add a client",
      body: <form className="admin-form" onSubmit={handleSubmit}>
        <label>Full name<input name="name" required defaultValue={existing?.name}/></label>
        <div className="admin-form-row"><label>Age<input name="age" type="number" min="1" max="120" required defaultValue={existing?.age}/></label><label>Gender<select name="gender" defaultValue={existing?.gender || "Female"}><option>Female</option><option>Male</option><option>Other</option><option>Prefer not to say</option></select></label></div>
        <label>Phone<input name="phone" type="tel" required defaultValue={existing?.phone}/></label>
        <label>Email<input name="email" type="email" required defaultValue={existing?.email}/></label>
        <label>Selected package<select name="package" defaultValue={existing?.package || "Diabetes Support"}>{packageList.map((item) => <option key={item.name}>{item.name}</option>)}</select></label>
        <div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={() => setFormModal(null)}>Cancel</button><button className="admin-button primary"><Check size={16}/> Save client</button></div>
      </form>,
    });
  }

  function openTherapistForm(existing?: (typeof initialTherapists)[number]) {
    const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      const data = new FormData(event.currentTarget);
      const record = {
        id: existing?.id || `TH-${Date.now().toString().slice(-2)}`,
        name: String(data.get("name")), email: String(data.get("email")), phone: String(data.get("phone")),
        role: String(data.get("role")), assigned: existing?.assigned || 0, active: existing?.active ?? true,
      };
      setTherapists((items) => existing ? items.map((item) => item.id === existing.id ? record : item) : [record, ...items]);
      setFormModal(null);
      notify(existing ? "Therapist details updated." : "Therapist added.");
    };
    setFormModal({
      title: existing ? "Edit therapist" : "Add therapist",
      body: <form className="admin-form" onSubmit={handleSubmit}>
        <label>Therapist name<input name="name" required defaultValue={existing?.name}/></label>
        <label>Email<input name="email" type="email" required defaultValue={existing?.email}/></label>
        <label>Contact number<input name="phone" type="tel" required defaultValue={existing?.phone}/></label>
        <label>Role<select name="role" defaultValue={existing?.role || "Energy Therapist"}><option>Lead Therapist</option><option>Energy Therapist</option><option>Client Coordinator</option></select></label>
        <div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={() => setFormModal(null)}>Cancel</button><button className="admin-button primary"><Check size={16}/> Save therapist</button></div>
      </form>,
    });
  }

  function openProfile(client: Client) {
    setProfileTab("Personal Information");
    setProfileClient(client);
  }

  function saveAssessment() {
    notify(`Assessment for ${assessmentPerson} saved as a wellness record.`);
  }

  function resetAssessment() {
    setAssessmentValuesByPerson((items) => ({ ...items, [assessmentPerson]: createAssessmentValues() }));
    setAssessmentNotes("");
    notify("Assessment fields reset.");
  }

  function createReport() {
    const report = { id: `RPT-${Date.now().toString().slice(-3)}`, client: "Meera Subramanian", age: 58, package: "Arthritis / Knee Pain", sessions: "3 / 7", date: "Dec 6, 2026", baseline: "Knee pain · Leg swelling · Hypertension", status: "Draft" };
    setReports((items) => [report, ...items]);
    setReportPreview(report);
    notify("Demonstration report generated.");
  }

  const navLabel = labelFor(activeModule, t);
  const moduleContent = (() => {
    switch (activeModule) {
      case "Dashboard":
        return <DashboardView clients={clients} registrations={registrations} appointments={appointments} notifications={notifications} payments={payments} changeModule={changeModule}/>;
      case "Client Management":
        return <ClientManagement clients={visibleClients} total={filteredClients.length} page={clientPage} pages={pageCount} status={clientStatus} setStatus={(value) => { setClientStatus(value); setClientPage(1); }} setPage={setClientPage} sortAscending={sortAscending} toggleSort={() => setSortAscending((value) => !value)} openProfile={openProfile} editClient={openClientForm} addClient={() => openClientForm()} deleteClient={(client) => { if (window.confirm(`Remove ${client.name} from the demo client records?`)) { setClients((items) => items.filter((item) => item.id !== client.id)); notify(`${client.name} removed from demo records.`); } }}/>;
      case "New Registrations":
        return <RegistrationsView registrations={registrations} onStatus={updateRegistration} openProfile={openRegistrationDetails}/>;
      case "Appointments":
        return <AppointmentsView appointments={appointments} view={appointmentView} setView={setAppointmentView} month={calendarMonth} setMonth={setCalendarMonth} updateStatus={updateAppointment} onAdd={openAppointmentForm}/>;
      case "Therapy Sessions":
      case "Healing Session Management":
        return <SessionsView sessions={sessions} updateSession={updateSession} updateNotes={updateSessionNotes} notify={notify}/>;
      case "Chakra Assessment":
        return <AssessmentView person={assessmentPerson} setPerson={(person) => { setAssessmentPerson(person); setAssessmentValuesByPerson((items) => items[person] ? items : { ...items, [person]: createAssessmentValues() }); }} session={assessmentSession} setSession={setAssessmentSession} date={assessmentDate} setDate={setAssessmentDate} notes={assessmentNotes} setNotes={setAssessmentNotes} values={assessmentValues} setValues={(values) => setAssessmentValuesByPerson((items) => ({ ...items, [assessmentPerson]: values }))} onSave={saveAssessment} onReset={resetAssessment}/>;
      case "Progress Tracking":
        return <ProgressView/>;
      case "Feedback Management":
        return <FeedbackView feedback={feedback} setFeedback={setFeedback} notify={notify}/>;
      case "Healing Reports":
        return <ReportsView reports={reports} onGenerate={createReport} onPreview={setReportPreview} notify={notify}/>;
      case "Reports & Analytics":
        return <AnalyticsView payments={payments}/>;
      case "Package Management":
        return <PackagesView packages={packageList} setPackages={setPackageList} notify={notify} onAdd={openPackageForm}/>;
      case "Healing Program Management":
        return <ProgramsView programs={programList} setPrograms={setProgramList} search={search} notify={notify}/>;
      case "Payment Management":
        return <PaymentsView payments={payments} setPayments={setPayments} search={search} notify={notify}/>;
      case "Free Sample Control":
        return <FreeSampleView enabled={sampleEnabled} setEnabled={setSampleEnabled} price={samplePrice} setPrice={setSamplePrice} minimum={sampleMinimum} setMinimum={setSampleMinimum} notify={notify}/>;
      case "Notifications":
        return <NotificationsView notifications={notifications} setNotifications={setNotifications} filter={notificationFilter} setFilter={setNotificationFilter} sound={soundEnabled} setSound={setSoundEnabled} notify={notify}/>;
      case "Testimonials":
        return <TestimonialsView testimonials={testimonials} setTestimonials={setTestimonials} setPreview={setTestimonialPreview} notify={notify}/>;
      case "Therapist Management":
        return <TherapistsView therapists={therapists} setTherapists={setTherapists} addTherapist={() => openTherapistForm()} editTherapist={openTherapistForm} notify={notify}/>;
      case "Admin Profile & Settings":
        return <SettingsView timezone={settingsTimezone} setTimezone={setSettingsTimezone} saved={settingsSaved} setSaved={setSettingsSaved} notify={notify}/>;
      case "Admin Users & Roles":
        return <AdminUsersView users={adminUsers} setUsers={setAdminUsers} notify={notify}/>;
      case "Audit Logs":
        return <AuditView/>;
    }
  })();

  return <main className="admin-app">
    <aside className={`admin-sidebar ${mobileNavOpen ? "open" : ""}`}>
      <div className="admin-logo-row"><span className="admin-logo"><Flower2 size={22}/></span><span className="admin-logo-copy"><strong>AuraLife</strong><small>HEALER CONSOLE</small></span><button className="admin-close-mobile" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation"><X size={18}/></button></div>
      <div className="admin-sidebar-caption">WORKSPACE</div>
      <nav className="admin-navigation" aria-label="Admin modules">
        {modules.map(({ label, icon: Icon }) => <button key={label} onClick={() => changeModule(label)} className={`admin-nav-item ${activeModule === label ? "selected" : ""}`}>
          <Icon size={17}/><span>{label}</span>{label === "New Registrations" && <em>{registrations.filter((item) => item.status === "Pending").length}</em>}
        </button>)}
      </nav>
      <div className="admin-sidebar-bottom"><div className="admin-help-icon"><CircleHelp size={17}/></div><div><strong>Need a hand?</strong><small>Visit the help center</small></div><ChevronRight size={15}/></div>
    </aside>
    {mobileNavOpen && <button className="admin-mobile-scrim" aria-label="Close navigation" onClick={() => setMobileNavOpen(false)}/>}

    <section className="admin-workspace">
      <header className="admin-topbar">
        <div className="admin-top-left"><button className="admin-menu-toggle" onClick={() => setMobileNavOpen(true)} aria-label="Open navigation"><Menu size={20}/></button><div className="admin-breadcrumb"><span>Workspace</span><ChevronRight size={14}/><strong>{navLabel}</strong></div></div>
        <div className="admin-top-actions">
          <label className="admin-search"><Search size={16}/><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search clients, packages..."/><kbd>⌘ K</kbd></label>
          <div className="admin-popover-wrap">
            <button className="admin-icon-btn notification-trigger" aria-label="Notifications" onClick={() => { setNotificationsOpen((value) => !value); setProfileMenuOpen(false); }}><Bell size={18}/>{unreadCount > 0 && <i>{unreadCount}</i>}</button>
            {notificationsOpen && <div className="admin-popover notification-popover"><div className="admin-popover-title"><strong>Notifications</strong><button onClick={() => setNotifications((items) => items.map((item) => ({ ...item, read: true })))}>Mark all read</button></div>{notifications.slice(0, 4).map((item) => <div className="admin-popover-row" key={item.id}><span className={`notification-dot ${item.read ? "read" : ""}`}/><div><strong>{item.title}</strong><small>{item.time}</small></div></div>)}<button className="admin-popover-link" onClick={() => { changeModule("Notifications"); setNotificationsOpen(false); }}>Open notification center</button></div>}
          </div>
          <LanguageSwitcher/>
          <div className="admin-popover-wrap">
            <button className="admin-profile-trigger" onClick={() => { setProfileMenuOpen((value) => !value); setNotificationsOpen(false); }}><span className="admin-avatar">AR</span><span className="admin-profile-name"><strong>Ananya Raman</strong><small>Administrator</small></span><ChevronDown size={14}/></button>
            {profileMenuOpen && <div className="admin-popover profile-popover"><button onClick={() => { changeModule("Admin Profile & Settings"); setProfileMenuOpen(false); }}>Account settings</button><button onClick={() => notify("This static demo has no sign-out service.")}>Sign out</button></div>}
          </div>
        </div>
      </header>
      <div className="admin-page-content">
        {moduleContent}
        <footer className="admin-footer"><span>© 2026 AuraLife Wellness</span><span>Confidential practice workspace · Demo data only</span></footer>
      </div>
    </section>

    {formModal && <Modal title={formModal.title} onClose={() => setFormModal(null)}>{formModal.body}</Modal>}
    {profileClient && <ClientProfileModal client={profileClient} tab={profileTab} setTab={setProfileTab} onClose={() => setProfileClient(null)} onEdit={() => { setProfileClient(null); openClientForm(profileClient); }}/>}
    {reportPreview && <Modal title="Sample healing report preview" wide onClose={() => setReportPreview(null)}><ReportPreview report={reportPreview} onPrint={() => window.print()}/></Modal>}
    {testimonialPreview && <Modal title="Anonymous testimonial preview" onClose={() => setTestimonialPreview(null)}><div className="anonymous-preview"><ShieldCheck size={22}/><Pill tone={testimonialPreview.approved ? "green" : "amber"}>{testimonialPreview.approved ? "Approved for review" : "Awaiting approval"}</Pill><p>&ldquo;{testimonialPreview.comment}&rdquo;</p><strong>Age {testimonialPreview.age} · {testimonialPreview.category}</strong><small>Preview contains only approved anonymous fields. Client contact details and documents are excluded.</small></div></Modal>}
    {toast && <div className="admin-toast"><CircleCheck size={18}/>{toast}</div>}
  </main>;
}

function DashboardView({ clients, registrations, appointments, notifications, payments, changeModule }: {
  clients: Client[]; registrations: Registration[]; appointments: Appointment[]; notifications: typeof initialNotifications;
  payments: Payment[];
  changeModule: (module: ModuleName) => void;
}) {
  const pending = registrations.filter((item) => item.status === "Pending").length;
  const completed = 86;
  const demoRevenue = payments.filter((payment) => payment.status === "Paid").reduce((total, payment) => total + payment.amount, 0);
  const stats = [
    { title: "Total Clients", value: clients.length + 216, delta: "+12.8%", icon: Users, tone: "mint" },
    { title: "New Registrations", value: pending, delta: "+4 this week", icon: UserPlus, tone: "violet" },
    { title: "Today's Appointments", value: appointments.filter((item) => item.date === "2026-12-06").length, delta: "2 upcoming", icon: CalendarDays, tone: "blue" },
    { title: "Completed Sessions", value: completed, delta: "+18.4%", icon: CircleCheck, tone: "mint" },
    { title: "Pending Sessions", value: 12, delta: "4 today", icon: Clock3, tone: "amber" },
    { title: "Pending Reviews", value: 3, delta: "Needs attention", icon: MessageSquare, tone: "rose" },
    { title: "Reports Generated", value: 42, delta: "+6 this month", icon: FileText, tone: "blue" },
    { title: "Revenue Summary", value: `₹${demoRevenue.toLocaleString("en-IN")}`, delta: "Demo paid records only", icon: CircleDollarSign, tone: "mint" },
  ];
  return <>
    <SectionHeading eyebrow="SUNDAY, DECEMBER 6, 2026" title="Good morning, Ananya" description="Here’s what’s happening at your practice today." action={<button className="admin-button primary" onClick={() => changeModule("New Registrations")}><Plus size={16}/> Review registrations <span className="button-count">{pending}</span></button>}/>
    <div className="admin-stat-grid">{stats.map(({ title, value, delta, icon: Icon, tone }) => <article className="admin-stat-card" key={title}><div className="stat-top"><span>{title}</span><i className={`stat-icon ${tone}`}><Icon size={17}/></i></div><strong className="stat-value">{value}</strong><span className={`stat-delta ${delta.startsWith("+") ? "positive" : ""}`}>{delta}</span></article>)}</div>
    <div className="dashboard-chart-grid">
      <Panel title="Appointment overview" action={<select className="admin-select compact"><option>This week</option><option>This month</option></select>}>
        <div className="chart-legend"><span><i className="legend-booked"/>Appointments</span><span><i className="legend-done"/>Completed</span></div>
        <div className="bar-chart">{appointmentChart.map((day) => <div className="bar-day" key={day.label}><div className="bar-pair"><i style={{ height: `${day.booked * 5}%` }}/><i style={{ height: `${day.done * 5}%` }}/></div><small>{day.label}</small></div>)}</div>
        <div className="chart-footer"><span><strong>72</strong> scheduled sessions</span><Pill tone="green"><ArrowUp size={12}/> 14.2% vs last week</Pill></div>
      </Panel>
      <Panel title="Client registrations" action={<select className="admin-select compact"><option>Last 6 months</option><option>This year</option></select>}>
        <div className="registration-summary"><strong>162</strong><span><ArrowUp size={13}/> 18.6% <small>vs last period</small></span></div>
        <div className="registration-chart">{registrationChart.map((month) => <div className="registration-bar" key={month.label}><i style={{ height: `${month.value * 2.4}px` }}/><small>{month.label}</small></div>)}</div>
      </Panel>
    </div>
    <div className="dashboard-lower-grid">
      <Panel title="Recent registrations" action={<button className="admin-text-btn" onClick={() => changeModule("New Registrations")}>View all <ChevronRight size={14}/></button>}>
        <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CLIENT</th><th>PACKAGE</th><th>SUBMITTED</th><th>STATUS</th><th/></tr></thead><tbody>{registrations.slice(0,4).map((item) => <tr key={item.id}><td><div className="table-person"><span className="person-avatar">{initials(item.name)}</span><span><strong>{item.name}</strong><small>{item.id} · Age {item.age}</small></span></div></td><td>{item.package}</td><td>{item.submitted}</td><td><Pill tone={statusTone(item.status)}>{item.status}</Pill></td><td><button className="admin-icon-btn small" aria-label={`View ${item.name}`} onClick={() => changeModule("New Registrations")}><MoreHorizontal size={17}/></button></td></tr>)}</tbody></table></div>
      </Panel>
      <Panel title="Upcoming appointments" action={<button className="admin-text-btn" onClick={() => changeModule("Appointments")}>Calendar <ChevronRight size={14}/></button>}>
        <div className="upcoming-list">{appointments.slice(0,4).map((item) => <div className="upcoming-row" key={item.id}><div className="upcoming-time"><strong>{item.time}</strong><small>{dateLabel(item.date)}</small></div><span className="upcoming-separator"/><div className="upcoming-person"><strong>{item.name}</strong><small>{item.package}</small></div><Pill tone={statusTone(item.status)}>{item.status}</Pill></div>)}</div>
      </Panel>
    </div>
    <div className="dashboard-bottom-grid">
      <Panel title="Recent notifications" action={<button className="admin-text-btn" onClick={() => changeModule("Notifications")}>View all <ChevronRight size={14}/></button>}>
        {notifications.slice(0,3).map((item) => <div className="simple-notification" key={item.id}><span className={`notification-dot ${item.read ? "read" : ""}`}/><div><strong>{item.title}</strong><small>{item.category} · {item.time}</small></div></div>)}
      </Panel>
      <Panel title="Pending actions">
        <button className="action-list-item" onClick={() => changeModule("New Registrations")}><span className="action-icon amber"><UserPlus size={16}/></span><span><strong>{pending} registrations to review</strong><small>Review submitted client details</small></span><ChevronRight size={16}/></button>
        <button className="action-list-item" onClick={() => changeModule("Feedback Management")}><span className="action-icon violet"><MessageSquare size={16}/></span><span><strong>3 feedback reviews pending</strong><small>Moderate client feedback</small></span><ChevronRight size={16}/></button>
        <button className="action-list-item" onClick={() => changeModule("Therapy Sessions")}><span className="action-icon blue"><Clock3 size={16}/></span><span><strong>4 session follow-ups due</strong><small>Check client wellness updates</small></span><ChevronRight size={16}/></button>
      </Panel>
    </div>
    <p className="wellness-note"><ShieldCheck size={15}/> This workspace contains demonstration data. Revenue is calculated only from mock records marked Paid; no payment is processed. Energy therapy records are wellness notes and not medical diagnoses.</p>
  </>;
}

function ClientManagement({ clients, total, page, pages, status, setStatus, setPage, sortAscending, toggleSort, openProfile, editClient, addClient, deleteClient }: {
  clients: Client[]; total: number; page: number; pages: number; status: string; setStatus: (value: string) => void;
  setPage: (page: number) => void; sortAscending: boolean; toggleSort: () => void; openProfile: (client: Client) => void;
  editClient: (client: Client) => void; addClient: () => void; deleteClient: (client: Client) => void;
}) {
  return <>
    <SectionHeading eyebrow="PEOPLE & CARE" title="Client Management" description="Manage client profiles, care plans, and session progress." action={<button className="admin-button primary" onClick={addClient}><Plus size={16}/> Add client</button>}/>
    <div className="admin-toolbar"><div className="toolbar-search"><Search size={16}/><span>Search by name, ID, email or package using the top search</span></div><label className="filter-control"><Filter size={15}/><select className="admin-select" value={status} onChange={(event) => setStatus(event.target.value)}><option>All statuses</option><option>New</option><option>Active</option><option>Completed</option><option>On hold</option></select></label><button className="admin-button secondary"><SlidersHorizontal size={15}/> Filters</button></div>
    <Panel title={`All clients · ${total}`}>
      <div className="admin-table-wrap"><table className="admin-table client-table"><thead><tr><th>CLIENT ID</th><th><button className="th-sort" onClick={toggleSort}>CLIENT NAME {sortAscending ? <ArrowDown size={12}/> : <ArrowUp size={12}/>}</button></th><th>AGE / GENDER</th><th>CONTACT</th><th>PACKAGE</th><th>REGISTERED</th><th>SESSIONS</th><th>STATUS</th><th/></tr></thead>
        <tbody>{clients.map((client) => <tr key={client.id}><td className="mono">{client.id}</td><td><div className="table-person"><span className="person-avatar">{initials(client.name)}</span><strong>{client.name}</strong></div></td><td>{client.age} · {client.gender}</td><td><span className="contact-lines">{client.phone}<small>{client.email}</small></span></td><td>{client.package}</td><td>{client.registered}</td><td><span className="progress-cell"><i><b style={{ width: `${sessionPercent(client.sessions)}%` }}/></i>{client.sessions}</span></td><td><Pill tone={statusTone(client.status)}>{client.status}</Pill></td><td><div className="row-actions"><button className="admin-icon-btn small" title="View profile" onClick={() => openProfile(client)}><Eye size={15}/></button><button className="admin-icon-btn small" title="Edit client" onClick={() => editClient(client)}><Pencil size={15}/></button><button className="admin-icon-btn small reject" title="Delete client" onClick={() => deleteClient(client)}><Trash2 size={14}/></button></div></td></tr>)}
        {!clients.length && <tr><td colSpan={9}><EmptyState title="No clients found" copy="Try a different search or status filter."/></td></tr>}</tbody>
      </table></div>
      <Pagination page={page} pages={pages} total={total} pageSize={5} setPage={setPage}/>
    </Panel>
    <p className="wellness-note"><ShieldCheck size={15}/> Client details shown here are fictional demonstration records. Handle real wellness information with care and consent.</p>
  </>;
}

function RegistrationsView({ registrations, onStatus, openProfile }: { registrations: Registration[]; onStatus: (id: string, status: Registration["status"]) => void; openProfile: (registration: Registration) => void }) {
  return <>
    <SectionHeading eyebrow="INTAKE WORKFLOW" title="New Registrations" description="Review recently submitted intake forms before adding clients to your practice." action={<Pill tone="amber">{registrations.filter((item) => item.status === "Pending").length} awaiting review</Pill>}/>
    <Panel title="Recent submissions" action={<select className="admin-select compact"><option>All submissions</option><option>Today</option><option>This week</option></select>}>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REGISTRATION</th><th>CLIENT</th><th>AGE</th><th>SELECTED PACKAGE</th><th>SUBMITTED</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{registrations.map((item) => <tr key={item.id}><td className="mono">{item.id}</td><td><strong>{item.name}</strong></td><td>{item.age}</td><td>{item.package}</td><td>{item.submitted}</td><td><Pill tone={statusTone(item.status)}>{item.status}</Pill></td><td><div className="row-actions"><button className="admin-button tiny secondary" onClick={() => openProfile(item)}>View details</button>{item.status === "Pending" && <><button className="admin-icon-btn small approve" title="Approve" onClick={() => onStatus(item.id, "Approved")}><Check size={15}/></button><button className="admin-icon-btn small reject" title="Reject" onClick={() => onStatus(item.id, "Rejected")}><X size={15}/></button></>}</div></td></tr>)}</tbody></table></div>
    </Panel>
    <div className="registration-note"><ShieldCheck size={18}/><span><strong>Review before approval</strong><small>Check contact details, selected care plan, and consent before moving a registration into client management.</small></span></div>
  </>;
}

function AppointmentsView({ appointments, view, setView, month, setMonth, updateStatus, onAdd }: {
  appointments: Appointment[]; view: "List" | "Calendar"; setView: (view: "List" | "Calendar") => void;
  month: string; setMonth: (month: string) => void; updateStatus: (id: string, status: Appointment["status"]) => void; onAdd: () => void;
}) {
  return <>
    <SectionHeading eyebrow="SCHEDULE & CARE" title="Appointments" description="Coordinate client sessions across locations and time zones." action={<button className="admin-button primary" onClick={onAdd}><Plus size={16}/> Add appointment</button>}/>
    <div className="admin-toolbar"><div className="view-switch"><button className={view === "List" ? "active" : ""} onClick={() => setView("List")}><List size={15}/> List</button><button className={view === "Calendar" ? "active" : ""} onClick={() => setView("Calendar")}><CalendarDays size={15}/> Calendar</button></div><button className="admin-button secondary"><Filter size={15}/> Filter</button><button className="admin-button secondary"><Download size={15}/> Export</button></div>
    {view === "List" ? <Panel title="Scheduled sessions">
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CLIENT</th><th>DATE / TIME</th><th>CLIENT TIME ZONE</th><th>PACKAGE</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{appointments.map((item) => <tr key={item.id}><td><div className="table-person"><span className="person-avatar">{initials(item.name)}</span><strong>{item.name}</strong></div></td><td><strong>{item.date}</strong><small className="table-subline">{item.time}</small></td><td>{item.timezone}</td><td>{item.package}</td><td><Pill tone={statusTone(item.status)}>{item.status}</Pill></td><td><div className="row-actions">{item.status === "Pending" && <button className="admin-button tiny primary" onClick={() => updateStatus(item.id, "Confirmed")}>Confirm</button>}<button className="admin-icon-btn small" title="Reschedule" onClick={() => { updateStatus(item.id, "Pending"); setMonth("Rescheduled · "+month); }}><CalendarDays size={15}/></button><button className="admin-icon-btn small reject" title="Cancel" onClick={() => updateStatus(item.id, "Cancelled")}><X size={15}/></button></div></td></tr>)}</tbody></table></div>
    </Panel> : <Panel title="December 2026 calendar" action={<div className="calendar-month"><button className="admin-icon-btn small" onClick={() => setMonth("November 2026")}><ChevronLeft size={16}/></button><strong>{month}</strong><button className="admin-icon-btn small" onClick={() => setMonth("January 2027")}><ChevronRight size={16}/></button></div>}>
      <div className="calendar-grid">{["Mon","Tue","Wed","Thu","Fri","Sat","Sun"].map((day) => <strong className="calendar-day-head" key={day}>{day}</strong>)}{Array.from({ length: 35 }, (_, index) => {
        const day = index;
        const matched = appointments.filter((item) => Number(item.date.slice(-2)) === day);
        return <div className={`calendar-cell ${day < 1 || day > 31 ? "outside" : ""}`} key={index}><span>{day < 1 ? 30 + day : day > 31 ? day - 31 : day}</span>{matched.map((item) => <button className={`calendar-event ${statusTone(item.status)}`} key={item.id} onClick={() => window.alert(`${item.name} · ${item.time}`)}>{item.time} {item.name.split(" ")[0]}</button>)}</div>;
      })}</div>
    </Panel>}
    <p className="wellness-note"><Clock3 size={15}/> Check each client’s local time zone before confirming or rescheduling an appointment.</p>
  </>;
}

function SessionsView({ sessions, updateSession, updateNotes, notify }: { sessions: TherapySession[]; updateSession: (id: string, status: string) => void; updateNotes: (id: string, notes: string) => void; notify: (message: string) => void }) {
  return <>
    <SectionHeading eyebrow="7-SESSION TRANSFORMATION PROTOCOL" title="Therapy Sessions" description="Track session completion, private practitioner notes, and optional follow-ups." action={<button className="admin-button secondary" onClick={() => notify("Session history is displayed in this demo view.")}><Clock3 size={16}/> Session history</button>}/>
    <div className="session-summary-strip"><span><strong>4</strong> clients in protocol</span><span><strong>12</strong> sessions scheduled this week</span><span><strong>4</strong> 24-hour check-ins due</span><Pill tone="blue">Sessions 1–7+</Pill></div>
    <Panel title="Active session plans">
      <div className="admin-table-wrap"><table className="admin-table sessions-table"><thead><tr><th>CLIENT / PACKAGE</th><th>SESSION</th><th>DATE</th><th>BEFORE STATE</th><th>AFTER STATE</th><th>PRIVATE THERAPIST NOTES</th><th>STATUS / FOLLOW-UP</th><th>ACTIONS</th></tr></thead>
        <tbody>{sessions.map((item) => <tr key={item.id}>
          <td><div className="table-person"><span className="person-avatar">{initials(item.client)}</span><span><strong>{item.client}</strong><small>{item.package}</small></span></div></td>
          <td><div className="session-stepper"><span className="step-count">S{item.session}</span><i><b style={{ width: `${item.session / 7 * 100}%` }}/></i><small>/ 7</small></div></td>
          <td>{item.date}</td><td>{item.before}</td><td>{item.after}</td>
          <td><input className="session-note-input" aria-label={`Practitioner notes for ${item.client}`} value={item.notes} onChange={(event) => updateNotes(item.id, event.target.value)}/></td>
          <td><Pill tone={statusTone(item.status)}>{item.status}</Pill><small className="table-subline">{item.followUp}</small></td>
          <td><div className="row-actions"><button className="admin-button tiny secondary" onClick={() => notify(`${item.client}: session history opened.`)}>History</button>{item.status !== "Completed" && <button className="admin-button tiny primary" onClick={() => updateSession(item.id, item.status === "Scheduled" ? "In progress" : "Completed")}>{item.status === "Scheduled" ? "Start" : "Mark complete"}</button>}<button className="admin-icon-btn small" title="Save session" onClick={() => notify("Session notes saved to this demo.")}><Check size={15}/></button></div></td>
        </tr>)}</tbody>
      </table></div>
    </Panel>
    <div className="dashboard-lower-grid"><Panel title="Post-session workflow"><div className="workflow-item"><span className="workflow-number">01</span><div><strong>Complete session record</strong><small>Record before / after chakra states and private notes.</small></div><button className="admin-text-btn" onClick={() => notify("Open Chakra Assessment from the sidebar.")}>Open assessment <ChevronRight size={14}/></button></div><div className="workflow-item"><span className="workflow-number">02</span><div><strong>Send optional 24-hour check-in</strong><small>Sessions 1–6 check-in; skipping does not block progress.</small></div><Pill tone="amber">Optional</Pill></div><div className="workflow-item"><span className="workflow-number">03</span><div><strong>Collect final transformation review</strong><small>Request after session 7 completion.</small></div><Pill tone="violet">Session 7</Pill></div></Panel><Panel title="Protocol reminder"><p className="admin-muted">Progress tracking is based on client-reported experience and practitioner wellness notes. This dashboard does not provide medical diagnosis or treatment advice.</p></Panel></div>
  </>;
}

function AssessmentView({ person, setPerson, session, setSession, date, setDate, notes, setNotes, values, setValues, onSave, onReset }: {
  person: string; setPerson: (value: string) => void; session: string; setSession: (value: string) => void; date: string; setDate: (value: string) => void;
  notes: string; setNotes: (value: string) => void; values: Record<string, BeforeAfter>; setValues: (value: Record<string, BeforeAfter>) => void;
  onSave: () => void; onReset: () => void;
}) {
  return <>
    <SectionHeading eyebrow="PRACTITIONER WELLNESS RECORD" title="Chakra Assessment" description="Record a separate before-and-after wellness assessment for each listed energy location." action={<Pill tone="blue"><ShieldCheck size={13}/> Private practitioner notes</Pill>}/>
    <div className="assessment-toolbar"><label>Client<select className="admin-select"><option>Meera Subramanian · AL-48219</option><option>Lakshmi Narayanan · AL-48212</option></select></label><label>Assessment for<select className="admin-select" value={person} onChange={(event) => setPerson(event.target.value)}><option>Parent 1</option><option>Parent 2</option><option>Self</option><option>Child</option></select></label><label>Session number<select className="admin-select" value={session} onChange={(event) => setSession(event.target.value)}>{Array.from({ length: 12 }, (_, index) => <option key={index + 1}>{index + 1}</option>)}</select></label><label>Assessment date<input className="admin-input" type="date" value={date} onChange={(event) => setDate(event.target.value)}/></label></div>
    <Panel title={`Assessment locations · ${assessmentLocations.length}`}>
      <div className="assessment-legend">{chakraStates.map((state) => <span key={state}><i className={stateClass(state)}/>{state}</span>)}</div>
      <div className="admin-table-wrap"><table className="admin-table assessment-table"><thead><tr><th>ENERGY LOCATION</th><th>BEFORE HEALING STATUS</th><th>AFTER HEALING STATUS</th><th>CHANGE</th></tr></thead><tbody>{assessmentLocations.map((location) => {
        const value = values[location] || { before: chakraStates[0], after: chakraStates[4] };
        return <tr key={location}><td><span className="chakra-location"><span className={`chakra-mark ${stateClass(value.before)}`}/><strong>{location}</strong></span></td><td><select className={`chakra-select ${stateClass(value.before)}`} value={value.before} onChange={(event) => setValues({ ...values, [location]: { ...value, before: event.target.value } })}>{chakraStates.map((state) => <option key={state}>{state}</option>)}</select></td><td><select className={`chakra-select ${stateClass(value.after)}`} value={value.after} onChange={(event) => setValues({ ...values, [location]: { ...value, after: event.target.value } })}>{chakraStates.map((state) => <option key={state}>{state}</option>)}</select></td><td><Pill tone={value.before === value.after ? "neutral" : "green"}>{value.before === value.after ? "No change" : `${value.before} → ${value.after}`}</Pill></td></tr>;
      })}</tbody></table></div>
      <label className="assessment-notes">Therapist private notes<textarea rows={4} value={notes} onChange={(event) => setNotes(event.target.value)} placeholder="Add private notes about the cleansing / energizing protocol used..."/></label>
      <div className="admin-form-actions"><button className="admin-button secondary" onClick={onReset}><Trash2 size={15}/> Reset</button><button className="admin-button primary" onClick={onSave}><Check size={15}/> Save assessment</button></div>
    </Panel>
    <p className="wellness-note"><ShieldCheck size={15}/> These entries are wellness assessment records, not medical diagnoses. Parent 1 and Parent 2 assessments are kept separate.</p>
  </>;
}

function ProgressView() {
  const values = [20, 32, 38, 48, 62, 71, 84];
  return <>
    <SectionHeading eyebrow="CLIENT WELLNESS JOURNEY" title="Progress Tracking" description="Review session-by-session updates and practitioner-recorded before / after comparisons." action={<select className="admin-select"><option>Meera Subramanian</option><option>Arun Prakash</option><option>Lakshmi Narayanan</option></select>}/>
    <div className="progress-overview"><div><span>Package completion</span><strong>3 of 7 sessions</strong><i><b style={{ width: "43%" }}/></i><small>Transformation protocol is in progress</small></div><div><span>Client-reported wellbeing</span><strong>Improving gradually</strong><Pill tone="green">Based on check-ins</Pill></div><div><span>Next session</span><strong>Dec 8, 2026 · 10:00 AM</strong><small>Session 4 · Asia/Kolkata</small></div></div>
    <div className="dashboard-chart-grid"><Panel title="Session-wise reported improvement" action={<Pill tone="blue">Client self-report</Pill>}><div className="progress-chart">{values.map((value, index) => <div className="progress-chart-col" key={index}><span>{value}%</span><i style={{ height: `${value * 2}px` }}/><small>Session {index + 1}</small></div>)}</div><div className="progress-legend"><i/>Reported improvement trend · demonstration only</div></Panel><Panel title="Chakra state trend"><div className="chart-empty-state"><div className="mini-line-chart"><svg viewBox="0 0 300 130" role="img" aria-label="Illustrative chakra state trend chart"><path d="M5 108 C45 95,35 50,80 68 S120 88,150 48 S200 57,220 31 S260 53,295 15" fill="none" stroke="#688f76" strokeWidth="3"/><path d="M5 108 C45 95,35 50,80 68 S120 88,150 48 S200 57,220 31 S260 53,295 15" fill="url(#chart-fill)" stroke="none" opacity=".13"/><defs><linearGradient id="chart-fill" x1="0" x2="0" y1="0" y2="1"><stop stopColor="#688f76"/><stop offset="1" stopColor="#fff"/></linearGradient></defs></svg><div className="chart-axis"><span>Session 1</span><span>Session 7</span></div></div><p>Visual comparison of practitioner-recorded wellness states across completed sessions.</p></div></Panel></div>
    <Panel title="Session history"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>SESSION</th><th>DATE</th><th>BEFORE-STATE</th><th>AFTER-STATE</th><th>CLIENT CHECK-IN</th><th>NOTES</th></tr></thead><tbody>{Array.from({ length: 7 }, (_, index) => <tr key={index}><td><Pill tone={index < 3 ? "green" : "neutral"}>Session {index + 1}</Pill></td><td>{index < 3 ? `Dec ${6 - index * 2}, 2026` : "Upcoming"}</td><td>{index < 3 ? "Congestion · 4 locations" : "—"}</td><td>{index < 3 ? "Balanced · 3 locations" : "—"}</td><td>{index === 0 ? "Received" : index < 3 ? "Optional check-in" : "Not due"}</td><td>{index < 3 ? "Private practitioner note saved" : "—"}</td></tr>)}</tbody></table></div></Panel>
  </>;
}

function AnalyticsView({ payments }: { payments: typeof initialPayments }) {
  const scheduled = appointmentChart.reduce((total, day) => total + day.booked, 0);
  const completed = appointmentChart.reduce((total, day) => total + day.done, 0);
  const paidRevenue = payments.filter((payment) => payment.status === "Paid").reduce((total, payment) => total + payment.amount, 0);
  return <>
    <SectionHeading eyebrow="DEMO REPORTING" title="Reports & Analytics" description="Sample practice activity metrics and static charts for frontend review."/>
    <div className="report-disclaimer"><ChartNoAxesCombined size={18}/><span><strong>Illustrative analytics only</strong><small>These charts use sample values and should not be used for operational or financial decisions.</small></span></div>
    <div className="admin-stat-grid three-stats"><StatSimple label="Mock appointments" value={scheduled} icon={CalendarDays}/><StatSimple label="Mock completed" value={completed} icon={CircleCheck}/><StatSimple label="Mock paid amount" value={`₹${paidRevenue.toLocaleString("en-IN")}`} icon={CircleDollarSign}/></div>
    <div className="dashboard-chart-grid">
      <Panel title="Weekly appointment volume"><div className="chart-legend"><span><i className="legend-booked"/>Scheduled</span><span><i className="legend-done"/>Completed</span></div><div className="bar-chart">{appointmentChart.map((day) => <div className="bar-day" key={day.label}><div className="bar-pair"><i style={{ height: `${day.booked * 5}%` }}/><i style={{ height: `${day.done * 5}%` }}/></div><small>{day.label}</small></div>)}</div></Panel>
      <Panel title="Monthly registrations"><div className="registration-chart">{registrationChart.map((month) => <div className="registration-bar" key={month.label}><i style={{ height: `${month.value * 2.4}px` }}/><small>{month.label}</small></div>)}</div></Panel>
    </div>
  </>;
}

function FeedbackView({ feedback, setFeedback, notify }: { feedback: typeof initialFeedback; setFeedback: (items: typeof initialFeedback) => void; notify: (message: string) => void }) {
  function setStatus(id: string, status: string) {
    setFeedback(feedback.map((item) => item.id === id ? { ...item, status } : item));
    notify(`Feedback ${status.toLowerCase()}.`);
  }
  return <>
    <SectionHeading eyebrow="CLIENT VOICE" title="Feedback Management" description="Review optional check-ins and mandatory end-of-cycle transformation feedback."/>
    <div className="feedback-filter-row"><Pill tone="amber">{feedback.filter((item) => item.status === "Pending").length} awaiting review</Pill><Pill tone="blue">24-hour check-ins · Sessions 1–6</Pill><Pill tone="violet">Final review · After session 7</Pill></div>
    <div className="feedback-list">{feedback.map((item) => <article className="feedback-card" key={item.id}><div className="feedback-card-top"><div className="table-person"><span className="person-avatar">{initials(item.client)}</span><span><strong>{item.client}</strong><small>{item.package} · Session {item.session} · {item.date}</small></span></div><Pill tone={statusTone(item.status)}>{item.status}</Pill></div><div className="star-row">{Array.from({ length: 5 }, (_, index) => <Star key={index} size={15} fill={index < item.rating ? "#d9b760" : "none"} color={index < item.rating ? "#d9b760" : "#cbd2cd"}/>)}</div><p className="feedback-comment">&ldquo;{item.comment}&rdquo;</p><div className="feedback-followup"><Clock3 size={14}/>{item.followUp}</div><div className="feedback-actions"><button className="admin-button secondary" onClick={() => notify(`Feedback from ${item.client} opened.`)}><Eye size={15}/> View feedback</button>{item.status === "Pending" && <><button className="admin-button secondary" onClick={() => setStatus(item.id, "Follow-up")}><MessageSquare size={15}/> Mark for follow-up</button><button className="admin-button primary" onClick={() => setStatus(item.id, "Approved")}><Check size={15}/> Approve</button><button className="admin-icon-btn reject" title="Reject feedback" onClick={() => setStatus(item.id, "Rejected")}><X size={15}/></button></>}</div></article>)}</div>
  </>;
}

function ReportsView({ reports, onGenerate, onPreview, notify }: { reports: typeof initialReports; onGenerate: () => void; onPreview: (report: typeof initialReports[number]) => void; notify: (message: string) => void }) {
  return <>
    <SectionHeading eyebrow="DOCUMENTS & SUMMARIES" title="Healing Reports" description="Create demonstration wellness summaries for milestones and completed packages." action={<button className="admin-button primary" onClick={onGenerate}><Plus size={16}/> Generate report</button>}/>
    <div className="report-disclaimer"><ShieldCheck size={19}/><span><strong>Demonstration reports only</strong><small>Sample summaries are wellness documents, not medical reports, diagnoses, or treatment recommendations.</small></span></div>
    <Panel title={`Generated reports · ${reports.length}`} action={<button className="admin-button secondary" onClick={() => notify("Report list exported in this demo.")}><Download size={15}/> Export list</button>}>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REPORT ID</th><th>CLIENT</th><th>PACKAGE</th><th>SESSIONS</th><th>GENERATED</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{reports.map((report) => <tr key={report.id}><td className="mono">{report.id}</td><td>{report.client}</td><td>{report.package}</td><td>{report.sessions}</td><td>{report.date}</td><td><Pill tone={statusTone(report.status)}>{report.status}</Pill></td><td><div className="row-actions"><button className="admin-icon-btn small" title="Preview PDF" onClick={() => onPreview(report)}><Eye size={15}/></button><button className="admin-icon-btn small" title="Download sample report" onClick={() => { onPreview(report); notify("Use Print → Save as PDF to download this sample."); }}><Download size={15}/></button><button className="admin-icon-btn small" title="Share report (mock)" onClick={() => notify("Demo share link copied.")}><MoreHorizontal size={15}/></button></div></td></tr>)}</tbody></table></div>
    </Panel>
  </>;
}

function PackagesView({ packages, setPackages, notify, onAdd }: { packages: typeof initialPackages; setPackages: (items: typeof initialPackages) => void; notify: (message: string) => void; onAdd: () => void }) {
  return <>
    <SectionHeading eyebrow="SERVICES & PRICING" title="Package Management" description="Edit sample prices, protocol minimums, duration, and package availability." action={<button className="admin-button primary" onClick={onAdd}><Plus size={16}/> Add package</button>}/>
    <div className="package-warning"><CircleDollarSign size={17}/><span>Prices are sample configuration values in INR. Changes remain in this browser session only.</span></div>
    <Panel title="Healing packages"><div className="admin-table-wrap"><table className="admin-table package-table"><thead><tr><th>PACKAGE NAME</th><th>DESCRIPTION</th><th>PRICE (INR)</th><th>MIN. SESSIONS</th><th>DURATION</th><th>STATUS</th><th/></tr></thead><tbody>{packages.map((item, index) => <tr key={item.name}><td><div className="package-name-cell"><span className="package-mini-icon"><Flower2 size={16}/></span><strong>{item.name}</strong></div></td><td><input className="package-description-input" aria-label={`${item.name} description`} value={item.description} onChange={(event) => setPackages(packages.map((record, row) => row === index ? { ...record, description: event.target.value } : record))}/></td><td><label className="money-input"><span>₹</span><input type="number" min="0" value={item.price} aria-label={`${item.name} price`} onChange={(event) => setPackages(packages.map((record, row) => row === index ? { ...record, price: Number(event.target.value) } : record))}/></label></td><td><input className="number-input" type="number" min="1" value={item.sessions} aria-label={`${item.name} minimum sessions`} onChange={(event) => setPackages(packages.map((record, row) => row === index ? { ...record, sessions: Number(event.target.value) } : record))}/></td><td>{item.duration}</td><td><button className={`toggle ${item.active ? "on" : ""}`} aria-label={`${item.active ? "Deactivate" : "Activate"} ${item.name}`} onClick={() => setPackages(packages.map((record, row) => row === index ? { ...record, active: !record.active } : record))}><i/></button><small className="toggle-label">{item.active ? "Active" : "Inactive"}</small></td><td><button className="admin-icon-btn small" title="Save package" onClick={() => notify(`${item.name} settings saved.`)}><Check size={15}/></button></td></tr>)}</tbody></table></div></Panel>
    <p className="wellness-note"><CircleHelp size={15}/> Keep descriptions supportive and avoid claims of medical cures or guaranteed outcomes.</p>
  </>;
}

function ProgramsView({ programs, setPrograms, search, notify }: {
  programs: typeof initialPrograms;
  setPrograms: (items: typeof initialPrograms) => void;
  search: string;
  notify: (message: string) => void;
}) {
  const filtered = programs.filter((item) => `${item.id} ${item.name} ${item.focus} ${item.description}`.toLowerCase().includes(search.toLowerCase()));
  return <>
    <SectionHeading eyebrow="PUBLIC WELLNESS CATALOG" title="Healing Program Management" description="Review sample program descriptions, session plans, and visibility."/>
    <div className="report-disclaimer"><ShieldCheck size={18}/><span><strong>Frontend demo catalog</strong><small>Program content is illustrative. Avoid medical claims; availability and actual arrangements are not configured.</small></span></div>
    <Panel title={`Programs · ${filtered.length}`}>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>PROGRAM</th><th>WELLNESS FOCUS</th><th>DESCRIPTION</th><th>PLAN</th><th>VISIBILITY</th><th/></tr></thead><tbody>
        {filtered.map((program) => <tr key={program.id}>
          <td><strong>{program.name}</strong><small className="table-subline">{program.id}</small></td>
          <td>{program.focus}</td>
          <td><input className="package-description-input" aria-label={`${program.name} description`} value={program.description} onChange={(event) => setPrograms(programs.map((item) => item.id === program.id ? { ...item, description: event.target.value } : item))}/></td>
          <td>{program.sessions} sessions · {program.duration}</td>
          <td><Pill tone={program.active ? "green" : "neutral"}>{program.active ? "Visible" : "Hidden"}</Pill></td>
          <td><div className="row-actions"><button className="admin-button tiny secondary" onClick={() => notify(`${program.name}: ${program.sessions} illustrative sessions over ${program.duration}.`)}><Eye size={14}/> Details</button><button className="admin-button tiny secondary" onClick={() => { setPrograms(programs.map((item) => item.id === program.id ? { ...item, active: !item.active } : item)); notify("Program visibility changed in this demo."); }}>{program.active ? "Hide" : "Show"}</button></div></td>
        </tr>)}
        {!filtered.length && <tr><td colSpan={6}><EmptyState title="No programs found" copy="Try a different search term."/></td></tr>}
      </tbody></table></div>
    </Panel>
    <p className="wellness-note"><ShieldCheck size={15}/> Edits are held in temporary page state and reset on refresh. Package pricing is managed separately.</p>
  </>;
}

function PaymentsView({ payments, setPayments, search, notify }: {
  payments: typeof initialPayments;
  setPayments: (items: typeof initialPayments) => void;
  search: string;
  notify: (message: string) => void;
}) {
  const [filter, setFilter] = useState("All statuses");
  const filtered = payments.filter((payment) => {
    const matchesSearch = `${payment.id} ${payment.client} ${payment.package}`.toLowerCase().includes(search.toLowerCase());
    return matchesSearch && (filter === "All statuses" || payment.status === filter);
  });
  const paidTotal = payments.filter((payment) => payment.status === "Paid").reduce((total, payment) => total + payment.amount, 0);
  return <>
    <SectionHeading eyebrow="DEMO RECORDS ONLY" title="Payment Management" description="Review fictional payment entries. This module has no payment processor or financial integration."/>
    <div className="report-disclaimer"><CircleDollarSign size={18}/><span><strong>No real payments are processed</strong><small>Amounts are sample INR values. Never treat this static screen as a receipt or accounting record.</small></span></div>
    <div className="admin-stat-grid three-stats"><StatSimple label="Mock paid total" value={`₹${paidTotal.toLocaleString("en-IN")}`} icon={CircleDollarSign}/><StatSimple label="Paid entries" value={payments.filter((item) => item.status === "Paid").length} icon={CircleCheck}/><StatSimple label="Pending entries" value={payments.filter((item) => item.status === "Pending").length} icon={Clock3}/></div>
    <Panel title={`Payment entries · ${filtered.length}`} action={<label className="filter-control"><Filter size={14}/><select className="admin-select" value={filter} onChange={(event) => setFilter(event.target.value)}><option>All statuses</option><option>Paid</option><option>Pending</option><option>Refunded</option></select></label>}>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>REFERENCE</th><th>CLIENT</th><th>PACKAGE</th><th>AMOUNT (INR)</th><th>DATE</th><th>METHOD</th><th>STATUS</th></tr></thead><tbody>
        {filtered.map((payment) => <tr key={payment.id}><td className="mono">{payment.id}</td><td>{payment.client}</td><td>{payment.package}</td><td>₹{payment.amount.toLocaleString("en-IN")}</td><td>{payment.date}</td><td>{payment.method}</td><td><select className="admin-select compact" aria-label={`${payment.id} demo status`} value={payment.status} onChange={(event) => { setPayments(payments.map((item) => item.id === payment.id ? { ...item, status: event.target.value as Payment["status"] } : item)); notify("Demo payment status updated; no transaction was made."); }}><option>Paid</option><option>Pending</option><option>Refunded</option></select></td></tr>)}
        {!filtered.length && <tr><td colSpan={7}><EmptyState title="No payment entries found" copy="Try another search or status."/></td></tr>}
      </tbody></table></div>
    </Panel>
  </>;
}

function AdminUsersView({ users, setUsers, notify }: {
  users: typeof initialAdminUsers;
  setUsers: (items: typeof initialAdminUsers) => void;
  notify: (message: string) => void;
}) {
  return <>
    <SectionHeading eyebrow="DEMO ACCESS DIRECTORY" title="Admin Users & Roles" description="Manage sample workspace roles and account status for this UI demonstration."/>
    <div className="report-disclaimer"><ShieldCheck size={18}/><span><strong>Not an access-control system</strong><small>Role edits affect only temporary page state. This frontend demo does not authenticate users or enforce permissions.</small></span></div>
    <Panel title={`Workspace users · ${users.length}`}>
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>USER</th><th>EMAIL</th><th>ROLE</th><th>STATUS</th></tr></thead><tbody>
        {users.map((user) => <tr key={user.id}><td><div className="table-person"><span className="person-avatar">{initials(user.name)}</span><span><strong>{user.name}</strong><small>{user.id}</small></span></div></td><td>{user.email}</td><td><select className="admin-select" value={user.role} onChange={(event) => { setUsers(users.map((item) => item.id === user.id ? { ...item, role: event.target.value } : item)); notify("Demo role updated in this page session."); }}><option>Administrator</option><option>Therapist</option><option>Coordinator</option><option>Read-only</option></select></td><td><button className={`toggle ${user.status === "Active" ? "on" : ""}`} aria-label={`Set ${user.name} ${user.status === "Active" ? "inactive" : "active"}`} onClick={() => { setUsers(users.map((item) => item.id === user.id ? { ...item, status: item.status === "Active" ? "Inactive" : "Active" } : item)); notify("Demo user status updated."); }}><i/></button><small className="toggle-label">{user.status}</small></td></tr>)}
      </tbody></table></div>
    </Panel>
  </>;
}

function FreeSampleView({ enabled, setEnabled, price, setPrice, minimum, setMinimum, notify }: {
  enabled: boolean; setEnabled: (value: boolean) => void; price: number; setPrice: (value: number) => void;
  minimum: number; setMinimum: (value: number) => void; notify: (message: string) => void;
}) {
  return <>
    <SectionHeading eyebrow="ENTRY OFFER" title="Free Sample Control" description="Configure the first-time sample booking offer and minimum session rules."/>
    <div className="free-sample-layout"><Panel title="Offer configuration"><div className="setting-row"><div><strong>Free sample healing</strong><small>Allow first-time clients to request one sample session.</small></div><button className={`toggle large ${enabled ? "on" : ""}`} onClick={() => setEnabled(!enabled)} aria-label="Toggle free sample offer"><i/></button></div><label className="admin-field">Sample session price (INR)<div className="input-with-prefix"><span>₹</span><input type="number" min="0" value={price} onChange={(event) => setPrice(Number(event.target.value))}/></div><small>Set to zero to offer the session free of charge.</small></label><label className="admin-field">Minimum sessions<input type="number" min="1" max="30" value={minimum} onChange={(event) => setMinimum(Number(event.target.value))}/><small>May be adjusted based on your practice policy.</small></label><button className="admin-button primary" onClick={() => notify("Free sample settings saved in this demo.")}><Check size={16}/> Save settings</button></Panel><Panel title="Sample offer at a glance"><div className="sample-preview-card"><span className="sample-orb"><Sparkles size={24}/></span><Pill tone={enabled ? "green" : "rose"}>{enabled ? "Offer enabled" : "Offer disabled"}</Pill><h3>Free Sample Healing</h3><p>One complimentary introductory session for first-time clients.</p><div><strong>{price === 0 ? "FREE" : `₹${price.toLocaleString("en-IN")}`}</strong><small> · {minimum} minimum session{minimum === 1 ? "" : "s"}</small></div></div><div className="sample-booking-count"><span>Sample bookings this month</span><strong>28</strong><small>18 sessions completed · 10 scheduled</small></div></Panel></div>
  </>;
}

function NotificationsView({ notifications, setNotifications, filter, setFilter, sound, setSound, notify }: {
  notifications: typeof initialNotifications; setNotifications: (items: typeof initialNotifications) => void;
  filter: string; setFilter: (filter: string) => void; sound: boolean; setSound: (enabled: boolean) => void; notify: (message: string) => void;
}) {
  const categories = ["All", "New Registration", "New Booking", "Session Completed", "Feedback Received", "Follow-up Pending", "Report Generated"];
  const filtered = filter === "All" ? notifications : notifications.filter((item) => item.category === filter);
  function markRead(id: string) {
    setNotifications(notifications.map((item) => item.id === id ? { ...item, read: true } : item));
  }
  return <>
    <SectionHeading eyebrow="ACTIVITY CENTER" title="Notifications" description="Stay on top of intake, bookings, session completion, and follow-up tasks." action={<button className="admin-button secondary" onClick={() => { setNotifications(notifications.map((item) => ({ ...item, read: true }))); notify("All notifications marked as read."); }}><CheckCheck size={16}/> Mark all read</button>}/>
    <div className="notification-settings"><span><Bell size={16}/><strong>Sound alerts</strong><small>Optional mock notification sound control</small></span><button className={`toggle ${sound ? "on" : ""}`} aria-label="Toggle sound alerts" onClick={() => setSound(!sound)}><i/></button><button className="admin-button tiny secondary" onClick={() => notify(sound ? "Mock alert sound played." : "Turn on sound alerts to preview.")}>Test alert</button></div>
    <div className="notification-categories">{categories.map((category) => <button className={filter === category ? "active" : ""} key={category} onClick={() => setFilter(category)}>{category}{category === "All" && <em>{notifications.length}</em>}</button>)}</div>
    <Panel title={`${filtered.length} notifications`} action={<button className="admin-text-btn danger-text" onClick={() => { setNotifications([]); notify("Notifications cleared."); }}><Trash2 size={14}/> Clear all</button>}>
      <div className="notification-list">{filtered.map((item) => <article className={`notification-card ${item.read ? "" : "unread"}`} key={item.id}><div className={`notification-symbol ${item.category.toLowerCase().replaceAll(" ", "-")}`}><Bell size={17}/></div><div className="notification-content"><div><Pill tone={statusTone(item.category)}>{item.category}</Pill><small>{item.time}</small></div><strong>{item.title}</strong><p>Open the related admin module to view details and continue follow-up.</p></div><div className="notification-actions">{!item.read && <button className="admin-icon-btn small" title="Mark as read" onClick={() => markRead(item.id)}><Check size={15}/></button>}<button className="admin-icon-btn small reject" title="Clear notification" onClick={() => { setNotifications(notifications.filter((record) => record.id !== item.id)); notify("Notification cleared."); }}><X size={15}/></button></div></article>)}</div>
      {!filtered.length && <EmptyState title="You're all caught up" copy="No notifications match this category."/>}
    </Panel>
  </>;
}

function TestimonialsView({ testimonials, setTestimonials, setPreview, notify }: {
  testimonials: typeof initialTestimonials; setTestimonials: (items: typeof initialTestimonials) => void;
  setPreview: (item: typeof initialTestimonials[number]) => void; notify: (message: string) => void;
}) {
  function update(id: string, changes: Partial<(typeof initialTestimonials)[number]>) {
    setTestimonials(testimonials.map((item) => item.id === id ? { ...item, ...changes } : item));
  }
  return <>
    <SectionHeading eyebrow="PRIVACY-FIRST PUBLISHING" title="Testimonials" description="Review anonymous client stories and publish only explicitly approved content."/>
    <div className="report-disclaimer"><ShieldCheck size={19}/><span><strong>Privacy protection is on</strong><small>Public previews only include approved feedback, age, condition / package category. No names, contact details, photos, or uploaded records are shown.</small></span></div>
    <div className="testimonial-grid">{testimonials.map((item) => <article className="testimonial-admin-card" key={item.id}><div className="testimonial-card-head"><span className="person-avatar anonymous-avatar"><ShieldCheck size={17}/></span><div><strong>Anonymous client · Age {item.age}</strong><small>{item.package} · {item.category}</small></div><Pill tone={statusTone(item.approved ? "Approved" : "Pending")}>{item.approved ? "Approved" : "Needs approval"}</Pill></div><blockquote>&ldquo;{item.comment}&rdquo;</blockquote><div className="testimonial-privacy"><ShieldCheck size={13}/> No personal identifying information</div><div className="testimonial-card-actions"><button className="admin-button secondary" onClick={() => setPreview(item)}><Eye size={15}/> Preview</button>{!item.approved && <button className="admin-button secondary" onClick={() => { update(item.id, { approved: true }); notify("Anonymous review approved."); }}><Check size={15}/> Approve</button>}<button className={`admin-button ${item.published ? "danger" : "primary"}`} disabled={!item.approved} onClick={() => { update(item.id, { published: !item.published }); notify(item.published ? "Testimonial unpublished." : "Anonymous testimonial published."); }}>{item.published ? "Unpublish" : "Publish anonymously"}</button></div></article>)}</div>
    <Panel title="Public website preview">
      <div className="public-testimonial-preview">
        {testimonials.filter((item) => item.approved && item.published).map((item) => (
          <article key={item.id}>
            <ShieldCheck size={17}/>
            <p>&ldquo;{item.comment}&rdquo;</p>
            <small>Age {item.age} · {item.category}</small>
          </article>
        ))}
        {!testimonials.some((item) => item.approved && item.published) && (
          <EmptyState title="No testimonials are published" copy="Approve a review, preview it, then publish anonymously."/>
        )}
      </div>
    </Panel>
  </>;
}

function TherapistsView({ therapists, setTherapists, addTherapist, editTherapist, notify }: {
  therapists: typeof initialTherapists; setTherapists: (items: typeof initialTherapists) => void;
  addTherapist: () => void; editTherapist: (therapist: (typeof initialTherapists)[number]) => void; notify: (message: string) => void;
}) {
  return <>
    <SectionHeading eyebrow="PRACTICE TEAM" title="Therapist Management" description="Manage practitioner accounts, assigned client counts, and availability." action={<button className="admin-button primary" onClick={addTherapist}><Plus size={16}/> Add therapist</button>}/>
    <div className="admin-stat-grid three-stats"><StatSimple label="Team members" value={therapists.length} icon={Users}/><StatSimple label="Active accounts" value={therapists.filter((item) => item.active).length} icon={CircleCheck}/><StatSimple label="Assigned clients" value={therapists.reduce((sum, item) => sum + item.assigned, 0)} icon={HeartPulse}/></div>
    <Panel title="Team members"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>THERAPIST</th><th>EMAIL</th><th>CONTACT NUMBER</th><th>ROLE</th><th>ASSIGNED CLIENTS</th><th>STATUS</th><th>ACTIONS</th></tr></thead><tbody>{therapists.map((item) => <tr key={item.id}><td><div className="table-person"><span className="person-avatar">{initials(item.name)}</span><strong>{item.name}</strong></div></td><td>{item.email}</td><td>{item.phone}</td><td>{item.role}</td><td>{item.assigned}</td><td><Pill tone={item.active ? "green" : "neutral"}>{item.active ? "Active" : "Inactive"}</Pill></td><td><div className="row-actions"><button className="admin-icon-btn small" title="Edit therapist" onClick={() => editTherapist(item)}><Pencil size={15}/></button><button className="admin-button tiny secondary" onClick={() => { setTherapists(therapists.map((record) => record.id === item.id ? { ...record, active: !record.active } : record)); notify(item.active ? "Therapist deactivated." : "Therapist activated."); }}>{item.active ? "Deactivate" : "Activate"}</button></div></td></tr>)}</tbody></table></div></Panel>
  </>;
}

function SettingsView({ timezone, setTimezone, saved, setSaved, notify }: {
  timezone: string; setTimezone: (value: string) => void; saved: boolean; setSaved: (value: boolean) => void; notify: (message: string) => void;
}) {
  const { language, setLanguage } = useLanguage();
  const [emailNotifications, setEmailNotifications] = useState(true);
  const [followupNotifications, setFollowupNotifications] = useState(true);
  const [compactDashboard, setCompactDashboard] = useState(false);
  return <>
    <SectionHeading eyebrow="PREFERENCES & ACCESS" title="Settings" description="Manage your profile, language, timezone, and dashboard notification preferences."/>
    <div className="settings-layout"><div className="settings-nav"><button className="active"><Users size={16}/> Admin profile</button><button><Globe2 size={16}/> Language & region</button><button><Bell size={16}/> Notifications</button><button><LayoutDashboard size={16}/> Dashboard</button></div><div className="settings-content">
      <Panel title="Admin profile" action={<Pill tone="green">Administrator</Pill>}><div className="settings-profile"><span className="admin-avatar big-avatar">AR</span><div><strong>Ananya Raman</strong><small>Workspace administrator</small><button className="admin-text-btn" onClick={() => notify("Profile photo upload is a demo interaction.")}>Change photo</button></div></div><div className="admin-form settings-form"><label>Full name<input defaultValue="Ananya Raman"/></label><label>Email address<input type="email" defaultValue="ananya.r@example.test"/></label><label>Contact number<input type="tel" defaultValue="+91 98800 12345"/></label><label>Language preference<select value={language} onChange={(event) => setLanguage(event.target.value as "en" | "ta" | "tx")}><option value="en">English</option><option value="ta">தமிழ்</option><option value="tx">Tanglish</option></select></label><label>Timezone<select value={timezone} onChange={(event) => setTimezone(event.target.value)}><option>Asia/Kolkata (IST)</option><option>Asia/Dubai (GST)</option><option>Europe/London (GMT)</option><option>America/New_York (EST)</option></select></label></div></Panel>
      <Panel title="Notification preferences"><PreferenceRow title="Email notifications" detail="Receive registration and session update alerts." value={emailNotifications} onChange={setEmailNotifications}/><PreferenceRow title="Follow-up reminders" detail="Remind me about optional check-ins and session 7 reviews." value={followupNotifications} onChange={setFollowupNotifications}/></Panel>
      <Panel title="Dashboard preferences"><PreferenceRow title="Compact dashboard cards" detail="Use a denser layout for summary cards." value={compactDashboard} onChange={setCompactDashboard}/><button className="admin-button primary" onClick={() => { setSaved(true); notify("Settings saved in this session."); }}><Check size={16}/> {saved ? "Settings saved" : "Save preferences"}</button></Panel>
    </div></div>
    <p className="wellness-note"><ShieldCheck size={15}/> Settings in this frontend prototype are held in temporary page state and reset on refresh.</p>
  </>;
}

function AuditView() {
  return <>
    <SectionHeading eyebrow="ACCOUNTABILITY" title="Audit Logs" description="Review sample administrator actions and workspace activity." action={<button className="admin-button secondary" onClick={() => window.print()}><Download size={15}/> Export log</button>}/>
    <div className="admin-toolbar"><div className="toolbar-search"><Search size={16}/><span>Search within activity log</span></div><select className="admin-select"><option>All actions</option><option>Client profile viewed</option><option>Session completed</option><option>Report generated</option></select><button className="admin-button secondary"><CalendarDays size={15}/> Date range</button></div>
    <Panel title="Recent activity"><div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>DATE / TIME</th><th>USER</th><th>ACTION</th><th>REFERENCE</th><th>STATUS</th></tr></thead><tbody>{auditEntries.map(([time, user, action, reference, status], index) => <tr key={index}><td>{time}</td><td><div className="table-person"><span className="person-avatar small-avatar">{initials(user)}</span><strong>{user}</strong></div></td><td>{action}</td><td className="mono">{reference}</td><td><Pill tone={statusTone(status)}>{status}</Pill></td></tr>)}</tbody></table></div></Panel>
    <div className="report-disclaimer"><ShieldCheck size={18}/><span><strong>Sample audit entries</strong><small>This static prototype does not persist audit records and does not connect to authentication services.</small></span></div>
  </>;
}

function ClientProfileModal({ client, tab, setTab, onClose, onEdit }: { client: Client; tab: string; setTab: (tab: string) => void; onClose: () => void; onEdit: () => void }) {
  const tabs = ["Personal Information", "Initial Health Information", "Medication Details", "Voice Transcripts", "Uploaded Documents", "Therapy Sessions", "Chakra Assessment", "Feedback", "Healing Reports"];
  const content: Record<string, ReactNode> = {
    "Personal Information": <div className="profile-info-grid"><InfoField label="Full name" value={client.name}/><InfoField label="Client ID" value={client.id}/><InfoField label="Age / gender" value={`${client.age} · ${client.gender}`}/><InfoField label="Phone number" value={client.phone}/><InfoField label="Email" value={client.email}/><InfoField label="Selected package" value={client.package}/><InfoField label="Registration date" value={client.registered}/><InfoField label="Session progress" value={client.sessions}/></div>,
    "Initial Health Information": <div><h3>Baseline concerns shared at intake</h3><div className="profile-tags">{client.conditions.map((condition) => <Pill key={condition} tone="blue">{condition}</Pill>)}</div><p className="admin-muted">Information is shown as client-reported wellness context, not a medical assessment.</p></div>,
    "Medication Details": <div><h3>Client-provided medication notes</h3><p>Medication list is available in this fictional demo record only. Do not change or advise on medication through this dashboard.</p></div>,
    "Voice Transcripts": <div><h3>Intake transcript (sample)</h3><blockquote className="profile-transcript">“I would like to share how I have been feeling and ask about a wellness support session.”</blockquote></div>,
    "Uploaded Documents": <div><h3>Reference documents</h3><div className="document-row"><FileText size={17}/> Sample intake summary.pdf <Pill tone="neutral">Demo file</Pill></div></div>,
    "Therapy Sessions": <div><h3>7-session protocol</h3><div className="profile-tags">{Array.from({ length: 7 }, (_, index) => <Pill key={index} tone={index < Number(client.sessions.split("/")[0].trim()) ? "green" : "neutral"}>Session {index + 1}</Pill>)}</div></div>,
    "Chakra Assessment": <div><h3>Latest wellness comparison</h3><div className="profile-tags"><Pill tone="amber">Before · Congestion</Pill><Pill tone="green">After · Balanced / Normal</Pill></div><p>Assessment stored as private practitioner wellness notes.</p></div>,
    Feedback: <div><h3>Recent client feedback</h3><p>&ldquo;I felt relaxed after the session and my sleep has been better.&rdquo;</p><Pill tone="green">Feedback received</Pill></div>,
    "Healing Reports": <div><h3>Available sample reports</h3><div className="document-row"><FileText size={17}/> Demonstration wellness summary <Pill tone="blue">Sample</Pill></div></div>,
  };
  return <Modal title="Client profile" onClose={onClose} wide><div className="profile-modal-heading"><div className="table-person"><span className="person-avatar large-person-avatar">{initials(client.name)}</span><span><strong>{client.name}</strong><small>{client.id} · {client.package}</small></span></div><button className="admin-button secondary" onClick={onEdit}><Pencil size={15}/> Edit profile</button></div><div className="profile-tabs">{tabs.map((item) => <button className={item === tab ? "active" : ""} key={item} onClick={() => setTab(item)}>{item}</button>)}</div><div className="profile-tab-content">{content[tab]}</div></Modal>;
}

function ReportPreview({ report, onPrint }: { report: typeof initialReports[number]; onPrint: () => void }) {
  return <div className="report-preview"><div className="report-paper"><div className="report-paper-brand"><Flower2 size={20}/> AuraLife <span>WELLNESS SUMMARY · DEMONSTRATION</span></div><h2>Session Progress Summary</h2><p className="report-paper-sub">This sample document is for demonstration only. It is not a medical report or diagnosis.</p><div className="report-meta-grid"><span>Client<strong>{report.client}</strong></span><span>Age<strong>{report.age}</strong></span><span>Package<strong>{report.package}</strong></span><span>Sessions completed<strong>{report.sessions}</strong></span><span>Report date<strong>{report.date}</strong></span><span>Initial concerns<strong>{report.baseline}</strong></span></div><h3>Initial wellness information</h3><p>At intake, the client shared the following concerns: {report.baseline}. This is client-reported information and does not represent a medical assessment.</p><h3>Assessment history · Before / After</h3><p>Practitioner wellness notes record an initial state of congestion in selected locations and a later recorded state of balanced / normal. Refer to the session record for location-by-location detail.</p><h3>Session progress summary</h3><p>{report.sessions} sessions are recorded in the current package. Client-reported experience varies; this summary does not promise a particular outcome.</p><h3>Wellness recommendations</h3><p>Continue wellness check-ins and consult a qualified healthcare professional for medical questions or changes to treatment.</p><div className="report-paper-disclaimer">Complementary wellness information only · Not a substitute for medical care</div></div><div className="admin-form-actions"><button className="admin-button secondary" onClick={onPrint}><Printer size={15}/> Print / Save as PDF</button><Pill tone="amber">Sample report</Pill></div></div>;
}

function ClientFormHelp({ title, value }: { title: string; value: string }) {
  return <div className="info-field"><small>{title}</small><strong>{value}</strong></div>;
}

function InfoField({ label, value }: { label: string; value: string }) {
  return <ClientFormHelp title={label} value={value}/>;
}

function PreferenceRow({ title, detail, value, onChange }: { title: string; detail: string; value: boolean; onChange: (value: boolean) => void }) {
  return <div className="preference-row"><span><strong>{title}</strong><small>{detail}</small></span><button className={`toggle ${value ? "on" : ""}`} onClick={() => onChange(!value)} aria-label={`Toggle ${title}`}><i/></button></div>;
}

function StatSimple({ label, value, icon: Icon }: { label: string; value: string | number; icon: LucideIcon }) {
  return <article className="admin-stat-card"><div className="stat-top"><span>{label}</span><i className="stat-icon mint"><Icon size={17}/></i></div><strong className="stat-value">{value}</strong></article>;
}

function Pagination({ page, pages, total, pageSize, setPage }: { page: number; pages: number; total: number; pageSize: number; setPage: (page: number) => void }) {
  return <div className="admin-pagination"><span>Showing {total ? (page - 1) * pageSize + 1 : 0}–{Math.min(page * pageSize, total)} of {total} clients</span><div><button className="admin-icon-btn small" disabled={page <= 1} onClick={() => setPage(page - 1)} aria-label="Previous page"><ChevronLeft size={16}/></button><button className="page-number">{page}</button><span>of {pages}</span><button className="admin-icon-btn small" disabled={page >= pages} onClick={() => setPage(page + 1)} aria-label="Next page"><ChevronRight size={16}/></button></div></div>;
}

function EmptyState({ title, copy }: { title: string; copy: string }) {
  return <div className="empty-state"><span><Search size={20}/></span><strong>{title}</strong><p>{copy}</p></div>;
}

function initials(name: string) {
  return name.split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
}

function sessionPercent(value: string) {
  const [complete, total] = value.split("/").map((part) => Number(part.trim()));
  return total ? complete / total * 100 : 0;
}

function dateLabel(date: string) {
  return date === "2026-12-06" ? "Today" : new Date(`${date}T12:00:00`).toLocaleDateString("en-IN", { month: "short", day: "numeric" });
}

function stateClass(value: string) {
  if (value === "Balanced / Normal") return "state-balanced";
  if (value === "Congestion") return "state-congestion";
  if (value === "Depletion") return "state-depletion";
  if (value === "Over-Activation") return "state-over";
  return "state-under";
}
