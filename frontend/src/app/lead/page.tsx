"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Activity,
  CalendarDays,
  Check,
  ChevronRight,
  CircleAlert,
  Clock3,
  Heart,
  LogOut,
  Menu,
  RefreshCw,
  Search,
  ShieldCheck,
  Users,
  UserRound,
  X,
} from "lucide-react";
import {
  adminDownload,
  getAuthenticatedRoles,
  healerRequest,
  initializeAuthSession,
  logout,
} from "../../lib/api";
import { todayInIndia } from "../../lib/time";
import { ApprovalsWorkspace } from "../admin/approvals-workspace";
import { AutomationWorkspace } from "../automation-workspace";
import { ReportsWorkspace } from "../reports-workspace";
import { BeforeAfterComparisonWorkspace } from "../before-after-comparison";
import { SessionTimelinePanel } from "../session-timeline";
import styles from "./lead-dashboard.module.css";

type Dashboard = {
  date: string;
  summary: Record<string, number>;
  healers: Array<{
    id: string;
    name: string;
    activeCases: number;
    activeCustomers: number;
    scheduledSessions: number;
    completedSessions: number;
    dailyCapacity: number;
    remainingCapacity: number;
    availabilityStatus: string;
    schedulingConflict: boolean;
  }>;
  sessions: Session[];
  upcomingSessions: Session[];
  unassignedSessions: Array<{
    id: string;
    bookingReference: string;
    customerName: string;
    requestedStartAt: string;
    status: string;
  }>;
  cases: Array<{
    id: string;
    caseRef: string;
    title: string;
    status: string;
    startDate: string;
    customerId: string;
    customerName: string;
    customerPhone: string;
    healerName: string | null;
    plannedSessions: number;
    completedSessions: number;
    progressPercent: number;
    approachingCompletion: boolean;
    lastSessionAt: string | null;
    unassigned: boolean;
    delayed: boolean;
    attentionReason: string;
  }>;
  monthlyTrends: Array<{
    month: string;
    completedSessions: number;
    casesStarted: number;
    casesCompleted: number;
  }>;
};

type Session = {
  id: string;
  healerId: string;
  customerId: string;
  bookingReference: string;
  customerName: string;
  customerPhone: string;
  healerName: string;
  scheduledStartAt: string;
  bookingStatus: string;
  sessionStatus: string;
};

type Workspace =
  | "dashboard"
  | "approvals"
  | "automation"
  | "reports"
  | "timeline"
  | "comparison";

const metrics = [
  { key: "active_customers", label: "Active customers", icon: Users, tone: "blue" },
  { key: "active_cases", label: "Active healing cases", icon: Heart, tone: "green" },
  { key: "assigned_healers", label: "Assigned healers", icon: UserRound, tone: "violet" },
  { key: "scheduled_sessions", label: "Scheduled today", icon: CalendarDays, tone: "gold" },
  { key: "completed_sessions", label: "Completed sessions", icon: Check, tone: "green" },
  { key: "pending_sessions", label: "Pending sessions", icon: Clock3, tone: "blue" },
  { key: "missed_sessions", label: "Missed sessions", icon: CircleAlert, tone: "rose" },
  { key: "rescheduled_sessions", label: "Rescheduled", icon: RefreshCw, tone: "gold" },
  { key: "cases_requiring_attention", label: "Cases needing attention", icon: Activity, tone: "rose" },
];

function formatTime(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    hour: "2-digit",
    minute: "2-digit",
  }).format(new Date(value));
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    day: "numeric",
    month: "short",
  }).format(new Date(`${value}T00:00:00+05:30`));
}

function formatSessionDate(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    day: "numeric",
    month: "short",
  }).format(new Date(value));
}

function displayStatus(value: string) {
  return value.replaceAll("_", " ").toLowerCase().replace(/^\w/, (letter) => letter.toUpperCase());
}

function sessionStatusClass(status: string) {
  const classes: Record<string, string> = {
    COMPLETED: styles.status_completed,
    CONFIRMED: styles.status_confirmed,
    IN_PROGRESS: styles.status_in_progress,
    MISSED: styles.status_missed,
    NO_SHOW: styles.status_no_show,
    PENDING: styles.status_pending,
    RESCHEDULED: styles.status_rescheduled,
    SCHEDULED: styles.status_scheduled,
  };
  return classes[status.toUpperCase()] ?? "";
}

export default function LeadDashboardPage() {
  return <LeadDashboardContent />;
}

function LeadDashboardContent() {
  const router = useRouter();
  const [authorized, setAuthorized] = useState(false);
  const [data, setData] = useState<Dashboard | null>(null);
  const [date, setDate] = useState("");
  const [search, setSearch] = useState("");
  const [error, setError] = useState("");
  const [busyId, setBusyId] = useState("");
  const [healerSelections, setHealerSelections] = useState<Record<string, string>>({});
  const [workspace, setWorkspace] = useState<Workspace>("dashboard");
  const [mobileNavigationOpen, setMobileNavigationOpen] = useState(false);
  const [timelineCaseId, setTimelineCaseId] = useState("");
  const previousBodyOverflow = useRef<string | null>(null);

  useEffect(() => {
    if (!mobileNavigationOpen) {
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
      if (event.key === "Escape") setMobileNavigationOpen(false);
    };
    const closeOnDesktop = () => {
      if (window.innerWidth > 760) setMobileNavigationOpen(false);
    };
    window.addEventListener("keydown", closeOnEscape);
    window.addEventListener("resize", closeOnDesktop);
    return () => {
      window.removeEventListener("keydown", closeOnEscape);
      window.removeEventListener("resize", closeOnDesktop);
    };
  }, [mobileNavigationOpen]);

  const refresh = useCallback(async () => {
    try {
      setError("");
      const query = new URLSearchParams({ date, search });
      setData(await healerRequest<Dashboard>(`/lead/dashboard?${query.toString()}`));
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : "Dashboard could not be loaded.");
    }
  }, [date, search]);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((ok) => {
      if (!active) return;
      if (!ok || !getAuthenticatedRoles().includes("LEAD_PRACTITIONER")) {
        router.replace("/login");
        return;
      }
      setDate(todayInIndia());
      setAuthorized(true);
    });
    return () => {
      active = false;
    };
  }, [router]);

  useEffect(() => {
    if (!authorized || !date) return;
    const timer = window.setTimeout(() => void refresh(), search ? 250 : 0);
    return () => window.clearTimeout(timer);
  }, [authorized, date, refresh, search]);

  const attentionCases = useMemo(
    () => data?.cases.filter((caseItem) => caseItem.unassigned || caseItem.delayed) ?? [],
    [data],
  );
  const completedToday = data?.summary.completed_sessions ?? 0;
  const scheduledToday = data?.summary.scheduled_sessions ?? 0;
  const completionRate = scheduledToday > 0
    ? Math.min(100, Math.round((completedToday / scheduledToday) * 100))
    : 0;

  async function assignCase(caseId: string) {
    const healerId = healerSelections[caseId];
    if (!healerId) {
      setError("Choose a healer before assigning the case.");
      return;
    }
    try {
      setBusyId(caseId);
      setError("");
      await healerRequest(`/lead/cases/${caseId}/healers`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ healerIds: [healerId], reason: "Lead Practitioner assignment" }),
      });
      await refresh();
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : "Case assignment failed.");
    } finally {
      setBusyId("");
    }
  }

  async function reassignSession(session: Session) {
    const healerId = healerSelections[session.id];
    if (!healerId) {
      setError("Choose a healer before reassigning the session.");
      return;
    }
    try {
      setBusyId(session.id);
      setError("");
      await healerRequest(`/lead/sessions/${session.id}/reassign`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          healerId,
          reason: "Lead Practitioner schedule coordination",
        }),
      });
      await refresh();
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : "Session reassignment failed.");
    } finally {
      setBusyId("");
    }
  }

  function setHealerSelection(id: string, healerId: string) {
    setHealerSelections((current) => ({ ...current, [id]: healerId }));
  }

  async function signOut() {
    await logout();
    router.replace("/login");
  }

  function openWorkspace(value: Workspace) {
    setWorkspace(value);
    setMobileNavigationOpen(false);
  }

  function navigateFromMenu(path: string) {
    setMobileNavigationOpen(false);
    router.push(path);
  }

  if (!authorized) {
    return <main className={styles.loading}>Verifying Lead Practitioner access…</main>;
  }

  return (
    <main className={styles.page}>
      <header className={styles.topbar}>
        <div className={styles.brand}>
          <span className={styles.brandMark}><Heart size={20} fill="currentColor" /></span>
          <span className={styles.brandName}>AuraLife<span>CARE OPERATIONS</span></span>
        </div>
        <button type="button" className={styles.mobileMenuToggle} onClick={() => setMobileNavigationOpen((open) => !open)} aria-label={mobileNavigationOpen ? "Close navigation" : "Open navigation"} aria-expanded={mobileNavigationOpen} aria-controls="lead-navigation">{mobileNavigationOpen ? <X size={20}/> : <Menu size={20}/>}</button>
        {mobileNavigationOpen && <button type="button" className={styles.mobileMenuBackdrop} onClick={() => setMobileNavigationOpen(false)} aria-label="Close navigation"/>}
        <nav className={`${styles.topActions} ${mobileNavigationOpen ? styles.mobileNavigationOpen : ""}`} id="lead-navigation" aria-label="Lead Practitioner tools">
          <button type="button" onClick={() => openWorkspace("approvals")}>Approvals</button>
          <button type="button" onClick={() => openWorkspace("automation")}>Checkpoint automation</button>
          <button type="button" onClick={() => openWorkspace("timeline")}>Session timeline</button>
          <button type="button" onClick={() => openWorkspace("comparison")}>Before & after</button>
          <button type="button" onClick={() => openWorkspace("reports")}>Reports</button>
          <button type="button" onClick={() => navigateFromMenu("/lead/clinical")}>Clinical analytics</button>
          <button type="button" onClick={() => navigateFromMenu("/lead/session-reports")}>Session reports</button>
          <button type="button" onClick={() => navigateFromMenu("/feedback")}>Voice feedback</button>
          <button type="button" onClick={() => navigateFromMenu("/lead/history")}>Activity</button>
          <button type="button" className={styles.signOut} onClick={() => void signOut()} aria-label="Sign out">
            <LogOut size={17} /><span>Sign out</span>
          </button>
        </nav>
      </header>

      <div className={styles.content}>
        {workspace === "dashboard" ? (
          <>
            <section className={styles.pageHeading}>
              <div>
                <p className={styles.eyebrow}>LEAD PRACTITIONER · OPERATIONS</p>
                <h1>Good day. Here’s your care overview.</h1>
                <p className={styles.subtitle}>Keep your healing team, customers, and sessions moving forward.</p>
              </div>
              <div className={styles.headingActions}>
                <label className={styles.datePicker}>
                  <CalendarDays size={17} aria-hidden="true" />
                  <span className={styles.visuallyHidden}>Schedule date</span>
                  <input type="date" value={date} onChange={(event) => setDate(event.target.value)} />
                </label>
                <button className={styles.refreshButton} type="button" onClick={() => void refresh()} aria-label="Refresh dashboard">
                  <RefreshCw size={17} />
                </button>
              </div>
            </section>

            <section className={styles.toolbar} aria-label="Dashboard filters and access">
              <label className={styles.searchBox}>
                <Search size={18} aria-hidden="true" />
                <span className={styles.visuallyHidden}>Search customers by name, mobile or customer ID</span>
                <input
                  type="search"
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                  placeholder="Search customer, mobile or customer ID"
                />
                {search && <button type="button" onClick={() => setSearch("")} aria-label="Clear search">Clear</button>}
              </label>
              <div className={styles.secureNote}><ShieldCheck size={16} /> Operational information only</div>
            </section>

            {error && <p className={styles.error} role="alert">{error}</p>}

            {!data ? (
              <section className={styles.loadingCard}>Loading current operational data…</section>
            ) : (
              <>
                <section className={styles.metrics} aria-label="Operational summary">
                  {metrics.map(({ key, label, icon: Icon, tone }) => (
                    <article className={styles.metricCard} key={key}>
                      <span className={`${styles.metricIcon} ${styles[tone]}`}><Icon size={18} /></span>
                      <span className={styles.metricLabel}>{label}</span>
                      <strong>{data.summary[key] ?? 0}</strong>
                    </article>
                  ))}
                </section>

                <section className={styles.overviewGrid}>
                  <article className={styles.progressCard}>
                    <div className={styles.sectionHeading}>
                      <div><p className={styles.eyebrow}>TODAY AT A GLANCE</p><h2>Session progress</h2></div>
                      <span className={styles.dateTag}>{formatDate(date)}</span>
                    </div>
                    <div className={styles.progressSummary}>
                      <div><strong>{completedToday}<span> / {scheduledToday}</span></strong><small>sessions completed</small></div>
                      <div className={styles.rate}>{completionRate}%<small>complete</small></div>
                    </div>
                    <div
                      className={styles.progressTrack}
                      role="progressbar"
                      aria-label="Today's session completion"
                      aria-valuenow={completionRate}
                      aria-valuemin={0}
                      aria-valuemax={100}
                    ><span style={{ width: `${completionRate}%` }} /></div>
                    <div className={styles.progressFoot}>
                      <span><i className={styles.dotGreen} /> Completed</span>
                      <span><i className={styles.dotGray} /> Remaining today</span>
                    </div>
                  </article>

                  <article className={styles.monthlyCard}>
                    <div className={styles.sectionHeading}>
                      <div><p className={styles.eyebrow}>LAST SIX MONTHS</p><h2>Care activity</h2></div>
                      <Activity size={19} className={styles.headingIcon} />
                    </div>
                    <div className={styles.chart} role="img" aria-label="Completed sessions, cases started and completed by month">
                      {data.monthlyTrends.map((month) => {
                        const max = Math.max(1, ...data.monthlyTrends.map((item) =>
                          Math.max(item.completedSessions, item.casesStarted, item.casesCompleted)));
                        return (
                          <div className={styles.chartColumn} key={month.month}>
                            <div className={styles.barStack}>
                              <span
                                className={styles.sessionBar}
                                style={{ height: `${month.completedSessions ? Math.max(3, month.completedSessions / max * 100) : 0}%` }}
                                title={`${month.completedSessions} completed sessions`}
                              />
                              <span
                                className={styles.startedBar}
                                style={{ height: `${month.casesStarted ? Math.max(3, month.casesStarted / max * 100) : 0}%` }}
                                title={`${month.casesStarted} cases started`}
                              />
                              <span
                                className={styles.caseBar}
                                style={{ height: `${month.casesCompleted ? Math.max(3, month.casesCompleted / max * 100) : 0}%` }}
                                title={`${month.casesCompleted} completed cases`}
                              />
                            </div>
                            <small>{new Intl.DateTimeFormat("en-IN", { month: "short", timeZone: "Asia/Kolkata" })
                              .format(new Date(`${month.month}T00:00:00+05:30`))}</small>
                          </div>
                        );
                      })}
                    </div>
                    <div className={styles.chartLegend}>
                      <span><i className={styles.sessionLegend} /> Completed sessions</span>
                      <span><i className={styles.startedLegend} /> Cases started</span>
                      <span><i className={styles.caseLegend} /> Cases completed</span>
                    </div>
                  </article>
                </section>

                <section className={styles.panel}>
                  <div className={styles.sectionHeading}>
                    <div><p className={styles.eyebrow}>TEAM CAPACITY</p><h2>Healing team</h2></div>
                    <span className={styles.countTag}>{data.healers.length} active healers</span>
                  </div>
                  {data.healers.length === 0 ? (
                    <p className={styles.emptyState}>No active healers found.</p>
                  ) : (
                    <div className={styles.tableWrap}>
                      <table>
                        <thead><tr>
                          <th>Practitioner</th><th>Active customers</th><th>Today’s sessions</th>
                          <th>Progress</th><th>Availability</th><th>Schedule check</th>
                        </tr></thead>
                        <tbody>{data.healers.map((healer) => {
                          const progress = healer.scheduledSessions > 0
                            ? Math.min(100, Math.round(healer.completedSessions / healer.scheduledSessions * 100))
                            : 0;
                          return (
                            <tr key={healer.id}>
                              <td><div className={styles.practitioner}>
                                <span className={styles.avatar}>{healer.name.trim().charAt(0).toUpperCase()}</span>
                                <span><strong>{healer.name}</strong><small>{healer.activeCases} active cases</small></span>
                              </div></td>
                              <td>{healer.activeCustomers}</td>
                              <td>{healer.scheduledSessions}</td>
                              <td><div className={styles.teamProgress}>
                                <span>{healer.completedSessions} completed</span>
                                <div className={styles.miniTrack}><span style={{ width: `${progress}%` }} /></div>
                              </div></td>
                              <td><span className={`${styles.statusPill} ${healer.availabilityStatus === "Available" ? styles.available : healer.availabilityStatus === "At capacity" ? styles.atCapacity : healer.availabilityStatus === "Unavailable" ? styles.unavailable : styles.notScheduled}`}>
                                {healer.availabilityStatus}
                              </span><small className={styles.capacityHint}>
                                {healer.dailyCapacity > 0 ? `${healer.remainingCapacity} slots remaining` : "Capacity not set"}
                              </small></td>
                              <td>{healer.schedulingConflict
                                ? <span className={`${styles.statusPill} ${styles.conflict}`}>Conflict detected</span>
                                : <span className={`${styles.statusPill} ${styles.clear}`}>Clear</span>}</td>
                            </tr>
                          );
                        })}</tbody>
                      </table>
                    </div>
                  )}
                </section>

                <section className={styles.contentGrid}>
                  <article className={styles.panel}>
                    <div className={styles.sectionHeading}>
                      <div><p className={styles.eyebrow}>LIVE SCHEDULE</p><h2>Today’s sessions</h2></div>
                      <span className={styles.countTag}>{data.sessions.length} scheduled</span>
                    </div>
                    {data.sessions.length === 0 ? <p className={styles.emptyState}>No sessions scheduled for this date.</p> : (
                      <div className={styles.sessionList}>
                        {data.sessions.map((session) => {
                          const status = session.sessionStatus.toLowerCase();
                          const canReassign = !["completed", "missed", "cancelled", "no_show"].includes(status);
                          return (
                            <article className={styles.sessionRow} key={session.id}>
                              <div className={styles.timeBlock}><strong>{formatTime(session.scheduledStartAt)}</strong><small>{session.bookingReference}</small></div>
                              <div className={styles.sessionDetails}>
                                <strong>{session.customerName}</strong>
                                <small>{session.healerName} · {session.customerPhone || "No phone on file"}</small>
                              </div>
                              <span                               className={`${styles.statusPill} ${sessionStatusClass(session.sessionStatus)}`}>{displayStatus(session.sessionStatus)}</span>
                              {canReassign && (
                                <div className={styles.reassignControl}>
                                  <label className={styles.visuallyHidden} htmlFor={`session-healer-${session.id}`}>Select healer for {session.bookingReference}</label>
                                  <select id={`session-healer-${session.id}`} value={healerSelections[session.id] ?? session.healerId} onChange={(event) => setHealerSelection(session.id, event.target.value)}>
                                    <option value="">Choose healer</option>
                                    {data.healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.name}</option>)}
                                  </select>
                                  <button type="button" disabled={busyId === session.id || !healerSelections[session.id] || healerSelections[session.id] === session.healerId} onClick={() => void reassignSession(session)}>
                                    {busyId === session.id ? "Saving…" : "Reassign"}
                                  </button>
                                </div>
                              )}
                            </article>
                          );
                        })}
                      </div>
                    )}
                  </article>

                  <article className={styles.panel}>
                    <div className={styles.sectionHeading}>
                      <div><p className={styles.eyebrow}>NEXT SEVEN DAYS</p><h2>Upcoming sessions</h2></div>
                      <Clock3 size={19} className={styles.headingIcon} />
                    </div>
                    {data.upcomingSessions.length === 0 ? <p className={styles.emptyState}>No upcoming sessions in this date range.</p> : (
                      <div className={styles.upcomingList}>
                        {data.upcomingSessions.slice(0, 7).map((session) => (
                          <div className={styles.upcomingRow} key={session.id}>
                            <div className={styles.upcomingDate}><strong>{formatSessionDate(session.scheduledStartAt)}</strong><small>{formatTime(session.scheduledStartAt)}</small></div>
                            <div><strong>{session.customerName}</strong><small>{session.healerName}</small></div>
                            <span className={`${styles.statusPill} ${sessionStatusClass(session.sessionStatus)}`}>{displayStatus(session.sessionStatus)}</span>
                          </div>
                        ))}
                        {data.upcomingSessions.length > 7 && <p className={styles.moreSessions}>+ {data.upcomingSessions.length - 7} more sessions this week</p>}
                      </div>
                    )}
                    {data.unassignedSessions.length > 0 && (
                      <div className={styles.unassignedBox}>
                        <strong><CircleAlert size={16} /> Unassigned requests</strong>
                        {data.unassignedSessions.slice(0, 3).map((session) => (
                          <p key={session.id}>{session.customerName}<small>{session.bookingReference} · Request for {formatSessionDate(session.requestedStartAt)}</small></p>
                        ))}
                        {data.unassignedSessions.length > 3 && <small>+{data.unassignedSessions.length - 3} more waiting for assignment</small>}
                      </div>
                    )}
                  </article>
                </section>

                <section className={styles.panel}>
                  <div className={styles.sectionHeading}>
                    <div><p className={styles.eyebrow}>CASE FOLLOW-THROUGH</p><h2>Active healing cases</h2></div>
                    <span className={styles.countTag}>{data.cases.length} cases</span>
                  </div>
                  {data.cases.length === 0 ? <p className={styles.emptyState}>No active cases match your search.</p> : (
                    <div className={styles.tableWrap}>
                      <table className={styles.caseTable}>
                        <thead><tr><th>Customer / case</th><th>Assigned healer</th><th>Started</th><th>Progress</th><th>Last session</th><th>Follow-up</th><th>Assignment</th></tr></thead>
                        <tbody>{data.cases.map((caseItem) => (
                          <tr key={caseItem.id}>
                            <td><div className={styles.caseCustomer}>
                              <strong>{caseItem.customerName}</strong>
                              <a href={`tel:${caseItem.customerPhone}`}>{caseItem.customerPhone || caseItem.customerId}</a>
                              <small>{caseItem.caseRef} · {caseItem.title}</small>
                            </div></td>
                            <td>{caseItem.healerName || <span className={styles.unassignedText}>Unassigned</span>}</td>
                            <td>{formatDate(caseItem.startDate)}</td>
                            <td><div className={styles.caseProgress}>
                              <div className={styles.caseProgressLabel}><strong>{caseItem.completedSessions} / {caseItem.plannedSessions}</strong><span>{caseItem.progressPercent}%</span></div>
                              <div className={styles.miniTrack}><span style={{ width: `${caseItem.progressPercent}%` }} /></div>
                            </div></td>
                            <td>{caseItem.lastSessionAt ? formatSessionDate(caseItem.lastSessionAt) : "No completed session"}</td>
                            <td><div className={styles.followUpBadges}>
                              {caseItem.unassigned && <span className={`${styles.statusPill} ${styles.conflict}`}>Needs healer</span>}
                              {caseItem.delayed && <span className={`${styles.statusPill} ${styles.delayed}`}>Delayed</span>}
                              {caseItem.approachingCompletion && <span className={`${styles.statusPill} ${styles.nearComplete}`}>Near completion</span>}
                              {!caseItem.unassigned && !caseItem.delayed && !caseItem.approachingCompletion && <span className={`${styles.statusPill} ${styles.clear}`}>On track</span>}
                            </div></td>
                            <td><div className={styles.assignmentControl}>
                              <label className={styles.visuallyHidden} htmlFor={`case-healer-${caseItem.id}`}>Select healer for {caseItem.caseRef}</label>
                              <select id={`case-healer-${caseItem.id}`} value={healerSelections[caseItem.id] ?? ""} onChange={(event) => setHealerSelection(caseItem.id, event.target.value)}>
                                <option value="">Choose healer</option>
                                {data.healers.map((healer) => <option key={healer.id} value={healer.id}>{healer.name}</option>)}
                              </select>
                              <button type="button" disabled={busyId === caseItem.id || !healerSelections[caseItem.id]} onClick={() => void assignCase(caseItem.id)}>
                                {busyId === caseItem.id ? "Saving…" : caseItem.healerName ? "Reassign" : "Assign"}
                              </button>
                            </div></td>
                          </tr>
                        ))}</tbody>
                      </table>
                    </div>
                  )}
                </section>

                {attentionCases.length > 0 && (
                  <section className={styles.attentionPanel}>
                    <div className={styles.attentionHeading}>
                      <span className={styles.attentionIcon}><CircleAlert size={20} /></span>
                      <div><p className={styles.eyebrow}>FOLLOW-UP QUEUE</p><h2>Cases requiring attention</h2></div>
                      <span className={styles.attentionCount}>{attentionCases.length}</span>
                    </div>
                    <div className={styles.attentionList}>
                      {attentionCases.slice(0, 5).map((caseItem) => (
                        <div key={caseItem.id}>
                          <strong>{caseItem.customerName}</strong>
                          <span>{caseItem.caseRef} · {caseItem.attentionReason || "Review progress"}</span>
                          <button type="button" onClick={() => document.getElementById(`case-healer-${caseItem.id}`)?.focus()}>
                            Review <ChevronRight size={15} />
                          </button>
                        </div>
                      ))}
                    </div>
                  </section>
                )}

                <section className={styles.reportLinks} aria-label="Operational reports">
                  <button type="button" onClick={() => router.push("/lead/session-reports")}><CalendarDays size={18} /><span><strong>Session reports</strong><small>Healer completion and attendance</small></span><ChevronRight size={17} /></button>
                  <button type="button" onClick={() => router.push("/lead/clinical")}><Activity size={18} /><span><strong>Customer progress</strong><small>Clinical journey and case analysis</small></span><ChevronRight size={17} /></button>
                  <button type="button" onClick={() => setWorkspace("reports")}><Users size={18} /><span><strong>Operational reports</strong><small>Active cases and monthly performance</small></span><ChevronRight size={17} /></button>
                  <button type="button" onClick={() => setWorkspace("automation")}><RefreshCw size={18} /><span><strong>Checkpoint automation</strong><small>Follow-up coordination tools</small></span><ChevronRight size={17} /></button>
                </section>

                <footer className={styles.footer}><ShieldCheck size={15} /> Access limited to authorized operational information.</footer>
              </>
            )}
          </>
        ) : (
          <section className={styles.workspace}>
            <div className={styles.workspaceHeader}>
              <button type="button" className={styles.backButton} onClick={() => setWorkspace("dashboard")}>← Dashboard</button>
              <button type="button" className={styles.backButton} onClick={() => void signOut()}><LogOut size={16} /> Sign out</button>
            </div>
            {workspace === "comparison" ? (
              <BeforeAfterComparisonWorkspace basePath="/lead/comparisons" request={healerRequest} downloadReport={adminDownload} canApproveFinalReport />
            ) : workspace === "reports" ? (
              <ReportsWorkspace basePath="/lead/reports" role="LEAD_PRACTITIONER" />
            ) : workspace === "approvals" ? (
              <ApprovalsWorkspace canConfigurePolicies={false} />
            ) : workspace === "automation" ? (
              <AutomationWorkspace mode="lead" />
            ) : (
              <section className={styles.panel}>
                <div className={styles.sectionHeading}><div><p className={styles.eyebrow}>SESSION HISTORY</p><h2>Session timeline</h2></div></div>
                {data?.cases.length ? (
                  <>
                    <label className={styles.casePicker}>Case / episode
                      <select value={timelineCaseId || data.cases[0].id} onChange={(event) => setTimelineCaseId(event.target.value)}>
                        {data.cases.map((caseItem) => <option key={caseItem.id} value={caseItem.id}>{caseItem.caseRef} · {caseItem.customerName}</option>)}
                      </select>
                    </label>
                    <SessionTimelinePanel caseId={timelineCaseId || data.cases[0].id} request={healerRequest} downloadReport={adminDownload} />
                  </>
                ) : <p className={styles.emptyState}>Select an active case to view its timeline.</p>}
              </section>
            )}
          </section>
        )}
      </div>
    </main>
  );
}
