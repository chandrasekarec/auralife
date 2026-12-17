"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { adminRequest } from "../../lib/api";

type CommunicationDashboard = {
  totalCommunications: number;
  messagesSentToday: number;
  sentMessages: number;
  deliveredMessages: number;
  readMessages: number;
  failedMessages: number;
  pendingMessages: number;
  scheduledMessages: number;
  processingMessages: number;
  retryPendingMessages: number;
  cancelledMessages: number;
  skippedMessages: number;
  expiredMessages: number;
  upcomingAutomatedReminders: number;
  customerResponses: number;
  pendingFollowUps: number;
  deliverySuccessRate: number;
  failedMessageAlerts: number;
  automationIssues: number;
};

type CommunicationHistoryItem = {
  id: string;
  customerId: string | null;
  customerName: string | null;
  appointmentId: string | null;
  bookingReference: string | null;
  caseEpisodeId: string | null;
  sessionId: string | null;
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  category: string | null;
  eventType: string;
  templateCode: string | null;
  subject: string | null;
  content: string | null;
  status: "DRAFT" | "SCHEDULED" | "QUEUED" | "PROCESSING" | "SENT" |
    "DELIVERED" | "READ" | "RETRY_PENDING" | "FAILED" | "CANCELLED" |
    "SKIPPED" | "EXPIRED";
  failureReason: string | null;
  customerResponse: string | null;
  responseReceivedAt: string | null;
  senderOrSource: string | null;
  attempts: number;
  maxAttempts: number;
  providerMessageId: string | null;
  sentAt: string | null;
  createdAt: string;
};

type CommunicationHistoryPage = {
  content: CommunicationHistoryItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type CommunicationTemplate = {
  id: string;
  code: string;
  name: string;
  category: string;
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  language: "EN" | "TA" | "HI";
  subject: string | null;
  body: string;
  providerTemplateName: string | null;
  placeholders: string[];
  version: number;
  active: boolean;
};

type CommunicationRule = {
  id: string;
  code: string;
  name: string;
  eventType: string;
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  templateCode: string;
  enabled: boolean;
  scheduleOffsetMinutes: number | null;
  quietHoursStart: string | null;
  quietHoursEnd: string | null;
  consentRequired: boolean;
  config: Record<string, unknown>;
};

type CommunicationChannelConfig = {
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  enabled: boolean;
  provider: string;
  config: Record<string, unknown>;
  secretConfigured: boolean;
};

type MonitoringDashboard = {
  totalNotifications: number;
  scheduledNotifications: number;
  queuedNotifications: number;
  processingNotifications: number;
  sentNotifications: number;
  deliveredNotifications: number;
  readNotifications: number;
  failedNotifications: number;
  pendingRetries: number;
  cancelledNotifications: number;
  skippedNotifications: number;
  expiredNotifications: number;
  deliverySuccessRate: number;
  deliveryFailureRate: number;
  channelStats: Array<{ channel: string; total: number; sent: number; delivered: number; failed: number; pendingRetries: number; deliverySuccessRate: number }>;
};

type MonitoringHistoryItem = {
  id: string;
  customerId: string | null;
  customerName: string | null;
  appointmentId: string | null;
  bookingReference: string | null;
  caseEpisodeId: string | null;
  sessionId: string | null;
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  category: string | null;
  eventType: string;
  templateCode: string | null;
  subject: string | null;
  recipient: string | null;
  status: CommunicationHistoryItem["status"];
  scheduledAt: string | null;
  sentAt: string | null;
  deliveredAt: string | null;
  readAt: string | null;
  cancelledAt: string | null;
  failureReason: string | null;
  failureCategory: string | null;
  provider: string | null;
  providerMessageId: string | null;
  providerResponseStatus: string | null;
  providerErrorCode: string | null;
  retryStatus: string | null;
  attempts: number;
  maxAttempts: number;
  nextAttemptAt: string | null;
  nextRetryAt: string | null;
  automationRuleId: string | null;
  triggerSource: string | null;
  eligibilityResult: string | null;
  consentResult: string | null;
  createdAt: string;
};

type MonitoringHistoryPage = {
  content: MonitoringHistoryItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

type AutomationExecution = {
  id: string;
  ruleId: string | null;
  ruleName: string | null;
  executionId: string;
  triggerEvent: string;
  customerId: string | null;
  appointmentId: string | null;
  caseEpisodeId: string | null;
  sessionId: string | null;
  startedAt: string;
  completedAt: string | null;
  durationMs: number | null;
  status: string;
  result: string | null;
  errorDetails: string | null;
  eligibilityResult: string | null;
  consentResult: string | null;
  notificationIds: string[];
};

type ProviderHealth = {
  provider: string;
  channel: string;
  checkedAt: string;
  healthStatus: string;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
  successCount: number;
  failureCount: number;
  averageResponseMs: number | null;
};

type WebhookEvent = {
  id: string;
  provider: string;
  eventId: string;
  providerMessageId: string | null;
  eventType: string | null;
  receivedAt: string;
  processingStatus: string;
  processingAttempts: number;
  errorDetails: string | null;
  signatureValid: boolean;
};

type NotificationDetail = MonitoringHistoryItem & {
  templateName: string | null;
  templateVersion: number | null;
  content: string | null;
  providerResponse: string | null;
  providerReceivedAt: string | null;
  deliveryReceipt: Record<string, unknown>;
  updatedAt: string;
  attemptHistory: Array<{ attemptNumber: number; startedAt: string; completedAt: string | null; status: string; providerResponseStatus: string | null; providerErrorCode: string | null; errorMessage: string | null; durationMs: number | null }>;
};

type Tab = "Overview" | "History" | "Monitoring" | "Templates" | "Automation" | "Failed" | "Feedback" | "Channels";

const tabs: Tab[] = ["Overview", "History", "Monitoring", "Templates", "Automation", "Failed", "Feedback", "Channels"];

function displayDate(value: string | null) {
  if (!value) return "—";
  return new Intl.DateTimeFormat("en-IN", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Asia/Kolkata",
  }).format(new Date(value));
}

function statusTone(status: string) {
  if (status === "SENT" || status === "DELIVERED" || status === "READ") return "green";
  if (status === "FAILED") return "rose";
  if (status === "QUEUED" || status === "RETRY_PENDING" || status === "PROCESSING"
    || status === "SCHEDULED") return "amber";
  return "blue";
}

function channelLabel(channel: string) {
  return channel === "IN_APP" ? "In-app" : channel.charAt(0) + channel.slice(1).toLowerCase();
}

function MetricCard({ label, value, detail }: { label: string; value: string | number; detail: string }) {
  return <article className="communication-metric"><span>{label}</span><strong>{value}</strong><small>{detail}</small></article>;
}

export default function CommunicationCentre() {
  const [activeTab, setActiveTab] = useState<Tab>("Overview");
  const [dashboard, setDashboard] = useState<CommunicationDashboard | null>(null);
  const [history, setHistory] = useState<CommunicationHistoryPage | null>(null);
  const [templates, setTemplates] = useState<CommunicationTemplate[]>([]);
  const [rules, setRules] = useState<CommunicationRule[]>([]);
  const [channelConfigs, setChannelConfigs] = useState<CommunicationChannelConfig[]>([]);
  const [monitoringDashboard, setMonitoringDashboard] = useState<MonitoringDashboard | null>(null);
  const [monitoringHistory, setMonitoringHistory] = useState<MonitoringHistoryPage | null>(null);
  const [automationExecutions, setAutomationExecutions] = useState<AutomationExecution[]>([]);
  const [providerHealth, setProviderHealth] = useState<ProviderHealth[]>([]);
  const [webhookEvents, setWebhookEvents] = useState<WebhookEvent[]>([]);
  const [notificationDetail, setNotificationDetail] = useState<NotificationDetail | null>(null);
  const [selectedTemplateId, setSelectedTemplateId] = useState("");
  const [templateDraft, setTemplateDraft] = useState<CommunicationTemplate | null>(null);
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [channel, setChannel] = useState("");
  const [category, setCategory] = useState("");
  const [status, setStatus] = useState("");
  const [search, setSearch] = useState("");
  const [customerId, setCustomerId] = useState("");
  const [caseEpisodeId, setCaseEpisodeId] = useState("");
  const [bookingReference, setBookingReference] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [historyPage, setHistoryPage] = useState(0);
  const [monitoringPage, setMonitoringPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const historyCategory = activeTab === "Feedback" ? "CUSTOMER_FEEDBACK_REQUEST" : category;
  const historyStatus = activeTab === "Failed" ? "FAILED" : status;

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams({ page: String(historyPage), size: "25" });
      if (from) params.set("from", from);
      if (to) params.set("to", to);
      if (channel) params.set("channel", channel);
      if (historyCategory) params.set("category", historyCategory);
      if (historyStatus) params.set("status", historyStatus);
      if (search) params.set("search", search);
      if (customerId) params.set("customerId", customerId);
      if (caseEpisodeId) params.set("caseEpisodeId", caseEpisodeId);
      if (bookingReference) params.set("bookingReference", bookingReference);
      if (sessionId) params.set("sessionId", sessionId);
      const monitoringParams = new URLSearchParams({
        page: String(monitoringPage),
        size: "25",
      });
      if (from) monitoringParams.set("from", from);
      if (to) monitoringParams.set("to", to);
      if (channel) monitoringParams.set("channel", channel);
      if (status) monitoringParams.set("status", status);
      if (category) monitoringParams.set("category", category);
      if (search) monitoringParams.set("search", search);
      if (customerId) monitoringParams.set("customerId", customerId);
      if (caseEpisodeId) monitoringParams.set("caseEpisodeId", caseEpisodeId);
      if (bookingReference) monitoringParams.set("bookingReference", bookingReference);
      if (sessionId) monitoringParams.set("sessionId", sessionId);

      const [
        dashboardResult, historyResult, templatesResult, rulesResult, channelResult,
        monitoringDashboardResult, monitoringHistoryResult, automationResult,
        providerHealthResult, webhookResult,
      ] =
        await Promise.all([
          adminRequest<CommunicationDashboard>(`/admin/communication-centre/dashboard${from || to || channel || status ? `?${new URLSearchParams({
            ...(from ? { from } : {}),
            ...(to ? { to } : {}),
            ...(channel ? { channel } : {}),
            ...(status ? { status } : {}),
          })}` : ""}`),
          adminRequest<CommunicationHistoryPage>(`/admin/communication-centre/history?${params}`),
          adminRequest<CommunicationTemplate[]>("/admin/communication-centre/templates"),
          adminRequest<CommunicationRule[]>("/admin/communication-centre/rules"),
          adminRequest<CommunicationChannelConfig[]>("/admin/communication-centre/channel-config"),
          adminRequest<MonitoringDashboard>(`/admin/communication-centre/monitoring/dashboard${monitoringParams.size ? `?${new URLSearchParams({
            ...(from ? { from } : {}),
            ...(to ? { to } : {}),
            ...(channel ? { channel } : {}),
            ...(status ? { status } : {}),
          })}` : ""}`),
          adminRequest<MonitoringHistoryPage>(`/admin/communication-centre/monitoring/history?${monitoringParams}`),
          adminRequest<{ content: AutomationExecution[] }>("/admin/communication-centre/monitoring/automation-executions?page=0&size=25"),
          adminRequest<ProviderHealth[]>("/admin/communication-centre/monitoring/provider-health"),
          adminRequest<{ content: WebhookEvent[] }>("/admin/communication-centre/monitoring/webhook-events?page=0&size=25"),
        ]);
      setDashboard(dashboardResult);
      setHistory(historyResult);
      setTemplates(templatesResult);
      setRules(rulesResult);
      setChannelConfigs(channelResult);
      setMonitoringDashboard(monitoringDashboardResult);
      setMonitoringHistory(monitoringHistoryResult);
      setAutomationExecutions(automationResult.content);
      setProviderHealth(providerHealthResult);
      setWebhookEvents(webhookResult.content);
      const nextTemplateId = selectedTemplateId || templatesResult[0]?.id || "";
      if (nextTemplateId) {
        setSelectedTemplateId(nextTemplateId);
        setTemplateDraft(templatesResult.find((item) => item.id === nextTemplateId) || null);
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Communication data could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [bookingReference, caseEpisodeId, category, channel, customerId, from,
    historyCategory, historyPage, historyStatus, monitoringPage, search,
    selectedTemplateId, sessionId, status, to]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void load();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [load]);

  const metricCards = useMemo(() => {
    if (!dashboard) return [];
    return [
      ["Total communications", dashboard.totalCommunications, "All recorded communication"],
      ["Sent today", dashboard.messagesSentToday, "Created today"],
      ["Provider accepted", dashboard.sentMessages, "Sent status"],
      ["Delivered", dashboard.deliveredMessages, "Provider confirmed"],
      ["Read", dashboard.readMessages, "Read receipt"],
      ["Failed", dashboard.failedMessages, "Requires review"],
      ["Pending", dashboard.pendingMessages, "Queued or awaiting retry"],
      ["Scheduled", dashboard.scheduledMessages, "Upcoming"],
      ["Retry pending", dashboard.retryPendingMessages, "Controlled retry"],
      ["Cancelled", dashboard.cancelledMessages, "Cancelled records"],
      ["Upcoming reminders", dashboard.upcomingAutomatedReminders, "Within the next 24 hours"],
      ["Automation issues", dashboard.automationIssues, "Open incidents and failed executions"],
      ["Customer responses", dashboard.customerResponses, "Feedback or response received"],
      ["Pending follow-ups", dashboard.pendingFollowUps, "Feedback and follow-up requests"],
    ] as const;
  }, [dashboard]);

  async function saveTemplate() {
    if (!templateDraft) return;
    setError("");
    setNotice("");
    try {
      const placeholders = Array.from(new Set(
        `${templateDraft.subject || ""} ${templateDraft.body}`
          .match(/\{([A-Za-z][A-Za-z0-9]*)\}/g)?.map((value) => value.slice(1, -1)) || [],
      ));
      await adminRequest(`/admin/communication-centre/templates/${templateDraft.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          code: templateDraft.code,
          name: templateDraft.name,
          category: templateDraft.category,
          channel: templateDraft.channel,
          language: templateDraft.language,
          subject: templateDraft.subject,
          body: templateDraft.body,
          providerTemplateName: templateDraft.providerTemplateName,
          placeholders,
        }),
      });
      setNotice("Template saved with a new version.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Template could not be saved.");
    }
  }

  async function updateRule(rule: CommunicationRule, enabled: boolean) {
    try {
      await adminRequest(`/admin/communication-centre/rules/${rule.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          enabled,
          scheduleOffsetMinutes: rule.scheduleOffsetMinutes,
          quietHoursStart: rule.quietHoursStart,
          quietHoursEnd: rule.quietHoursEnd,
          consentRequired: rule.consentRequired,
          config: rule.config,
        }),
      });
      setNotice(enabled ? "Automation rule enabled." : "Automation rule paused.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Automation rule could not be updated.");
    }
  }

  async function updateChannel(config: CommunicationChannelConfig, enabled: boolean) {
    try {
      await adminRequest(`/admin/communication-centre/channel-config/${config.channel}`, {
        method: "PATCH",
        body: JSON.stringify({ enabled, provider: config.provider, config: config.config }),
      });
      setNotice(`${channelLabel(config.channel)} channel updated.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Channel configuration could not be updated.");
    }
  }

  async function retry(id: string) {
    try {
      await adminRequest(`/admin/communication-centre/notifications/${id}/retry`, { method: "POST" });
      setNotice("Failed communication queued for retry.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Retry could not be queued.");
    }
  }

  async function openNotificationDetail(id: string) {
    try {
      setError("");
      const detail = await adminRequest<NotificationDetail>(
        `/admin/communication-centre/monitoring/${id}`,
      );
      setNotificationDetail(detail);
    } catch (caught) {
      setError(caught instanceof Error
        ? caught.message
        : "Notification detail could not be loaded.");
    }
  }

  const historyItems = history?.content || [];

  return <section className="communication-centre">
    <header className="communication-centre-head">
      <div><span>Customer communication</span><h2>Communication Centre</h2><p>Consent-aware messaging, delivery monitoring, templates, automation and feedback in one workspace.</p></div>
      <div className="communication-tabs" role="tablist">
        {tabs.map((tab) => <button key={tab} className={activeTab === tab ? "active" : ""} onClick={() => setActiveTab(tab)}>{tab}</button>)}
      </div>
    </header>

    {(error || notice) && <div className={`communication-notice ${error ? "error" : ""}`}>{error || notice}</div>}

    {(activeTab === "Overview" || activeTab === "History" || activeTab === "Monitoring" || activeTab === "Failed" || activeTab === "Feedback") &&
      <div className="communication-filterbar">
        <label>From<input type="date" value={from} onChange={(event) => setFrom(event.target.value)} /></label>
        <label>To<input type="date" value={to} onChange={(event) => setTo(event.target.value)} /></label>
        <label>Customer ID<input value={customerId} onChange={(event) => setCustomerId(event.target.value)} placeholder="Customer UUID" /></label>
        <label>Case ID<input value={caseEpisodeId} onChange={(event) => setCaseEpisodeId(event.target.value)} placeholder="Case UUID" /></label>
        <label>Booking ID / reference<input value={bookingReference} onChange={(event) => setBookingReference(event.target.value)} placeholder="Booking reference" /></label>
        <label>Session ID<input value={sessionId} onChange={(event) => setSessionId(event.target.value)} placeholder="Session UUID" /></label>
        <label>Channel<select value={channel} onChange={(event) => setChannel(event.target.value)}><option value="">All channels</option><option>EMAIL</option><option>WHATSAPP</option><option>SMS</option><option>IN_APP</option></select></label>
        <label>Notification type<select value={category} onChange={(event) => { setCategory(event.target.value); setHistoryPage(0); setMonitoringPage(0); }} disabled={activeTab === "Feedback"}><option value="">All types</option><option value="BOOKING_CONFIRMATION">Booking confirmation</option><option value="SESSION_REMINDER">Session reminders</option><option value="RESCHEDULING">Rescheduling</option><option value="CANCELLATION">Cancellation</option><option value="PAYMENT_ACKNOWLEDGEMENT">Payment acknowledgement</option><option value="HEALING_SESSION_COMPLETION">Session completion</option><option value="CUSTOMER_FEEDBACK_REQUEST">Feedback request</option><option value="HEALING_PROGRESS_FOLLOW_UP">Progress follow-up</option><option value="HEALING_PACKAGE_ACTIVATION">Package activation</option><option value="NEW_CASE_REGISTRATION">New case</option><option value="HEALER_ASSIGNMENT">Healer assignment</option><option value="PACKAGE_COMPLETION">Package completion</option><option value="MAINTENANCE_SESSION_REMINDER">Maintenance reminder</option><option value="GENERAL_ANNOUNCEMENT">Announcement</option></select></label>
        <label>Status<select value={status} onChange={(event) => setStatus(event.target.value)} disabled={activeTab === "Failed"}><option value="">All statuses</option><option>DRAFT</option><option>SCHEDULED</option><option>QUEUED</option><option>PROCESSING</option><option>SENT</option><option>DELIVERED</option><option>READ</option><option>RETRY_PENDING</option><option>FAILED</option><option>CANCELLED</option><option>SKIPPED</option><option>EXPIRED</option></select></label>
        <label className="communication-search">Search<input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Customer, booking or message" /></label>
      </div>}

    {activeTab === "Overview" && <>
      <div className="communication-metrics">{metricCards.map(([label, value, detail]) => <MetricCard key={label} label={label} value={value} detail={detail} />)}</div>
      <div className="communication-panel"><div className="communication-panel-head"><h3>Recent communication activity</h3><span>{history?.totalElements || 0} records</span></div><HistoryTable items={historyItems.slice(0, 12)} retry={retry} /></div>
    </>}

    {(activeTab === "History" || activeTab === "Failed" || activeTab === "Feedback") &&
      <div className="communication-panel"><div className="communication-panel-head"><h3>{activeTab === "Feedback" ? "Feedback management" : activeTab === "Failed" ? "Failed communications" : "Customer communication history"}</h3><span>{history?.totalElements || 0} records</span></div><HistoryTable items={historyItems} retry={retry} showResponse={activeTab === "Feedback"} /><PageControls page={historyPage} totalPages={history?.totalPages || 0} onChange={setHistoryPage} /></div>}

    {activeTab === "Monitoring" && <>
      {monitoringDashboard && <div className="communication-metrics">
        <MetricCard label="Total notifications" value={monitoringDashboard.totalNotifications} detail="Actual notification records" />
        <MetricCard label="Scheduled" value={monitoringDashboard.scheduledNotifications} detail="Scheduled lifecycle" />
        <MetricCard label="Queued" value={monitoringDashboard.queuedNotifications} detail="Awaiting processing" />
        <MetricCard label="Processing" value={monitoringDashboard.processingNotifications} detail="Active attempts" />
        <MetricCard label="Provider accepted" value={monitoringDashboard.sentNotifications} detail="Sent status" />
        <MetricCard label="Delivered" value={monitoringDashboard.deliveredNotifications} detail="Provider confirmed" />
        <MetricCard label="Read" value={monitoringDashboard.readNotifications} detail="Read receipt" />
        <MetricCard label="Failed" value={monitoringDashboard.failedNotifications} detail="Terminal failures" />
        <MetricCard label="Pending retries" value={monitoringDashboard.pendingRetries} detail="Controlled retry backlog" />
        <MetricCard label="Success rate" value={`${monitoringDashboard.deliverySuccessRate}%`} detail="Delivered / (delivered + failed)" />
        <MetricCard label="Failure rate" value={`${monitoringDashboard.deliveryFailureRate}%`} detail="Failed / (delivered + failed)" />
      </div>}
      <div className="communication-panel"><div className="communication-panel-head"><h3>Notification logs</h3><span>{monitoringHistory?.totalElements || 0} records</span></div><MonitoringHistoryTable items={monitoringHistory?.content || []} openDetail={openNotificationDetail} retry={retry} /><PageControls page={monitoringPage} totalPages={monitoringHistory?.totalPages || 0} onChange={setMonitoringPage} /></div>
      <div className="communication-panel"><div className="communication-panel-head"><h3>Automation executions</h3><span>{automationExecutions.length} recent executions</span></div><AutomationExecutionTable items={automationExecutions} /></div>
      <div className="communication-panel"><div className="communication-panel-head"><h3>Provider health</h3><span>Latest actual health snapshots</span></div><ProviderHealthGrid items={providerHealth} /></div>
      <div className="communication-panel"><div className="communication-panel-head"><h3>Webhook events</h3><span>{webhookEvents.length} recent events</span></div><WebhookTable items={webhookEvents} /></div>
      {notificationDetail && <NotificationDetailPanel detail={notificationDetail} close={() => setNotificationDetail(null)} />}
    </>}

    {activeTab === "Templates" && <div className="communication-template-layout">
      <div className="communication-panel"><div className="communication-panel-head"><h3>Approved templates</h3><span>{templates.length} templates</span></div><div className="communication-template-list">{templates.map((item) => <button key={item.id} className={selectedTemplateId === item.id ? "active" : ""} onClick={() => { setSelectedTemplateId(item.id); setTemplateDraft(item); }}><strong>{item.name}</strong><small>{item.channel} · {item.language} · v{item.version}</small></button>)}</div></div>
      {templateDraft && <div className="communication-panel communication-template-editor"><div className="communication-panel-head"><h3>Edit template</h3><span>{templateDraft.code}</span></div><label>Name<input value={templateDraft.name} onChange={(event) => setTemplateDraft({ ...templateDraft, name: event.target.value })} /></label><label>Subject<input value={templateDraft.subject || ""} onChange={(event) => setTemplateDraft({ ...templateDraft, subject: event.target.value })} /></label><label>Message<textarea value={templateDraft.body} onChange={(event) => setTemplateDraft({ ...templateDraft, body: event.target.value })} /></label><label>Provider template name<input value={templateDraft.providerTemplateName || ""} onChange={(event) => setTemplateDraft({ ...templateDraft, providerTemplateName: event.target.value })} /></label><div className="communication-editor-note">Supported placeholders: {templateDraft.placeholders.join(", ") || "none"}</div><button className="admin-button primary" onClick={() => void saveTemplate()} disabled={loading}>Save new version</button></div>}
    </div>}

    {activeTab === "Automation" && <div className="communication-panel"><div className="communication-panel-head"><h3>Automation rules</h3><span>{rules.length} rules</span></div><div className="communication-rule-grid">{rules.map((rule) => <article key={rule.id}><div><strong>{rule.name}</strong><small>{rule.eventType.replaceAll("_", " ")} · {channelLabel(rule.channel)}</small></div><span className={`admin-pill ${rule.enabled ? "green" : "amber"}`}>{rule.enabled ? "Enabled" : "Paused"}</span><p>Template: {rule.templateCode}<br />Consent required: {rule.consentRequired ? "Yes" : "No"}<br />Schedule offset: {rule.scheduleOffsetMinutes ?? "Immediate"} minutes</p><button className="admin-button tiny secondary" onClick={() => void updateRule(rule, !rule.enabled)}>{rule.enabled ? "Pause" : "Enable"}</button></article>)}</div></div>}

    {activeTab === "Channels" && <div className="communication-panel"><div className="communication-panel-head"><h3>Channel configuration</h3><span>Credentials remain server-side</span></div><div className="communication-channel-grid">{channelConfigs.map((config) => <article key={config.channel}><div><strong>{channelLabel(config.channel)}</strong><small>Provider: {config.provider}</small></div><span className={`admin-pill ${config.enabled ? "green" : "rose"}`}>{config.enabled ? "Enabled" : "Disabled"}</span><p>Secrets configured: {config.secretConfigured ? "Yes" : "No"}</p><button className="admin-button tiny secondary" onClick={() => void updateChannel(config, !config.enabled)}>{config.enabled ? "Disable" : "Enable"}</button></article>)}</div></div>}

    {loading && <p className="communication-loading">Loading communication records…</p>}
  </section>;
}

function HistoryTable({ items, retry, showResponse = false }: {
  items: CommunicationHistoryItem[];
  retry: (id: string) => void;
  showResponse?: boolean;
}) {
  return <div className="admin-table-wrap"><table className="admin-table">
    <thead><tr><th>CUSTOMER</th><th>CHANNEL</th><th>CATEGORY</th><th>RELATED RECORD</th><th>STATUS</th><th>DELIVERY</th>{showResponse && <th>RESPONSE</th>}<th>ACTIONS</th></tr></thead>
    <tbody>{items.map((item) => <tr key={item.id}>
      <td><strong>{item.customerName || "—"}</strong><small>{item.senderOrSource || "Automation"} · {displayDate(item.createdAt)}</small></td>
      <td><strong>{channelLabel(item.channel)}</strong><small>{item.templateCode || item.eventType.replaceAll("_", " ")}</small></td>
      <td>{item.category || item.eventType.replaceAll("_", " ")}</td>
      <td>{item.bookingReference || item.sessionId || item.caseEpisodeId || "—"}</td>
      <td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span><small>{item.failureReason || (item.sentAt ? `Sent ${displayDate(item.sentAt)}` : "")}</small></td>
      <td>{item.attempts}/{item.maxAttempts}<small>{item.providerMessageId || "No provider reference"}</small></td>
      {showResponse && <td>{item.customerResponse || "Pending"}<small>{item.responseReceivedAt ? displayDate(item.responseReceivedAt) : ""}</small></td>}
      <td>{(item.status === "FAILED" || item.status === "RETRY_PENDING") && <button className="admin-button tiny secondary" onClick={() => retry(item.id)}>Retry</button>}</td>
    </tr>)}{items.length === 0 && <tr><td colSpan={showResponse ? 8 : 7}>No communications match these filters.</td></tr>}</tbody>
  </table></div>;
}

function PageControls({ page, totalPages, onChange }: {
  page: number;
  totalPages: number;
  onChange: (page: number) => void;
}) {
  if (totalPages < 2) return null;
  return <div className="communication-pagination">
    <button className="admin-button tiny secondary" disabled={page === 0}
      onClick={() => onChange(page - 1)}>Previous</button>
    <span>Page {page + 1} of {totalPages}</span>
    <button className="admin-button tiny secondary" disabled={page + 1 >= totalPages}
      onClick={() => onChange(page + 1)}>Next</button>
  </div>;
}

function MonitoringHistoryTable({ items, openDetail, retry }: {
  items: MonitoringHistoryItem[];
  openDetail: (id: string) => void;
  retry: (id: string) => void;
}) {
  return <div className="admin-table-wrap"><table className="admin-table">
    <thead><tr><th>NOTIFICATION</th><th>CUSTOMER</th><th>CHANNEL</th><th>STATUS</th><th>PROVIDER</th><th>ATTEMPTS</th><th>ACTIONS</th></tr></thead>
    <tbody>{items.map((item) => <tr key={item.id}>
      <td><strong>{item.id.slice(0, 8)}</strong><small>{item.eventType.replaceAll("_", " ")} · {displayDate(item.createdAt)}</small></td>
      <td><strong>{item.customerName || "—"}</strong><small>{item.bookingReference || item.sessionId || item.caseEpisodeId || "—"}</small></td>
      <td><strong>{channelLabel(item.channel)}</strong><small>{item.templateCode || item.category || "—"}</small></td>
      <td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span><small>{item.failureReason || item.retryStatus || ""}</small></td>
      <td><strong>{item.provider || "—"}</strong><small>{item.providerMessageId || "No provider reference"}</small></td>
      <td>{item.attempts}/{item.maxAttempts}<small>{item.providerErrorCode || item.providerResponseStatus || "—"}</small></td>
      <td><button className="admin-button tiny secondary" onClick={() => openDetail(item.id)}>Detail</button>{(item.status === "FAILED" || item.status === "RETRY_PENDING") && <button className="admin-button tiny secondary" onClick={() => retry(item.id)}>Retry</button>}</td>
    </tr>)}{items.length === 0 && <tr><td colSpan={7}>No notifications match these filters.</td></tr>}</tbody>
  </table></div>;
}

function AutomationExecutionTable({ items }: { items: AutomationExecution[] }) {
  return <div className="admin-table-wrap"><table className="admin-table">
    <thead><tr><th>RULE</th><th>TRIGGER</th><th>STATUS</th><th>DURATION</th><th>NOTIFICATIONS</th><th>ERROR</th></tr></thead>
    <tbody>{items.map((item) => <tr key={item.id}>
      <td><strong>{item.ruleName || "Unassigned rule"}</strong><small>{item.executionId.slice(0, 8)}</small></td>
      <td>{item.triggerEvent.replaceAll("_", " ")}<small>{displayDate(item.startedAt)}</small></td>
      <td><span className={`admin-pill ${item.status === "COMPLETED" ? "green" : item.status === "FAILED" ? "rose" : "amber"}`}>{item.status}</span><small>{item.result || ""}</small></td>
      <td>{item.durationMs == null ? "—" : `${item.durationMs} ms`}</td>
      <td>{item.notificationIds.length}<small>{item.notificationIds.slice(0, 2).join(", ") || "None"}</small></td>
      <td>{item.errorDetails || "—"}</td>
    </tr>)}</tbody>
  </table></div>;
}

function ProviderHealthGrid({ items }: { items: ProviderHealth[] }) {
  return <div className="communication-channel-grid">{items.map((item) => <article key={`${item.provider}-${item.channel}`}>
    <div><strong>{item.provider}</strong><small>{channelLabel(item.channel)}</small></div>
    <span className={`admin-pill ${item.healthStatus === "HEALTHY" ? "green" : item.healthStatus === "AUTHENTICATION_ERROR" || item.healthStatus === "UNAVAILABLE" ? "rose" : "amber"}`}>{item.healthStatus}</span>
    <p>Success: {item.successCount}<br />Failures: {item.failureCount}<br />Average response: {item.averageResponseMs == null ? "—" : `${item.averageResponseMs} ms`}<br />Checked: {displayDate(item.checkedAt)}</p>
  </article>)}</div>;
}

function WebhookTable({ items }: { items: WebhookEvent[] }) {
  return <div className="admin-table-wrap"><table className="admin-table">
    <thead><tr><th>PROVIDER</th><th>EVENT</th><th>MESSAGE</th><th>STATUS</th><th>SIGNATURE</th><th>RECEIVED</th></tr></thead>
    <tbody>{items.map((item) => <tr key={item.id}>
      <td><strong>{item.provider}</strong><small>{item.eventId.slice(0, 16)}</small></td>
      <td>{item.eventType || "—"}</td>
      <td>{item.providerMessageId || "—"}</td>
      <td><span className={`admin-pill ${item.processingStatus === "PROCESSED" ? "green" : item.processingStatus === "FAILED" ? "rose" : "amber"}`}>{item.processingStatus}</span><small>{item.errorDetails || ""}</small></td>
      <td>{item.signatureValid ? "Valid" : "Invalid"}</td>
      <td>{displayDate(item.receivedAt)}</td>
    </tr>)}</tbody>
  </table></div>;
}

function NotificationDetailPanel({ detail, close }: {
  detail: NotificationDetail;
  close: () => void;
}) {
  return <div className="communication-panel"><div className="communication-panel-head"><h3>Notification detail</h3><button className="admin-button tiny secondary" onClick={close}>Close</button></div>
    <div className="communication-rule-grid">
      <article><strong>Notification</strong><p>ID: {detail.id}<br />Channel: {channelLabel(detail.channel)}<br />Status: {detail.status}<br />Recipient: {detail.recipient || "—"}<br />Template: {detail.templateName || detail.templateCode || "—"}</p></article>
      <article><strong>Delivery</strong><p>Provider: {detail.provider || "—"}<br />Provider message: {detail.providerMessageId || "—"}<br />Response: {detail.providerResponseStatus || "—"}<br />Error: {detail.providerErrorCode || detail.failureReason || "—"}<br />Sent: {displayDate(detail.sentAt)}<br />Delivered: {displayDate(detail.deliveredAt)}<br />Read: {displayDate(detail.readAt)}</p></article>
      <article><strong>Automation</strong><p>Rule: {detail.automationRuleId || "—"}<br />Source: {detail.triggerSource || "—"}<br />Eligibility: {detail.eligibilityResult || "—"}<br />Consent: {detail.consentResult || "—"}<br />Attempts: {detail.attempts}/{detail.maxAttempts}<br />Next retry: {displayDate(detail.nextRetryAt)}</p></article>
    </div>
    <div className="communication-panel-head"><h3>Attempt history</h3><span>{detail.attemptHistory.length} attempts</span></div>
    <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>ATTEMPT</th><th>STATUS</th><th>PROVIDER</th><th>ERROR</th><th>DURATION</th></tr></thead><tbody>{detail.attemptHistory.map((attempt) => <tr key={attempt.attemptNumber}><td>{attempt.attemptNumber}</td><td>{attempt.status}</td><td>{attempt.providerResponseStatus || "—"}</td><td>{attempt.providerErrorCode || attempt.errorMessage || "—"}</td><td>{attempt.durationMs == null ? "—" : `${attempt.durationMs} ms`}</td></tr>)}</tbody></table></div>
  </div>;
}
