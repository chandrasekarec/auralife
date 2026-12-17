"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from "react";
import Link from "next/link";
import Image from "next/image";
import { useRouter } from "next/navigation";
import {
  Activity, Bell, CalendarDays, Check, ChevronRight, CircleHelp,
  FileText, Flower2, Heart, LayoutDashboard, LogOut, MessageSquare, ShieldCheck,
  UserRound, Wallet, Menu, X, type LucideIcon,
} from "lucide-react";
import {
  adminRequest,
  adminDownload,
  createCustomerProfileChangeRequest,
  createCustomerRescheduleRequest,
  createCustomerSupportRequest,
  getAuthenticatedRoles,
  getCustomerPortalOverview,
  initializeAuthSession,
  logout,
  markCustomerNotificationRead,
  submitCustomerPortalFeedback,
  type CustomerPortalOverview,
} from "../../lib/api";
import { AutoSaveDraftControls } from "../auto-save-draft-controls";
import { useAutoSaveDraft } from "../../lib/use-auto-save-draft";
import { ProgressPanel } from "../progress-panel";
import { BeforeAfterComparisonWorkspace } from "../before-after-comparison";
import { AutomationWorkspace } from "../automation-workspace";
import { ReportsWorkspace } from "../reports-workspace";
import { SessionTimelinePanel } from "../session-timeline";
import { formatDateTimeInIndia } from "../../lib/time";
import styles from "./portal.module.css";

type PortalLanguage = "en" | "ta" | "hi";
type PortalSection = "dashboard" | "profile" | "cases" | "notes" | "bookings" | "sessions" | "timeline" | "progress" | "comparison" | "automation" | "reports" | "payments" | "feedback" | "notifications" | "support" | "privacy";
type DataRow = Record<string, unknown>;
type SupportCategory = "GENERAL" | "BOOKING" | "PAYMENT" | "PROFILE" | "DOCUMENT";
const RESCHEDULE_REASONS = [
  "Customer Unavailable",
  "Customer Requested Change",
  "Healer Unavailable",
  "Healer Emergency",
  "Technical / Connectivity Issue",
  "Weather / Travel Issue",
  "Practice Schedule Change",
  "Other",
];
type ProfileChanges = {
  fullName: string;
  phoneE164: string;
  email: string;
  dateOfBirth: string;
  preferredLanguage: string;
  addressLine: string;
  area: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
};

const words: Record<PortalLanguage, Record<string, string>> = {
  en: {
    dashboard: "My Dashboard", profile: "My Profile", cases: "My Healing Cases", notes: "Shared Notes", bookings: "My Bookings",
    sessions: "My Sessions", timeline: "My Session Timeline", progress: "My Progress", comparison: "Before & After Comparison", automation: "Checkpoint & Maintenance", reports: "My Reports", payments: "Payments & Receipts",
    feedback: "Feedback", notifications: "Notifications", support: "Support", privacy: "Account & Privacy",
    welcome: "Your wellness journey, in one place.", activeCases: "Active cases", completedSessions: "Sessions completed",
    remainingSessions: "Sessions remaining", pendingFeedback: "Feedback requests", latestSession: "Latest session",
    nextSession: "Next appointment", outstanding: "Outstanding balance", openPortal: "A private customer space",
    loading: "Loading your portal…", retry: "Try again", empty: "Nothing to show yet.", newBooking: "Request a booking",
    requestReschedule: "Request reschedule", requestCancellation: "Request cancellation", send: "Submit request",
    download: "Download securely", language: "Language", consent: "I consent to AuraLife securely processing this feedback.",
    logout: "Sign out", secureNote: "You can access only information shared with your account.",
  },
  ta: {
    dashboard: "எனது முகப்பு", profile: "எனது சுயவிவரம்", cases: "எனது குணமடைதல் வழக்குகள்", notes: "பகிரப்பட்ட குறிப்புகள்", bookings: "எனது முன்பதிவுகள்",
    sessions: "எனது அமர்வுகள்", timeline: "எனது அமர்வு காலவரிசை", progress: "எனது முன்னேற்றம்", comparison: "முன் மற்றும் பின் ஒப்பீடு", automation: "சோதனை மற்றும் பராமரிப்பு", reports: "எனது அறிக்கைகள்", payments: "கட்டணங்கள் மற்றும் ரசீதுகள்",
    feedback: "கருத்து", notifications: "அறிவிப்புகள்", support: "ஆதரவு", privacy: "கணக்கு மற்றும் தனியுரிமை",
    welcome: "உங்கள் நலப் பயணம், ஒரே இடத்தில்.", activeCases: "செயலில் உள்ள வழக்குகள்", completedSessions: "நிறைவு செய்த அமர்வுகள்",
    remainingSessions: "மீதமுள்ள அமர்வுகள்", pendingFeedback: "கருத்துக் கோரிக்கைகள்", latestSession: "சமீபத்திய அமர்வு",
    nextSession: "அடுத்த சந்திப்பு", outstanding: "நிலுவைத் தொகை", openPortal: "தனிப்பட்ட வாடிக்கையாளர் பகுதி",
    loading: "உங்கள் பகுதி ஏற்றப்படுகிறது…", retry: "மீண்டும் முயற்சி", empty: "தற்போது காட்ட எதுவும் இல்லை.", newBooking: "முன்பதிவு கோரிக்கை",
    requestReschedule: "மறுஅட்டவணை கோரிக்கை", requestCancellation: "ரத்துசெய்தல் கோரிக்கை", send: "கோரிக்கையை அனுப்பு",
    download: "பாதுகாப்பாகப் பதிவிறக்கு", language: "மொழி", consent: "இந்தக் கருத்தை AuraLife பாதுகாப்பாகச் செயலாக்க ஒப்புக்கொள்கிறேன்.",
    logout: "வெளியேறு", secureNote: "உங்கள் கணக்குடன் பகிரப்பட்ட தகவல்களை மட்டுமே அணுக முடியும்.",
  },
  hi: {
    dashboard: "मेरा डैशबोर्ड", profile: "मेरी प्रोफ़ाइल", cases: "मेरे हीलिंग केस", notes: "साझा किए गए नोट्स", bookings: "मेरी बुकिंग",
    sessions: "मेरे सत्र", timeline: "मेरी सत्र समयरेखा", progress: "मेरी प्रगति", comparison: "Before & After Comparison", automation: "चेकपॉइंट और मेंटेनेंस", reports: "मेरी रिपोर्ट", payments: "भुगतान और रसीदें",
    feedback: "प्रतिक्रिया", notifications: "सूचनाएँ", support: "सहायता", privacy: "खाता और गोपनीयता",
    welcome: "आपकी वेलनेस यात्रा, एक ही जगह पर।", activeCases: "सक्रिय केस", completedSessions: "पूरे हुए सत्र",
    remainingSessions: "शेष सत्र", pendingFeedback: "प्रतिक्रिया अनुरोध", latestSession: "पिछला सत्र",
    nextSession: "अगली अपॉइंटमेंट", outstanding: "बकाया राशि", openPortal: "निजी ग्राहक क्षेत्र",
    loading: "आपका पोर्टल लोड हो रहा है…", retry: "फिर प्रयास करें", empty: "अभी दिखाने के लिए कुछ नहीं है।", newBooking: "बुकिंग का अनुरोध",
    requestReschedule: "समय बदलने का अनुरोध", requestCancellation: "रद्द करने का अनुरोध", send: "अनुरोध भेजें",
    download: "सुरक्षित रूप से डाउनलोड करें", language: "भाषा", consent: "मैं AuraLife को इस प्रतिक्रिया को सुरक्षित रूप से संसाधित करने की सहमति देता/देती हूँ।",
    logout: "साइन आउट", secureNote: "आप केवल अपने खाते के साथ साझा की गई जानकारी देख सकते हैं।",
  },
};

const sections: Array<{ id: PortalSection; icon: LucideIcon; label: string }> = [
  { id: "dashboard", icon: LayoutDashboard, label: "dashboard" },
  { id: "profile", icon: UserRound, label: "profile" },
  { id: "cases", icon: Heart, label: "cases" },
  { id: "notes", icon: FileText, label: "notes" },
  { id: "bookings", icon: CalendarDays, label: "bookings" },
  { id: "sessions", icon: Activity, label: "sessions" },
  { id: "timeline", icon: Activity, label: "timeline" },
  { id: "progress", icon: Activity, label: "progress" },
  { id: "comparison", icon: Activity, label: "comparison" },
  { id: "automation", icon: Activity, label: "automation" },
  { id: "reports", icon: FileText, label: "reports" },
  { id: "payments", icon: Wallet, label: "payments" },
  { id: "feedback", icon: MessageSquare, label: "feedback" },
  { id: "notifications", icon: Bell, label: "notifications" },
  { id: "support", icon: CircleHelp, label: "support" },
  { id: "privacy", icon: ShieldCheck, label: "privacy" },
];

function text(row: DataRow, key: string, fallback = ""): string {
  const value = row[key];
  return typeof value === "string" || typeof value === "number" ? String(value) : fallback;
}

function count(row: DataRow, key: string): number {
  const value = row[key];
  return typeof value === "number" ? value : Number(value ?? 0);
}

function dateLabel(value: unknown): string {
  if (typeof value !== "string" && !(value instanceof Date)) return "—";
  try {
    return formatDateTimeInIndia(String(value));
  } catch {
    return "—";
  }
}

function readable(value: string): string {
  return value.replaceAll("_", " ").toLowerCase().replace(/^\w/, (first) => first.toUpperCase());
}

export default function CustomerPortalPage() {
  const router = useRouter();
  const [language, setLanguage] = useState<PortalLanguage>("en");
  const [section, setSection] = useState<PortalSection>("dashboard");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [data, setData] = useState<CustomerPortalOverview | null>(null);
  const [sharedNotes, setSharedNotes] = useState<DataRow[]>([]);
  const [progressCaseId, setProgressCaseId] = useState("");
  const [timelineCaseId, setTimelineCaseId] = useState("");
  const [loading, setLoading] = useState(true);
  const [currentTime, setCurrentTime] = useState<number | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [supportCategory, setSupportCategory] = useState<SupportCategory>("GENERAL");
  const [supportSubject, setSupportSubject] = useState("");
  const [supportMessage, setSupportMessage] = useState("");
  const [supportBooking, setSupportBooking] = useState("");
  const [rescheduleTarget, setRescheduleTarget] = useState<DataRow | null>(null);
  const [rescheduleReason, setRescheduleReason] = useState("Customer Requested Change");
  const [rescheduleRemarks, setRescheduleRemarks] = useState("");
  const [feedbackMessage, setFeedbackMessage] = useState("");
  const [feedbackLanguage, setFeedbackLanguage] = useState<"EN" | "TA" | "HI">("EN");
  const [feedbackSession, setFeedbackSession] = useState("");
  const [feedbackConsent, setFeedbackConsent] = useState(false);
  const [profileChanges, setProfileChanges] = useState<ProfileChanges>({
    fullName: "", phoneE164: "", email: "", dateOfBirth: "", preferredLanguage: "",
    addressLine: "", area: "", city: "", state: "", postalCode: "", country: "",
  });
  const [profileReason, setProfileReason] = useState("");
  const previousBodyOverflow = useRef<string | null>(null);

  useEffect(() => {
    const overlayOpen = mobileNavOpen || Boolean(rescheduleTarget);
    if (!overlayOpen) {
      if (previousBodyOverflow.current !== null) {
        document.body.style.overflow = previousBodyOverflow.current;
        previousBodyOverflow.current = null;
      }
      return;
    }
    if (previousBodyOverflow.current === null) {
      previousBodyOverflow.current = document.body.style.overflow;
    }
    document.body.style.overflow = "hidden";
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      if (mobileNavOpen) setMobileNavOpen(false);
      else if (!busy) setRescheduleTarget(null);
    };
    const closeOnDesktop = () => {
      if (window.innerWidth > 760) setMobileNavOpen(false);
    };
    window.addEventListener("keydown", closeOnEscape);
    window.addEventListener("resize", closeOnDesktop);
    return () => {
      window.removeEventListener("keydown", closeOnEscape);
      window.removeEventListener("resize", closeOnDesktop);
    };
  }, [busy, mobileNavOpen, rescheduleTarget]);

  const customerId = data ? text(data.profile, "customer_id") : "";
  const profileDraftValue = useMemo(
    () => ({ profileChanges, profileReason }),
    [profileChanges, profileReason],
  );
  const feedbackDraftValue = useMemo(
    () => ({ feedbackMessage, feedbackLanguage, feedbackSession }),
    [feedbackLanguage, feedbackMessage, feedbackSession],
  );
  const supportDraftValue = useMemo(
    () => ({ supportCategory, supportSubject, supportMessage, supportBooking }),
    [supportBooking, supportCategory, supportMessage, supportSubject],
  );
  const restoreProfileDraft = useCallback((payload: Record<string, unknown>) => {
    if (payload.profileChanges && typeof payload.profileChanges === "object") {
      const restored = payload.profileChanges as Record<string, unknown>;
      const readField = (field: keyof ProfileChanges) =>
        typeof restored[field] === "string" ? restored[field] : "";
      setProfileChanges({
        fullName: readField("fullName"),
        phoneE164: readField("phoneE164"),
        email: readField("email"),
        dateOfBirth: readField("dateOfBirth"),
        preferredLanguage: readField("preferredLanguage"),
        addressLine: readField("addressLine"),
        area: readField("area"),
        city: readField("city"),
        state: readField("state"),
        postalCode: readField("postalCode"),
        country: readField("country"),
      });
    }
    setProfileReason(typeof payload.profileReason === "string" ? payload.profileReason : "");
  }, []);
  const restoreFeedbackDraft = useCallback((payload: Record<string, unknown>) => {
    setFeedbackMessage(typeof payload.feedbackMessage === "string" ? payload.feedbackMessage : "");
    setFeedbackLanguage(
      payload.feedbackLanguage === "TA" || payload.feedbackLanguage === "HI"
        ? payload.feedbackLanguage
        : "EN",
    );
    setFeedbackSession(typeof payload.feedbackSession === "string" ? payload.feedbackSession : "");
    setFeedbackConsent(false);
  }, []);
  const restoreSupportDraft = useCallback((payload: Record<string, unknown>) => {
    const category = payload.supportCategory;
    setSupportCategory(
      category === "BOOKING" || category === "PAYMENT" || category === "PROFILE" || category === "DOCUMENT"
        ? category
        : "GENERAL",
    );
    setSupportSubject(typeof payload.supportSubject === "string" ? payload.supportSubject : "");
    setSupportMessage(typeof payload.supportMessage === "string" ? payload.supportMessage : "");
    setSupportBooking(typeof payload.supportBooking === "string" ? payload.supportBooking : "");
  }, []);
  const profileDraft = useAutoSaveDraft({
    formKey: "customer.profile-change",
    entityId: customerId || null,
    value: profileDraftValue,
    enabled: Boolean(data && customerId),
    onRestore: restoreProfileDraft,
  });
  const feedbackDraft = useAutoSaveDraft({
    formKey: "customer.feedback",
    entityId: customerId || null,
    value: feedbackDraftValue,
    enabled: Boolean(data && customerId),
    onRestore: restoreFeedbackDraft,
  });
  const supportDraft = useAutoSaveDraft({
    formKey: "customer.support",
    entityId: customerId || null,
    value: supportDraftValue,
    enabled: Boolean(data && customerId),
    onRestore: restoreSupportDraft,
  });

  const t = words[language];
  const load = useCallback(async () => {
    setError("");
    try {
      setData(await getCustomerPortalOverview());
      setCurrentTime(Date.now());
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The portal could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (section !== "notes") return;
    let active = true;
    adminRequest<DataRow[]>("/customer/portal/notes").then((notes) => {
      if (active) setSharedNotes(notes);
    }).catch((cause) => {
      if (active) setError(cause instanceof Error ? cause.message : "Shared notes could not be loaded.");
    });
    return () => { active = false; };
  }, [section]);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((authenticated) => {
      if (!active) return;
      if (!authenticated) {
        router.replace("/login");
        return;
      }
      const roles = getAuthenticatedRoles();
      if (!roles.includes("CUSTOMER")) {
        router.replace(roles.includes("ADMIN") ? "/admin" : roles.includes("HEALER") ? "/healer" : "/login");
        return;
      }
      void load();
    });
    return () => { active = false; };
  }, [load, router]);

  const upcomingBooking = useMemo(() => {
    if (currentTime === null) return undefined;
    return (data?.bookings ?? [])
      .filter((booking) => ["CONFIRMED", "RESCHEDULED"].includes(text(booking, "status"))
        && Date.parse(text(booking, "scheduled_start_at")) >= currentTime)
      .sort((left, right) => Date.parse(text(left, "scheduled_start_at")) - Date.parse(text(right, "scheduled_start_at")))[0];
  }, [currentTime, data]);

  const sessionsRemaining = useMemo(() => {
    const cases = data?.cases ?? [];
    if (!cases.length) return 0;
    if (cases.some((item) => typeof item.remaining_sessions !== "number")) return null;
    return cases.reduce((total, item) => total + count(item, "remaining_sessions"), 0);
  }, [data]);

  const packageSessionTotal = useMemo(() => (data?.cases ?? []).reduce(
    (total, item) => total + count(item, "total_sessions"),
    0,
  ), [data]);

  const sessionProgress = packageSessionTotal > 0
    ? Math.min(100, Math.round((data?.dashboard.completed_sessions ?? 0) / packageSessionTotal * 100))
    : null;

  async function submitSupport(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true); setError(""); setNotice("");
    try {
      await supportDraft.saveNow();
      await createCustomerSupportRequest({
        category: supportCategory,
        subject: supportSubject,
        message: supportMessage,
        ...(supportBooking ? { appointmentId: supportBooking } : {}),
      });
      await supportDraft.discard();
      supportDraft.markClean({
        supportCategory: "GENERAL",
        supportSubject: "",
        supportMessage: "",
        supportBooking: "",
      });
      setSupportSubject(""); setSupportMessage(""); setSupportBooking("");
      setSupportCategory("GENERAL");
      setNotice("Your request has been submitted. The support team will follow up.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Your request could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function requestBookingAction(booking: DataRow, action: "RESCHEDULE" | "CANCEL") {
    const isCancel = action === "CANCEL";
    if (!isCancel) {
      setRescheduleTarget(booking);
      setRescheduleReason("Customer Requested Change");
      setRescheduleRemarks("");
      return;
    }
    setBusy(true); setError(""); setNotice("");
    try {
      await createCustomerSupportRequest({
        category: "BOOKING",
        subject: `${isCancel ? "Cancellation" : "Reschedule"} request · ${text(booking, "booking_reference")}`,
        message: `The customer requested to cancel this booking. This request does not change the appointment; staff confirmation is required.`,
        appointmentId: text(booking, "id"),
      });
      setNotice("Cancellation requested. Your booking remains unchanged until AuraLife confirms.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The booking request could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function submitRescheduleRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!rescheduleTarget) return;
    setBusy(true); setError(""); setNotice("");
    try {
      await createCustomerRescheduleRequest({
        appointmentId: text(rescheduleTarget, "id"),
        reason: rescheduleReason,
        remarks: rescheduleRemarks.trim() || undefined,
      });
      setRescheduleTarget(null);
      setNotice("Reschedule requested. Your current appointment remains unchanged until AuraLife confirms.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The reschedule request could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function submitProfileChange(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const changes = Object.fromEntries(
      Object.entries(profileChanges).filter(([, value]) => value.trim()).map(([key, value]) => [key, value.trim()]),
    );
    if (!Object.keys(changes).length) {
      setError("Enter at least one change to request.");
      return;
    }
    setBusy(true); setError(""); setNotice("");
    try {
      await profileDraft.saveNow();
      await createCustomerProfileChangeRequest({ changes, reason: profileReason });
      await profileDraft.discard();
      profileDraft.markClean({
        profileChanges: {
          fullName: "", phoneE164: "", email: "", dateOfBirth: "", preferredLanguage: "",
          addressLine: "", area: "", city: "", state: "", postalCode: "", country: "",
        },
        profileReason: "",
      });
      setProfileChanges({
        fullName: "", phoneE164: "", email: "", dateOfBirth: "", preferredLanguage: "",
        addressLine: "", area: "", city: "", state: "", postalCode: "", country: "",
      });
      setProfileReason("");
      setNotice("Your profile change request was sent for administrator review.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The profile change request could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function submitFeedback(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true); setError(""); setNotice("");
    try {
      await feedbackDraft.saveNow();
      const session = data?.sessions.find((item) => text(item, "id") === feedbackSession);
      const sessionCaseId = session ? text(session, "case_episode_id") : "";
      await submitCustomerPortalFeedback({
        ...(sessionCaseId ? { caseEpisodeId: sessionCaseId } : {}),
        ...(feedbackSession ? { therapySessionId: feedbackSession } : {}),
        language: feedbackLanguage,
        message: feedbackMessage,
        consentAccepted: feedbackConsent,
      });
      await feedbackDraft.discard();
      feedbackDraft.markClean({
        feedbackMessage: "",
        feedbackLanguage,
        feedbackSession: "",
      });
      setFeedbackMessage(""); setFeedbackSession(""); setFeedbackConsent(false);
      setNotice("Your feedback was submitted.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Your feedback could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function markRead(id: string) {
    try {
      await markCustomerNotificationRead(id);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The notification could not be updated.");
    }
  }

  async function signOut() {
    await logout();
    router.replace("/login");
  }

  function renderDashboard() {
    if (!data) return null;
    const dashboard = data.dashboard;
    const cards = [
      [Heart, t.activeCases, dashboard.active_cases],
      [Activity, t.completedSessions, dashboard.completed_sessions],
      [Check, t.remainingSessions, sessionsRemaining ?? "—"],
      [MessageSquare, t.pendingFeedback, dashboard.pending_feedback],
    ] as const;
    return <>
      <section className={styles.hero}>
        <div><span className={styles.eyebrow}>{t.openPortal}</span><h2>{t.welcome}</h2><p>{t.secureNote}</p></div>
        <div className={styles.heroMark}><Flower2 size={36} aria-hidden="true" /></div>
      </section>
      <section className={styles.metrics} aria-label="Journey overview">
        {cards.map(([Icon, label, value]) => <article className={styles.metric} key={label}>
          <span className={styles.metricIcon}><Icon size={19} aria-hidden="true" /></span>
          <span className={styles.metricLabel}>{label}</span><strong>{value}</strong>
        </article>)}
      </section>
      <section className={styles.columns}>
        <article className={styles.panel}>
          <h3>{t.nextSession}</h3>
          {upcomingBooking ? <div className={styles.nextBooking}>
            <span className={styles.dateBadge}><CalendarDays size={20}/></span>
            <div><strong>{text(upcomingBooking, "program_name", "AuraLife session")}</strong>
              <p>{dateLabel(upcomingBooking.scheduled_start_at)} · {readable(text(upcomingBooking, "session_type"))}</p>
              <small>{text(upcomingBooking, "booking_reference")} · {readable(text(upcomingBooking, "status"))}</small>
            </div>
          </div> : <EmptyState label={t.empty} />}
          <Link className={styles.textLink} href="/book">{t.newBooking}<ChevronRight size={15}/></Link>
        </article>
        <article className={styles.panel}>
          <h3>Journey overview</h3>
          {sessionProgress === null ? <p className={styles.muted}>Package session totals are not available yet.</p> : <div className={styles.progressLine} aria-label={`${sessionProgress}% of package sessions recorded as completed`}><span style={{ width: `${sessionProgress}%` }} /></div>}
          <p className={styles.muted}>Attendance is shown for reference, not as a measure or promise of a health outcome.</p>
          <div className={styles.smallStat}><span>{t.latestSession}</span><strong>{dateLabel(dashboard.latest_session_at)}</strong></div>
          {dashboard.outstanding_balance > 0 && <div className={styles.smallStat}><span>{t.outstanding}</span><strong>₹{dashboard.outstanding_balance.toLocaleString("en-IN")}</strong></div>}
        </article>
      </section>
      <section className={styles.panel}><h3>Recent sessions</h3>{data.sessions.slice(0, 4).length
        ? data.sessions.slice(0, 4).map((session) => <SessionRow key={text(session, "id")} item={session}/>)
        : <EmptyState label={t.empty}/>}</section>
    </>;
  }

  function renderContent() {
    if (!data) return null;
    switch (section) {
      case "dashboard": return renderDashboard();
      case "profile": return <section className={styles.panel}>
        <SectionHeading title={t.profile} subtitle="Your account details are private to you and authorized AuraLife staff."/>
        <dl className={styles.profileGrid}>
          <Info label="Customer ID" value={text(data.profile, "customer_id")}/>
          <Info label="Full name" value={text(data.profile, "full_name")}/>
          <Info label="Mobile" value={text(data.profile, "phone_e164")}/>
          <Info label="Email" value={text(data.profile, "email")}/>
          <Info label="Date of birth" value={text(data.profile, "date_of_birth")}/>
          <Info label="Preferred language" value={text(data.profile, "preferred_language")}/>
          <Info label="Address" value={[text(data.profile, "address_line"), text(data.profile, "area"), text(data.profile, "city"), text(data.profile, "state"), text(data.profile, "postal_code"), text(data.profile, "country")].filter(Boolean).join(", ")}/>
        </dl>
        <h3>Request a profile correction</h3>
        <p className={styles.muted}>Sensitive changes are submitted to an administrator for review; your profile is not changed immediately.</p>
        <AutoSaveDraftControls draft={profileDraft}/>
        <form className={styles.formGrid} onSubmit={(event) => void submitProfileChange(event)}>
          <fieldset className={styles.draftFieldset} disabled={profileDraft.hasRecovery || profileDraft.status === "loading"}
            onBlurCapture={() => void profileDraft.saveNow()}>
          <label>Full name<input value={profileChanges.fullName} onChange={(event) => setProfileChanges({ ...profileChanges, fullName: event.target.value })} maxLength={160}/></label>
          <label>Mobile (international format)<input value={profileChanges.phoneE164} onChange={(event) => setProfileChanges({ ...profileChanges, phoneE164: event.target.value })} placeholder="+919876543210" maxLength={20}/></label>
          <label>Email<input type="email" value={profileChanges.email} onChange={(event) => setProfileChanges({ ...profileChanges, email: event.target.value })}/></label>
          <label>Date of birth<input type="date" value={profileChanges.dateOfBirth} onChange={(event) => setProfileChanges({ ...profileChanges, dateOfBirth: event.target.value })}/></label>
          <label>Preferred language<input value={profileChanges.preferredLanguage} onChange={(event) => setProfileChanges({ ...profileChanges, preferredLanguage: event.target.value })} maxLength={32}/></label>
          <label>Address<input value={profileChanges.addressLine} onChange={(event) => setProfileChanges({ ...profileChanges, addressLine: event.target.value })} maxLength={300}/></label>
          <label>Area<input value={profileChanges.area} onChange={(event) => setProfileChanges({ ...profileChanges, area: event.target.value })} maxLength={160}/></label>
          <label>City<input value={profileChanges.city} onChange={(event) => setProfileChanges({ ...profileChanges, city: event.target.value })} maxLength={120}/></label>
          <label>State<input value={profileChanges.state} onChange={(event) => setProfileChanges({ ...profileChanges, state: event.target.value })} maxLength={120}/></label>
          <label>Postal code<input value={profileChanges.postalCode} onChange={(event) => setProfileChanges({ ...profileChanges, postalCode: event.target.value })} maxLength={24}/></label>
          <label>Country<input value={profileChanges.country} onChange={(event) => setProfileChanges({ ...profileChanges, country: event.target.value })} maxLength={120}/></label>
          <label className={styles.fullWidth}>Reason for request<textarea value={profileReason} onChange={(event) => setProfileReason(event.target.value)} maxLength={1000} rows={3}/></label>
          <button className={styles.primaryButton} type="submit" disabled={busy}>{t.send}</button>
          </fieldset>
        </form>
        <h3>Change requests</h3><RequestList rows={data.profileChangeRequests} empty={t.empty}/>
      </section>;
      case "notes": return <section className={styles.panel}>
        <SectionHeading title={t.notes} subtitle="Only notes explicitly approved and shared by AuraLife are shown here. Internal healer and administrative notes remain private."/>
        {sharedNotes.length ? sharedNotes.map((note) => <article className={styles.sharedNote} key={text(note, "id")}>
          <div className={styles.sharedNoteHeading}>
            <div><span className={styles.sharedNoteBadge}>Shared with you</span><h3>{text(note, "title")}</h3></div>
            <small>{dateLabel(note.createdAt)}</small>
          </div>
          <div className={styles.sharedNoteMeta}>
            <span>{text(note, "category")}</span>
            {text(note, "caseRef") && <span>Case {text(note, "caseRef")}</span>}
            {text(note, "therapySessionId") && <span>Session {text(note, "therapySessionId").slice(0, 8)}</span>}
            {text(note, "bookingReference") && <span>Booking {text(note, "bookingReference")}</span>}
          </div>
          <p>{text(note, "content")}</p>
        </article>) : <EmptyState label={t.empty}/>}
      </section>;
      case "cases": return <section className={styles.panel}>
        <SectionHeading title={t.cases} subtitle="Only your own case details are shown. Internal clinical notes are not included."/>
        {data.cases.length ? data.cases.map((item) => <article className={styles.caseCard} key={text(item, "id")}>
          <div className={styles.caseTop}><div><span className={styles.eyebrow}>{text(item, "case_ref")}</span><h3>{text(item, "title", "Healing case")}</h3></div><Status value={text(item, "status")}/></div>
          <p className={styles.muted}>{text(item, "primary_concern") || "No customer-facing concern has been added."}</p>
          <div className={styles.factRow}><span>Started {text(item, "start_date") || "—"}</span><span>{text(item, "package_name", "Package details pending")}</span><span>{count(item, "completed_sessions")} / {count(item, "total_sessions")} sessions</span></div>
          {data.healers.filter((healer) =>
            text(healer, "case_episode_id") === text(item, "id")).map((healer) =>
              <div className={styles.healerProfile} key={text(healer, "assignment_id")}>
                {typeof healer.profile_photo_url === "string" && healer.profile_photo_url &&
                  <Image src={healer.profile_photo_url} alt="" width={48} height={48} unoptimized/>}
                <div><strong>{text(healer, "display_name")}</strong>
                  <p>{text(healer, "professional_designation") || "AuraLife healer"} · {readable(text(healer, "session_format"))}</p>
                  <small>{text(healer, "languages_supported") || "Languages on request"}{healer.qualifications_verified === true && text(healer, "approved_qualifications") ? ` · Verified: ${text(healer, "approved_qualifications")}` : ""}</small>
                </div>
              </div>)}
          {text(item, "next_session_at") && <small>Next session: {dateLabel(item.next_session_at)}</small>}
        </article>) : <EmptyState label={t.empty}/>}
      </section>;
      case "bookings": return <section className={styles.panel}>
        <SectionHeading title={t.bookings} subtitle="Requests remain pending until the existing booking workflow confirms them."/>
        <Link className={styles.primaryButton} href="/book">{t.newBooking}</Link>
        {data.bookings.length ? <div className={styles.tableWrap}><table><thead><tr><th>Reference</th><th>Type</th><th>Case / trial details</th><th>Date</th><th>Session</th><th>Healer</th><th>Status</th><th>Payment</th><th>Actions</th></tr></thead><tbody>
          {data.bookings.map((item) => {
            const requests = data.rescheduleRequests.filter((request) => text(request, "appointment_id") === text(item, "id"));
            const pendingRequest = requests.some((request) => text(request, "status") === "PENDING");
            const freeTrial = text(item, "booking_type") === "FREE_TRIAL";
            return <tr key={text(item, "id")}><td>{text(item, "booking_reference")}</td><td>{freeTrial ? "Free Trial" : readable(text(item, "booking_type", "PAID"))}</td><td>{text(item, "case_ref")} · {text(item, "case_name")}{freeTrial && <details><summary>Trial details</summary><small>{text(item, "duration_minutes")} minutes · {text(item, "trial_language")}</small><small>Concern: {text(item, "trial_primary_concern", "—")}</small><small>Instructions: {text(item, "trial_special_instructions", "—")}</small></details>}</td><td>{dateLabel(item.scheduled_start_at || item.requested_start_at)}</td><td>{readable(text(item, "session_type"))}</td><td>{text(item, "healer_name") || "To be assigned"}</td><td><Status value={text(item, "status")}/>{requests.map((request) => <small className={styles.requestStatus} key={text(request, "id")}>Reschedule {readable(text(request, "status"))} · {dateLabel(request.requested_at)}</small>)}</td><td>{freeTrial ? "₹0 · Free trial" : readable(text(item, "payment_status"))}</td><td className={styles.actionCell}>
            {["CONFIRMED", "RESCHEDULED", "NO_SHOW"].includes(text(item, "status")) && <button type="button" onClick={() => void requestBookingAction(item, "RESCHEDULE")} disabled={busy || pendingRequest}>{t.requestReschedule}</button>}
            {["PENDING", "CONFIRMED", "RESCHEDULED"].includes(text(item, "status")) && <button type="button" onClick={() => void requestBookingAction(item, "CANCEL")} disabled={busy}>{t.requestCancellation}</button>}
          </td></tr>;
          })}
        </tbody></table></div> : <EmptyState label={t.empty}/>}
      </section>;
      case "sessions": return <section className={styles.panel}>
        <SectionHeading title={t.sessions} subtitle="Session dates and attendance only. Private healer notes and unapproved summaries are not displayed."/>
        {data.sessions.length ? data.sessions.map((session) => <SessionRow key={text(session, "id")} item={session}/>) : <EmptyState label={t.empty}/>}
      </section>;
      case "timeline": return <section className={styles.panel}>
        <SectionHeading title={t.timeline} subtitle="Your own episode history, with private practitioner observations removed."/>
        {data.cases.length > 0 ? <>
          <label className={styles.languageSelect}>Case / episode<select value={timelineCaseId || text(data.cases[0], "id")}
            onChange={(event) => setTimelineCaseId(event.target.value)}>
            {data.cases.map((item) => <option key={text(item, "id")} value={text(item, "id")}>
              {text(item, "case_ref")} · {text(item, "title", "Healing case")}
            </option>)}
          </select></label>
          <SessionTimelinePanel
            caseId={timelineCaseId || text(data.cases[0], "id")}
            request={adminRequest}
            downloadReport={adminDownload}
            locale={language === "ta" ? "ta" : "en"}
            onOpenProgress={() => setSection("progress")}/>
        </> : <EmptyState label={t.empty}/>}
      </section>;
      case "progress": return <section className={styles.panel}>
        <SectionHeading title={t.progress} subtitle="A record of attendance and your own feedback, not a medical assessment or guarantee."/>
        {data.cases.length > 0 ? <>
          <label className={styles.languageSelect}>Case / episode<select value={progressCaseId || text(data.cases[0], "id")}
            onChange={(event) => setProgressCaseId(event.target.value)}>
            {data.cases.map((item) => <option key={text(item, "id")} value={text(item, "id")}>
              {text(item, "case_ref")} · {text(item, "title", "Healing case")}
            </option>)}
          </select></label>
          <ProgressPanel caseId={progressCaseId || text(data.cases[0], "id")}
            request={adminRequest} basePath="/customer/portal/cases"
            downloadReport={adminDownload} customerView/>
        </> : <EmptyState label={t.empty}/>}
      </section>;
      case "comparison": return <BeforeAfterComparisonWorkspace basePath="/customer/comparisons"
        request={adminRequest} downloadReport={adminDownload} customerView
        language={language === "ta" ? "TA" : "EN"}/>;
      case "automation": return <AutomationWorkspace mode="customer"/>;
      case "reports": return <ReportsWorkspace basePath="/customer/reports" role="CUSTOMER"/>;
      case "payments": return <section className={styles.panel}>
        <SectionHeading title={t.payments} subtitle="Payment records are read-only here. AuraLife does not store card numbers or CVV."/>
        <div className={styles.metrics}>
          {[["Total billed","total_billed"],["Paid","total_paid"],["Outstanding","outstanding_balance"],["Refunds","total_refunds"],["Pending","pending_payments"],["Overdue","overdue_payments"]].map(([label,key]) => <article className={styles.metric} key={key}><span className={styles.metricLabel}>{label}</span><strong>₹{count(data.billingSummary,key).toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}</strong></article>)}
        </div>
        <h3>Case-wise billing</h3>{data.caseBilling.length ? data.caseBilling.map((item) => <div className={styles.listRow} key={text(item,"case_episode_id")}><div><strong>{text(item,"case_name")}</strong><p>{text(item,"case_ref")}</p></div><div className={styles.alignRight}><strong>₹{count(item,"outstanding").toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})} outstanding</strong><small>₹{count(item,"billed").toLocaleString("en-IN")} billed · ₹{count(item,"paid").toLocaleString("en-IN")} paid</small></div></div>) : <EmptyState label={t.empty}/>}
        <h3>Invoices</h3>{data.invoices.length ? data.invoices.map((item) => <div className={styles.listRow} key={text(item, "id")}><div><strong>{text(item, "invoice_number")}</strong><p>{text(item, "description")} · {text(item, "invoice_date")} · {text(item,"case_name")}</p></div><div className={styles.alignRight}><strong>₹{count(item, "total_amount").toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}</strong><Status value={text(item, "status")}/><button type="button" onClick={() => void adminDownload(`/customer/portal/invoices/${text(item,"id")}/pdf`,`invoice-${text(item,"invoice_number")}.pdf`)}>{t.download} invoice</button></div></div>) : <EmptyState label={t.empty}/>}
        <h3>Payments</h3>{data.payments.length ? data.payments.map((item) => <div className={styles.listRow} key={text(item, "id")}><div><strong>₹{count(item, "amount").toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}</strong><p>{readable(text(item, "payment_method"))} · {dateLabel(item.paid_at || item.created_at)} · {text(item,"invoice_number")}</p></div><div className={styles.alignRight}><Status value={text(item, "status")}/><small>{text(item, "receipt_number") || text(item,"payment_reference")}</small><button type="button" onClick={() => void adminDownload(`/customer/portal/payments/${text(item,"id")}/receipt.pdf`,`receipt-${text(item,"receipt_number")||text(item,"id")}.pdf`)}>{t.download} receipt</button></div></div>) : <EmptyState label={t.empty}/>}
        <h3>Refunds</h3>{data.refunds.length ? data.refunds.map((item) => <div className={styles.listRow} key={text(item,"id")}><div><strong>₹{count(item,"amount").toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}</strong><p>{text(item,"reason")} · {text(item,"invoice_number")}</p></div><div className={styles.alignRight}><Status value={text(item,"status")}/><small>{text(item,"refund_reference") || "Refund reference pending"}</small></div></div>) : <EmptyState label={t.empty}/>}
      </section>;
      case "feedback": return <section className={styles.panel}>
        <SectionHeading title={t.feedback} subtitle="Share a wellness experience in English, Tamil or Hindi. Avoid including information you do not want AuraLife to process."/>
        <AutoSaveDraftControls draft={feedbackDraft}/>
        <form className={styles.stackedForm} onSubmit={(event) => void submitFeedback(event)}>
          <fieldset className={`${styles.draftFieldset} ${styles.stackedDraftFieldset}`}
            disabled={feedbackDraft.hasRecovery || feedbackDraft.status === "loading"}
            onBlurCapture={() => void feedbackDraft.saveNow()}>
          <label>Feedback language<select value={feedbackLanguage} onChange={(event) => setFeedbackLanguage(event.target.value as "EN" | "TA" | "HI")}><option value="EN">English</option><option value="TA">தமிழ் (Tamil)</option><option value="HI">हिन्दी (Hindi)</option></select></label>
          <label>Related completed session (optional)<select value={feedbackSession} onChange={(event) => setFeedbackSession(event.target.value)}><option value="">General feedback</option>{data.sessions.filter((item) => text(item, "status") === "COMPLETED").map((item) => <option key={text(item, "id")} value={text(item, "id")}>{text(item, "case_ref")} · Session {text(item, "session_number")} · {dateLabel(item.session_date)}</option>)}</select></label>
          <label>Your feedback<textarea required maxLength={4000} rows={5} value={feedbackMessage} onChange={(event) => setFeedbackMessage(event.target.value)}/></label>
          <label className={styles.consent}><input type="checkbox" checked={feedbackConsent} onChange={(event) => setFeedbackConsent(event.target.checked)}/>{t.consent}</label>
          <button className={styles.primaryButton} type="submit" disabled={busy || !feedbackConsent}>{t.send}</button>
          </fieldset>
        </form>
        <h3>My submitted feedback</h3>{data.feedback.map((item) => <div className={styles.listRow} key={text(item, "id")}><div><strong>{readable(text(item, "language"))} · {dateLabel(item.submitted_at)}</strong>{text(item,"corrected_message")?<><p><small>Original feedback</small><br/>{text(item,"original_message")}</p><p><small>Corrected feedback</small><br/>{text(item,"corrected_message")}</p></>:<p>{text(item,"message")}</p>}</div></div>)}
        <Link className={styles.textLink} href="/feedback">Record or review voice feedback<ChevronRight size={15}/></Link>
      </section>;
      case "notifications": return <section className={styles.panel}>
        <SectionHeading title={t.notifications} subtitle="Important updates for this account."/>
        {data.notifications.length ? data.notifications.map((item) => <article className={styles.notification} key={text(item, "id")}><span className={text(item, "read_at") ? styles.readDot : styles.unreadDot}/><div><strong>{text(item, "title")}</strong><p>{text(item, "body")}</p><small>{dateLabel(item.created_at)}</small></div>{!text(item, "read_at") && <button type="button" onClick={() => void markRead(text(item, "id"))} aria-label="Mark notification as read">Mark read</button>}</article>) : <EmptyState label={t.empty}/>}
        <p className={styles.privacyNote}>Message delivery preferences follow the communication consent recorded for your account.</p>
      </section>;
      case "support": return <section className={styles.panel}>
        <SectionHeading title={t.support} subtitle="Support requests are visible to you and authorized administrators. Staff-only conversations are never exposed here."/>
        <AutoSaveDraftControls draft={supportDraft}/>
        <form className={styles.formGrid} onSubmit={(event) => void submitSupport(event)}>
          <fieldset className={styles.draftFieldset} disabled={supportDraft.hasRecovery || supportDraft.status === "loading"}
            onBlurCapture={() => void supportDraft.saveNow()}>
          <label>Request type<select value={supportCategory} onChange={(event) => setSupportCategory(event.target.value as SupportCategory)}><option value="GENERAL">General</option><option value="BOOKING">Booking</option><option value="PAYMENT">Payment</option><option value="PROFILE">Profile correction</option><option value="DOCUMENT">Document assistance</option></select></label>
          <label>Related booking (optional)<select value={supportBooking} onChange={(event) => setSupportBooking(event.target.value)}><option value="">No booking selected</option>{data.bookings.map((item) => <option key={text(item, "id")} value={text(item, "id")}>{text(item, "booking_reference")}</option>)}</select></label>
          <label className={styles.fullWidth}>Subject<input required maxLength={180} value={supportSubject} onChange={(event) => setSupportSubject(event.target.value)}/></label>
          <label className={styles.fullWidth}>How can we help?<textarea required maxLength={4000} rows={4} value={supportMessage} onChange={(event) => setSupportMessage(event.target.value)}/></label>
          <button className={styles.primaryButton} type="submit" disabled={busy}>{t.send}</button>
          </fieldset>
        </form>
        <h3>My support requests</h3>{data.supportRequests.length ? data.supportRequests.map((item) => <div className={styles.listRow} key={text(item, "id")}><div><strong>{text(item, "subject")}</strong><p>{text(item, "message")}</p><small>{text(item, "booking_reference")} · {dateLabel(item.created_at)}</small></div><Status value={text(item, "status")}/></div>) : <EmptyState label={t.empty}/>}
      </section>;
      case "privacy": return <section className={styles.panel}>
        <SectionHeading title={t.privacy} subtitle="Your access is protected by your account and server-side customer role and ownership checks."/>
        <div className={styles.privacyCard}><ShieldCheck size={23}/><div><strong>{t.secureNote}</strong><p>Customer records, documents, sessions, bookings and payments are loaded for your authenticated account. Requests for protected profile changes require administrator review.</p></div></div>
        <p className={styles.muted}>Sign out to clear this device’s active AuraLife session. If you share a device, always sign out when finished.</p>
        <button className={styles.dangerButton} type="button" onClick={() => void signOut()}><LogOut size={17}/>{t.logout}</button>
      </section>;
    }
  }

  if (loading) return <main className={styles.loading}><div className={styles.spinner}/><p>{t.loading}</p></main>;
  return <main className={styles.shell}>
    <aside className={styles.sidebar}>
      <Link href="/" className={styles.brand}><span className={styles.brandIcon}><Flower2 size={22}/></span><span><strong>AuraLife</strong><small>Customer portal</small></span></Link>
      <nav className={styles.sideNav} aria-label="Customer navigation">
        {sections.map(({ id, icon: Icon, label }) => <button key={id} type="button" className={section === id ? styles.activeNav : ""} onClick={() => setSection(id)} aria-current={section === id ? "page" : undefined}><Icon size={17}/><span>{t[label]}</span></button>)}
      </nav>
      <div className={styles.sidebarBottom}><p><ShieldCheck size={15}/>{t.secureNote}</p><button type="button" onClick={() => void signOut()}><LogOut size={16}/>{t.logout}</button></div>
    </aside>
    <div className={styles.main}>
      <header className={styles.topbar}><div><span className={styles.eyebrow}>{t.openPortal}</span><h1>{t[section]}</h1></div>
        <div className={styles.topbarActions}>
          <label className={styles.languageSelect}>{t.language}<select value={language} onChange={(event) => setLanguage(event.target.value as PortalLanguage)}><option value="en">English</option><option value="ta">தமிழ்</option><option value="hi">हिन्दी</option></select></label>
          <button type="button" className={styles.mobileNavToggle} onClick={() => setMobileNavOpen((open) => !open)} aria-label={mobileNavOpen ? "Close navigation" : "Open navigation"} aria-expanded={mobileNavOpen} aria-controls="customer-navigation">{mobileNavOpen ? <X size={20}/> : <Menu size={20}/>}</button>
        </div>
      </header>
      {mobileNavOpen && <button className={styles.mobileNavBackdrop} type="button" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation"/>}
      <nav className={`${styles.mobileNav} ${mobileNavOpen ? styles.mobileNavOpen : ""}`} id="customer-navigation" aria-label="Customer navigation">
        <div className={styles.mobileNavHeader}><strong>Navigate</strong><button type="button" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation"><X size={20}/></button></div>
        {sections.map(({ id, label }) => <button key={id} type="button" className={section === id ? styles.mobileActive : ""} onClick={() => { setSection(id); setMobileNavOpen(false); }} aria-current={section === id ? "page" : undefined}>{t[label]}</button>)}
      </nav>
      {error && <div className={styles.alert} role="alert"><span>{error}</span><button type="button" onClick={() => void load()}>{t.retry}</button></div>}
      {notice && <div className={styles.success} role="status">{notice}<button type="button" onClick={() => setNotice("")} aria-label="Dismiss">×</button></div>}
      <div className={styles.content}>{renderContent()}</div>
      {rescheduleTarget && <div className={styles.requestBackdrop} onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) setRescheduleTarget(null); }}>
        <form className={styles.requestDialog} onSubmit={(event) => void submitRescheduleRequest(event)}>
          <div className={styles.requestDialogHeader}><div><h2>Request a reschedule</h2><p>{text(rescheduleTarget, "booking_reference")} · {dateLabel(rescheduleTarget.scheduled_start_at || rescheduleTarget.requested_start_at)}</p></div><button type="button" onClick={() => setRescheduleTarget(null)} disabled={busy} aria-label="Close">×</button></div>
          <label>Reason<select required value={rescheduleReason} onChange={(event) => setRescheduleReason(event.target.value)}>{RESCHEDULE_REASONS.map((reason) => <option key={reason}>{reason}</option>)}</select></label>
          <label>Additional remarks<textarea rows={3} maxLength={2000} value={rescheduleRemarks} onChange={(event) => setRescheduleRemarks(event.target.value)} placeholder="Share any helpful scheduling details"/></label>
          <p>Your current booking remains unchanged while this request is reviewed.</p>
          <div className={styles.requestDialogActions}><button type="button" onClick={() => setRescheduleTarget(null)} disabled={busy}>Keep appointment</button><button type="submit" disabled={busy}>{busy ? "Submitting…" : "Submit request"}</button></div>
        </form>
      </div>}
      <footer className={styles.footer}><span>© AuraLife · Customer portal</span><span>Complementary wellness support; not medical diagnosis or treatment.</span></footer>
    </div>
  </main>;
}

function EmptyState({ label }: { label: string }) {
  return <div className={styles.empty}><Flower2 size={21}/><p>{label}</p></div>;
}

function SectionHeading({ title, subtitle }: { title: string; subtitle: string }) {
  return <div className={styles.sectionHeading}><h2>{title}</h2><p>{subtitle}</p></div>;
}

function Info({ label, value }: { label: string; value: string }) {
  return <div><dt>{label}</dt><dd>{value || "—"}</dd></div>;
}

function Status({ value }: { value: string }) {
  return <span className={styles.status}>{readable(value || "Pending")}</span>;
}

function SessionRow({ item }: { item: DataRow }) {
  const trial = text(item, "booking_type") === "FREE_TRIAL";
  return <div className={styles.sessionRow}><span className={styles.sessionIcon}><Activity size={17}/></span><div><strong>{text(item, "case_ref", "AuraLife session")} · {trial ? "Free Trial Session" : `Session ${text(item, "session_number")}`}</strong><p>{dateLabel(item.session_date)} · {readable(text(item, "session_type"))} · {text(item, "healer_name") || "Healer pending"}{trial ? " · FREE_TRIAL" : ""}</p></div><Status value={text(item, "status")}/></div>;
}

function RequestList({ rows, empty }: { rows: DataRow[]; empty: string }) {
  if (!rows.length) return <EmptyState label={empty}/>;
  return <div>{rows.map((row) => <div className={styles.listRow} key={text(row, "id")}><div><strong>{displayChanges(row.proposed_changes)}</strong><p>{text(row, "reason") || "Profile correction request"}</p><small>{dateLabel(row.created_at)}</small></div><Status value={text(row, "status")}/></div>)}</div>;
}

function displayChanges(value: unknown): string {
  if (typeof value !== "string") return "Profile correction request";
  try {
    const parsed: unknown = JSON.parse(value);
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      return Object.entries(parsed).map(([key, item]) => `${readable(key)}: ${String(item)}`).join(" · ");
    }
  } catch {
    return "Profile correction request";
  }
  return "Profile correction request";
}
