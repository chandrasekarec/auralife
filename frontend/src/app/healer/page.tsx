"use client";

import { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import type { FormEvent, ReactNode } from "react";
import { useRouter } from "next/navigation";
import { Menu, X } from "lucide-react";
import { adminDownload, healerRequest, initializeAuthSession, logout, getAuthenticatedRoles } from "../../lib/api";
import { formatDateTimeInIndia, todayInIndia } from "../../lib/time";
import { ProgressPanel } from "../progress-panel";
import { BeforeAfterComparisonWorkspace } from "../before-after-comparison";
import { ClinicalDocumentationPanel } from "../clinical-documentation-panel";
import { ClinicalAnalyticsWorkspace } from "../clinical-analytics-workspace";
import { ReportsWorkspace } from "../reports-workspace";
import { AutomationWorkspace } from "../automation-workspace";
import { SessionTimelinePanel } from "../session-timeline";
import { RoleSessionReports } from "../role-session-reports";
import { LeaveWorkspace } from "./leave-workspace";

type Appointment = {
  appointmentId:string;
  bookingReference:string;
  customerId:string;
  customerName:string;
  customerPhone?:string|null;
  sessionType:string;
  bookingType?:string|null;
  durationMinutes?:number|null;
  actualDurationMinutes?:number|null;
  specialInstructions?:string|null;
  preferredTimeSlot?:string|null;
  healingPurpose:string|null;
  scheduledStartAt:string;
  scheduledEndAt:string;
  status?:string;
  bookingStatus?:string;
  sessionStatus:string;
  caseEpisodeId:string|null;
  caseReference?:string|null;
  caseName:string|null;
};
type Schedule = { date: string; dailyCompleted: number; lifetimeCompleted: number; appointments: Appointment[] };
type ScheduleAvailability = {
  weeklySchedule:Array<{weekday:number;startTime:string;endTime:string;timezone:string}>;
  availableDates:Array<{date:string;remainingCapacity:number;slots:Array<{time:string;remainingCapacity:number}>}>;
  blockedTimeSlots:Array<{startsAt:string;endsAt:string}>;
};
type CaseItem = {
  id:string; customerId:string; caseRef:string; title:string; status:string;
  priority:string; startDate:string|null; customerName:string; category:string|null;
  packageName:string|null; totalSessions:number; completedSessions:number;
  remainingSessions:number; assignmentRole:string; assignmentDate:string|null;
  assignmentStatus:string;
  lastSessionAt:string|null; nextSessionAt:string|null;
};
type DashboardSummary = {
  displayName:string;
  today_sessions:number;
  completed_sessions_today:number;
  upcoming_sessions:number;
  completed_sessions:number;
  pending_sessions:number;
  pending_session_entries:number;
  missed_sessions:number;
  total_assigned_customers:number;
  active_assigned_cases:number;
  new_case_assignments:number;
  pending_reschedule_requests:number;
  pending_case_updates:number;
  pending_follow_ups:number;
  totalAssignedCases:number;
  completion_rate:number;
  rescheduled_sessions:number;
  no_show_count:number;
  todayActivity:DashboardActivity[];
  recentCustomerActivities:DashboardActivity[];
};
type DashboardActivity = {
  id:string;
  eventType:string;
  title:string;
  description:string|null;
  eventAt:string;
  caseReference:string;
  customerName:string;
};
type Customer = {
  id:string; name:string; mobile:string; activeCases:number;
  lastSessionAt:string|null; activeCaseId:string|null;
  activeCaseReference:string|null; activeCaseName:string|null;
  caseStatus:string|null; nextSessionAt:string|null;
};
type CustomerProfile = {
  profile:{id:string;fullName:string;mobile:string};
  totals:Record<string,number>;
  cases:CaseItem[];
  bookings:Array<Record<string,unknown>>;
  sessions:Array<Record<string,unknown>>;
  healerName:string;
};
type CustomerProfileTab = "Profile"|"Cases"|"Bookings"|"Sessions"|"Healers"|"Payments"|"Notes"|"Documents";
type Section = "Dashboard" | "Clinical Analytics" | "My Customers" | "My Active Cases" | "Documents" | "Before & After Comparison" | "Feedback" | "Timeline" | "Clinical Documentation" | "Checkpoint Automation" | "Today's Sessions" | "Session Entry" | "Session History" | "Session Reports" | "Approvals" | "Follow-ups" | "Rescheduling" | "My Schedule" | "My Leave" | "Payouts" | "Reports" | "Notifications" | "My Profile";
type AssignedDocument = {
  id:string; fileName:string; contentType:string; fileSize:number; title:string;
  category:string; description:string|null; documentDate:string|null;
  caseEpisodeId:string; caseRef:string; therapySessionId:string|null;
  version:number; createdAt:string;
};
type RescheduleRequest = { id:string; appointmentId:string; bookingReference:string; customerName:string; originalAppointmentAt:string|null; reason:string; remarks:string|null; status:string; requestedByRole:string; requestedAt:string; decidedAt:string|null; decisionNotes:string|null };
type HealerFeedback = { id:string; feedback_type:"VOICE"|"TEXT"; customer_name:string; case_ref:string; booking_reference:string|null; therapy_session_id:string|null; checkpoint_session:number|null; language:string; transcription_status:string; feedback_status:string; submitted_at:string; content_original:string|null; content_corrected:string|null };
type FollowUp = { id:string; caseEpisodeId:string; customerName:string; followUpDate:string; customerFeedback:string; nextSessionRecommendations:string; notes:string; status:string };
type SessionDocument = {
  conditionBefore:string;
  feedbackDuring:string;
  techniquesPerformed:string;
  areasAddressed:string;
  observationsDuring:string;
  conditionAfter:string;
  healerNotes:string;
  nextSessionRecommendations:string;
  followUpRequired:boolean;
  progressScores:Record<ProgressScoreKey,string>;
};
type ProgressScoreKey = "symptomSeverity" | "physicalComfort" | "emotionalWellbeing"
  | "sleepQuality" | "energyLevel" | "stressLevel";
type ProgressMeasurement = {
  metricKey:ProgressScoreKey;
  label:string;
  category:"SYMPTOM"|"WELLBEING";
  value:number;
  scale:{min:number;max:number};
  direction:"LOWER_IS_BETTER"|"HIGHER_IS_BETTER";
  reporter:"CUSTOMER";
};
type SessionContext = {
  sessionId:string;
  status:string;
  sessionNumber:number;
  customerId:string;
  customerName:string;
  caseEpisodeId:string;
  caseRef:string;
  caseName:string;
  bookingReference:string;
  bookingId:string;
  bookingType:string|null;
  bookingStatus:string;
  bookingDurationMinutes:number|null;
  specialInstructions:string|null;
  primaryConcern:string|null;
  privacyConsent:boolean;
  wellnessDisclaimerConsent:boolean;
  sessionDate:string;
  scheduledStartAt:string|null;
  actualStartAt:string|null;
  actualEndAt:string|null;
  durationMinutes:number|null;
  sessionType:string;
  healerName:string;
  packageTotal:number;
  completedSessions:number;
  remainingSessions:number;
  lastUpdated:string;
  entry:Partial<SessionDocument> & {
    healingDocumentation?:string;
    customerFeedback?:string;
    progressMeasurements?:ProgressMeasurement[];
  };
};
type HealerProfile = { displayName:string; email:string; active:boolean; timezone:string };
type ApprovalItem = {
  id:string; recordType:string; action:string; recordId:string; version:number;
  status:string; priority:string; submittedAt:string; dueAt:string|null;
  customerName:string|null; caseReference:string|null;
};
type ApprovalQueue = {
  summary:Record<string,number>; items:ApprovalItem[];
  page:number; size:number; totalElements:number; totalPages:number;
};
type ApprovalDetail = ApprovalItem & {
  payload:Record<string,unknown>; originalPayload:Record<string,unknown>;
  levels:Array<{levelNumber:number;reviewer:string|null;status:string;comments:string|null;fieldsRequested:string[]}>;
  history:Array<{action:string;previousStatus:string|null;newStatus:string|null;version:number;comments:string|null;reason:string|null;createdAt:string}>;
  versions:Array<{id:string;version:number;status:string;submittedAt:string|null}>;
};
const emptyEntry:SessionDocument = {
  conditionBefore:"",feedbackDuring:"",techniquesPerformed:"",areasAddressed:"",
  observationsDuring:"",conditionAfter:"",healerNotes:"",nextSessionRecommendations:"",
  followUpRequired:false,
  progressScores:{
    symptomSeverity:"",physicalComfort:"",emotionalWellbeing:"",
    sleepQuality:"",energyLevel:"",stressLevel:"",
  },
};
const progressFields:Array<{
  key:ProgressScoreKey;
  label:string;
  category:"SYMPTOM"|"WELLBEING";
  direction:"LOWER_IS_BETTER"|"HIGHER_IS_BETTER";
}> = [
  {key:"symptomSeverity",label:"Symptom severity",category:"SYMPTOM",direction:"LOWER_IS_BETTER"},
  {key:"physicalComfort",label:"Physical comfort",category:"WELLBEING",direction:"HIGHER_IS_BETTER"},
  {key:"emotionalWellbeing",label:"Emotional wellbeing",category:"WELLBEING",direction:"HIGHER_IS_BETTER"},
  {key:"sleepQuality",label:"Sleep quality",category:"WELLBEING",direction:"HIGHER_IS_BETTER"},
  {key:"energyLevel",label:"Energy level",category:"WELLBEING",direction:"HIGHER_IS_BETTER"},
  {key:"stressLevel",label:"Stress level",category:"SYMPTOM",direction:"LOWER_IS_BETTER"},
];
const nav: Section[] = ["Dashboard", "Clinical Analytics", "My Customers", "My Active Cases", "Documents", "Before & After Comparison", "Feedback", "Timeline", "Clinical Documentation", "Checkpoint Automation", "Today's Sessions", "Session Entry", "Session History", "Session Reports", "Approvals", "Follow-ups", "Rescheduling", "My Schedule", "My Leave", "Payouts", "Reports", "Notifications", "My Profile"];

export default function HealerPage() {
  return <Suspense fallback={<main className="healer-shell"><p>Loading healer workspace…</p></main>}><HealerWorkspace /></Suspense>;
}

function HealerWorkspace() {
  const router = useRouter();
  const [section, setSection] = useState<Section>("Dashboard");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [progressCaseId, setProgressCaseId] = useState("");
  const [date, setDate] = useState(todayInIndia());
  const [schedule, setSchedule] = useState<Schedule | null>(null);
  const [dashboardSummary,setDashboardSummary]=useState<DashboardSummary|null>(null);
  const [upcomingSessions,setUpcomingSessions]=useState<Appointment[]>([]);
  const [upcomingView,setUpcomingView]=useState<"LIST"|"CALENDAR">("LIST");
  const [cases, setCases] = useState<CaseItem[]>([]);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [customerCaseFilter,setCustomerCaseFilter]=useState("ALL");
  const [customerPage,setCustomerPage]=useState(0);
  const [customerProfile, setCustomerProfile] = useState<CustomerProfile|null>(null);
  const [profileCustomer, setProfileCustomer] = useState<Customer|null>(null);
  const [profileTab, setProfileTab] = useState<CustomerProfileTab>("Profile");
  const [profileNotes, setProfileNotes] = useState<Array<Record<string,unknown>>>([]);
  const [profileDocuments, setProfileDocuments] = useState<AssignedDocument[]>([]);
  const [profileLoading, setProfileLoading] = useState(false);
  const [dashboardFollowUps, setDashboardFollowUps] = useState<FollowUp[]>([]);
  const [documents,setDocuments]=useState<AssignedDocument[]>([]);
  const [feedback, setFeedback] = useState<HealerFeedback[]>([]);
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [scheduleMode, setScheduleMode] = useState<"DAY"|"WEEK"|"MONTH">("WEEK");
  const [rangeAppointments, setRangeAppointments] = useState<Appointment[]>([]);
  const [scheduleAvailability,setScheduleAvailability]=useState<ScheduleAvailability>({
    weeklySchedule:[],availableDates:[],blockedTimeSlots:[],
  });
  const [sessionHistory, setSessionHistory] = useState<Array<Record<string,unknown>>>([]);
  const [historyFilters, setHistoryFilters] = useState({from:"",to:"",customerId:"",caseId:"",status:"",healer:""});
  const [followUps, setFollowUps] = useState<FollowUp[]>([]);
  const [rescheduleRequests, setRescheduleRequests] = useState<RescheduleRequest[]>([]);
  const [rescheduleRequestTarget, setRescheduleRequestTarget] = useState<Appointment|null>(null);
  const [rescheduleRequestReason, setRescheduleRequestReason] = useState("Healer Unavailable");
  const [rescheduleRequestRemarks, setRescheduleRequestRemarks] = useState("");
  const [notifications, setNotifications] = useState<Array<Record<string,unknown>>>([]);
  const [profile, setProfile] = useState<HealerProfile | null>(null);
  const [payoutData, setPayoutData] = useState<{ payouts: Array<Record<string,unknown>>; sessions: Array<Record<string,unknown>> }>({payouts:[],sessions:[]});
  const [payoutPerformance, setPayoutPerformance] = useState<Record<string,unknown> | null>(null);
  const [payoutClarifications, setPayoutClarifications] = useState<Array<Record<string,unknown>>>([]);
  const [clarificationTarget, setClarificationTarget] = useState<string | null>(null);
  const [clarificationMessage, setClarificationMessage] = useState("");
  const [payoutPageIndex, setPayoutPageIndex] = useState(0);
  const [sessionPageIndex, setSessionPageIndex] = useState(0);
  const [payoutPage, setPayoutPage] = useState({page:0,size:50,totalElements:0,totalPages:0});
  const [sessionPage, setSessionPage] = useState({page:0,size:50,totalElements:0,totalPages:0});
  const [entryAppointmentId, setEntryAppointmentId] = useState("");
  const [pendingCaseId,setPendingCaseId]=useState("");
  const [reassignmentTarget, setReassignmentTarget] = useState<CaseItem | null>(null);
  const [reassignmentReason, setReassignmentReason] = useState("");
  const [entryContext, setEntryContext] = useState<SessionContext|null>(null);
  const [entry, setEntry] = useState<SessionDocument>(emptyEntry);
  const [followUpDraft, setFollowUpDraft] = useState({caseEpisodeId:"",followUpDate:todayInIndia(),customerFeedback:"",nextSessionRecommendations:"",notes:""});
  const [actionBusy, setActionBusy] = useState(false);
  const [currentTime,setCurrentTime]=useState<number|null>(null);
  const [pendingFollowUps, setPendingFollowUps] = useState(0);
  const [unreadNotifications, setUnreadNotifications] = useState(0);
  const [approvalQueue, setApprovalQueue] = useState<ApprovalQueue>({
    summary:{},items:[],page:0,size:25,totalElements:0,totalPages:0,
  });
  const [approvalDetail,setApprovalDetail]=useState<ApprovalDetail|null>(null);
  const [resubmitPayload,setResubmitPayload]=useState("{}");
  useEffect(() => {
    if (!mobileNavOpen) return;
    const previousOverflow = document.body.style.overflow;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMobileNavOpen(false);
    };
    const closeOnDesktop = () => {
      if (window.innerWidth > 760) setMobileNavOpen(false);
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
  useEffect(()=>{
    const updateTime=()=>setCurrentTime(Date.now());
    updateTime();
    const timer=window.setInterval(updateTime,60_000);
    return ()=>window.clearInterval(timer);
  },[]);
  const refresh = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const today=todayInIndia();
      const upcomingEnd=new Date(`${today}T12:00:00Z`);
      upcomingEnd.setUTCDate(upcomingEnd.getUTCDate()+30);
      const [nextSchedule, nextCases, nextCustomers,followupCounts,unreadCount,nextSummary,nextUpcoming,nextFollowUps] = await Promise.all([
        healerRequest<Schedule>(`/healer/schedule?date=${date}`),
        healerRequest<CaseItem[]>("/healer/cases"),
        healerRequest<Customer[]>("/healer/customers"),
        healerRequest<{pending:number}>("/healer/follow-ups/count"),
        healerRequest<{count:number}>("/healer/notifications/unread-count"),
        healerRequest<DashboardSummary>("/healer/dashboard"),
        healerRequest<Appointment[]>(`/healer/schedule/range?from=${today}&to=${upcomingEnd.toISOString().slice(0,10)}`),
        healerRequest<FollowUp[]>("/healer/follow-ups?pendingOnly=true"),
      ]);
      setSchedule(nextSchedule); setCases(nextCases); setCustomers(nextCustomers);
      setDashboardSummary(nextSummary);setUpcomingSessions(nextUpcoming);
      setPendingFollowUps(followupCounts.pending);setUnreadNotifications(unreadCount.count);
      setDashboardFollowUps(nextFollowUps);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Workspace data could not be loaded."); }
    finally { setLoading(false); }
  }, [date]);

  async function submitCaseReassignment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!reassignmentTarget || !reassignmentReason.trim()) return;
    setActionBusy(true);
    setError("");
    setSuccess("");
    try {
      await healerRequest(`/healer/cases/${encodeURIComponent(reassignmentTarget.id)}/reassignment-requests`, {
        method: "POST",
        body: JSON.stringify({ reason: reassignmentReason.trim() }),
      });
      setSuccess(`Reassignment request submitted for ${reassignmentTarget.caseRef}.`);
      setReassignmentTarget(null);
      setReassignmentReason("");
      await refresh();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The reassignment request could not be submitted.");
    } finally {
      setActionBusy(false);
    }
  }

  const loadSection = useCallback(async () => {
    try {
      if (section === "Session History") {
        const query = new URLSearchParams();
        if(historyFilters.from)query.set("from",historyFilters.from);
        if(historyFilters.to)query.set("to",historyFilters.to);
        if(historyFilters.customerId)query.set("customerId",historyFilters.customerId);
        if(historyFilters.caseId)query.set("caseId",historyFilters.caseId);
        if(historyFilters.status)query.set("status",historyFilters.status);
        const suffix=query.size?`?${query.toString()}`:"";
        setSessionHistory(await healerRequest<Array<Record<string,unknown>>>(`/healer/sessions/history${suffix}`));
      }
      if (section === "Approvals") {
        setApprovalQueue(await healerRequest<ApprovalQueue>("/healer/approvals/queue"));
      }
      if (section === "Follow-ups") setFollowUps(await healerRequest<FollowUp[]>("/healer/follow-ups"));
      if (section === "Rescheduling") setRescheduleRequests(await healerRequest<RescheduleRequest[]>("/healer/reschedule-requests"));
      if (section === "Feedback") setFeedback(await healerRequest<HealerFeedback[]>("/healer/feedback"));
      if (section === "Notifications") setNotifications(await healerRequest<Array<Record<string,unknown>>>("/healer/notifications"));
      if (section === "My Profile") setProfile(await healerRequest<HealerProfile>("/healer/profile"));
      if (section === "Documents") setDocuments(await healerRequest<AssignedDocument[]>("/healer/documents"));
      if (section === "Payouts") {
        const [ownPayouts, ownPerformance, ownClarifications] = await Promise.all([
          healerRequest<{payouts:Array<Record<string,unknown>>;sessions:Array<Record<string,unknown>>;payoutPage:{page:number;size:number;totalElements:number;totalPages:number};sessionPage:{page:number;size:number;totalElements:number;totalPages:number}}>(`/healer/payouts?page=${payoutPageIndex}&sessionPage=${sessionPageIndex}&size=50`),
          healerRequest<Record<string,unknown>>("/healer/payouts/performance"),
          healerRequest<Array<Record<string,unknown>>>("/healer/payouts/clarifications"),
        ]);
        setPayoutData(ownPayouts);
        setPayoutPage(ownPayouts.payoutPage);
        setSessionPage(ownPayouts.sessionPage);
        setPayoutPerformance(ownPerformance);
        setPayoutClarifications(ownClarifications);
      }
      if (section === "My Schedule") {
        const day=new Date(`${date}T00:00:00Z`); let from:Date,to:Date;
        if(scheduleMode==="DAY"){from=new Date(day);to=new Date(day);}
        else if(scheduleMode==="WEEK"){const offset=(day.getUTCDay()+6)%7;from=new Date(day);from.setUTCDate(day.getUTCDate()-offset);to=new Date(from);to.setUTCDate(from.getUTCDate()+6);}
        else {from=new Date(Date.UTC(day.getUTCFullYear(),day.getUTCMonth(),1));to=new Date(Date.UTC(day.getUTCFullYear(),day.getUTCMonth()+1,0));}
        const iso=(d:Date)=>d.toISOString().slice(0,10);
        const [appointments,availability] = await Promise.all([
          healerRequest<Appointment[]>(`/healer/schedule/range?from=${iso(from)}&to=${iso(to)}`),
          healerRequest<ScheduleAvailability>(`/healer/availability?from=${iso(from)}&to=${iso(to)}`),
        ]);
        setRangeAppointments(appointments);
        setScheduleAvailability(availability);
      }
    } catch (cause) { setError(cause instanceof Error?cause.message:"This workspace section could not be loaded."); }
  },[section,date,scheduleMode,historyFilters,payoutPageIndex,sessionPageIndex]);
  useEffect(()=>{if(!loading)void Promise.resolve().then(loadSection);},[loading,loadSection]);

  useEffect(() => { void initializeAuthSession().then((authenticated) => {
    if (!authenticated || !getAuthenticatedRoles().includes("HEALER")) router.replace("/login");
    else void refresh();
  }); }, [refresh, router]);

  const filteredCustomers = useMemo(() => customers.filter((c) => {
    const matchesSearch=`${c.name} ${c.mobile} ${c.id} ${c.activeCaseReference??""} ${c.activeCaseName??""}`
      .toLowerCase().includes(search.toLowerCase());
    const matchesCase=customerCaseFilter==="ALL"
      ||(customerCaseFilter==="ACTIVE"&&c.activeCases>0)
      ||(customerCaseFilter==="NO_ACTIVE_CASE"&&c.activeCases===0);
    return matchesSearch&&matchesCase;
  }), [customers, search, customerCaseFilter]);
  const customerPageSize=10;
  const customerPageCount=Math.max(1,Math.ceil(filteredCustomers.length/customerPageSize));
  const visibleCustomers=filteredCustomers.slice(customerPage*customerPageSize,(customerPage+1)*customerPageSize);
  const scheduleCalendarDates=useMemo(()=>{
    const selected=new Date(`${date}T12:00:00Z`);
    if(scheduleMode==="DAY")return [date];
    if(scheduleMode==="WEEK") {
      const mondayOffset=(selected.getUTCDay()+6)%7;
      selected.setUTCDate(selected.getUTCDate()-mondayOffset);
      return Array.from({length:7},(_,index)=>{
        const day=new Date(selected);day.setUTCDate(selected.getUTCDate()+index);
        return day.toISOString().slice(0,10);
      });
    }
    const first=new Date(Date.UTC(selected.getUTCFullYear(),selected.getUTCMonth(),1));
    const lastDay=new Date(Date.UTC(selected.getUTCFullYear(),selected.getUTCMonth()+1,0)).getUTCDate();
    const offset=(first.getUTCDay()+6)%7;
    const count=Math.ceil((offset+lastDay)/7)*7;
    first.setUTCDate(first.getUTCDate()-offset);
    return Array.from({length:count},(_,index)=>{
      const day=new Date(first);day.setUTCDate(first.getUTCDate()+index);
      return day.toISOString().slice(0,10);
    });
  },[date,scheduleMode]);
  const appointmentsByDate=useMemo(()=>{
    const grouped=new Map<string,Appointment[]>();
    for(const appointment of rangeAppointments) {
      const key=appointment.scheduledStartAt.slice(0,10);
      grouped.set(key,[...(grouped.get(key)??[]),appointment]);
    }
    return grouped;
  },[rangeAppointments]);
  const activeCases = cases.filter((item) => ["ACTIVE","REOPENED","MAINTENANCE"].includes(item.status));
  const upcoming = upcomingSessions.filter((item) =>
    (currentTime===null||new Date(item.scheduledStartAt).getTime()>=currentTime)
    && !["COMPLETED","MISSED","CANCELLED"].includes(item.sessionStatus));
  const historyVisible=sessionHistory.filter((item)=>{
    const healerMatches=!historyFilters.healer||String(item.healerName??"").toLowerCase().includes(historyFilters.healer.toLowerCase());
    return healerMatches;
  });
  const historyHealers=[...new Set(sessionHistory.map((item)=>String(item.healerName??"")).filter(Boolean))];
  const entryEditable=entryContext?.status==="IN_PROGRESS";
  const knownAppointments=[...(schedule?.appointments??[]),...upcomingSessions,...rangeAppointments];
  const selectedEntryAppointment=knownAppointments.find((item)=>item.appointmentId===entryAppointmentId);
  const casesForEntry=selectedEntryAppointment
    ? cases.filter((item)=>item.customerId===selectedEntryAppointment.customerId&&item.status==="ACTIVE")
    : [];
  async function signOut() { await logout(); router.replace("/login"); }
  async function openCustomerProfile(customer:Customer) {
    setProfileCustomer(customer);
    setCustomerProfile(null);
    setProfileNotes([]);
    setProfileDocuments([]);
    setProfileTab("Profile");
    setProfileLoading(true);
    setError("");
    try {
      const [profileResult,notesResult,documentsResult] = await Promise.all([
        healerRequest<CustomerProfile>(`/healer/customers/${encodeURIComponent(customer.id)}/profile`),
        healerRequest<Array<Record<string,unknown>>>(`/healer/customers/${encodeURIComponent(customer.id)}/notes`),
        healerRequest<AssignedDocument[]>("/healer/documents"),
      ]);
      const assignedCaseIds = new Set(profileResult.cases.map((item)=>item.id));
      setCustomerProfile(profileResult);
      setProfileNotes(notesResult);
      setProfileDocuments(documentsResult.filter((item)=>assignedCaseIds.has(item.caseEpisodeId)));
    } catch(cause) {
      setError(cause instanceof Error?cause.message:"Customer profile could not be loaded.");
      setProfileCustomer(null);
    } finally {
      setProfileLoading(false);
    }
  }
  async function requestCustomerFollowUpCommunication(caseEpisodeId:string) {
    if(!profileCustomer||!window.confirm(`Request a follow-up communication for ${profileCustomer.name}?`))return;
    setActionBusy(true);
    setError("");
    setSuccess("");
    try {
      await healerRequest("/healer/communication-centre/follow-up",{
        method:"POST",
        body:JSON.stringify({
          customerId:profileCustomer.id,
          caseEpisodeId,
          reason:"Healer requested a customer follow-up from the assigned customer profile.",
        }),
      });
      setSuccess("Follow-up communication request submitted through the existing communication workflow.");
    } catch(cause) {
      setError(cause instanceof Error?cause.message:"Follow-up communication request could not be submitted.");
    } finally {
      setActionBusy(false);
    }
  }
  async function openEntry(appointmentId:string,start=true,caseAlreadyLinked=false) {
    const appointment=knownAppointments.find((item)=>item.appointmentId===appointmentId);
    if(start&&!caseAlreadyLinked&&appointment&&!appointment.caseEpisodeId) {
      setEntryAppointmentId(appointmentId);setEntryContext(null);setEntry(emptyEntry);
      setPendingCaseId("");setSection("Session Entry");setError("");setSuccess("");
      return;
    }
    setActionBusy(true);setError("");setSuccess("");
    try {
      if(start)await healerRequest(`/healer/sessions/${appointmentId}/start`,{method:"POST"});
      const loaded=await healerRequest<SessionContext>(`/healer/sessions/${appointmentId}/entry`);
      const {progressMeasurements,...savedEntry}=loaded.entry;
      const progressScores=Object.fromEntries(progressFields.map((field)=>[
        field.key,
        String(progressMeasurements?.find((metric)=>metric.metricKey===field.key)?.value??""),
      ])) as Record<ProgressScoreKey,string>;
      setEntryAppointmentId(appointmentId);setEntryContext(loaded);
      setEntry({...emptyEntry,...savedEntry,progressScores,
        healerNotes:loaded.entry.healerNotes??loaded.entry.healingDocumentation??"",
        feedbackDuring:loaded.entry.feedbackDuring??loaded.entry.customerFeedback??"",
        followUpRequired:Boolean(loaded.entry.followUpRequired)});
      setSection("Session Entry");if(start)await refresh();
    }
    catch(cause){setError(cause instanceof Error?cause.message:"Session entry could not be opened.");}finally{setActionBusy(false);}
  }
  async function linkCaseAndStart() {
    if(!entryAppointmentId||!pendingCaseId)return;
    setActionBusy(true);setError("");
    try {
      await healerRequest(`/healer/sessions/${entryAppointmentId}/case`,{
        method:"PUT",body:JSON.stringify({caseEpisodeId:pendingCaseId}),
      });
      await openEntry(entryAppointmentId,true,true);
    } catch(cause) {
      setError(cause instanceof Error?cause.message:"The booking could not be linked to this case.");
      setActionBusy(false);
    }
  }
  async function saveEntry(status:"DRAFT"|"COMPLETED") {
    if(!entryAppointmentId)return; if(status==="COMPLETED"&&!window.confirm("Complete this session? This records its end time and updates the case and package progress."))return;
    setActionBusy(true);setError("");setSuccess("");
    try{
      const progressMeasurements:ProgressMeasurement[]=progressFields
        .filter((field)=>entry.progressScores[field.key]!=="")
        .map((field)=>({
          metricKey:field.key,
          label:field.label,
          category:field.category,
          direction:field.direction,
          value:Number(entry.progressScores[field.key]),
          scale:{min:0,max:10},
          reporter:"CUSTOMER",
        }));
      await healerRequest(`/healer/sessions/${entryAppointmentId}/entry`,{
        method:"PUT",
        body:JSON.stringify({...entry,progressScores:undefined,progressMeasurements,status}),
      });
      setSuccess(status==="COMPLETED"?"Session completed and added to case progress.":"Draft saved securely.");
      if(status==="COMPLETED"){setSection("Session History");setEntryAppointmentId("");setEntryContext(null);}
      await refresh();
    }
    catch(cause){setError(cause instanceof Error?cause.message:"Session entry could not be saved.");}finally{setActionBusy(false);}
  }
  async function createFollowUp(event:FormEvent<HTMLFormElement>){event.preventDefault();setActionBusy(true);setError("");try{await healerRequest("/healer/follow-ups",{method:"POST",body:JSON.stringify(followUpDraft)});setFollowUpDraft({caseEpisodeId:"",followUpDate:todayInIndia(),customerFeedback:"",nextSessionRecommendations:"",notes:""});await loadSection();}catch(cause){setError(cause instanceof Error?cause.message:"Follow-up could not be saved.");}finally{setActionBusy(false);}}
  async function submitRescheduleRequest(event:FormEvent<HTMLFormElement>){
    event.preventDefault();if(!rescheduleRequestTarget)return;
    setActionBusy(true);setError("");setSuccess("");
    try{
      await healerRequest(`/healer/appointments/${rescheduleRequestTarget.appointmentId}/reschedule-requests`,{
        method:"POST",
        body:JSON.stringify({reason:rescheduleRequestReason,remarks:rescheduleRequestRemarks.trim()||undefined}),
      });
      setRescheduleRequestTarget(null);setSuccess("Reschedule request submitted. The current appointment remains unchanged pending admin review.");
      setSection("Rescheduling");
      await refresh();
    }catch(cause){setError(cause instanceof Error?cause.message:"Reschedule request could not be submitted.");}
    finally{setActionBusy(false);}
  }
  async function reportNoShow(appointment:Appointment) {
    if(!window.confirm(`Report ${appointment.customerName} as a no-show for ${appointment.bookingReference}?`))return;
    setActionBusy(true);setError("");setSuccess("");
    try {
      await healerRequest(`/healer/sessions/${appointment.appointmentId}/no-show`,{
        method:"POST",
        body:JSON.stringify({
          status:"CUSTOMER_NO_SHOW",
          reason:"Customer did not attend the scheduled session",
          remarks:"Reported by the assigned healer from the session workspace.",
        }),
      });
      setSuccess("Customer no-show recorded.");
      await refresh();
    } catch(cause) {
      setError(cause instanceof Error?cause.message:"No-show could not be recorded.");
    } finally {setActionBusy(false);}
  }
  async function downloadAssignedDocument(document:AssignedDocument) {
    setActionBusy(true);setError("");
    try {
      await adminDownload(`/healer/documents/${document.id}`,document.fileName);
    } catch(cause) {
      setError(cause instanceof Error?cause.message:"The assigned case document could not be downloaded.");
    } finally {setActionBusy(false);}
  }
  async function submitPayoutClarification() {
    if (!clarificationTarget || !clarificationMessage.trim()) return;
    setActionBusy(true); setError(""); setSuccess("");
    try {
      await healerRequest(`/healer/payouts/${clarificationTarget}/clarifications`, {
        method:"POST",
        body:JSON.stringify({message:clarificationMessage.trim()}),
      });
      setClarificationTarget(null); setClarificationMessage("");
      setSuccess("Payout clarification submitted.");
      await loadSection();
    } catch (cause) {
      setError(cause instanceof Error?cause.message:"Payout clarification could not be submitted.");
    } finally { setActionBusy(false); }
  }
  async function completeFollowUp(id:string){setActionBusy(true);try{await healerRequest(`/healer/follow-ups/${id}/complete`,{method:"POST"});await loadSection();}catch(cause){setError(cause instanceof Error?cause.message:"Follow-up could not be completed.");}finally{setActionBusy(false);}}
  async function markRead(id:string){try{await healerRequest(`/healer/notifications/${id}/read`,{method:"POST"});await loadSection();}catch(cause){setError(cause instanceof Error?cause.message:"Notification could not be updated.");}}
  async function openApproval(id:string){
    setActionBusy(true);setError("");
    try{
      const detail=await healerRequest<ApprovalDetail>(`/healer/approvals/${id}`);
      setApprovalDetail(detail);
      setResubmitPayload(JSON.stringify(detail.payload,null,2));
    }catch(cause){setError(cause instanceof Error?cause.message:"Submission details could not be loaded.");}
    finally{setActionBusy(false);}
  }
  async function resubmitApproval(){
    if(!approvalDetail)return;
    if(!window.confirm("Resubmit this corrected record for review? Editing will be disabled while it is under review."))return;
    let payload:Record<string,unknown>;
    try{payload=JSON.parse(resubmitPayload) as Record<string,unknown>;}
    catch{setError("Enter valid JSON for the updated submission.");return;}
    setActionBusy(true);setError("");
    try{
      const detail=await healerRequest<ApprovalDetail>(`/healer/approvals/${approvalDetail.id}/resubmit`,{
        method:"POST",body:JSON.stringify(payload),
      });
      setApprovalDetail(detail);setSuccess("Submission resubmitted for review.");
      await loadSection();
    }catch(cause){setError(cause instanceof Error?cause.message:"Submission could not be resubmitted.");}
    finally{setActionBusy(false);}
  }
  async function withdrawApproval(){
    if(!approvalDetail||!window.confirm("Withdraw this submission?"))return;
    setActionBusy(true);setError("");
    try{
      const detail=await healerRequest<ApprovalDetail>(`/healer/approvals/${approvalDetail.id}/withdraw`,{method:"POST"});
      setApprovalDetail(detail);setSuccess("Submission withdrawn.");
      await loadSection();
    }catch(cause){setError(cause instanceof Error?cause.message:"Submission could not be withdrawn.");}
    finally{setActionBusy(false);}
  }

  return <main className="healer-shell">
    <header className="healer-header"><div><span className="healer-eyebrow">AURALIFE · PRACTITIONER PORTAL</span><h1>Healer Workspace</h1></div><div className="healer-header-actions"><button className="healer-nav-toggle" type="button" onClick={() => setMobileNavOpen((open) => !open)} aria-label={mobileNavOpen ? "Close navigation" : "Open navigation"} aria-expanded={mobileNavOpen} aria-controls="healer-navigation">{mobileNavOpen ? <X size={20}/> : <Menu size={20}/>}</button><button className="healer-button secondary" onClick={() => void signOut()}>Sign out</button></div></header>
    {mobileNavOpen && <button className="healer-nav-scrim" type="button" onClick={() => setMobileNavOpen(false)} aria-label="Close navigation"/>}
    <nav className={`healer-nav ${mobileNavOpen ? "open" : ""}`} id="healer-navigation" aria-label="Healer navigation">{nav.map((item) => <button key={item} className={section === item ? "selected" : ""} onClick={() => { setSection(item); setMobileNavOpen(false); }} aria-current={section === item ? "page" : undefined}>{item}{item==="Follow-ups"&&pendingFollowUps>0?<em>{pendingFollowUps}</em>:null}{item==="Notifications"&&unreadNotifications>0?<em>{unreadNotifications}</em>:null}</button>)}</nav>
    <section className="healer-content">
      <div className="healer-title-row"><div><h2>{section}</h2><p>Your assigned customers, cases and schedule.</p></div>{section !== "Clinical Analytics" && <label className="healer-date">Schedule date <input type="date" value={date} onChange={(event) => setDate(event.target.value)} /></label>}</div>
      {error && <p className="healer-error" role="alert">{error}<button onClick={() => void refresh()}>Retry</button></p>}
      {success && <p className="healer-success" role="status">{success}</p>}
      {loading ? <DashboardSkeleton /> : <>
        {section === "Dashboard" && <>
          <section className="healer-welcome">
            <div><span className="healer-eyebrow">YOUR PRACTICE, AT A GLANCE</span>
              <h2>Welcome back{dashboardSummary?.displayName ? `, ${dashboardSummary.displayName}` : ""}</h2>
              <p>Your schedule, assigned cases, and follow-ups are up to date.</p>
            </div>
            <div className="welcome-date"><span>Today</span><strong>{new Intl.DateTimeFormat("en-IN",{timeZone:"Asia/Kolkata",weekday:"long",day:"numeric",month:"long"}).format(new Date())}</strong></div>
          </section>
          <nav className="healer-quick-actions" aria-label="Quick actions">
            <button onClick={()=>setSection("My Active Cases")}>My cases</button>
            <button onClick={()=>setSection("Today's Sessions")}>Today&apos;s sessions</button>
            <button onClick={()=>setSection("My Schedule")}>Open calendar</button>
            <button onClick={()=>setSection("Notifications")}>Notifications{unreadNotifications>0?` · ${unreadNotifications} unread`:""}</button>
          </nav>
          <div className="healer-metrics">
            <Metric title="Assigned customers" value={dashboardSummary?.total_assigned_customers ?? customers.length} />
            <Metric title="Active healing cases" value={dashboardSummary?.active_assigned_cases ?? activeCases.length} />
            <Metric title="Today's scheduled sessions" value={dashboardSummary?.today_sessions ?? 0} />
            <Metric title="Sessions completed today" value={dashboardSummary?.completed_sessions_today ?? schedule?.dailyCompleted ?? 0} />
            <Metric title="Pending session entries" value={dashboardSummary?.pending_session_entries ?? 0} />
            <Metric title="Upcoming sessions" value={dashboardSummary?.upcoming_sessions ?? 0} />
            <Metric title="Missed sessions" value={dashboardSummary?.missed_sessions ?? 0} />
            <Metric title="Pending follow-ups" value={dashboardSummary?.pending_follow_ups ?? pendingFollowUps} />
          </div>
          <div className="healer-columns dashboard-primary">
            <section className="healer-panel"><div className="healer-tools"><div><h3>Today&apos;s schedule</h3><p className="healer-muted">Only bookings and cases currently assigned to you.</p></div><button className="healer-button secondary" onClick={()=>setSection("Today's Sessions")}>View all</button></div>
              {(schedule?.appointments??[]).map((item)=><SessionRow key={item.appointmentId} item={item}
                onEnter={()=>void openEntry(item.appointmentId,true)}
                onRecordNotes={()=>void openEntry(item.appointmentId,item.sessionStatus!=="IN_PROGRESS")}
                onRequestReschedule={()=>setRescheduleRequestTarget(item)}
                onReportNoShow={()=>void reportNoShow(item)}
                currentTime={currentTime} busy={actionBusy}/>)}
              {!schedule?.appointments.length&&<Empty>No sessions are scheduled for this date.</Empty>}
            </section>
            <section className="healer-panel"><div className="healer-tools"><div><h3>Upcoming sessions</h3><p className="healer-muted">Your next 30 days · dates and instructions for assigned bookings only.</p></div>
              <div className="row-actions compact"><button className={`healer-button ${upcomingView==="LIST"?"primary":"secondary"}`} onClick={()=>setUpcomingView("LIST")}>List</button><button className={`healer-button ${upcomingView==="CALENDAR"?"primary":"secondary"}`} onClick={()=>setUpcomingView("CALENDAR")}>Calendar</button></div>
            </div>
              {upcomingView==="LIST" ? upcoming.slice(0,6).map(item=><SessionRow key={item.appointmentId} item={item}
                onEnter={()=>void openEntry(item.appointmentId,true)}
                onRecordNotes={()=>void openEntry(item.appointmentId,item.sessionStatus!=="IN_PROGRESS")}
                onRequestReschedule={()=>setRescheduleRequestTarget(item)}
                onReportNoShow={()=>void reportNoShow(item)} currentTime={currentTime} busy={actionBusy}/>) :
                <div className="upcoming-calendar">{Array.from({length:7},(_,index)=>{
                  const day=new Date(`${todayInIndia()}T12:00:00Z`);day.setUTCDate(day.getUTCDate()+index);
                  const key=day.toISOString().slice(0,10);
                  const sessions=upcoming.filter(item=>item.scheduledStartAt.slice(0,10)===key);
                  return <article key={key} className="upcoming-calendar-day"><strong>{new Intl.DateTimeFormat("en-IN",{timeZone:"Asia/Kolkata",weekday:"short",day:"numeric",month:"short"}).format(day)}</strong>
                    {sessions.map(item=><button key={item.appointmentId} onClick={()=>{setDate(key);setSection("Today's Sessions");}}><span>{new Date(item.scheduledStartAt).toLocaleTimeString("en-IN",{timeZone:"Asia/Kolkata",hour:"2-digit",minute:"2-digit"})}</span>{item.customerName}</button>)}
                    {!sessions.length&&<small>No sessions</small>}
                  </article>;
                })}</div>}
              {!upcoming.length&&<Empty>No upcoming sessions are scheduled.</Empty>}
            </section>
          </div>
          <div className="healer-columns dashboard-performance">
            <section className="healer-panel"><div className="healer-tools"><h3>My assigned cases</h3><button className="healer-button secondary" onClick={()=>setSection("My Active Cases")}>Open cases</button></div>
              {activeCases.slice(0,5).map(item=><article className="healer-list-row" key={item.id}><div><strong>{item.title}</strong><small>{item.customerName} · {item.caseRef} · {item.completedSessions}/{item.totalSessions} sessions</small></div><Status value={item.status}/></article>)}
              {!activeCases.length&&<Empty>No active cases assigned.</Empty>}
            </section>
            <section className="healer-panel"><h3>Performance overview</h3><div className="performance-grid">
              <Metric title="Total assigned cases" value={dashboardSummary?.totalAssignedCases??0}/>
              <Metric title="Session completion rate" value={`${dashboardSummary?.completion_rate??0}%`}/>
              <Metric title="Rescheduled sessions" value={dashboardSummary?.rescheduled_sessions??0}/>
              <Metric title="Customer no-shows" value={dashboardSummary?.no_show_count??0}/>
            </div><p className="healer-muted">Completion rate = completed ÷ (completed + missed) sessions across your assigned bookings.</p></section>
          </div>
          <div className="healer-columns dashboard-activity">
            <section className="healer-panel">
              <div className="healer-tools"><div><h3>Today&apos;s activity</h3><p className="healer-muted">Updates for cases assigned to you.</p></div></div>
              {(dashboardSummary?.todayActivity??[]).map((activity)=><article className="healer-list-row" key={activity.id}>
                <div><strong>{activity.title}</strong><small>{activity.customerName} · {activity.caseReference} · {formatDateTimeInIndia(activity.eventAt)}</small>
                  {activity.description&&<small>{activity.description}</small>}</div>
              </article>)}
              {!dashboardSummary?.todayActivity.length&&<Empty>No case activity recorded today.</Empty>}
            </section>
            <section className="healer-panel">
              <div className="healer-tools"><div><h3>Pending tasks & reminders</h3><p className="healer-muted">Follow-ups due for customers in your care.</p></div>
                <button className="healer-button secondary" onClick={()=>setSection("Follow-ups")}>View follow-ups</button></div>
              {dashboardFollowUps.slice(0,5).map((item)=><article className="healer-list-row" key={item.id}>
                <div><strong>{item.customerName} · {item.followUpDate}</strong><small>{item.nextSessionRecommendations||item.customerFeedback||"Follow-up reminder"}</small></div>
                <Status value={item.status}/>
              </article>)}
              {!dashboardFollowUps.length&&<Empty>No pending follow-ups.</Empty>}
            </section>
          </div>
          <div className="healer-columns dashboard-activity">
            <section className="healer-panel">
              <div className="healer-tools"><div><h3>Recent customer activities</h3><p className="healer-muted">The latest case updates for your assigned customers.</p></div></div>
              {(dashboardSummary?.recentCustomerActivities??[]).map((activity)=><article className="healer-list-row" key={activity.id}>
                <div><strong>{activity.customerName} · {activity.title}</strong><small>{activity.caseReference} · {formatDateTimeInIndia(activity.eventAt)}</small>
                  {activity.description&&<small>{activity.description}</small>}</div>
              </article>)}
              {!dashboardSummary?.recentCustomerActivities.length&&<Empty>No recent customer activities.</Empty>}
            </section>
            <section className="healer-panel">
              <div className="healer-tools"><div><h3>Today&apos;s session progress</h3><p className="healer-muted">Completed sessions compared with today&apos;s scheduled sessions.</p></div>
                <strong>{dashboardSummary?.completed_sessions_today??schedule?.dailyCompleted??0} / {dashboardSummary?.today_sessions??0}</strong></div>
              <div className="session-progress-track" role="progressbar"
                aria-label="Today's session completion progress"
                aria-valuenow={dashboardSummary?.completed_sessions_today??schedule?.dailyCompleted??0}
                aria-valuemin={0} aria-valuemax={dashboardSummary?.today_sessions??0}>
                <span style={{width:`${dashboardSummary?.today_sessions?Math.min(100,(dashboardSummary.completed_sessions_today/dashboardSummary.today_sessions)*100):0}%`}}/>
              </div>
            </section>
          </div>
        </>}
        {section === "My Customers" && <>
          <section className="healer-panel">
            <div className="healer-tools">
              <h3>Assigned customers <span>{filteredCustomers.length} of {customers.length}</span></h3>
              <div className="row-actions">
                <input aria-label="Search customers" placeholder="Search name, ID, mobile or case"
                  value={search} onChange={(event) => {setSearch(event.target.value);setCustomerPage(0);}} />
                <select aria-label="Filter customers by active case" value={customerCaseFilter}
                  onChange={(event) => {setCustomerCaseFilter(event.target.value);setCustomerPage(0);}}>
                  <option value="ALL">All assigned customers</option>
                  <option value="ACTIVE">With active cases</option>
                  <option value="NO_ACTIVE_CASE">No active cases</option>
                </select>
              </div>
            </div>
            <div className="healer-table-wrap"><table className="healer-table">
              <thead><tr><th>Customer ID</th><th>Customer</th><th>Mobile</th><th>Active case</th><th>Last session</th><th>Next session</th><th>Case status</th><th>Action</th></tr></thead>
              <tbody>{visibleCustomers.map((customer)=><tr key={customer.id}>
                <td>{customer.id}</td><td>{customer.name}</td><td>{customer.mobile}</td>
                <td>{customer.activeCaseReference?`${customer.activeCaseReference} · ${customer.activeCaseName}`:"—"}</td>
                <td>{customer.lastSessionAt?formatDateTimeInIndia(customer.lastSessionAt):"—"}</td>
                <td>{customer.nextSessionAt?formatDateTimeInIndia(customer.nextSessionAt):"Not scheduled"}</td>
                <td>{customer.caseStatus?<Status value={customer.caseStatus}/>:<span className="healer-muted">No active case</span>}</td>
                <td><button className="healer-button secondary" disabled={profileLoading}
                  onClick={()=>void openCustomerProfile(customer)}>View profile</button></td>
              </tr>)}</tbody>
            </table></div>
            {!filteredCustomers.length&&<Empty>No assigned customers match these filters.</Empty>}
            {filteredCustomers.length>customerPageSize&&<div className="row-actions customer-pagination">
              <button className="healer-button secondary" disabled={customerPage===0}
                onClick={()=>setCustomerPage((page)=>Math.max(0,page-1))}>Previous</button>
              <span>Page {customerPage+1} of {customerPageCount}</span>
              <button className="healer-button secondary" disabled={customerPage+1>=customerPageCount}
                onClick={()=>setCustomerPage((page)=>Math.min(customerPageCount-1,page+1))}>Next</button>
            </div>}
          </section>
          {profileCustomer&&<section className="healer-panel healer-customer-profile">
            <div className="healer-tools">
              <div><span className="healer-eyebrow">ASSIGNED CUSTOMER PROFILE</span>
                <h3>{profileCustomer.name}</h3><p className="healer-muted">{profileCustomer.id} · {profileCustomer.mobile}</p></div>
              <button className="healer-button secondary" onClick={()=>{setProfileCustomer(null);setCustomerProfile(null);}}>Close profile</button>
            </div>
            {profileLoading?<DashboardSkeleton/>:customerProfile&&<>
              <nav className="healer-profile-tabs" aria-label="Customer profile sections">
                {(["Profile","Cases","Bookings","Sessions","Healers","Payments","Notes","Documents"] as const).map((tab)=>
                  <button key={tab} className={profileTab===tab?"selected":""}
                    disabled={tab==="Payments"}
                    title={tab==="Payments"?"Payment records are restricted to administrators.":undefined}
                    onClick={()=>setProfileTab(tab)}>{tab}{tab==="Payments"?" · Admin only":""}</button>)}
              </nav>
              {profileTab==="Profile"&&<div className="session-context">
                <div><span>Customer ID</span><strong>{customerProfile.profile.id}</strong></div>
                <div><span>Customer name</span><strong>{customerProfile.profile.fullName}</strong></div>
                <div><span>Mobile number</span><strong>{customerProfile.profile.mobile}</strong><small>Masked for healer privacy</small></div>
                <div><span>Assigned active cases</span><strong>{customerProfile.totals.active??0}</strong></div>
                <div><span>Customer communication</span><strong>Use configured templates and consent settings</strong>
                  <button className="healer-button secondary" disabled={actionBusy||!customerProfile.cases.length}
                    onClick={()=>void requestCustomerFollowUpCommunication(customerProfile.cases[0].id)}>
                    Request follow-up communication
                  </button>
                </div>
              </div>}
              {profileTab==="Cases"&&<div className="healer-table-wrap"><table className="healer-table">
                <thead><tr><th>Case</th><th>Concern</th><th>Package</th><th>Sessions</th><th>Next session</th><th>Status</th></tr></thead>
                <tbody>{customerProfile.cases.map((item)=><tr key={item.id}>
                  <td>{item.caseRef}<small>{item.title}</small></td><td>{item.category||"—"}</td>
                  <td>{item.packageName||"—"}</td><td>{item.completedSessions}/{item.totalSessions} · {item.remainingSessions} remaining</td>
                  <td>{item.nextSessionAt?formatDateTimeInIndia(item.nextSessionAt):"Not scheduled"}</td><td><Status value={item.status}/></td>
                </tr>)}</tbody>
              </table>{!customerProfile.cases.length&&<Empty>No assigned cases are available.</Empty>}</div>}
              {profileTab==="Bookings"&&<div className="healer-table-wrap"><table className="healer-table">
                <thead><tr><th>Booking</th><th>Case</th><th>Scheduled</th><th>Type</th><th>Status</th></tr></thead>
                <tbody>{customerProfile.bookings.map((item)=><tr key={String(item.id)}>
                  <td>{String(item.bookingReference)}</td><td>{String(item.caseReference)} · {String(item.caseName)}</td>
                  <td>{item.scheduledStartAt?formatDateTimeInIndia(String(item.scheduledStartAt)):"—"}</td>
                  <td>{sessionTypeLabel(String(item.sessionType))}</td><td><Status value={String(item.status)}/></td>
                </tr>)}</tbody>
              </table>{!customerProfile.bookings.length&&<Empty>No assigned bookings are available.</Empty>}</div>}
              {profileTab==="Sessions"&&<div className="healer-table-wrap"><table className="healer-table">
                <thead><tr><th>Session</th><th>Case</th><th>Date</th><th>Duration</th><th>Status</th></tr></thead>
                <tbody>{customerProfile.sessions.map((item)=><tr key={String(item.sessionId)}>
                  <td>#{String(item.sessionNumber??"—")}</td><td>{String(item.caseReference??item.caseRef??"")} · {String(item.caseName??"")}</td>
                  <td>{item.sessionDate?formatDateTimeInIndia(String(item.sessionDate)):"—"}</td>
                  <td>{item.durationMinutes?`${String(item.durationMinutes)} min`:"—"}</td>
                  <td><Status value={String(item.status)}/></td>
                </tr>)}</tbody>
              </table>{!customerProfile.sessions.length&&<Empty>No assigned session history is available.</Empty>}</div>}
              {profileTab==="Healers"&&<article className="healer-list-row">
                <div><strong>{customerProfile.healerName}</strong><small>Current healer viewing this assigned customer</small></div>
              </article>}
              {profileTab==="Payments"&&<Empty>Payment records and billing information are restricted to administrators.</Empty>}
              {profileTab==="Notes"&&<div>{profileNotes.map((note,index)=><article className="healer-list-row" key={String(note.id??index)}>
                <div><strong>{String(note.title??note.noteType??"Customer note")}</strong>
                  <small>{note.createdAt?formatDateTimeInIndia(String(note.createdAt)):""}{note.caseRef?` · ${String(note.caseRef)}`:""}</small>
                  <p>{String(note.content??note.text??"")}</p></div>
              </article>)}{!profileNotes.length&&<Empty>No authorized customer notes are available.</Empty>}</div>}
              {profileTab==="Documents"&&<div>{profileDocuments.map((document)=><article className="healer-list-row" key={document.id}>
                <div><strong>{document.title||document.fileName}</strong><small>{document.caseRef} · {document.category.replaceAll("_"," ")}</small></div>
                <button className="healer-button secondary" disabled={actionBusy}
                  onClick={()=>void downloadAssignedDocument(document)}>Download</button>
              </article>)}{!profileDocuments.length&&<Empty>No shared documents are available for this customer&apos;s assigned cases.</Empty>}</div>}
            </>}
          </section>}
        </>}
        {section === "My Active Cases" && <section className="healer-panel"><div className="healer-case-grid">{cases.map((item)=><article className="healer-case-card" key={item.id}>
            <div className="healer-tools"><div><span className="healer-eyebrow">CASE {item.caseRef}</span><h3>{item.title}</h3></div><Status value={item.status}/></div>
            <p>{item.category||"Wellness case"} · {item.packageName||"Package details unavailable"}</p>
            <dl><div><dt>Customer</dt><dd>{item.customerName}</dd></div><div><dt>Customer ID</dt><dd>{item.customerId}</dd></div>
              <div><dt>Assignment</dt><dd>{item.assignmentRole==="PRIMARY"?"Primary":"Supporting"}</dd></div>
              <div><dt>Assigned</dt><dd>{item.assignmentDate?formatDateTimeInIndia(item.assignmentDate):"—"}</dd></div>
              <div><dt>Last session</dt><dd>{item.lastSessionAt?formatDateTimeInIndia(item.lastSessionAt):"—"}</dd></div>
              <div><dt>Next session</dt><dd>{item.nextSessionAt?formatDateTimeInIndia(item.nextSessionAt):"Not scheduled"}</dd></div>
            </dl>
            <div className="case-progress-label"><span>Sessions completed</span><strong>{item.completedSessions} / {item.totalSessions} · {item.remainingSessions} remaining</strong></div>
            <div className="session-progress-track"><span style={{width:`${item.totalSessions?Math.min(100,item.completedSessions/item.totalSessions*100):0}%`}}/></div>
            <div className="healer-case-actions">
              <button className="healer-button secondary" onClick={()=>setProgressCaseId(item.id)}>Open case details</button>
              {item.assignmentStatus === "ACTIVE" && <button className="healer-button secondary" onClick={() => {
                setReassignmentTarget(item);
                setReassignmentReason("");
              }}>Request reassignment</button>}
              {item.assignmentStatus === "REASSIGNMENT_REQUESTED" && <span className="healer-muted">Reassignment requested</span>}
            </div>
            {reassignmentTarget?.id === item.id && <form className="healer-reassignment-form" onSubmit={(event) => void submitCaseReassignment(event)}>
              <label>Reason for reassignment<textarea required maxLength={500} value={reassignmentReason}
                onChange={(event) => setReassignmentReason(event.target.value)} /></label>
              <div className="healer-case-actions">
                <button className="healer-button secondary" type="button" disabled={actionBusy}
                  onClick={() => setReassignmentTarget(null)}>Cancel</button>
                <button className="healer-button primary" type="submit" disabled={actionBusy || !reassignmentReason.trim()}>
                  {actionBusy ? "Submitting…" : "Submit request"}
                </button>
              </div>
            </form>}
          </article>)}</div>{!cases.length && <Empty>No assigned cases were found.</Empty>}
          {progressCaseId && <ProgressPanel caseId={progressCaseId}
            request={healerRequest} basePath="/healer/cases" canEdit
            downloadReport={adminDownload}/>}
        </section>}
        {section === "Documents" && <section className="healer-panel">
          <div className="healer-tools"><div><h3>Shared case documents</h3><p className="healer-muted">Only documents attached to your currently assigned cases are listed.</p></div><button className="healer-button secondary" onClick={()=>void loadSection()}>Refresh</button></div>
          {documents.map((document)=><article className="healer-list-row" key={document.id}>
            <div><strong>{document.title||document.fileName}</strong><small>{document.caseRef} · {document.category.replaceAll("_"," ")} · Version {document.version} · {(document.fileSize/1024).toFixed(0)} KB</small>
              {document.description&&<small>{document.description}</small>}
              <small>Added {formatDateTimeInIndia(document.createdAt)}{document.documentDate?` · Document date ${document.documentDate}`:""}</small>
            </div><button className="healer-button secondary" disabled={actionBusy} onClick={()=>void downloadAssignedDocument(document)}>Download</button>
          </article>)}
          {!documents.length&&<Empty>No shared documents are available for your assigned cases.</Empty>}
        </section>}
        {section === "Before & After Comparison" &&
          <BeforeAfterComparisonWorkspace basePath="/healer/comparisons"
            request={healerRequest} downloadReport={adminDownload}/>}
        {section === "Feedback" && <section className="healer-panel"><div className="healer-tools"><div><h3>Feedback for assigned cases</h3><p className="healer-muted">Read-only feedback for currently assigned cases. Correction reasons and internal history are not shown.</p></div><button className="healer-button secondary" onClick={()=>router.push("/feedback")}>Record or manage voice feedback</button><button className="healer-button secondary" onClick={()=>void loadSection()}>Refresh</button></div>{feedback.map(item=><article className="healer-list-row" key={`${item.feedback_type}-${item.id}`}><div><strong>{item.customer_name} · {item.case_ref}</strong><small>{item.feedback_type} · {item.booking_reference||"—"} · Session {item.checkpoint_session??"—"} · {item.language} · {formatDateTimeInIndia(item.submitted_at)}</small><p><strong>Original feedback</strong><br/>{item.content_original||"Transcription is not available yet."}</p>{item.content_corrected&&<p><strong>Corrected feedback</strong><br/>{item.content_corrected}</p>}</div></article>)}{!feedback.length&&<Empty>No feedback is available for your currently assigned cases.</Empty>}</section>}
        {section === "Timeline" && <section className="healer-panel">
          {cases.length > 0 ? <>
            <label>Assigned case<select value={progressCaseId || cases[0].id}
              onChange={(event) => setProgressCaseId(event.target.value)}>
              {cases.map((item) => <option key={item.id} value={item.id}>{item.caseRef} · {item.customerName}</option>)}
            </select></label>
            <SessionTimelinePanel
              caseId={progressCaseId || cases[0].id}
              request={healerRequest}
              downloadReport={adminDownload}
              onOpenProgress={() => setSection("My Active Cases")}
              onOpenSession={() => setSection("Session Entry")}/>
          </> : <Empty>No assigned cases were found.</Empty>}
        </section>}
        {section === "Clinical Documentation" && <ClinicalDocumentationPanel cases={cases} />}
        {section === "Clinical Analytics" && <ClinicalAnalyticsWorkspace basePath="/healer" />}
        {section === "Checkpoint Automation" && <AutomationWorkspace mode="healer"/>}
        {section === "Today's Sessions" && <section className="healer-panel"><div className="healer-tools"><h3>Sessions on {date}</h3><button className="healer-button secondary" onClick={() => void refresh()}>Refresh</button></div>{(schedule?.appointments ?? []).map((a) => <SessionRow key={a.appointmentId} item={a} onEnter={()=>void openEntry(a.appointmentId,true)} onRecordNotes={()=>void openEntry(a.appointmentId,a.sessionStatus!=="IN_PROGRESS")} onReportNoShow={()=>void reportNoShow(a)} onRequestReschedule={()=>setRescheduleRequestTarget(a)} currentTime={currentTime} busy={actionBusy}/>)}{!schedule?.appointments.length && <Empty>No assigned sessions for this date.</Empty>}</section>}
        {section === "Session Entry" && <section className="healer-panel">
          <div className="healer-tools"><div><h3>Healing session entry</h3><p className="healer-muted">Clinical documentation is encrypted and linked to this booking and case.</p></div><button className="healer-button secondary" onClick={()=>{setSection("Session History");setSuccess("");}}>Session history</button></div>
          <label>Session<select value={entryAppointmentId} onChange={(event)=>{const selected=schedule?.appointments.find(item=>item.appointmentId===event.target.value);if(selected)void openEntry(selected.appointmentId);}}>
            <option value="">Choose a session from today</option>{entryContext&&!schedule?.appointments.some((item)=>item.appointmentId===entryAppointmentId)&&<option value={entryAppointmentId}>{entryContext.customerName} · {entryContext.bookingReference}</option>}{(schedule?.appointments??[]).map(item=><option key={item.appointmentId} value={item.appointmentId}>{item.customerName} · {item.bookingReference}</option>)}
          </select></label>
          {entryContext?<>
            <div className="session-context">
              <div><span>Customer</span><strong>{entryContext.customerName}</strong><small>{entryContext.customerId}</small></div>
              <div><span>Case / Episode</span><strong>{entryContext.caseName}</strong><small>{entryContext.caseRef} · {entryContext.caseEpisodeId}</small></div>
              <div><span>Wellness concern</span><strong>{entryContext.primaryConcern||"Not recorded"}</strong><small>Assigned case context</small></div>
              <div><span>Booking</span><strong>{entryContext.bookingReference}</strong><small>ID {entryContext.bookingId} · Session {entryContext.sessionNumber} · {sessionTypeLabel(entryContext.sessionType)} · {bookingTypeLabel(entryContext.bookingType)}</small></div>
              <div><span>Booking status</span><strong>{entryContext.bookingStatus.replaceAll("_"," ")}</strong><small>{entryContext.bookingDurationMinutes?`${entryContext.bookingDurationMinutes} minute booking`:"Duration not specified"}</small></div>
              <div><span>Special instructions</span><strong>{entryContext.specialInstructions||"None shared"}</strong></div>
              <div><span>Booking consent</span><strong>Privacy: {entryContext.privacyConsent?"Accepted":"Not recorded"}</strong><small>Wellness disclaimer: {entryContext.wellnessDisclaimerConsent?"Accepted":"Not recorded"}</small></div>
              <div><span>Session date</span><strong>{formatDateTimeInIndia(entryContext.sessionDate)}</strong><small>Scheduled: {entryContext.scheduledStartAt?formatDateTimeInIndia(entryContext.scheduledStartAt):"—"}</small></div>
              <div><span>Assigned healer</span><strong>{entryContext.healerName}</strong><small>Status: {entryContext.status.replaceAll("_"," ")}</small></div>
              <div><span>Actual timing</span><strong>{entryContext.actualStartAt?formatDateTimeInIndia(entryContext.actualStartAt):"Not started"}</strong><small>Ended: {entryContext.actualEndAt?formatDateTimeInIndia(entryContext.actualEndAt):"—"}{entryContext.durationMinutes?` · ${entryContext.durationMinutes} min`:""}</small></div>
            </div>
            <div className="session-progress">
              <div className="healer-tools"><strong>Case package progress</strong><span>{entryContext.completedSessions} of {entryContext.packageTotal} completed · {entryContext.remainingSessions} remaining</span></div>
              <div className="session-progress-track"><span style={{width:`${entryContext.packageTotal?Math.min(100,entryContext.completedSessions/entryContext.packageTotal*100):0}%`}}/></div>
            </div>
            <div className="healer-form session-documentation">
              {([
                ["conditionBefore","Client's condition before session",3],
                ["feedbackDuring","Client's feedback during session",3],
                ["techniquesPerformed","Healing techniques performed",4],
                ["areasAddressed","Areas addressed",3],
                ["observationsDuring","Observations during healing",4],
                ["conditionAfter","Client's condition after session",3],
                ["healerNotes","Healer's notes",5],
                ["nextSessionRecommendations","Recommendations for next session",3],
              ] as const).map(([field,label,rows])=><label key={field}>{label}<textarea rows={rows} value={entry[field]} readOnly={!entryEditable} onChange={(event)=>setEntry({...entry,[field]:event.target.value})}/></label>)}
              <label className="follow-up-check"><input type="checkbox" checked={entry.followUpRequired} disabled={!entryEditable} onChange={(event)=>setEntry({...entry,followUpRequired:event.target.checked})}/> Follow-up required</label>
            </div>
            <fieldset className="healer-panel">
              <legend>Customer-reported progress scores (0–10)</legend>
              <p className="healer-muted">Record only scores shared by the customer. Leave unavailable measures blank.</p>
              <div className="healer-form session-documentation">
                {progressFields.map((field)=><label key={field.key}>
                  {field.label} · {field.direction==="LOWER_IS_BETTER"?"lower is better":"higher is better"}
                  <input type="number" min="0" max="10" step="0.1"
                    value={entry.progressScores[field.key]} readOnly={!entryEditable}
                    onChange={(event)=>setEntry({...entry,progressScores:{
                      ...entry.progressScores,[field.key]:event.target.value,
                    }})}/>
                </label>)}
              </div>
            </fieldset>
            <div className="row-actions">
              {entryEditable&&<><button className="healer-button secondary" disabled={actionBusy} onClick={()=>void saveEntry("DRAFT")}>{actionBusy?"Saving…":"Save draft"}</button><button className="healer-button primary" disabled={actionBusy} onClick={()=>void saveEntry("COMPLETED")}>{actionBusy?"Completing…":"Complete session"}</button></>}
              {!entryEditable&&<span className="healer-muted">{entryContext.status==="COMPLETED"?"Completed entries are read-only. Contact an administrator for a correction.":"This session is not currently editable."}</span>}
            </div>
          </>:selectedEntryAppointment&&!selectedEntryAppointment.caseEpisodeId?<div className="session-case-link">
            <div className="session-context">
              <div><span>Customer</span><strong>{selectedEntryAppointment.customerName}</strong><small>{selectedEntryAppointment.customerId}</small></div>
              <div><span>Booking</span><strong>{selectedEntryAppointment.bookingReference}</strong><small>{sessionTypeLabel(selectedEntryAppointment.sessionType)} · {formatDateTimeInIndia(selectedEntryAppointment.scheduledStartAt)}</small></div>
            </div>
            <p className="healer-muted">Link this booking to one of the customer&apos;s active cases assigned to you. The case becomes read-only session context after linking.</p>
            <label>Case / Episode<select value={pendingCaseId} onChange={(event)=>setPendingCaseId(event.target.value)}><option value="">Choose an assigned active case</option>{casesForEntry.map((item)=><option key={item.id} value={item.id}>{item.caseRef} · {item.title}</option>)}</select></label>
            {!casesForEntry.length&&<p className="healer-error">There are no active cases for this customer assigned to you. Ask an administrator to assign an existing case before starting the session.</p>}
            <button className="healer-button primary" disabled={actionBusy||!pendingCaseId} onClick={()=>void linkCaseAndStart()}>{actionBusy?"Linking…":"Link case and start session"}</button>
          </div>:<Empty>Select a scheduled session to begin its entry.</Empty>}
        </section>}
        {section === "Session Reports" && <RoleSessionReports role="HEALER"/>}
        {section === "Session History" && <section className="healer-panel">
          <div className="healer-tools"><div><h3>Session history</h3><p className="healer-muted">Review session progress and securely saved documentation.</p></div><button className="healer-button secondary" onClick={()=>void loadSection()}>Refresh</button></div>
          <div className="session-filters">
            <label>Customer<select value={historyFilters.customerId} onChange={(event)=>setHistoryFilters({...historyFilters,customerId:event.target.value})}><option value="">All customers</option>{customers.map(item=><option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
            <label>Case / Episode<select value={historyFilters.caseId} onChange={(event)=>setHistoryFilters({...historyFilters,caseId:event.target.value})}><option value="">All cases</option>{cases.map(item=><option key={item.id} value={item.id}>{item.caseRef} · {item.title}</option>)}</select></label>
            <label>Healer<select value={historyFilters.healer} onChange={(event)=>setHistoryFilters({...historyFilters,healer:event.target.value})}><option value="">All healers</option>{historyHealers.map(name=><option key={name} value={name}>{name}</option>)}</select></label>
            <label>From<input type="date" value={historyFilters.from} onChange={(event)=>setHistoryFilters({...historyFilters,from:event.target.value})}/></label>
            <label>To<input type="date" value={historyFilters.to} onChange={(event)=>setHistoryFilters({...historyFilters,to:event.target.value})}/></label>
            <label>Status<select value={historyFilters.status} onChange={(event)=>setHistoryFilters({...historyFilters,status:event.target.value})}><option value="">All statuses</option>{["SCHEDULED","IN_PROGRESS","COMPLETED","MISSED","CANCELLED","RESCHEDULED"].map(value=><option key={value} value={value}>{value.replaceAll("_"," ")}</option>)}</select></label>
          </div>
          <div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Session</th><th>Date</th><th>Customer / case</th><th>Healer</th><th>Type</th><th>Duration</th><th>Status</th><th>Last updated</th><th>Action</th></tr></thead><tbody>
            {historyVisible.map((session)=><tr key={String(session.sessionId)}>
              <td>#{String(session.sessionNumber??"—")}</td>
              <td>{session.sessionDate?formatDateTimeInIndia(String(session.sessionDate)):"—"}</td>
              <td><strong>{String(session.customerName)}</strong><small className="table-subtext">{String(session.caseRef??"")} · {String(session.caseName??"")}</small></td>
              <td>{String(session.healerName??"—")}</td><td>{session.sessionType?sessionTypeLabel(String(session.sessionType)):"—"}</td>
              <td>{session.durationMinutes?`${String(session.durationMinutes)} min`:"—"}</td>
              <td><Status value={String(session.status)}/></td>
              <td>{session.lastUpdated?formatDateTimeInIndia(String(session.lastUpdated)):"—"}</td>
              <td><div className="row-actions compact"><button className="healer-button secondary" disabled={actionBusy} onClick={()=>void openEntry(String(session.appointmentId),session.status==="SCHEDULED"||session.status==="RESCHEDULED")}>{session.status==="IN_PROGRESS"?"Edit":"View"}</button></div></td>
            </tr>)}
          </tbody></table></div>{!historyVisible.length&&<Empty>No sessions match these filters.</Empty>}
        </section>}
        {section === "Approvals" && <>
          <div className="healer-metrics">
            <Metric title="My pending submissions" value={approvalQueue.summary.pending_reviews??0}/>
            <Metric title="Under review" value={approvalQueue.summary.under_review??0}/>
            <Metric title="Changes requested" value={approvalQueue.summary.changes_requested??0}/>
            <Metric title="Resubmission required" value={approvalQueue.summary.resubmitted??0}/>
            <Metric title="Approved submissions" value={approvalQueue.summary.approved??0}/>
            <Metric title="Rejected submissions" value={approvalQueue.summary.rejected_items??0}/>
          </div>
          <section className="healer-panel"><div className="healer-tools"><h3>My review submissions</h3><button className="healer-button secondary" onClick={()=>void loadSection()}>Refresh</button></div>
            <div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Submission</th><th>Customer / case</th><th>Version</th><th>Status</th><th>Submitted</th><th>Due</th><th/></tr></thead><tbody>
              {approvalQueue.items.map(item=><tr key={item.id}><td><strong>{item.recordType.replaceAll("_"," ")}</strong><small>{item.action.replaceAll("_"," ")}</small></td><td>{item.customerName||"—"}<small>{item.caseReference||"No case reference"}</small></td><td>v{item.version}</td><td><Status value={item.status}/></td><td>{formatDateTimeInIndia(item.submittedAt)}</td><td>{item.dueAt?formatDateTimeInIndia(item.dueAt):"Draft"}</td><td><button className="healer-button secondary" disabled={actionBusy} onClick={()=>void openApproval(item.id)}>Open</button></td></tr>)}
            </tbody></table></div>{!approvalQueue.items.length&&<Empty>No submissions found.</Empty>}
          </section>
          {approvalDetail&&<section className="healer-panel">
            <div className="healer-tools"><div><h3>{approvalDetail.recordType.replaceAll("_"," ")} · v{approvalDetail.version}</h3><p className="healer-muted">{approvalDetail.customerName||"Customer"} · {approvalDetail.caseReference||"No case reference"}</p></div><button className="healer-button secondary" onClick={()=>setApprovalDetail(null)}>Close</button></div>
            <div className="healer-columns">
              <div><h4>Original version</h4><pre>{JSON.stringify(approvalDetail.originalPayload,null,2)}</pre></div>
              <div><h4>Current submission</h4><pre>{JSON.stringify(approvalDetail.payload,null,2)}</pre></div>
            </div>
            <h4>Reviewer comments</h4>
            {approvalDetail.levels.map((level,index)=><article className="healer-list-row" key={`${level.levelNumber}-${index}`}><div><strong>Level {level.levelNumber} · {level.status.replaceAll("_"," ")}</strong><small>{level.reviewer||"Unassigned"} · {level.comments||"No comments"}</small></div></article>)}
            {approvalDetail.history.map((event,index)=><article className="healer-list-row" key={`${event.createdAt}-${index}`}><div><strong>{event.action.replaceAll("_"," ")}</strong><small>{event.comments||event.reason||"No comments"} · {formatDateTimeInIndia(event.createdAt)}</small></div></article>)}
            <h4>Submission history</h4>
            {approvalDetail.versions.map(version=><article className="healer-list-row" key={version.id}><div><strong>v{version.version} · {version.status.replaceAll("_"," ")}</strong><small>{version.submittedAt?formatDateTimeInIndia(version.submittedAt):"Draft"}</small></div></article>)}
            {["CHANGES_REQUESTED","REJECTED"].includes(approvalDetail.status)&&<div className="healer-form">
              <label>Updated submission JSON<textarea rows={10} value={resubmitPayload} onChange={e=>setResubmitPayload(e.target.value)}/></label>
              <button className="healer-button primary" disabled={actionBusy} onClick={()=>void resubmitApproval()}>{actionBusy?"Resubmitting…":"Update and resubmit"}</button>
            </div>}
            {["SUBMITTED_FOR_REVIEW","UNDER_REVIEW","RESUBMITTED","DRAFT"].includes(approvalDetail.status)&&<button className="healer-button secondary" disabled={actionBusy} onClick={()=>void withdrawApproval()}>Withdraw submission</button>}
          </section>}
        </>}
        {section === "Follow-ups" && <div className="healer-columns"><section className="healer-panel"><h3>Schedule a follow-up</h3><form className="healer-form" onSubmit={(e)=>void createFollowUp(e)}><label>Assigned case<select required value={followUpDraft.caseEpisodeId} onChange={(e)=>setFollowUpDraft({...followUpDraft,caseEpisodeId:e.target.value})}><option value="">Choose case</option>{cases.map(c=><option key={c.id} value={c.id}>{c.customerName} · {c.title}</option>)}</select></label><label>Follow-up date<input required type="date" value={followUpDraft.followUpDate} onChange={(e)=>setFollowUpDraft({...followUpDraft,followUpDate:e.target.value})}/></label><label>Customer feedback<textarea value={followUpDraft.customerFeedback} onChange={(e)=>setFollowUpDraft({...followUpDraft,customerFeedback:e.target.value})}/></label><label>Next-session recommendations<textarea value={followUpDraft.nextSessionRecommendations} onChange={(e)=>setFollowUpDraft({...followUpDraft,nextSessionRecommendations:e.target.value})}/></label><label>Private notes<textarea value={followUpDraft.notes} onChange={(e)=>setFollowUpDraft({...followUpDraft,notes:e.target.value})}/></label><button className="healer-button primary" disabled={actionBusy||!cases.length}>Save reminder</button></form></section><section className="healer-panel"><h3>My follow-ups</h3>{followUps.map(f=><article className="healer-list-row" key={f.id}><div><strong>{f.customerName} · {f.followUpDate}</strong><small>{f.status} · {f.nextSessionRecommendations || f.customerFeedback || "No additional note"}</small></div>{f.status==="PENDING"&&<button className="healer-button secondary" disabled={actionBusy} onClick={()=>void completeFollowUp(f.id)}>Complete</button>}</article>)}{!followUps.length&&<Empty>No follow-ups scheduled.</Empty>}</section></div>}
        {section === "Rescheduling" && <section className="healer-panel"><div className="healer-tools"><div><h3>Reschedule requests</h3><p className="healer-muted">Requests for appointments assigned to you. Admin approval is required; the booking remains unchanged until then.</p></div><button className="healer-button secondary" onClick={()=>void loadSection()}>Refresh</button></div>{rescheduleRequests.map((item)=><article className="healer-list-row" key={item.id}><div><strong>{item.customerName} · {item.bookingReference}</strong><small>{item.requestedByRole} · {item.reason} · {formatDateTimeInIndia(item.requestedAt)}</small>{item.remarks&&<small>{item.remarks}</small>}{item.decisionNotes&&<small>Admin: {item.decisionNotes}</small>}</div><Status value={item.status}/></article>)}{!rescheduleRequests.length&&<Empty>No reschedule requests for your assigned appointments.</Empty>}</section>}
        {section === "My Schedule" && <section className="healer-panel">
          <div className="healer-tools">
            <div><h3>My schedule · Asia/Kolkata</h3>
              <p className="healer-muted">Assigned sessions and availability. Availability is read-only here.</p></div>
            <div className="row-actions">
              {(["DAY","WEEK","MONTH"] as const).map(mode=><button key={mode}
                className={`healer-button ${scheduleMode===mode?"primary":"secondary"}`}
                onClick={()=>setScheduleMode(mode)}>{mode==="DAY"?"Day":mode==="WEEK"?"Week":"Month"}</button>)}
              <label className="healer-date">Date <input type="date" value={date}
                onChange={(event)=>setDate(event.target.value)}/></label>
            </div>
          </div>
          {scheduleMode!=="DAY"&&<div className="healer-calendar-weekdays" aria-hidden="true">
            {["Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"].map((day)=><strong key={day}>{day}</strong>)}
          </div>}
          <div className={`healer-calendar-grid ${scheduleMode.toLowerCase()}`}>
            {scheduleCalendarDates.map((calendarDate)=>{
              const daySessions=appointmentsByDate.get(calendarDate)??[];
              const dayAvailability=scheduleAvailability.availableDates.find((item)=>item.date===calendarDate);
              const availableSlots=dayAvailability?.slots.filter((slot)=>slot.remainingCapacity>0)??[];
              const blocked=scheduleAvailability.blockedTimeSlots.filter((item)=>item.startsAt.slice(0,10)===calendarDate);
              const dayLabel=new Intl.DateTimeFormat("en-IN",{timeZone:"UTC",weekday:"short",day:"numeric",month:"short"})
                .format(new Date(`${calendarDate}T12:00:00Z`));
              return <article className={`healer-calendar-day ${date===calendarDate?"selected":""}`}
                key={calendarDate}>
                <button className="healer-calendar-date" onClick={()=>setDate(calendarDate)}
                  aria-label={`Select ${dayLabel}`}>{dayLabel}</button>
                {daySessions.map((appointment)=><button className="healer-calendar-session"
                  key={appointment.appointmentId} onClick={()=>void openEntry(appointment.appointmentId,
                    ["SCHEDULED","RESCHEDULED"].includes(appointment.sessionStatus))}>
                  <strong>{new Intl.DateTimeFormat("en-IN",{timeZone:"Asia/Kolkata",hour:"2-digit",minute:"2-digit"})
                    .format(new Date(appointment.scheduledStartAt))}</strong>
                  <span>{appointment.customerName}</span><small>{appointment.caseName||"Assigned case"}</small>
                  <Status value={appointment.sessionStatus}/>
                </button>)}
                {availableSlots.slice(0,2).map((slot)=>
                  <small className="healer-calendar-availability" key={`${calendarDate}-${slot.time}`}>
                    Available · {slot.time}
                  </small>)}
                {availableSlots.length>2&&<small className="healer-muted">+{availableSlots.length-2} more available slots</small>}
                {blocked.map((slot)=><small className="healer-calendar-blocked" key={slot.startsAt}>
                  Unavailable · {new Intl.DateTimeFormat("en-IN",{timeZone:"Asia/Kolkata",hour:"2-digit",minute:"2-digit"})
                    .format(new Date(slot.startsAt))}–{new Intl.DateTimeFormat("en-IN",{timeZone:"Asia/Kolkata",hour:"2-digit",minute:"2-digit"})
                    .format(new Date(slot.endsAt))}
                </small>)}
                {!daySessions.length&&!availableSlots.length&&!blocked.length&&
                  <small className="healer-muted">No sessions or availability</small>}
              </article>;
            })}
          </div>
          <section className="healer-availability-summary">
            <h4>Weekly availability</h4>
            {scheduleAvailability.weeklySchedule.map((hours,index)=><span key={`${hours.weekday}-${hours.startTime}-${index}`}>
              {["Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"][hours.weekday]} · {hours.startTime}–{hours.endTime} {hours.timezone}
            </span>)}
            {!scheduleAvailability.weeklySchedule.length&&<Empty>No weekly availability is configured.</Empty>}
          </section>
          {!rangeAppointments.length&&<Empty>No assigned sessions in this period.</Empty>}
        </section>}
        {section === "My Leave" && <LeaveWorkspace />}
        {section === "Notifications" && <section className="healer-panel"><h3>Notifications</h3>{notifications.map((n)=><article className="healer-list-row" key={String(n.id)}><div><strong>{String(n.title)}</strong><small>{String(n.body||"")} · {n.createdAt?new Date(String(n.createdAt)).toLocaleString("en-IN",{timeZone:"Asia/Kolkata"}):""}</small></div>{!n.readAt&&<button className="healer-button secondary" onClick={()=>void markRead(String(n.id))}>Mark read</button>}</article>)}{!notifications.length&&<Empty>No notifications.</Empty>}</section>}
        {section === "My Profile" && <section className="healer-panel"><h3>My profile</h3>{profile?<div className="healer-metrics"><Metric title="Healer" value={profile.displayName}/><Metric title="Email" value={profile.email}/><Metric title="Account" value={profile.active?"Active":"Inactive"}/><Metric title="Timezone" value={profile.timezone}/></div>:<Empty>Profile information unavailable.</Empty>}</section>}
        {section === "Payouts" && <>
          {payoutPerformance && <section className="healer-panel"><h3>My performance</h3><div className="healer-metrics">
            <Metric title="Assigned sessions" value={String(payoutPerformance.assignedSessions ?? "—")}/>
            <Metric title="Completed sessions" value={String(payoutPerformance.completedSessions ?? "—")}/>
            <Metric title="Pending sessions" value={String(payoutPerformance.pendingSessions ?? "—")}/>
            <Metric title="Missed sessions" value={String(payoutPerformance.missedSessions ?? "—")}/>
            <Metric title="Cancelled sessions" value={String(payoutPerformance.cancelledSessions ?? "—")}/>
            <Metric title="Rescheduled sessions" value={String(payoutPerformance.rescheduledSessions ?? "—")}/>
            <Metric title="Active customers" value={String(payoutPerformance.activeCustomers ?? "—")}/>
            <Metric title="Active cases" value={String(payoutPerformance.activeCases ?? "—")}/>
            <Metric title="Completion rate" value={payoutPerformance.completionRate == null ? "—" : `${payoutPerformance.completionRate}%`}/>
            <Metric title="On-time completion" value={payoutPerformance.onTimeCompletionRate == null ? "—" : `${payoutPerformance.onTimeCompletionRate}%`}/>
            <Metric title="Report submission rate" value={payoutPerformance.reportSubmissionRate == null ? "—" : `${payoutPerformance.reportSubmissionRate}%`}/>
            <Metric title="Pending documentation" value={String(payoutPerformance.pendingDocumentation ?? "—")}/>
            <Metric title="Feedback records" value={String(payoutPerformance.feedbackCount ?? "—")}/>
            <Metric title="Average feedback rating" value={payoutPerformance.averageFeedbackRating == null ? "No ratings" : String(payoutPerformance.averageFeedbackRating)}/>
          </div><p className="healer-muted">Metrics use recorded sessions and reports only. Feedback ratings are shown only when actual rating records exist.</p>
            <details><summary>Monthly performance history</summary><div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Month</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(payoutPerformance.monthlyPerformance as Array<Record<string,unknown>>||[]).map((row)=><tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div></details>
            <details><summary>Daily activity</summary><div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Date</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(payoutPerformance.dailyActivity as Array<Record<string,unknown>>||[]).map((row)=><tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div></details>
            <details><summary>Weekly performance</summary><div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Week</th><th>Assigned</th><th>Completed</th><th>Missed</th></tr></thead><tbody>{(payoutPerformance.weeklyPerformance as Array<Record<string,unknown>>||[]).map((row)=><tr key={String(row.period_start)}><td>{String(row.period_start)}</td><td>{String(row.assigned_sessions)}</td><td>{String(row.completed_sessions)}</td><td>{String(row.missed_sessions)}</td></tr>)}</tbody></table></div></details>
          </section>}
          <section className="healer-panel"><h3>My payout history</h3><div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Payout</th><th>Period</th><th>Sessions</th><th>Net amount</th><th>Status</th><th>Payment date</th><th>Reference</th><th>Statement</th><th>Clarification</th></tr></thead><tbody>{payoutData.payouts.map((p)=><tr key={String(p.id)}><td>{String(p.payout_ref)}</td><td>{String(p.period_start)} – {String(p.period_end)}</td><td>{String(p.session_count??"—")}</td><td>₹{Number(p.net_amount||0).toLocaleString("en-IN")}</td><td><Status value={String(p.status)}/></td><td>{String(p.payment_date||"—")}</td><td>{String(p.payment_reference||"—")}</td><td><div className="row-actions"><button className="healer-button secondary" onClick={()=>void adminDownload(`/healer/payouts/${String(p.id)}/statement?format=PDF`,`healer-payout-${String(p.payout_ref)}.pdf`)}>PDF</button><button className="healer-button secondary" onClick={()=>void adminDownload(`/healer/payouts/${String(p.id)}/statement?format=XLSX`,`healer-payout-${String(p.payout_ref)}.xlsx`)}>Excel</button></div></td><td><button className="healer-button secondary" onClick={()=>{setClarificationTarget(String(p.id));setClarificationMessage("");}}>Ask</button></td></tr>)}</tbody></table></div>{!payoutData.payouts.length&&<Empty>No payout records are available yet.</Empty>}<div className="row-actions"><button className="healer-button secondary" disabled={payoutPageIndex===0} onClick={()=>setPayoutPageIndex((page)=>Math.max(0,page-1))}>Previous</button><span>Page {payoutPage.totalPages===0?0:payoutPageIndex+1} of {payoutPage.totalPages} · {payoutPage.totalElements} payouts</span><button className="healer-button secondary" disabled={payoutPage.totalPages===0||payoutPageIndex+1>=payoutPage.totalPages} onClick={()=>setPayoutPageIndex((page)=>page+1)}>Next</button></div>
            {clarificationTarget&&<form className="healer-form" onSubmit={(event)=>{event.preventDefault();void submitPayoutClarification();}}><label>Clarification message<textarea rows={3} maxLength={2000} required value={clarificationMessage} onChange={(event)=>setClarificationMessage(event.target.value)} placeholder="Describe the payout item you want reviewed."/></label><div className="row-actions"><button className="healer-button secondary" type="button" onClick={()=>setClarificationTarget(null)}>Cancel</button><button className="healer-button primary" disabled={actionBusy}>Submit request</button></div></form>}
          </section>
          <section className="healer-panel"><h3>Completed sessions and calculated earnings</h3><div className="healer-table-wrap"><table className="healer-table"><thead><tr><th>Date</th><th>Session</th><th>Customer reference</th><th>Booking</th><th>Format</th><th>Earnings</th><th>Payout state</th></tr></thead><tbody>{payoutData.sessions.map((s)=><tr key={String(s.therapy_session_id)}><td>{String(s.session_date)}</td><td>{String(s.therapy_session_id).slice(0,8)}</td><td>{String(s.customer_id).slice(0,8)}</td><td>{String(s.booking_reference)}</td><td>{String(s.session_type)}</td><td>{s.rate_amount==null?"Rate not configured":`₹${Number(s.rate_amount).toLocaleString("en-IN")}`}</td><td>{String(s.payout_status||"Not yet included")}</td></tr>)}</tbody></table></div>{!payoutData.sessions.length&&<Empty>No completed sessions are available.</Empty>}<div className="row-actions"><button className="healer-button secondary" disabled={sessionPageIndex===0} onClick={()=>setSessionPageIndex((page)=>Math.max(0,page-1))}>Previous</button><span>Page {sessionPage.totalPages===0?0:sessionPageIndex+1} of {sessionPage.totalPages} · {sessionPage.totalElements} sessions</span><button className="healer-button secondary" disabled={sessionPage.totalPages===0||sessionPageIndex+1>=sessionPage.totalPages} onClick={()=>setSessionPageIndex((page)=>page+1)}>Next</button></div></section>
          <section className="healer-panel"><h3>Clarification requests</h3>{payoutClarifications.map((request)=><article className="healer-list-row" key={String(request.id)}><div><strong>{String(request.payout_ref)} · {String(request.status).replaceAll("_"," ")}</strong><small>{String(request.message)}</small>{Boolean(request.response)&&<small>Response: {String(request.response)}</small>}</div></article>)}{!payoutClarifications.length&&<Empty>No payout clarification requests.</Empty>}</section>
        </>}
        {section === "Reports" && <ReportsWorkspace basePath="/healer/reports" role="HEALER"/>}
      </>}
    </section>
    {rescheduleRequestTarget && <div className="healer-modal-backdrop" onMouseDown={(event)=>{if(event.target===event.currentTarget&&!actionBusy)setRescheduleRequestTarget(null);}}>
      <form className="healer-modal" onSubmit={(event)=>void submitRescheduleRequest(event)}>
        <div className="healer-modal-heading"><div><h2>Request appointment reschedule</h2><p>{rescheduleRequestTarget.customerName} · {rescheduleRequestTarget.bookingReference}</p></div><button type="button" onClick={()=>setRescheduleRequestTarget(null)} disabled={actionBusy} aria-label="Close">×</button></div>
        <div className="healer-modal-original"><span>Current appointment</span><strong>{formatDateTimeInIndia(rescheduleRequestTarget.scheduledStartAt)}</strong><small>{rescheduleRequestTarget.caseName||"Assigned appointment"} · {sessionTypeLabel(rescheduleRequestTarget.sessionType)}</small></div>
        <label>Reason<select required value={rescheduleRequestReason} onChange={(event)=>setRescheduleRequestReason(event.target.value)}>{["Customer Unavailable","Customer Requested Change","Healer Unavailable","Healer Emergency","Technical / Connectivity Issue","Weather / Travel Issue","Practice Schedule Change","Other"].map((reason)=><option key={reason}>{reason}</option>)}</select></label>
        <label>Additional remarks<textarea rows={3} maxLength={2000} value={rescheduleRequestRemarks} onChange={(event)=>setRescheduleRequestRemarks(event.target.value)} placeholder="Provide scheduling context for the administrator"/></label>
        <p className="healer-modal-note">The existing booking remains unchanged until an administrator reviews and confirms a replacement time.</p>
        <div className="healer-modal-actions"><button type="button" className="healer-button secondary" onClick={()=>setRescheduleRequestTarget(null)} disabled={actionBusy}>Cancel</button><button type="submit" className="healer-button primary" disabled={actionBusy}>{actionBusy?"Submitting…":"Submit request"}</button></div>
      </form>
    </div>}
    <style jsx global>{`
      .healer-shell{min-height:100vh;background:#f5f7f6;color:#18332d;padding:28px clamp(16px,4vw,64px);font-family:Arial,sans-serif}.healer-header,.healer-title-row,.healer-tools{display:flex;align-items:center;justify-content:space-between;gap:20px}.healer-header{max-width:1320px;margin:0 auto 24px}.healer-header h1{margin:5px 0;font-size:27px}.healer-eyebrow{font-size:11px;letter-spacing:.14em;color:#648077}.healer-nav{max-width:1320px;margin:auto;display:flex;gap:8px;overflow:auto;border-bottom:1px solid #dce5e1}.healer-nav button{white-space:nowrap;border:0;background:transparent;padding:14px 16px;color:#526a62;cursor:pointer}.healer-nav button em{font-style:normal;border-radius:10px;padding:2px 6px;margin-left:5px;background:#e0eee8;color:#28624d;font-size:10px}.healer-nav button.selected{color:#155b45;border-bottom:2px solid #248363;font-weight:700}.healer-content{max-width:1320px;margin:30px auto}.healer-title-row{margin-bottom:20px}.healer-title-row h2{margin:0 0 6px;font-size:24px}.healer-title-row p,.healer-list-row small{color:#71827b;font-size:13px;margin:0}.healer-date{display:flex;align-items:center;gap:10px;font-size:13px}.healer-date input,.healer-tools input,.healer-panel input,.healer-panel select,.healer-panel textarea{border:1px solid #d8e1dd;border-radius:9px;background:#fff;padding:10px}.healer-metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:14px;margin-bottom:18px}.healer-metric,.healer-panel{background:#fff;border:1px solid #e2e9e6;border-radius:14px;padding:19px;box-shadow:0 4px 18px #18332d08}.healer-metric span{display:block;color:#64766e;font-size:13px}.healer-metric strong{display:block;font-size:20px;margin-top:10px;overflow-wrap:anywhere}.healer-columns{display:grid;grid-template-columns:1.15fr .85fr;gap:16px}.healer-panel h3{font-size:16px;margin:0 0 15px}.healer-list-row{display:flex;justify-content:space-between;gap:12px;padding:13px 0;border-top:1px solid #edf1ef}.healer-list-row strong,.healer-list-row small{display:block}.healer-list-row small{margin-top:5px}.healer-table-wrap{overflow-x:auto}.healer-table{width:100%;border-collapse:collapse;text-align:left;font-size:13px}.healer-table th{color:#708078;font-size:11px;letter-spacing:.06em;padding:12px;border-bottom:1px solid #e5ebe8}.healer-table td{padding:13px 12px;border-bottom:1px solid #eef2f0}.healer-button{border:0;border-radius:9px;padding:10px 14px;cursor:pointer}.healer-button.secondary{background:#eaf1ee;color:#244b3c}.healer-button.primary{background:#237456;color:#fff}.healer-button:disabled{opacity:.55;cursor:not-allowed}.healer-error{padding:14px;background:#fff0ee;color:#8c3126;border-radius:9px}.healer-error button{margin-left:12px}.healer-empty{color:#74837d;padding:14px 0}.healer-session{display:grid;grid-template-columns:110px 1fr auto;align-items:center;gap:14px;padding:14px 0;border-top:1px solid #edf1ef}.healer-session time{font-weight:700;color:#28624d}.healer-session strong,.healer-session small{display:block}.healer-session small{color:#74837d;margin-top:4px}.healer-session-actions{display:flex;align-items:center;gap:6px;flex-wrap:wrap;justify-content:flex-end}.healer-pill{padding:5px 9px;border-radius:30px;background:#edf2ef;color:#536860;font-size:11px}.healer-pill.active,.healer-pill.confirmed,.healer-pill.rescheduled,.healer-pill.completed{background:#e5f4ed;color:#23704d}.healer-pill.urgent,.healer-pill.high,.healer-pill.missed{background:#fff0e8;color:#9a4a20}.healer-form{display:grid;gap:12px}.healer-form label,.healer-panel>label{display:grid;gap:5px;font-size:13px;color:#52675e}.healer-panel textarea{font:inherit;resize:vertical}.healer-panel input,.healer-panel select,.healer-panel textarea{width:100%;box-sizing:border-box}@media(max-width:760px){.healer-shell{padding:18px 14px}.healer-columns{grid-template-columns:1fr}.healer-title-row{align-items:flex-start;flex-direction:column}.healer-session{grid-template-columns:75px 1fr}.healer-session-actions{grid-column:1/-1;justify-content:flex-start}.healer-header h1{font-size:22px}}
    `}</style>
    <style jsx global>{`
      .healer-success{padding:13px 16px;background:#e9f6ef;color:#246246;border-radius:10px}
      .healer-muted{color:#6b7e75;font-size:13px}
      .healer-welcome{display:flex;align-items:center;justify-content:space-between;gap:20px;margin-bottom:18px;padding:26px 30px;border:1px solid #dfeae3;border-radius:18px;background:linear-gradient(120deg,#edf7f0,#f8fbf8 65%,#e4f1e9);box-shadow:0 12px 32px #18332d0b}
      .healer-welcome h2{margin:8px 0;color:#194632;font-size:clamp(23px,3vw,32px)}
      .healer-welcome p{margin:0;color:#6b7e75;font-size:14px}
      .welcome-date{display:grid;gap:5px;text-align:right}.welcome-date span{color:#71827b;font-size:11px;text-transform:uppercase;letter-spacing:.08em}.welcome-date strong{color:#315b49;font-size:14px}
      .healer-quick-actions{display:flex;flex-wrap:wrap;gap:9px;margin:0 0 18px}
      .healer-quick-actions button{border:1px solid #dbe7df;border-radius:10px;padding:10px 14px;background:#fff;color:#315b49;font-weight:650;cursor:pointer}
      .healer-quick-actions button:hover,.upcoming-calendar-day button:hover{border-color:#a8c9b5;background:#f4faf5}
      .dashboard-primary,.dashboard-performance{margin-bottom:16px}
      .performance-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
      .performance-grid .healer-metric{padding:13px;box-shadow:none;background:#f8fbf9}
      .performance-grid .healer-metric strong{font-size:18px}
      .healer-case-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,360px),1fr));gap:14px}
      .healer-case-card{display:grid;gap:12px;padding:18px;border:1px solid #e3ebe6;border-radius:13px;background:#fff}
      .healer-case-card h3{margin:5px 0 0}.healer-case-card>p{margin:0;color:#71827b;font-size:12px}
      .healer-case-card dl{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;margin:0}
      .healer-case-card dl div{min-width:0}.healer-case-card dt{color:#71827b;font-size:10px;text-transform:uppercase;letter-spacing:.04em}
      .healer-case-card dd{overflow-wrap:anywhere;margin:4px 0 0;color:#315b49;font-size:12px;font-weight:600}
      .healer-case-actions{display:flex;flex-wrap:wrap;align-items:center;gap:8px}
      .healer-reassignment-form{display:grid;gap:10px;padding:12px;border:1px solid #e3ebe6;border-radius:10px;background:#f8fbf9}
      .healer-reassignment-form label{display:grid;gap:5px;color:#526b60;font-size:12px;font-weight:600}
      .healer-reassignment-form textarea{min-height:84px;resize:vertical;padding:9px;border:1px solid #d5e0da;border-radius:8px;font:inherit}
      .case-progress-label{display:flex;justify-content:space-between;gap:8px;color:#71827b;font-size:11px}.case-progress-label strong{color:#315b49}
      .upcoming-calendar{display:grid;grid-template-columns:repeat(7,minmax(115px,1fr));gap:7px;overflow-x:auto;padding:2px 0}
      .upcoming-calendar-day{display:grid;align-content:start;gap:7px;min-height:110px;padding:10px;border:1px solid #e5ece8;border-radius:10px;background:#fbfcfb}
      .upcoming-calendar-day>strong{color:#315b49;font-size:11px}.upcoming-calendar-day>small{color:#8a9891;font-size:10px}
      .upcoming-calendar-day button{display:grid;gap:3px;text-align:left;border:1px solid #dce9e0;border-radius:7px;padding:7px;background:#f3f8f4;color:#315b49;font-size:10px;cursor:pointer}
      .upcoming-calendar-day button span{font-weight:700}
      .session-summary{min-width:0}.session-summary strong{font-size:14px}.session-summary small{display:block;color:#71827b;font-size:11px;line-height:1.45}
      .session-details{display:grid;grid-column:1/-1;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:10px;padding:12px;border-radius:10px;background:#f7faf8}
      .session-details span{display:grid;gap:4px;overflow-wrap:anywhere;color:#536a5f;font-size:11px}.session-details strong{color:#71827b;font-size:10px;text-transform:uppercase}
      .dashboard-skeleton{display:grid;gap:16px;max-width:1320px;margin:auto}
      .dashboard-skeleton>span,.dashboard-skeleton i{display:block;border-radius:12px;background:linear-gradient(100deg,#edf1ee 20%,#f8faf8 45%,#edf1ee 70%);background-size:200% 100%;animation:healer-shimmer 1.4s ease-in-out infinite}
      .dashboard-skeleton>span{height:110px}.dashboard-skeleton>div{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:12px}
      .dashboard-skeleton>div i{height:90px}.dashboard-skeleton section{display:grid;grid-template-columns:1.15fr .85fr;gap:14px}.dashboard-skeleton section i{height:280px}
      @keyframes healer-shimmer{to{background-position:-200% 0}}
      .session-context{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:12px;margin:20px 0}
      .session-context>div{padding:14px;border:1px solid #e2eae6;border-radius:11px;background:#f9fbfa;min-width:0}
      .session-context span,.session-context small{display:block;color:#71827b;font-size:11px}
      .session-context strong{display:block;margin:6px 0;overflow-wrap:anywhere}
      .session-progress{padding:14px 0 20px}
      .session-progress-track{height:8px;margin-top:10px;background:#e8efeb;border-radius:8px;overflow:hidden}
      .session-progress-track span{display:block;height:100%;background:#2b8966;border-radius:8px;transition:width .2s ease}
      .session-documentation{grid-template-columns:repeat(2,minmax(0,1fr));margin:14px 0 20px}
      .session-documentation label{display:grid;gap:7px;color:#52675e;font-size:13px}
      .session-documentation textarea{width:100%;min-height:86px;padding:12px;border:1px solid #d8e1dd;border-radius:9px;resize:vertical;box-sizing:border-box;font:inherit}
      .session-documentation .follow-up-check{display:flex;align-items:center;gap:9px}
      .session-documentation .follow-up-check input{width:auto}
      .healer-modal-backdrop{position:fixed;inset:0;z-index:1000;display:grid;place-items:center;padding:16px;background:rgb(18 36 27 / 48%)}
      .healer-modal{display:grid;width:min(100%,520px);gap:13px;padding:20px;border:1px solid #e3ebe5;border-radius:14px;background:#fff;box-shadow:0 20px 70px #0f261940}
      .healer-modal-heading,.healer-modal-actions{display:flex;align-items:flex-start;justify-content:space-between;gap:12px}
      .healer-modal-heading h2{margin:0;color:#244b3c;font-size:18px}.healer-modal-heading p{margin:5px 0 0;color:#718278;font-size:12px}
      .healer-modal-heading>button{border:0;background:transparent;color:#526b5e;font-size:24px;cursor:pointer}
      .healer-modal label{display:grid;gap:6px;color:#52675e;font-size:13px}.healer-modal textarea{resize:vertical}
      .healer-modal-original{display:grid;gap:4px;padding:11px;border:1px solid #e2eae6;border-radius:9px;background:#f8fbf9}
      .healer-modal-original span{color:#71827b;font-size:10px;text-transform:uppercase}.healer-modal-original strong{color:#244b3c;font-size:13px}.healer-modal-original small,.healer-modal-note{color:#71827b;font-size:11px}
      .healer-modal-actions{justify-content:flex-end}.healer-modal-note{margin:0;line-height:1.5}
      .session-filters{display:grid;grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:10px;margin:14px 0 20px}
      .session-filters label{display:grid;gap:5px;color:#52675e;font-size:12px}
      .session-filters input,.session-filters select{min-width:0;width:100%;padding:9px;border:1px solid #d8e1dd;border-radius:8px;background:#fff;box-sizing:border-box}
      .session-case-link{display:grid;gap:12px;padding:14px;border:1px solid #dce8e2;border-radius:12px;background:#f8fbf9}
      .table-subtext{display:block;margin-top:4px;color:#71827b;font-size:11px}
      .row-actions.compact{gap:4px}
      .healer-profile-tabs{display:flex;flex-wrap:wrap;gap:6px;margin:12px 0 18px;padding-bottom:10px;border-bottom:1px solid #e4ebe7}
      .healer-profile-tabs button{padding:8px 11px;border:1px solid transparent;border-radius:8px;background:#f4f8f6;color:#536a5f;font:inherit;font-size:12px;cursor:pointer}
      .healer-profile-tabs button.selected{border-color:#b9d7c8;background:#e8f4ed;color:#246548;font-weight:650}
      .healer-profile-tabs button:disabled{color:#87958e;cursor:not-allowed}
      .customer-pagination{justify-content:flex-end;align-items:center;margin-top:12px;color:#71827b;font-size:12px}
      .healer-customer-profile{scroll-margin-top:16px}
      .healer-calendar-weekdays,.healer-calendar-grid{display:grid;grid-template-columns:repeat(7,minmax(0,1fr));gap:7px}
      .healer-calendar-weekdays{margin:12px 0 6px;color:#71827b;font-size:11px;text-align:center}
      .healer-calendar-grid.day{grid-template-columns:minmax(0,1fr)}
      .healer-calendar-day{display:grid;align-content:start;gap:6px;min-width:0;min-height:130px;padding:8px;border:1px solid #e1e9e5;border-radius:10px;background:#fff}
      .healer-calendar-grid.week .healer-calendar-day{min-height:260px}
      .healer-calendar-grid.day .healer-calendar-day{min-height:300px}
      .healer-calendar-day.selected{border-color:#79b497;background:#f6fbf8}
      .healer-calendar-date{justify-self:start;padding:3px 5px;border:0;border-radius:5px;background:transparent;color:#365b49;font:inherit;font-size:12px;font-weight:650;cursor:pointer}
      .healer-calendar-session{display:grid;gap:2px;width:100%;padding:7px;border:1px solid #dfeae3;border-radius:7px;background:#f6faf7;color:#284d3a;text-align:left;cursor:pointer}
      .healer-calendar-session span,.healer-calendar-session small{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
      .healer-calendar-session strong{font-size:11px}.healer-calendar-session span{font-size:11px}.healer-calendar-session small{font-size:10px}
      .healer-calendar-availability,.healer-calendar-blocked{display:block;padding:4px 5px;border-radius:5px;font-size:10px}
      .healer-calendar-availability{background:#edf7f0;color:#367451}
      .healer-calendar-blocked{background:#fff3ec;color:#9a5939}
      .healer-availability-summary{display:flex;flex-wrap:wrap;align-items:center;gap:8px;margin-top:16px;padding-top:12px;border-top:1px solid #e4ebe7}
      .healer-availability-summary h4{width:100%;margin:0;color:#365b49;font-size:13px}
      .healer-availability-summary>span{padding:6px 8px;border-radius:7px;background:#f4f8f6;color:#536a5f;font-size:11px}
      @media(max-width:760px){.healer-calendar-weekdays{display:none}.healer-calendar-grid,.healer-calendar-grid.week,.healer-calendar-grid.month{grid-template-columns:repeat(2,minmax(0,1fr))}.healer-calendar-grid.day{grid-template-columns:minmax(0,1fr)}}
      @media(max-width:760px){.session-documentation{grid-template-columns:1fr}.healer-tools{align-items:flex-start;flex-direction:column}.session-progress .healer-tools{align-items:flex-start}.session-context{grid-template-columns:1fr 1fr}.healer-welcome{align-items:flex-start;flex-direction:column;padding:21px}.welcome-date{text-align:left}.dashboard-skeleton>div{grid-template-columns:repeat(2,minmax(0,1fr))}.dashboard-skeleton section{grid-template-columns:1fr}.dashboard-skeleton section i{height:200px}.healer-case-card dl{grid-template-columns:1fr 1fr}}
      @media(max-width:480px){.healer-case-card dl{grid-template-columns:1fr}.case-progress-label{align-items:flex-start;flex-direction:column}.performance-grid{grid-template-columns:1fr 1fr}.healer-session{grid-template-columns:1fr}.session-details{grid-template-columns:1fr 1fr}}
    `}</style>
  </main>;
}

function Metric({ title, value }: { title: string; value: number|string }) { return <article className="healer-metric"><span>{title}</span><strong>{value}</strong></article>; }
function Status({ value }: { value: string }) { const tone = value.toLowerCase(); return <span className={`healer-pill ${tone}`}>{value.replaceAll("_", " ")}</span>; }
function Empty({ children }: { children: ReactNode }) { return <p className="healer-empty">{children}</p>; }
function DashboardSkeleton() {
  return <div className="dashboard-skeleton" role="status" aria-label="Loading healer dashboard">
    <span/><div>{Array.from({length:8},(_,index)=><i key={index}/>)}</div>
    <section><i/><i/></section>
  </div>;
}
function sessionTypeLabel(value:string) {
  if(value==="IN_PERSON")return "In-person";
  if(value==="ONLINE")return "Online";
  return "Distance";
}
function bookingTypeLabel(value:string|null|undefined) {
  if(value==="FREE_SAMPLE"||value==="FREE_TRIAL")return "Free trial";
  if(value==="MAINTENANCE"||value==="MAINTENANCE_PACKAGE")return "Maintenance package";
  if(value==="PAID")return "Regular healing session";
  if(value==="THURSDAY_CAMP")return "Camp session";
  return value?value.replaceAll("_"," ").toLowerCase().replace(/^\w/,letter=>letter.toUpperCase()):"Regular session";
}
function SessionRow({
  item,onEnter,onRecordNotes,onReportNoShow,onRequestReschedule,currentTime,busy=false,
}: {
  item:Appointment; onEnter?:()=>void; onRecordNotes?:()=>void;
  onReportNoShow?:()=>void; onRequestReschedule?:()=>void;
  currentTime:number|null; busy?:boolean;
}) {
  const [detailsOpen,setDetailsOpen]=useState(false);
  const bookingStatus=item.status??item.bookingStatus??"";
  const sessionStatus=item.sessionStatus;
  const canStart=["SCHEDULED","RESCHEDULED"].includes(sessionStatus)
    &&["CONFIRMED","RESCHEDULED"].includes(bookingStatus);
  const canReportNoShow=canStart&&currentTime!==null
    &&new Date(item.scheduledStartAt).getTime()<=currentTime;
  const canReschedule=["CONFIRMED","RESCHEDULED","NO_SHOW"].includes(bookingStatus)
    &&!["IN_PROGRESS","COMPLETED","CANCELLED"].includes(sessionStatus);
  return <article className="healer-session">
    <time>{new Date(item.scheduledStartAt).toLocaleTimeString("en-IN",{timeZone:"Asia/Kolkata",hour:"2-digit",minute:"2-digit"})}</time>
    <div className="session-summary"><strong>{item.customerName}</strong>
      <small>{item.bookingReference} · {sessionTypeLabel(item.sessionType)} · {bookingTypeLabel(item.bookingType)}</small>
      <small>{item.caseName||"Assigned case"} · {item.caseReference||"Case reference unavailable"} · {item.actualDurationMinutes?`Actual ${item.actualDurationMinutes} min`:item.durationMinutes?`Scheduled ${item.durationMinutes} min`:"Duration not specified"}</small>
    </div>
    <div className="healer-session-actions">
      <Status value={sessionStatus||bookingStatus}/>
      <button className="healer-button secondary" disabled={busy} aria-expanded={detailsOpen} onClick={()=>setDetailsOpen(!detailsOpen)}>View details</button>
      {canStart&&onEnter&&<button className="healer-button primary" disabled={busy} onClick={onEnter}>Start session</button>}
      {sessionStatus==="IN_PROGRESS"&&onRecordNotes&&<>
        <button className="healer-button secondary" disabled={busy} onClick={onRecordNotes}>Record notes</button>
        <button className="healer-button primary" disabled={busy} onClick={onRecordNotes}>Mark completed</button>
      </>}
      {canReportNoShow&&onReportNoShow&&<button className="healer-button secondary" disabled={busy} onClick={onReportNoShow}>Report no-show</button>}
      {canReschedule&&onRequestReschedule&&<button className="healer-button secondary" disabled={busy} onClick={onRequestReschedule}>Request reschedule</button>}
    </div>
    {detailsOpen&&<div className="session-details">
      <span><strong>Customer ID</strong>{item.customerId}</span>
      <span><strong>Case ID</strong>{item.caseEpisodeId||"Not linked"}</span>
      <span><strong>Booking status</strong>{bookingStatus.replaceAll("_"," ")||"Unavailable"}</span>
      <span><strong>Scheduled</strong>{formatDateTimeInIndia(item.scheduledStartAt)}</span>
      <span><strong>Session ends</strong>{formatDateTimeInIndia(item.scheduledEndAt)}</span>
      <span><strong>Special instructions</strong>{item.specialInstructions||"None shared"}</span>
    </div>}
  </article>;
}
