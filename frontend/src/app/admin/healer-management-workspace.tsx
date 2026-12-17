"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import {
  ArrowLeft, BadgeCheck, CalendarDays, Check, Clock3, FileText, HeartPulse, Plus,
  Search, ShieldCheck, UserRound, Users, X, type LucideIcon,
} from "lucide-react";
import { adminDownload, adminRequest } from "../../lib/api";

type Summary = {
  total_healers: number;
  active_healers: number;
  inactive_healers: number;
  pending_approval: number;
  currently_available: number;
  currently_unavailable: number;
  assigned_active_cases: number;
  todays_scheduled_sessions: number;
};

type Healer = {
  id: string;
  healerCode: string;
  userId: string;
  fullName: string;
  displayName: string;
  biography: string | null;
  active: boolean;
  profilePhotoUrl: string | null;
  professionalDesignation: string | null;
  qualifications: string;
  qualificationsVerified: boolean;
  languagesSupported: string;
  sessionFormat: string;
  dateOfBirth: string | null;
  gender: string | null;
  mobileNumber: string | null;
  whatsappNumber: string | null;
  personalEmail: string | null;
  preferredLanguage: string | null;
  loginEmail: string;
  practitionerType: string | null;
  certifications: string | null;
  experienceYears: number;
  assignedCaseCount: number;
  areasOfPractice: string | null;
  profileDescription: string | null;
  distanceHealing: boolean;
  inPersonHealing: boolean;
  supportedSessionTypes: string;
  defaultSessionDuration: number;
  maxDailySessions: number;
  accountStatus: string;
  currentlyAvailable: boolean;
  accountCreatedAt: string;
  lastLoginAt: string | null;
};

type HealerRecord = Healer & {
  performance?: Record<string, number>;
  assignments?: Array<Record<string, unknown>>;
  bookings?: Array<Record<string, unknown>>;
};

type AvailabilityDay = {
  healerId: string;
  availableDate: string;
  dailyCapacity: number;
  remainingCapacity: number;
  timeSlots: string[];
  active: boolean;
};

type HealerDocument = {
  id: string;
  documentName: string;
  category: string;
  fileName: string;
  fileSize: number;
  expiresOn: string | null;
  verificationStatus: string;
  uploadedAt: string;
};

type CaseOption = {
  id: string;
  caseRef: string;
  title: string;
  customerName: string;
  status: string;
};

type Draft = {
  fullName: string;
  profilePhotoUrl: string;
  dateOfBirth: string;
  gender: string;
  mobileNumber: string;
  whatsappNumber: string;
  personalEmail: string;
  email: string;
  preferredLanguage: string;
  professionalDisplayName: string;
  designation: string;
  practitionerType: string;
  qualifications: string;
  certifications: string;
  experienceYears: number;
  areasOfPractice: string;
  languagesSupported: string;
  biography: string;
  profileDescription: string;
  distanceHealing: boolean;
  inPersonHealing: boolean;
  supportedSessionTypes: string;
  defaultSessionDuration: number;
  maxDailySessions: number;
  initialPassword: string;
};

const blankDraft: Draft = {
  fullName: "", profilePhotoUrl: "", dateOfBirth: "", gender: "",
  mobileNumber: "", whatsappNumber: "", personalEmail: "", email: "", preferredLanguage: "",
  professionalDisplayName: "", designation: "", practitionerType: "",
  qualifications: "", certifications: "", experienceYears: 0,
  areasOfPractice: "", languagesSupported: "", biography: "",
  profileDescription: "", distanceHealing: true, inPersonHealing: false,
  supportedSessionTypes: "", defaultSessionDuration: 60, maxDailySessions: 6,
  initialPassword: "",
};

const tabs = [
  "Overview", "Professional", "Availability", "Holiday / Leave", "Assigned Cases",
  "Bookings", "Sessions", "Documents", "Performance", "Account",
] as const;
type ProfileTab = (typeof tabs)[number];

function messageOf(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback;
}

function todayIndia() {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata" }).format(new Date());
}

function dateOffset(date: string, offset: number) {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + offset);
  return value.toISOString().slice(0, 10);
}

function readableDate(value: unknown) {
  if (!value) return "Not recorded";
  const parsed = new Date(String(value));
  return Number.isNaN(parsed.valueOf()) ? String(value) : parsed.toLocaleDateString();
}

function statusOf(healer: Healer) {
  if (healer.accountStatus === "PENDING_ACTIVATION") return "Pending approval";
  if (healer.active && healer.accountStatus === "ACTIVE") return "Active";
  return "Inactive";
}

function Avatar({ healer, large = false }: { healer: Pick<Healer, "displayName" | "profilePhotoUrl">; large?: boolean }) {
  const initials = healer.displayName.split(/\s+/).slice(0, 2).map((part) => part[0] ?? "").join("");
  return healer.profilePhotoUrl
    ? <span className={`healer-avatar${large ? " large" : ""}`} role="img" aria-label={`${healer.displayName} profile photo`} style={{ backgroundImage: `url("${healer.profilePhotoUrl.replaceAll('"', "%22")}")` }} />
    : <span className={`healer-avatar${large ? " large" : ""}`} aria-hidden="true">{initials.toUpperCase()}</span>;
}

function Stat({ label, value, tone, icon: Icon }: {
  label: string; value: number; tone: string; icon: LucideIcon;
}) {
  return <article className="healer-stat">
    <span className={`healer-stat-icon ${tone}`}><Icon size={17} /></span>
    <span className="healer-stat-label">{label}</span>
    <strong>{value}</strong>
  </article>;
}

export function HealerManagementWorkspace({ onNavigate }: {
  onNavigate: (section: "Availability" | "Holiday Management" | "Customers") => void;
}) {
  const [summary, setSummary] = useState<Summary | null>(null);
  const [healers, setHealers] = useState<Healer[]>([]);
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const [format, setFormat] = useState("");
  const [language, setLanguage] = useState("");
  const [experience, setExperience] = useState("");
  const [qualification, setQualification] = useState("");
  const [availableFilter, setAvailableFilter] = useState("");
  const [assignedCasesFilter, setAssignedCasesFilter] = useState("");
  const [sort, setSort] = useState("name");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [showForm, setShowForm] = useState(false);
  const [draft, setDraft] = useState<Draft>(blankDraft);
  const [editingId, setEditingId] = useState("");
  const [selectedId, setSelectedId] = useState("");
  const [record, setRecord] = useState<HealerRecord | null>(null);
  const [activeTab, setActiveTab] = useState<ProfileTab>("Overview");
  const [availability, setAvailability] = useState<AvailabilityDay[]>([]);
  const [documents, setDocuments] = useState<HealerDocument[]>([]);
  const [caseOptions, setCaseOptions] = useState<CaseOption[]>([]);
  const [caseId, setCaseId] = useState("");
  const [assignmentReason, setAssignmentReason] = useState("");
  const [assignmentStart, setAssignmentStart] = useState(todayIndia());
  const [assignmentEnd, setAssignmentEnd] = useState("");
  const [keepCurrentTeam, setKeepCurrentTeam] = useState(true);
  const [documentName, setDocumentName] = useState("");
  const [documentCategory, setDocumentCategory] = useState("IDENTITY");
  const [documentExpiry, setDocumentExpiry] = useState("");
  const [documentFile, setDocumentFile] = useState<File | null>(null);
  const [resetPassword, setResetPassword] = useState("");

  const query = useMemo(() => {
    const params = new URLSearchParams();
    if (search.trim()) params.set("search", search.trim());
    if (status) params.set("status", status);
    if (format) params.set("sessionFormat", format);
    if (language.trim()) params.set("language", language.trim());
    if (experience) params.set("minExperience", experience);
    if (qualification.trim()) params.set("qualification", qualification.trim());
    if (availableFilter) params.set("available", availableFilter);
    if (assignedCasesFilter) params.set("minAssignedCases", assignedCasesFilter);
    return params.toString();
  }, [assignedCasesFilter, availableFilter, experience, format, language, qualification, search, status]);

  const fetchDirectory = useCallback(async () => {
    const [nextSummary, directory] = await Promise.all([
      adminRequest<Summary>("/admin/healer-management/dashboard"),
      adminRequest<{ items: Healer[] }>(`/admin/healer-management${query ? `?${query}` : ""}`),
    ]);
    return { nextSummary, items: directory.items };
  }, [query]);

  const load = useCallback(async () => {
    const { nextSummary, items } = await fetchDirectory();
    setSummary(nextSummary);
    setHealers(items);
  }, [fetchDirectory]);

  useEffect(() => {
    let active = true;
    fetchDirectory().then(({ nextSummary, items }) => {
      if (active) {
        setSummary(nextSummary);
        setHealers(items);
      }
    }).catch((loadError: unknown) => {
      if (active) setError(messageOf(loadError, "Healer records could not be loaded."));
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [fetchDirectory]);

  const openProfile = useCallback(async (healerId: string, tab: ProfileTab = "Overview") => {
    setError("");
    setSelectedId(healerId);
    setActiveTab(tab);
    setRecord(null);
    try {
      const profile = await adminRequest<HealerRecord>(`/admin/healer-management/${healerId}`);
      setRecord(profile);
    } catch (loadError) {
      setError(messageOf(loadError, "The healer profile could not be loaded."));
    }
  }, []);

  useEffect(() => {
    if (!selectedId || !record) return;
    if (activeTab === "Availability") {
      const from = todayIndia();
      adminRequest<AvailabilityDay[]>(
        `/admin/healers/${selectedId}/availability?from=${from}&to=${dateOffset(from, 13)}`,
      ).then(setAvailability).catch((loadError: unknown) => {
        setError(messageOf(loadError, "Availability could not be loaded."));
      });
    }
    if (activeTab === "Documents") {
      adminRequest<HealerDocument[]>(`/admin/healer-management/${selectedId}/documents`)
        .then(setDocuments).catch((loadError: unknown) => {
          setError(messageOf(loadError, "Healer documents could not be loaded."));
        });
    }
    if (activeTab === "Assigned Cases") {
        adminRequest<{ cases: CaseOption[] }>("/admin/cases?status=ACTIVE")
          .then((response) => setCaseOptions(response.cases))
          .catch((loadError: unknown) => {
            setError(messageOf(loadError, "Active cases could not be loaded."));
          });
    }
  }, [activeTab, record, selectedId]);

  function startCreate() {
    setEditingId("");
    setDraft(blankDraft);
    setShowForm(true);
    setError("");
  }

  function startEdit(healer: Healer) {
    setEditingId(healer.id);
    setDraft({
      ...blankDraft,
      fullName: healer.fullName ?? "",
      profilePhotoUrl: healer.profilePhotoUrl ?? "",
      dateOfBirth: healer.dateOfBirth ?? "",
      gender: healer.gender ?? "",
      mobileNumber: healer.mobileNumber ?? "",
      whatsappNumber: healer.whatsappNumber ?? "",
      personalEmail: healer.personalEmail ?? "",
      email: healer.loginEmail ?? "",
      preferredLanguage: healer.preferredLanguage ?? "",
      professionalDisplayName: healer.displayName ?? "",
      designation: healer.professionalDesignation ?? "",
      practitionerType: healer.practitionerType ?? "",
      qualifications: healer.qualifications ?? "",
      certifications: healer.certifications ?? "",
      experienceYears: healer.experienceYears ?? 0,
      areasOfPractice: healer.areasOfPractice ?? "",
      languagesSupported: healer.languagesSupported ?? "",
      biography: healer.biography ?? "",
      profileDescription: healer.profileDescription ?? "",
      distanceHealing: healer.distanceHealing,
      inPersonHealing: healer.inPersonHealing,
      supportedSessionTypes: healer.supportedSessionTypes ?? "",
      defaultSessionDuration: healer.defaultSessionDuration ?? 60,
      maxDailySessions: healer.maxDailySessions ?? 6,
    });
    setShowForm(true);
    setError("");
  }

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    const { initialPassword, ...profile } = draft;
    try {
      await adminRequest(
        editingId ? `/admin/healer-management/${editingId}` : "/admin/healer-management",
        {
          method: editingId ? "PUT" : "POST",
          body: JSON.stringify({
            ...profile,
            dateOfBirth: profile.dateOfBirth || null,
            initialPassword: editingId ? undefined : initialPassword,
          }),
        },
      );
      setShowForm(false);
      setNotice(editingId ? "Healer profile updated." : "Healer account created and is pending activation.");
      await load();
      if (editingId === selectedId) await openProfile(editingId);
    } catch (saveError) {
      setError(messageOf(saveError, "The healer profile could not be saved."));
    } finally {
      setBusy(false);
    }
  }

  async function updateStatus(healer: Healer, active: boolean) {
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/healer-management/${healer.id}/status`, {
        method: "PATCH",
        body: JSON.stringify({ active }),
      });
      setNotice(active ? "Healer account activated." : "Healer account deactivated. Historical records are unchanged.");
      await load();
      if (selectedId === healer.id) await openProfile(healer.id, "Account");
    } catch (statusError) {
      setError(messageOf(statusError, "Account status could not be updated."));
    } finally {
      setBusy(false);
    }
  }

  async function submitDocument(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || !documentFile) return;
    const payload = new FormData();
    payload.append("file", documentFile);
    payload.append("documentName", documentName);
    payload.append("category", documentCategory);
    if (documentExpiry) payload.append("expiresOn", documentExpiry);
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/healer-management/${selectedId}/documents`, {
        method: "POST",
        body: payload,
      });
      setDocumentName("");
      setDocumentExpiry("");
      setDocumentFile(null);
      setDocuments(await adminRequest<HealerDocument[]>(
        `/admin/healer-management/${selectedId}/documents`,
      ));
      setNotice("Secure healer document uploaded.");
    } catch (uploadError) {
      setError(messageOf(uploadError, "The document could not be uploaded."));
    } finally {
      setBusy(false);
    }
  }

  async function verifyDocument(documentId: string, verificationStatus: string) {
    if (!selectedId) return;
    setError("");
    try {
      await adminRequest(
        `/admin/healer-management/${selectedId}/documents/${documentId}/verification`,
        { method: "PATCH", body: JSON.stringify({ status: verificationStatus }) },
      );
      setDocuments(await adminRequest<HealerDocument[]>(
        `/admin/healer-management/${selectedId}/documents`,
      ));
      setNotice(`Document marked ${verificationStatus.toLowerCase()}.`);
    } catch (verifyError) {
      setError(messageOf(verifyError, "Document verification could not be updated."));
    }
  }

  async function downloadDocument(document: HealerDocument) {
    if (!selectedId) return;
    try {
      await adminDownload(
        `/admin/healer-management/${selectedId}/documents/${document.id}`,
        document.fileName,
      );
    } catch (downloadError) {
      setError(messageOf(downloadError, "The document could not be downloaded."));
    }
  }

  async function resetHealerPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId) return;
    try {
      await adminRequest(`/admin/healer-management/${selectedId}/password-reset`, {
        method: "POST",
        body: JSON.stringify({ password: resetPassword }),
      });
      setResetPassword("");
      setNotice("Password reset. Existing refresh sessions have been revoked.");
    } catch (passwordError) {
      setError(messageOf(passwordError, "Password could not be reset."));
    }
  }

  async function assignCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || !caseId || !assignmentReason.trim() || !assignmentStart) return;
    setBusy(true);
    setError("");
    try {
      const caseDetail = await adminRequest<{
        assignmentHistory?: Array<{
          id?: string;
          healerId?: string;
          assignmentType?: "PRIMARY" | "SUPPORTING";
          unassignedAt?: string | null;
          status?: string;
        }>;
      }>(`/admin/cases/${caseId}`);
      const currentAssignments = (caseDetail.assignmentHistory ?? [])
        .filter((assignment) => !assignment.unassignedAt
          && ["ACTIVE", "PENDING", "ON_HOLD", "REASSIGNMENT_REQUESTED"].includes(assignment.status ?? ""));
      const currentPrimary = currentAssignments.find((assignment) =>
        assignment.assignmentType === "PRIMARY");
      await adminRequest(`/admin/cases/${caseId}/healers`, {
        method: "PATCH",
        body: JSON.stringify({
          healerIds: [selectedId],
          assignmentType: keepCurrentTeam ? "SUPPORTING" : "PRIMARY",
          replacesAssignmentId: keepCurrentTeam ? null : currentPrimary?.id ?? null,
          reason: assignmentReason.trim(),
          startDate: assignmentStart,
          endDate: assignmentEnd || null,
          assignmentNotes: assignmentReason.trim(),
        }),
      });
      setNotice(keepCurrentTeam
        ? "Healer added to the case team. Previous assignment history is preserved."
        : "Case reassigned. Previous assignment history is preserved.");
      setCaseId("");
      setAssignmentReason("");
      setAssignmentEnd("");
      await load();
      await openProfile(selectedId, "Assigned Cases");
    } catch (assignmentError) {
      setError(messageOf(assignmentError, "The healer could not be assigned to this case."));
    } finally {
      setBusy(false);
    }
  }

  const appointmentRows = record?.bookings ?? [];
  const assignmentRows = record?.assignments ?? [];
  const performance = record?.performance ?? {};
  const sortedHealers = useMemo(() => [...healers].sort((a, b) => {
    if (sort === "experience") return b.experienceYears - a.experienceYears
      || a.displayName.localeCompare(b.displayName);
    if (sort === "cases") return b.assignedCaseCount - a.assignedCaseCount
      || a.displayName.localeCompare(b.displayName);
    return a.displayName.localeCompare(b.displayName);
  }), [healers, sort]);

  return <div className="healer-management">
    {error && <p className="admin-error" role="alert">{error}</p>}
    {notice && <p className="admin-notice" role="status">{notice}</p>}
    {selectedId ? <section className="healer-profile-view">
      <button className="admin-text-btn" onClick={() => { setSelectedId(""); setRecord(null); setError(""); }}>
        <ArrowLeft size={15} /> Back to healer directory
      </button>
      {!record ? <p className="admin-muted">Loading healer profile…</p> : <>
        <header className="healer-profile-header">
          <Avatar healer={record} large />
          <div className="healer-profile-heading">
            <span className="admin-eyebrow">{record.healerCode}</span>
            <h2>{record.displayName}</h2>
            <p>{record.professionalDesignation || "Healer"}{record.experienceYears ? ` · ${record.experienceYears} years’ experience` : ""}</p>
            <span className={`admin-pill ${statusOf(record) === "Active" ? "green" : statusOf(record) === "Pending approval" ? "amber" : "rose"}`}>
              {statusOf(record)}
            </span>
          </div>
          <button className="admin-button secondary" onClick={() => startEdit(record)}>Edit profile</button>
        </header>
        <nav className="healer-profile-tabs" aria-label="Healer profile sections">
          {tabs.map((tab) => <button key={tab} className={activeTab === tab ? "active" : ""}
            onClick={() => setActiveTab(tab)}>{tab}</button>)}
        </nav>
        {activeTab === "Overview" && <div className="healer-profile-grid">
          <ProfileFact label="Healer ID" value={record.healerCode} />
          <ProfileFact label="Experience" value={`${record.experienceYears} years`} />
          <ProfileFact label="Languages" value={record.languagesSupported || record.preferredLanguage || "Not specified"} />
          <ProfileFact label="Session formats" value={record.supportedSessionTypes || record.sessionFormat} />
          <ProfileFact label="Current availability" value={record.currentlyAvailable ? "Available today" : "Unavailable today"} />
          <ProfileFact label="Private mobile" value={record.mobileNumber || "Not provided"} />
          <ProfileFact label="Personal email" value={record.personalEmail || "Not provided"} />
          <ProfileFact label="Login email" value={record.loginEmail} />
          <ProfileFact label="Active cases" value={performance.active_cases ?? 0} />
          <ProfileFact label="Upcoming sessions" value={performance.upcoming_sessions ?? 0} />
          <section className="healer-profile-summary">
            <h3>Professional biography</h3>
            <p>{record.biography || record.profileDescription || "No professional biography has been added."}</p>
          </section>
        </div>}
        {activeTab === "Professional" && <div className="healer-profile-grid">
          <ProfileFact label="Practitioner type" value={record.practitionerType || "Not specified"} />
          <ProfileFact label="Qualifications" value={record.qualifications || "Not recorded"} />
          <ProfileFact label="Certifications" value={record.certifications || "Not recorded"} />
          <ProfileFact label="Areas of practice" value={record.areasOfPractice || "Not specified"} />
          <ProfileFact label="Default session duration" value={`${record.defaultSessionDuration} minutes`} />
          <ProfileFact label="Daily session capacity" value={record.maxDailySessions} />
          <ProfileFact label="Preferred language" value={record.preferredLanguage || "Not specified"} />
          <ProfileFact label="Qualification verification" value={record.qualificationsVerified ? "Verified" : "Pending verification"} />
          <section className="healer-profile-summary">
            <h3>Profile description</h3>
            <p>{record.profileDescription || "No profile description has been added."}</p>
          </section>
        </div>}
        {activeTab === "Availability" && <ProfilePanel title="Availability calendar" icon={CalendarDays}>
          <p>These are the healer’s saved slots from the shared Availability Engine. Bookings and capacity are managed by the existing scheduling calendar.</p>
          <div className="healer-availability-grid">
            {availability.map((day) => <article key={day.availableDate} className={!day.active ? "inactive" : ""}>
              <strong>{readableDate(day.availableDate)}</strong>
              <span>{day.active ? `${day.remainingCapacity} of ${day.dailyCapacity} sessions available` : "Unavailable"}</span>
              <small>{day.timeSlots.join(" · ") || "No time slots"}</small>
            </article>)}
            {!availability.length && <p className="healer-empty">No availability records were found for the next 14 days.</p>}
          </div>
          <button className="admin-button secondary" onClick={() => onNavigate("Availability")}>Manage availability</button>
        </ProfilePanel>}
        {activeTab === "Holiday / Leave" && <ProfilePanel title="Holiday and leave" icon={CalendarDays}>
          <p>Leave approvals and booking conflicts remain managed through the shared Holiday Management workflow.</p>
          <button className="admin-button secondary" onClick={() => onNavigate("Holiday Management")}>Open Holiday Management</button>
        </ProfilePanel>}
        {activeTab === "Assigned Cases" && <ProfilePanel title="Assignment history" icon={Users}>
          <form className="healer-assignment-form" onSubmit={(event) => void assignCase(event)}>
            <label>Active healing case<select required value={caseId} onChange={(event) => setCaseId(event.target.value)}>
              <option value="">Select a case (no previous case is carried over)</option>
              {caseOptions.filter((item) => item.status === "ACTIVE").map((item) => <option key={item.id} value={item.id}>
                {item.caseRef} · {item.title} · {item.customerName}
              </option>)}
            </select></label>
            <label>Assignment start<input required type="date" value={assignmentStart} onChange={(event) => setAssignmentStart(event.target.value)} /></label>
            <label>Assignment end (optional)<input type="date" min={assignmentStart} value={assignmentEnd} onChange={(event) => setAssignmentEnd(event.target.value)} /></label>
            <label>Reason<textarea required maxLength={500} value={assignmentReason} onChange={(event) => setAssignmentReason(event.target.value)} /></label>
            <label className="healer-checkbox"><input type="checkbox" checked={keepCurrentTeam} onChange={(event) => setKeepCurrentTeam(event.target.checked)} /> Keep current active healers and add to team</label>
            <button type="submit" className="admin-button primary" disabled={busy || !caseOptions.some((item) => item.status === "ACTIVE")}>
              {keepCurrentTeam ? "Add to case team" : "Reassign case"}
            </button>
            <small className="admin-muted">The shared case assignment service validates healer status and scheduled availability before saving.</small>
          </form>
          <RecordTable rows={assignmentRows} columns={[
            ["case_ref", "Case"], ["case_id", "Case ID"], ["customer_id", "Customer ID"],
            ["case_title", "Case title"], ["customer_name", "Customer"],
            ["assignment_status", "Status"], ["assigned_at", "Assigned"],
            ["start_date", "Start"], ["end_date", "End"],
          ]} empty="No case assignments are recorded for this healer." />
          <button className="admin-button secondary" onClick={() => onNavigate("Customers")}>Manage case assignments</button>
        </ProfilePanel>}
        {activeTab === "Bookings" && <ProfilePanel title="Healer bookings" icon={CalendarDays}>
          <RecordTable rows={appointmentRows} columns={[
            ["booking_reference", "Booking reference"], ["customer_id", "Customer ID"],
            ["customer_name", "Customer"], ["case_id", "Case ID"], ["case_ref", "Case"],
            ["status", "Booking status"], ["session_type", "Format"],
            ["scheduled_start_at", "Scheduled"], ["booking_type", "Booking type"],
          ]} empty="No bookings are linked to this healer." />
        </ProfilePanel>}
        {activeTab === "Sessions" && <ProfilePanel title="Session history" icon={HeartPulse}>
          <RecordTable rows={appointmentRows.filter((item) => item.session_status)} columns={[
            ["booking_reference", "Booking reference"], ["customer_id", "Customer ID"],
            ["customer_name", "Customer"], ["case_id", "Case ID"], ["case_ref", "Case"],
            ["session_status", "Session status"],
            ["scheduled_start_at", "Scheduled"], ["status", "Booking status"],
          ]} empty="No session records are linked to this healer." />
        </ProfilePanel>}
        {activeTab === "Documents" && <ProfilePanel title="Secure documents" icon={FileText}>
          <form className="admin-form healer-document-form" onSubmit={(event) => void submitDocument(event)}>
            <label>Document name<input required maxLength={255} value={documentName} onChange={(event) => setDocumentName(event.target.value)} /></label>
            <label>Category<select value={documentCategory} onChange={(event) => setDocumentCategory(event.target.value)}>
              <option value="IDENTITY">Identity verification</option><option value="QUALIFICATION">Professional qualification</option>
              <option value="CERTIFICATION">Certification</option><option value="TRAINING">Training record</option>
              <option value="AGREEMENT">Agreement</option><option value="OTHER">Other supporting document</option>
            </select></label>
            <label>Expiry date (optional)<input type="date" value={documentExpiry} onChange={(event) => setDocumentExpiry(event.target.value)} /></label>
            <label>PDF, JPEG or PNG (max 10 MB)<input required type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(event) => setDocumentFile(event.target.files?.[0] ?? null)} /></label>
            <button className="admin-button primary" type="submit" disabled={busy || !documentFile}><Plus size={14} /> Upload securely</button>
          </form>
          <div className="healer-document-list">{documents.map((item) => <article key={item.id}>
            <FileText size={17} /><div><strong>{item.documentName}</strong><small>{item.category} · {Math.ceil(item.fileSize / 1024)} KB · Uploaded {readableDate(item.uploadedAt)}</small>
              <small>Expires {item.expiresOn ? readableDate(item.expiresOn) : "not set"} · {item.verificationStatus}</small></div>
            <button className="admin-button secondary tiny" onClick={() => void downloadDocument(item)}>Download</button>
            {item.verificationStatus === "PENDING" && <button className="admin-button primary tiny" onClick={() => void verifyDocument(item.id, "VERIFIED")}><Check size={13} /> Verify</button>}
          </article>)}{documents.length === 0 && <p className="healer-empty">No documents uploaded.</p>}</div>
        </ProfilePanel>}
        {activeTab === "Performance" && <div className="healer-performance-grid">
          <ProfileFact label="Total assigned cases" value={performance.total_assigned_cases ?? 0} />
          <ProfileFact label="Active cases" value={performance.active_cases ?? 0} />
          <ProfileFact label="Completed sessions" value={performance.completed_sessions ?? 0} />
          <ProfileFact label="Upcoming sessions" value={performance.upcoming_sessions ?? 0} />
          <ProfileFact label="Customer no-shows" value={performance.customer_no_show_count ?? 0} />
          <ProfileFact label="Rescheduling events" value={performance.rescheduling_count ?? 0} />
          <ProfileFact label="Session completion rate" value={`${performance.session_completion_rate ?? 0}%`} />
          <p className="admin-muted">Metrics are calculated from the shared case, booking, attendance, and session records. Customer feedback rating is shown when a rating source is available.</p>
        </div>}
        {activeTab === "Account" && <ProfilePanel title="Account and permissions" icon={ShieldCheck}>
          <div className="healer-profile-grid">
            <ProfileFact label="Login email" value={record.loginEmail} />
            <ProfileFact label="Account status" value={record.accountStatus.replaceAll("_", " ")} />
            <ProfileFact label="Role" value="HEALER" />
            <ProfileFact label="Account created" value={readableDate(record.accountCreatedAt)} />
            <ProfileFact label="Last login" value={readableDate(record.lastLoginAt)} />
          </div>
          <div className="healer-account-actions">
            <button className={`admin-button ${record.active && record.accountStatus === "ACTIVE" ? "danger" : "primary"}`}
              disabled={busy} onClick={() => void updateStatus(record, !(record.active && record.accountStatus === "ACTIVE"))}>
              {record.active && record.accountStatus === "ACTIVE" ? "Deactivate account" : "Activate account"}
            </button>
            <form className="healer-reset-form" onSubmit={(event) => void resetHealerPassword(event)}>
              <label>Set new password<input required minLength={12} maxLength={128} type="password"
                value={resetPassword} onChange={(event) => setResetPassword(event.target.value)} /></label>
              <button className="admin-button secondary" type="submit">Reset password</button>
            </form>
            <p className="admin-muted">Deactivation preserves historical cases, bookings, and sessions. Only authorized admins can view this account and its private information.</p>
          </div>
        </ProfilePanel>}
      </>}
    </section> : <>
      <header className="healer-directory-heading">
        <div><span className="admin-eyebrow">PEOPLE &amp; OPERATIONS</span><h2>Healer directory</h2>
          <p>Manage verified profiles, account access, availability, case history and operational performance.</p></div>
        <button className="admin-button primary" onClick={startCreate}><Plus size={15} /> Add Healer</button>
      </header>
      <div className="healer-stats-grid">
        <Stat label="Total healers" value={summary?.total_healers ?? 0} tone="green" icon={Users} />
        <Stat label="Active healers" value={summary?.active_healers ?? 0} tone="mint" icon={BadgeCheck} />
        <Stat label="Inactive healers" value={summary?.inactive_healers ?? 0} tone="rose" icon={UserRound} />
        <Stat label="Pending approval" value={summary?.pending_approval ?? 0} tone="amber" icon={Clock3} />
        <Stat label="Currently available" value={summary?.currently_available ?? 0} tone="blue" icon={Check} />
        <Stat label="Currently unavailable" value={summary?.currently_unavailable ?? 0} tone="violet" icon={CalendarDays} />
        <Stat label="Assigned active cases" value={summary?.assigned_active_cases ?? 0} tone="mint" icon={HeartPulse} />
        <Stat label="Today's scheduled sessions" value={summary?.todays_scheduled_sessions ?? 0} tone="amber" icon={CalendarDays} />
      </div>
      <div className="healer-filters">
        <label className="healer-search"><Search size={16} /><input placeholder="Search name, healer ID, mobile or email" value={search} onChange={(event) => setSearch(event.target.value)} /></label>
        <select aria-label="Account status" value={status} onChange={(event) => setStatus(event.target.value)}>
          <option value="">All statuses</option><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive / pending</option>
        </select>
        <select aria-label="Session format" value={format} onChange={(event) => setFormat(event.target.value)}>
          <option value="">All formats</option><option value="DISTANCE">Distance</option><option value="IN_PERSON">In-person</option>
        </select>
        <input aria-label="Language filter" placeholder="Language" value={language} onChange={(event) => setLanguage(event.target.value)} />
        <input aria-label="Minimum experience" type="number" min="0" max="80" placeholder="Years exp." value={experience} onChange={(event) => setExperience(event.target.value)} />
        <input aria-label="Qualification filter" placeholder="Qualification" value={qualification} onChange={(event) => setQualification(event.target.value)} />
        <select aria-label="Availability filter" value={availableFilter} onChange={(event) => setAvailableFilter(event.target.value)}>
          <option value="">All availability</option><option value="true">Currently available</option><option value="false">Currently unavailable</option>
        </select>
        <input aria-label="Minimum assigned cases" type="number" min="0" placeholder="Assigned cases ≥" value={assignedCasesFilter} onChange={(event) => setAssignedCasesFilter(event.target.value)} />
        <select aria-label="Sort healers" value={sort} onChange={(event) => setSort(event.target.value)}>
          <option value="name">Sort: name</option><option value="experience">Sort: experience</option><option value="cases">Sort: assigned cases</option>
        </select>
      </div>
      {loading ? <p className="admin-muted">Loading healer records…</p> : <div className="healer-directory-grid">
        {sortedHealers.map((healer) => <article key={healer.id} className="healer-directory-card">
          <header><Avatar healer={healer} /><span className={`admin-pill ${statusOf(healer) === "Active" ? "green" : statusOf(healer) === "Pending approval" ? "amber" : "rose"}`}>{statusOf(healer)}</span></header>
          <h3>{healer.displayName}</h3>
          <p>{healer.professionalDesignation || healer.practitionerType || "Healer"}</p>
          <div className="healer-card-meta"><span>{healer.experienceYears} years experience</span><span>{healer.assignedCaseCount} assigned cases</span></div>
          <div className="healer-card-meta"><span>{healer.supportedSessionTypes || healer.sessionFormat}</span></div>
          <div className="healer-card-meta"><span>{healer.languagesSupported || healer.preferredLanguage || "Languages not set"}</span></div>
          <div className="healer-card-verify">
            {healer.qualificationsVerified ? <><BadgeCheck size={14} /> Credentials verified</> : <><ShieldCheck size={14} /> Verification pending</>}
          </div>
          <div className="healer-card-availability">
            <span className={`admin-pill ${healer.currentlyAvailable ? "green" : "neutral"}`}>
              {healer.currentlyAvailable ? "Available today" : "Unavailable today"}
            </span>
          </div>
          <footer><button className="admin-button secondary" onClick={() => void openProfile(healer.id)}>View profile</button>
            <button className="admin-button secondary" onClick={() => startEdit(healer)}>Edit</button></footer>
        </article>)}
        {!healers.length && <div className="healer-directory-empty"><Users size={24} /><strong>No healer profiles match these filters.</strong><p>Clear a filter or add a new healer.</p></div>}
      </div>}
    </>}

    {showForm && <div className="admin-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setShowForm(false); }}>
      <section className="admin-modal healer-edit-modal" role="dialog" aria-modal="true" aria-labelledby="healer-form-title">
        <header><h2 id="healer-form-title">{editingId ? "Edit healer profile" : "Add a healer"}</h2>
          <button className="admin-icon-btn" onClick={() => setShowForm(false)} aria-label="Close"><X size={18} /></button></header>
        <form className="admin-form" onSubmit={(event) => void saveProfile(event)}>
          <FormSection title="Personal information">
            <div className="healer-form-grid">
              <Field label="Full name" required value={draft.fullName} onChange={(value) => setDraft({ ...draft, fullName: value })} />
              <Field label="Professional display name" value={draft.professionalDisplayName} onChange={(value) => setDraft({ ...draft, professionalDisplayName: value })} />
              <Field label="Profile photo URL" value={draft.profilePhotoUrl} onChange={(value) => setDraft({ ...draft, profilePhotoUrl: value })} />
              <Field label="Date of birth (optional)" type="date" value={draft.dateOfBirth} onChange={(value) => setDraft({ ...draft, dateOfBirth: value })} />
              <Field label="Gender (optional)" value={draft.gender} onChange={(value) => setDraft({ ...draft, gender: value })} />
              <Field label="Mobile number" value={draft.mobileNumber} onChange={(value) => setDraft({ ...draft, mobileNumber: value })} />
              <Field label="WhatsApp number" value={draft.whatsappNumber} onChange={(value) => setDraft({ ...draft, whatsappNumber: value })} />
              <Field label="Personal email (optional)" type="email" value={draft.personalEmail} onChange={(value) => setDraft({ ...draft, personalEmail: value })} />
              <Field label="Login email / username" type="email" required value={draft.email} onChange={(value) => setDraft({ ...draft, email: value })} />
              <Field label="Preferred language" value={draft.preferredLanguage} onChange={(value) => setDraft({ ...draft, preferredLanguage: value })} />
              {!editingId &&               <Field label="Initial password (12–72 characters)" type="password" required min="12" max="72" value={draft.initialPassword} onChange={(value) => setDraft({ ...draft, initialPassword: value })} />}
            </div>
          </FormSection>
          <FormSection title="Professional information">
            <div className="healer-form-grid">
              <Field label="Designation" value={draft.designation} onChange={(value) => setDraft({ ...draft, designation: value })} />
              <Field label="Practitioner / healer type" value={draft.practitionerType} onChange={(value) => setDraft({ ...draft, practitionerType: value })} />
              <Field label="Experience (years)" type="number" min="0" max="80" value={draft.experienceYears} onChange={(value) => setDraft({ ...draft, experienceYears: Number(value) })} />
              <Field label="Qualifications (comma-separated)" value={draft.qualifications} onChange={(value) => setDraft({ ...draft, qualifications: value })} />
              <Field label="Certifications" value={draft.certifications} onChange={(value) => setDraft({ ...draft, certifications: value })} />
              <Field label="Languages supported (comma-separated)" value={draft.languagesSupported} onChange={(value) => setDraft({ ...draft, languagesSupported: value })} />
              <Field label="Areas of practice" value={draft.areasOfPractice} onChange={(value) => setDraft({ ...draft, areasOfPractice: value })} />
            </div>
            <TextField label="Professional biography" value={draft.biography} onChange={(value) => setDraft({ ...draft, biography: value })} />
            <TextField label="Profile description" value={draft.profileDescription} onChange={(value) => setDraft({ ...draft, profileDescription: value })} />
          </FormSection>
          <FormSection title="Session preferences">
            <div className="healer-form-grid">
              <label className="healer-checkbox"><input type="checkbox" checked={draft.distanceHealing} onChange={(event) => setDraft({ ...draft, distanceHealing: event.target.checked })} /> Distance healing</label>
              <label className="healer-checkbox"><input type="checkbox" checked={draft.inPersonHealing} onChange={(event) => setDraft({ ...draft, inPersonHealing: event.target.checked })} /> In-person healing</label>
              <Field label="Supported session types" value={draft.supportedSessionTypes} onChange={(value) => setDraft({ ...draft, supportedSessionTypes: value })} />
              <Field label="Default session duration (minutes)" type="number" min="15" max="240" value={draft.defaultSessionDuration} onChange={(value) => setDraft({ ...draft, defaultSessionDuration: Number(value) })} />
              <Field label="Maximum daily session capacity" type="number" min="1" max="100" value={draft.maxDailySessions} onChange={(value) => setDraft({ ...draft, maxDailySessions: Number(value) })} />
            </div>
          </FormSection>
          {editingId && <p className="admin-muted">Account activation, deactivation, password reset and permission status are managed in the Account tab.</p>}
          <div className="admin-form-actions"><button type="button" className="admin-button secondary" onClick={() => setShowForm(false)}>Cancel</button>
            <button type="submit" className="admin-button primary" disabled={busy}>{busy ? "Saving…" : editingId ? "Save changes" : "Create healer account"}</button></div>
        </form>
      </section>
    </div>}
  </div>;
}

function Field({ label, value, onChange, type = "text", required = false, min, max }: {
  label: string; value: string | number; onChange: (value: string) => void;
  type?: string; required?: boolean; min?: string; max?: string;
}) {
  return <label>{label}<input required={required} type={type} min={min} max={max}
    value={value} onChange={(event) => onChange(event.target.value)} /></label>;
}

function TextField({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return <label>{label}<textarea maxLength={8000} value={value} onChange={(event) => onChange(event.target.value)} rows={3} /></label>;
}

function FormSection({ title, children }: { title: string; children: React.ReactNode }) {
  return <fieldset className="healer-form-section"><legend>{title}</legend>{children}</fieldset>;
}

function ProfileFact({ label, value }: { label: string; value: unknown }) {
  return <article className="healer-profile-fact"><small>{label}</small><strong>{String(value ?? "Not recorded")}</strong></article>;
}

function ProfilePanel({ title, icon: Icon, children }: { title: string; icon: LucideIcon; children: React.ReactNode }) {
  return <section className="healer-profile-panel"><h3><Icon size={16} />{title}</h3>{children}</section>;
}

function RecordTable({ rows, columns, empty }: {
  rows: Array<Record<string, unknown>>;
  columns: Array<[string, string]>;
  empty: string;
}) {
  if (!rows.length) return <p className="healer-empty">{empty}</p>;
  return <div className="admin-table-wrap"><table className="admin-table healer-record-table">
    <thead><tr>{columns.map(([, title]) => <th key={title}>{title.toUpperCase()}</th>)}</tr></thead>
    <tbody>{rows.map((row, index) => <tr key={String(row.id ?? row.assignment_id ?? index)}>
      {columns.map(([key, title]) => <td key={title}>{readableDate(
        key.endsWith("_at") || key.endsWith("_date") ? row[key] : null,
      ) === "Not recorded" ? String(row[key] ?? "—") : readableDate(row[key])}</td>)}
    </tr>)}</tbody>
  </table></div>;
}
