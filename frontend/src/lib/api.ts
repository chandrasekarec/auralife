import { clearDraftCacheForUser } from "./draft-cache";

const DEFAULT_API_BASE_URL = process.env.NODE_ENV === "production"
  ? "https://auralife-eyo6.onrender.com/api/v1"
  : "/api/v1";
const API_BASE_URL = (process.env.NEXT_PUBLIC_API_BASE_URL ?? DEFAULT_API_BASE_URL).replace(/\/+$/, "");
const API_HOST = new URL(API_BASE_URL, "http://localhost").hostname;
export const localVoiceAiEnabled = process.env.NEXT_PUBLIC_LOCAL_VOICE_AI_ENABLED === "true"
  && ["localhost", "127.0.0.1", "::1"].includes(API_HOST);
const REQUEST_TIMEOUT_MS = 30_000;
const MAX_GET_ATTEMPTS = 2;
const ACCESS_TOKEN_REFRESH_BUFFER_MS = 60_000;
const ACCESS_TOKEN_REFRESH_RETRY_MS = 30_000;
const pendingGetRequests = new Map<string, Promise<unknown>>();

export type ApiProgram = {
  slug: string;
  locale: string;
  title: string;
  description: string;
  sessionCount: number | null;
  sessionDurationMinutes: number | null;
  sessionTypes: string[];
};

export type ApiCondition = {
  slug: string;
  category: string;
  name: string;
  description: string;
  sortOrder: number;
  programSlug: string | null;
};

export type ApiChakra = {
  id: string;
  slug: string;
  color: string;
  sortOrder: number;
  name: string;
  location: string | null;
  description: string;
};

export type ApiFaq = {
  id: string;
  pageKey: string;
  question: string;
  answer: string;
  sortOrder: number;
};

export type ApiTestimonial = {
  id: string;
  locale: string;
  displayName: string | null;
  content: string;
  rating: number | null;
  publishedAt: string;
};

export type ApiHealer = {
  displayName: string;
  biography: string | null;
};

export type ApiPage<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type AdminDashboard = {
  customers: number;
  pendingAppointments: number;
  confirmedAppointments: number;
  completedSessions: number;
  openContactMessages: number;
  totalCases: number;
  activeCases: number;
  completedCases: number;
  totalBookings: number;
  upcomingSessions: number;
  revenueCollected: number;
  pendingPayments: number;
};

export type AdminAnalytics = {
  revenue: {
    today: number;
    thisWeek: number;
    thisMonth: number;
    activePackages: number;
    maintenancePlans: number;
    pendingBalance: number;
  };
  journey: {
    trialAttendees: number;
    activePackageConversions: number;
    maintenanceTransitions: number;
    newCaseEpisodes: number;
  };
  healerWorkload: Array<{
    healerName: string;
    completedSessions: number;
    lifetimeSessions: number;
  }>;
  clinicalOutcomes: {
    averageReliefPercent: number;
    feedbackCount: number;
    checkpointTargetPercent: number;
  };
};

export type AdminAppointment = {
  id: string;
  bookingReference: string;
  status: string;
  requestSource: string;
  customerName: string;
  customerPhone: string;
  customerEmail: string | null;
  programSlug: string;
  sessionType: string;
  requestedStartAt: string;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  timezone: "Asia/Kolkata";
  healerId: string | null;
  bookingType: "FREE_SAMPLE" | "PAID" | "THURSDAY_CAMP" | "FREE_TRIAL";
  campDate: string | null;
  customerId?: string;
  caseEpisodeId?: string | null;
  caseRef?: string | null;
  caseName?: string | null;
  durationMinutes?: number | null;
  preferredLanguage?: string | null;
  specialInstructions?: string | null;
  supportingDocumentNames?: string[];
};

export type AdminHealer = {
  id: string;
  displayName: string;
  timezone: "Asia/Kolkata";
  profilePhotoUrl: string | null;
  professionalDesignation: string | null;
  approvedQualifications: string[];
  qualificationsVerified: boolean;
  languagesSupported: string[];
  sessionFormat: string;
  active: boolean;
};
export type AdminBookingSettings = {
  healerId: string;
  monthlyBookingFrequency: number;
};
export type AdminHealingPlan = {
  id: string;
  customerId: string;
  customerName: string;
  healerId: string;
  healerName: string;
  programId: string;
  programSlug: string;
  monthlyFrequency: number;
  sessionType: "ONLINE" | "DISTANCE" | "IN_PERSON";
  status: "PENDING_PAYMENT" | "ACTIVE" | "PAUSED" | "CANCELLED";
  startsOn: string;
  endsOn: string | null;
  paymentVerifiedAt: string | null;
  caseEpisodeId: string | null;
  lifecycleStage: string;
  activeSessionCount: number;
  maintenancePlan: "PLAN_A" | "PLAN_B" | "PLAN_C" | null;
  packageTotal: number | null;
  totalPaid: number | null;
  outstandingBalance: number | null;
  createdAt: string;
  updatedAt: string;
};
export type AdminHealingPlanSession = {
  id: string;
  planId: string;
  appointmentId: string | null;
  periodMonth: string;
  slotIndex: number;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  status: "PENDING" | "SCHEDULED" | "COMPLETED" | "CANCELLED" | "RESCHEDULED";
  createdAt: string;
  updatedAt: string;
};
export type AdminHealingPlanPayment = {
  id: string;
  planId: string;
  amount: number;
  currency: string;
  paymentMethod: "CASH" | "BANK_TRANSFER" | "MANUAL" | "OTHER";
  status: "PENDING" | "PAID" | "FAILED" | "REFUNDED" | "CANCELLED";
  paymentReference: string;
  paidAt: string | null;
  createdAt: string;
};
export type AdminDailyAvailability = {
  healerId: string;
  availableDate: string;
  dailyCapacity: number;
  remainingCapacity: number;
  timeSlots: string[];
  active: boolean;
};
export type AdminCalendarEvent = {
  id: string;
  bookingReference: string;
  bookingStatus: string;
  sessionStatus: string | null;
  bookingType: "FREE_SAMPLE" | "PAID" | "THURSDAY_CAMP";
  sessionType: "ONLINE" | "DISTANCE" | "IN_PERSON";
  customerName: string;
  customerId: string;
  caseId: string | null;
  caseReference: string | null;
  caseName: string | null;
  programName: string;
  requestedStartAt: string;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  durationMinutes: number | null;
  healerId: string | null;
  healerName: string | null;
  paymentStatus: string | null;
  packageStatus: string | null;
};
export type AdminCalendarBlock = {
  id: string;
  healerId: string;
  healerName: string;
  startsAt: string;
  endsAt: string;
  reason: string | null;
};
export type AdminCalendarResponse = {
  events: AdminCalendarEvent[];
  stats: {
    todaySessions: number;
    upcomingSessions: number;
    pendingConfirmations: number;
    freeTrialSessions: number;
    completedSessions: number;
    cancelledOrNoShowSessions: number;
  };
  healerWorkload: Array<{ healerId: string; healerName: string; sessions: number }>;
  blocks: AdminCalendarBlock[];
  weeklyAvailability: Array<{
    healerId: string;
    healerName: string;
    weekday: number;
    startTime: string;
    endTime: string;
    effectiveFrom: string | null;
    effectiveTo: string | null;
  }>;
  holidays: Array<{
    date: string;
    reason: string | null;
    id: string;
    name: string;
    type: string;
    scope: "PRACTICE" | "SELECTED_HEALERS";
    endDate: string | null;
    startTime: string | null;
    endTime: string | null;
    healerId: string | null;
    healerName: string | null;
  }>;
};
export type AdminCustomer = { id: string; fullName: string; phoneE164: string; email: string | null; createdAt: string; appointmentCount: number };
export type CustomerCase = {
  id: string; caseRef: string; title?: string | null; status: string; primaryAilment: string | null;
  complexityTag: string; startDate: string; completionDate: string | null;
  healerName: string | null; createdAt: string; updatedAt: string;
  sessionEntitlement?: number | null; completedSessions?: number | null;
  remainingSessions?: number | null; maintenancePackageType?: string | null;
  maintenanceEntitlement?: number | null; maintenanceUsed?: number | null;
  maintenanceRemaining?: number | null;
};
export type CustomerDocument = {
  id: string;
  caseEpisodeId: string | null;
  caseRef: string | null;
  therapySessionId: string | null;
  title: string;
  category: string;
  description: string | null;
  documentDate: string | null;
  caseName: string | null;
  fileName: string;
  contentType: string;
  fileSize: number;
  sharedWithCustomer: boolean;
  versionGroupId: string;
  versionNumber: number;
  uploadedBy: string | null;
  uploadedByEmail: string | null;
  createdAt: string;
  updatedAt: string;
};
export type CustomerHealerAssignment = {
  id: string;
  customerId: string;
  caseEpisodeId: string;
  caseRef: string;
  healerId: string;
  healerName: string;
  profilePhotoUrl: string | null;
  professionalDesignation: string | null;
  approvedQualifications: string[];
  qualificationsVerified: boolean;
  languagesSupported: string[];
  sessionFormat: string;
  healerActive: boolean;
  contactEmail: string | null;
  assignedAt: string;
  unassignedAt: string | null;
  startDate: string | null;
  endDate: string | null;
  status: "PENDING" | "ACTIVE" | "ON_HOLD" | "REASSIGNMENT_REQUESTED"
    | "COMPLETED" | "REASSIGNED" | "CANCELLED" | "REMOVED";
  assignmentType: "PRIMARY" | "SUPPORTING";
  assignmentNotes: string | null;
  reason: string | null;
  assignedBy: string | null;
  assignedByName: string | null;
  reassignedFromAssignmentId: string | null;
  previousHealerName: string | null;
  statusHistory: Array<{
    fromStatus: string | null;
    toStatus: string;
    changedBy: string | null;
    changedByName: string | null;
    changedAt: string;
    reason: string;
  }>;
  assignedSessionFormat: string;
  availabilitySummary: string | null;
};

export type CustomerProfileDetail = {
  profile: {
    id: string; fullName: string; phoneE164: string; email: string | null;
    addressLine: string | null; city: string | null; country: string | null;
    postalCode: string | null; state: string | null; area: string | null;
    preferredName: string | null; dateOfBirth: string | null; age: number | null;
    gender: string | null; profilePhotoUrl: string | null;
    alternateMobileE164: string | null; whatsappE164: string | null;
    preferredContactMethod: string | null; preferredLanguage: string | null;
    preferredSessionFormat: string | null; preferredCommunicationTime: string | null;
    preferredCommunicationChannel: string | null; communicationInstructions: string | null;
    emergencyContactName: string | null; emergencyRelationship: string | null;
    emergencyMobileE164: string | null; emergencyAlternateMobileE164: string | null;
    registrationSource: string | null; customerStatus: string | null;
    verificationStatus: string | null; createdBy: string | null;
    verifiedAt: string | null; accountStatus: string | null; lastLoginAt: string | null;
    createdAt: string; updatedAt: string;
  };
  cases: CustomerCase[];
  bookings: Array<Record<string, unknown>>;
  sessions: Array<Record<string, unknown>>;
  healers: CustomerHealerAssignment[];
  payments: Array<Record<string, unknown>>;
  notes: Array<Record<string, unknown>>;
  documents: CustomerDocument[];
  consents: Array<Record<string, unknown>>;
  profileAudit: Array<Record<string, unknown>>;
};
export type CustomerPortalOverview = {
  profile: {
    customer_id: string;
    full_name: string;
    phone_e164: string;
    email: string | null;
    date_of_birth: string | null;
    preferred_language: string | null;
    address_line: string | null;
    area: string | null;
    city: string | null;
    state: string | null;
    postal_code: string | null;
    country: string | null;
  };
  dashboard: {
    active_cases: number;
    completed_sessions: number;
    latest_session_at: string | null;
    outstanding_balance: number;
    pending_feedback: number;
  };
  cases: Array<Record<string, unknown>>;
  bookings: Array<Record<string, unknown>>;
  rescheduleRequests: Array<Record<string, unknown>>;
  sessions: Array<Record<string, unknown>>;
  healers: Array<Record<string, unknown>>;
  documents: Array<Record<string, unknown>>;
  invoices: Array<Record<string, unknown>>;
  payments: Array<Record<string, unknown>>;
  refunds: Array<Record<string, unknown>>;
  billingSummary: Record<string, unknown>;
  caseBilling: Array<Record<string, unknown>>;
  notifications: Array<Record<string, unknown>>;
  feedback: Array<Record<string, unknown>>;
  supportRequests: Array<Record<string, unknown>>;
  profileChangeRequests: Array<Record<string, unknown>>;
};
export type AdminSession = { id: string; appointmentId: string; status: string; actualStartAt: string | null; actualEndAt: string | null; durationMinutes: number | null; customerName: string; programSlug: string };
export type AdminContactMessage = { id: string; senderName: string; senderEmail: string | null; message: string; status: string; createdAt: string };
export type AdminProgram = {
  id: string;
  slug: string;
  priceAmount: number | null;
  currency: string | null;
  sessionCount: number | null;
  sessionDurationMinutes: number | null;
  sessionTypes: string[];
  active: boolean;
  published: boolean;
  translations: Record<string, { title: string; description: string; intendedAudience: string | null; objectives: string[]; sessionProcess: string[] }>;
};
export type AdminFaq = { id: string; pageKey: string; locale: string; question: string; answer: string; sortOrder: number; active: boolean; published: boolean };
export type AdminCondition = { id: string; slug: string; category: string; name: string; description: string; sortOrder: number; published: boolean };
export type AdminChakra = { id: string; slug: string; color: string; sortOrder: number; name: string; location: string | null; description: string; active: boolean };
export type AdminTestimonial = { id: string; locale: string; displayName: string | null; content: string; rating: number | null; approved: boolean; published: boolean; submittedAt: string };
export type AdminUser = { id: string; email: string; status: string; createdAt: string; roles: string[] };
export type TranslationResource = {
  translationKey: string;
  englishSource: string;
  translations: Record<string, string>;
  moduleName: string;
  translationStatus: string;
  verificationStatus: string;
  reviewerId: string | null;
  reviewerName: string | null;
  correctionComment: string | null;
  lastUpdatedAt: string;
};
export type TranslationDashboard = {
  totalKeys: number;
  verifiedTranslations: number;
  pendingTranslations: number;
  rejectedTranslations: number;
  missingTranslations: number;
  languageCoverage: Record<string, number>;
  qualityIssues: string[];
  modules: Array<{
    moduleName: string;
    totalKeys: number;
    verifiedKeys: number;
    pendingKeys: number;
    rejectedKeys: number;
    coverage: number;
  }>;
};
export type TranslationGlossaryTerm = {
  termKey: string;
  englishTerm: string;
  tamilTerm: string | null;
  hindiTerm: string | null;
  tanglishTerm: string | null;
};
export type TranslationLanguage = {
  locale: string;
  displayName: string;
  enabled: boolean;
  isDefault: boolean;
};
export type AdminNotification = {
  id: string;
  appointmentId: string | null;
  bookingReference: string | null;
  channel: "EMAIL" | "WHATSAPP" | "SMS" | "IN_APP";
  eventType: string;
  recipient: string;
  subject: string | null;
  status: "QUEUED" | "SENT" | "FAILED" | "SKIPPED";
  providerMessageId: string | null;
  attempts: number;
  maxAttempts: number;
  nextAttemptAt: string;
  lastError: string | null;
  sentAt: string | null;
  createdAt: string;
};

export type BookingRequest = {
  fullName: string;
  phoneE164: string;
  email?: string;
  city?: string;
  country?: string;
  programSlug: string;
  requestedStartAt: string;
  timezone: "Asia/Kolkata";
  sessionType: "ONLINE" | "DISTANCE" | "IN_PERSON";
  privacyConsentAccepted: true;
  wellnessDisclaimerAccepted: true;
  emailNotificationsConsentAccepted: boolean;
  whatsappNotificationsConsentAccepted: boolean;
  healerId?: string;
  healingPurpose?: string;
  preferredTimeSlot?: string;
  clientPhotoUrl?: string;
  wellnessCategoryId?: string;
  wellnessSubcategoryId?: string;
  wellnessProgramId?: string;
};

export type BookingResponse = {
  appointmentId: string;
  bookingReference: string;
  status: string;
  message: string;
  programSlug: string;
  requestedStartAt: string;
  bookingType?: "FREE_SAMPLE" | "PAID" | "THURSDAY_CAMP";
};

export type CampDateAvailability = {
  date: string;
  remainingCapacity: number;
};

export type HealingCampSettings = {
  enabled: boolean;
  bookingAvailable: boolean;
  startTime: string;
  endTime: string;
  timings: string;
  address: string;
  mapsDestinationUrl: string;
  latitude: number;
  longitude: number;
  maxParticipants: number;
  upcomingDates: CampDateAvailability[];
};

export type CampBookingRequest = {
  fullName: string;
  phoneE164: string;
  email?: string;
  city?: string;
  country?: string;
  campDate: string;
  privacyConsentAccepted: true;
  wellnessDisclaimerAccepted: true;
  emailNotificationsConsentAccepted: boolean;
  whatsappNotificationsConsentAccepted: boolean;
};

export type AvailableSlot = {
  time: string;
  remainingCapacity: number;
};

export type AvailableDate = {
  healerId: string;
  date: string;
  capacity: number;
  remainingCapacity: number;
  slots: AvailableSlot[];
};
export type PublicHoliday = {
  name: string;
  type: string;
  startDate: string;
  endDate: string | null;
  startTime: string | null;
  endTime: string | null;
  recurrenceWeekday: number | null;
  description: string | null;
};

export type WellnessCategory = {
  id: string;
  name: string;
  slug: string;
  description: string;
  displayOrder: number;
  active: boolean;
};

export type WellnessSubcategory = {
  id: string;
  categoryId: string;
  name: string;
  slug: string;
  description: string;
  displayOrder: number;
  active: boolean;
};

export type WellnessProgram = {
  id: string;
  subcategoryId: string;
  name: string;
  slug: string;
  description: string;
  displayOrder: number;
  active: boolean;
};

export type VoiceBookingExtraction = {
  fullName: string | null;
  countryCode: string | null;
  phone: string | null;
  email: string | null;
  city: string | null;
  country: string | null;
  programSlug: string | null;
  sessionType: BookingRequest["sessionType"] | null;
  date: string | null;
  time: string | null;
  extractedFields: string[];
  provider: "OLLAMA" | "RULES";
  followUpField: VoiceFollowUpField | null;
};

export type VoiceFollowUpField =
  | "fullName"
  | "countryCode"
  | "phone"
  | "email"
  | "city"
  | "country"
  | "programSlug"
  | "sessionType"
  | "date"
  | "time";

export type VoiceTranscription = {
  transcript: string;
  provider: "WHISPER_CPP";
};

export type AuthResponse = {
  accessToken: string;
  refreshToken?: string | null;
  tokenType: string;
  expiresInSeconds: number;
  userId: string;
  email: string;
  roles: string[];
};

export type RegistrationRequest = {
  fullName: string;
  email: string;
  password: string;
  phoneE164: string;
};

export type RegistrationResponse = {
  userId: string;
  status: string;
  message: string;
};

export class ApiError extends Error {
  status: number;
  code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

let accessToken: string | null = null;
let refreshInProgress: Promise<boolean> | null = null;
let authInitialization: Promise<boolean> | null = null;
let accessTokenRefreshTimer: ReturnType<typeof setTimeout> | null = null;
let authSessionGeneration = 0;

const ACCESS_TOKEN_STORAGE_KEY = "auralife-access-token";
const AUTH_SESSION_CHANNEL_NAME = "auralife-auth-session";
const authSessionChannel = typeof window !== "undefined" && typeof BroadcastChannel !== "undefined"
  ? new BroadcastChannel(AUTH_SESSION_CHANNEL_NAME)
  : null;

authSessionChannel?.addEventListener("message", (event: MessageEvent<unknown>) => {
  if (event.data === "session-ended") clearAuthSession();
});

function isAccessTokenUsable(token: string | null, minimumValidityMs = 5_000): boolean {
  if (!token) return false;
  try {
    const parts = token.split(".");
    if (parts.length !== 3) return false;
    const payload = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
    return typeof payload.exp === "number" && payload.exp * 1000 > Date.now() + minimumValidityMs;
  } catch {
    return false;
  }
}

function scheduleAccessTokenRefresh(retryDelayMs = 0): void {
  if (accessTokenRefreshTimer !== null) clearTimeout(accessTokenRefreshTimer);
  accessTokenRefreshTimer = null;
  if (typeof window === "undefined" || !accessToken) return;

  let expiresAt: number;
  try {
    const payload = JSON.parse(atob(accessToken.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
    if (typeof payload.exp !== "number") return;
    expiresAt = payload.exp * 1000;
  } catch {
    return;
  }

  const delay = retryDelayMs || Math.max(0, expiresAt - Date.now() - ACCESS_TOKEN_REFRESH_BUFFER_MS);
  accessTokenRefreshTimer = setTimeout(() => {
    void refreshAccessToken().catch(() => {
      scheduleAccessTokenRefresh(ACCESS_TOKEN_REFRESH_RETRY_MS);
    });
  }, delay);
}

function restoreStoredAuthSession(): void {
  if (typeof window === "undefined") return;
  try {
    accessToken = sessionStorage.getItem(ACCESS_TOKEN_STORAGE_KEY);
    if (!isAccessTokenUsable(accessToken)) accessToken = null;
  } catch {
    accessToken = null;
  }
}

function persistAuthSession(result: AuthResponse): void {
  authSessionGeneration += 1;
  accessToken = result.accessToken;
  scheduleAccessTokenRefresh();
  if (typeof window === "undefined") return;
  try {
    sessionStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, result.accessToken);
  } catch {
    // Authentication still works in memory for the current page session.
  }
}

function clearAuthSession(): void {
  authSessionGeneration += 1;
  accessToken = null;
  if (accessTokenRefreshTimer !== null) clearTimeout(accessTokenRefreshTimer);
  accessTokenRefreshTimer = null;
  if (typeof window === "undefined") return;
  try {
    sessionStorage.removeItem(ACCESS_TOKEN_STORAGE_KEY);
  } catch {
    // Storage access can be unavailable in restricted browser contexts.
  }
}

function announceSessionEnded(): void {
  authSessionChannel?.postMessage("session-ended");
}

function withAuthSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  if (typeof navigator !== "undefined" && navigator.locks) {
    return navigator.locks.request<Promise<T>>(
      "auralife-auth-refresh",
      () => operation(),
    ).then((result) => result);
  }
  return operation();
}

restoreStoredAuthSession();

async function decodeResponse<T>(response: Response): Promise<T> {
  let body: unknown;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (!response.ok) {
    const errorBody = body && typeof body === "object" ? body as { code?: unknown; message?: unknown } : null;
    throw new ApiError(
      response.status,
      typeof errorBody?.code === "string" ? errorBody.code : "REQUEST_FAILED",
      typeof errorBody?.message === "string" ? errorBody.message : "The request could not be completed.",
    );
  }
  if (response.status === 204) return undefined as T;
  if (body === null) {
    throw new ApiError(response.status, "INVALID_RESPONSE", "The service returned an invalid response.");
  }
  return body as T;
}

function waitBeforeRetry(attempt: number, response?: Response) {
  const retryAfter = response?.headers.get("Retry-After");
  const requestedDelay = retryAfter && /^\d+$/.test(retryAfter) ? Number(retryAfter) * 1000 : 500 * 2 ** attempt;
  return new Promise((resolve) => setTimeout(resolve, Math.min(requestedDelay, 2_000)));
}

async function fetchWithReliability(url: string, init: RequestInit = {}): Promise<Response> {
  const method = (init.method ?? "GET").toUpperCase();
  const canRetry = method === "GET";
  const attempts = canRetry ? MAX_GET_ATTEMPTS : 1;

  for (let attempt = 0; attempt < attempts; attempt += 1) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(url, { ...init, signal: controller.signal });
      clearTimeout(timeout);
      if (canRetry && attempt + 1 < attempts && (response.status === 429 || response.status >= 500)) {
        await waitBeforeRetry(attempt, response);
        continue;
      }
      return response;
    } catch (error) {
      clearTimeout(timeout);
      if (attempt + 1 >= attempts) {
        if (error instanceof Error && (error.name === "AbortError" || error.name === "TimeoutError")) {
          throw new ApiError(408, "REQUEST_TIMEOUT", "The service took too long to respond. Please try again.");
        }
        throw new ApiError(0, "NETWORK_ERROR", "The service could not be reached. Check your connection and try again.");
      }
      await waitBeforeRetry(attempt);
    }
  }

  throw new ApiError(0, "REQUEST_FAILED", "The request could not be completed.");
}

async function getJson<T>(url: string): Promise<T> {
  const pendingRequest = pendingGetRequests.get(url);
  if (pendingRequest) return pendingRequest as Promise<T>;

  const request = fetchWithReliability(url, { cache: "no-store" })
    .then((response) => decodeResponse<T>(response));
  pendingGetRequests.set(url, request);
  void request.then(
    () => pendingGetRequests.delete(url),
    () => pendingGetRequests.delete(url),
  );
  return request;
}

export async function getPublicTranslations(locale: string): Promise<Record<string, string>> {
  return getJson<Record<string, string>>(
    `${API_BASE_URL}/public/translations?locale=${encodeURIComponent(locale)}`
  );
}

export async function verifySignature(reference: string): Promise<Record<string, unknown>> {
  return getJson<Record<string, unknown>>(
    `/signatures/verify/${encodeURIComponent(reference)}`
  );
}

export async function getPrograms(locale: string): Promise<ApiProgram[]> {
  return getJson<ApiProgram[]>(`${API_BASE_URL}/programs?locale=${encodeURIComponent(locale)}`);
}

export async function getProgram(slug: string, locale: string): Promise<ApiProgram> {
  return getJson<ApiProgram>(
    `${API_BASE_URL}/programs/${encodeURIComponent(slug)}?locale=${encodeURIComponent(locale)}`,
  );
}

export async function getConditions(locale: string): Promise<ApiCondition[]> {
  return getJson<ApiCondition[]>(`${API_BASE_URL}/public/conditions?locale=${encodeURIComponent(locale)}`);
}

export async function getChakras(locale: string): Promise<ApiChakra[]> {
  return getJson<ApiChakra[]>(`${API_BASE_URL}/public/chakras?locale=${encodeURIComponent(locale)}`);
}

export async function getFaqs(page: string, locale: string): Promise<ApiFaq[]> {
  const query = new URLSearchParams({ page, locale });
  return getJson<ApiFaq[]>(`${API_BASE_URL}/public/faqs?${query}`);
}

export async function getTestimonials(locale: string): Promise<ApiTestimonial[]> {
  return getJson<ApiTestimonial[]>(`${API_BASE_URL}/public/testimonials?locale=${encodeURIComponent(locale)}`);
}

export async function getHealers(): Promise<ApiHealer[]> {
  return getJson<ApiHealer[]>(`${API_BASE_URL}/public/healer`);
}

export async function submitContact(name: string, email: string, message: string): Promise<{ id: string; status: string; message: string }> {
  const response = await fetchWithReliability(`${API_BASE_URL}/contact`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ name, ...(email.trim() ? { email: email.trim() } : {}), message }),
  });
  return decodeResponse(response);
}

export async function submitBooking(request: BookingRequest, idempotencyKey: string): Promise<BookingResponse> {
  const response = await fetchWithReliability(`${API_BASE_URL}/appointments`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Idempotency-Key": idempotencyKey,
    },
    body: JSON.stringify(request),
  });
  return decodeResponse<BookingResponse>(response);
}

export async function submitCampBooking(
  request: CampBookingRequest,
  idempotencyKey: string,
): Promise<BookingResponse> {
  await initializeAuthSession();
  if (customerSessionActive()) {
    return adminRequest<BookingResponse>("/appointments/camp", {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      body: JSON.stringify(request),
    });
  }
  const response = await fetchWithReliability(`${API_BASE_URL}/appointments/camp`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Idempotency-Key": idempotencyKey,
    },
    body: JSON.stringify(request),
  });
  return decodeResponse<BookingResponse>(response);
}

export async function submitCustomerBooking(
  request: BookingRequest,
  idempotencyKey: string,
): Promise<BookingResponse> {
  return adminRequest<BookingResponse>("/appointments/mine", {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey },
    body: JSON.stringify(request),
  });
}

export async function getBookingAvailability(
  from: string,
  to: string,
  healerId?: string,
  durationMinutes = 60,
): Promise<AvailableDate[]> {
  const query = new URLSearchParams({ from, to, durationMinutes: String(durationMinutes) });
  if (healerId) query.set("healerId", healerId);
  return getJson<AvailableDate[]>(`${API_BASE_URL}/appointments/availability?${query}`);
}

export async function getPublicHolidays(from: string, to: string): Promise<PublicHoliday[]> {
  const query = new URLSearchParams({ from, to });
  return getJson<PublicHoliday[]>(`${API_BASE_URL}/public/holidays?${query}`);
}

export async function getWellnessCategories(): Promise<WellnessCategory[]> {
  return getJson<WellnessCategory[]>(`${API_BASE_URL}/wellness/categories`);
}

export async function getWellnessSubcategories(categoryId: string): Promise<WellnessSubcategory[]> {
  return getJson<WellnessSubcategory[]>(`${API_BASE_URL}/wellness/categories/${encodeURIComponent(categoryId)}/subcategories`);
}

export async function getWellnessPrograms(subcategoryId: string): Promise<WellnessProgram[]> {
  return getJson<WellnessProgram[]>(`${API_BASE_URL}/wellness/subcategories/${encodeURIComponent(subcategoryId)}/programs`);
}

export async function getHealingCampSettings(): Promise<HealingCampSettings> {
  return getJson<HealingCampSettings>(`${API_BASE_URL}/public/healing-camp`);
}

export async function extractVoiceBooking(
  transcript: string,
  locale: "en" | "ta" | "tanglish" | "hi",
  currentFields: Record<string, string>,
  followUpField: VoiceFollowUpField | null,
): Promise<VoiceBookingExtraction> {
  const response = await fetchWithReliability(`${API_BASE_URL}/appointments/voice-extract`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ transcript, locale, currentFields, followUpField }),
  });
  return decodeResponse<VoiceBookingExtraction>(response);
}

export async function transcribeVoiceLocally(audio: Blob): Promise<VoiceTranscription> {
  const form = new FormData();
  form.append("audio", audio, "voice-recording.webm");
  const response = await fetchWithReliability(`${API_BASE_URL}/appointments/voice-transcribe`, {
    method: "POST",
    body: form,
  });
  return decodeResponse<VoiceTranscription>(response);
}

export async function register(request: RegistrationRequest): Promise<RegistrationResponse> {
  const response = await fetchWithReliability(`${API_BASE_URL}/auth/register`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(request),
  });
  return decodeResponse<RegistrationResponse>(response);
}

export async function login(email: string, password: string): Promise<AuthResponse> {
  return withAuthSessionLock(async () => {
    const response = await fetchWithReliability(`${API_BASE_URL}/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email, password }),
      credentials: "include",
    });
    const result = await decodeResponse<AuthResponse>(response);
    persistAuthSession(result);
    return result;
  });
}

export function customerSessionActive(): boolean {
  return accessToken !== null;
}

async function refreshAccessToken(): Promise<boolean> {
  if (!refreshInProgress) {
    const refresh = async (): Promise<boolean> => {
      const requestGeneration = authSessionGeneration;
      const response = await fetchWithReliability(`${API_BASE_URL}/auth/refresh`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({}),
        credentials: "include",
      });
      try {
        const result = await decodeResponse<AuthResponse>(response);
        if (requestGeneration !== authSessionGeneration) return isAccessTokenUsable(accessToken);
        persistAuthSession(result);
        return true;
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          if (requestGeneration !== authSessionGeneration) return isAccessTokenUsable(accessToken);
          clearAuthSession();
          announceSessionEnded();
          return false;
        }
        throw error;
      }
    };

    refreshInProgress = withAuthSessionLock(refresh).finally(() => {
      refreshInProgress = null;
    });
  }
  return refreshInProgress;
}

export async function initializeAuthSession(): Promise<boolean> {
  if (authInitialization) return authInitialization;
  authInitialization = (async () => {
    restoreStoredAuthSession();
    if (isAccessTokenUsable(accessToken, ACCESS_TOKEN_REFRESH_BUFFER_MS)) {
      scheduleAccessTokenRefresh();
      return true;
    }
    return refreshAccessToken();
  })();
  try {
    return await authInitialization;
  } finally {
    authInitialization = null;
  }
}

async function ensureAuthenticatedSession(): Promise<void> {
  if (isAccessTokenUsable(accessToken, ACCESS_TOKEN_REFRESH_BUFFER_MS)) return;
  const initialized = await initializeAuthSession();
  if (!initialized) {
    throw new ApiError(401, "UNAUTHENTICATED", "Your session has expired. Please sign in again.");
  }
}

async function sendAuthenticatedResponse(send: () => Promise<Response>): Promise<Response> {
  await ensureAuthenticatedSession();
  let response = await send();
  if (response.status === 401) {
    if (!await refreshAccessToken()) {
      throw new ApiError(401, "UNAUTHENTICATED", "Your session has expired. Please sign in again.");
    }
    response = await send();
  }
  return response;
}

async function sendAuthenticatedRequest<T>(send: () => Promise<Response>): Promise<T> {
  return decodeResponse<T>(await sendAuthenticatedResponse(send));
}

export function getAuthenticatedRoles(): string[] {
  if (!accessToken) return [];
  try {
    const parts = accessToken.split(".");
    if (parts.length !== 3) return [];
    const payload = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
    return Array.isArray(payload.roles) ? payload.roles.filter((role: unknown) => typeof role === "string") : [];
  } catch {
    return [];
  }
}

export function getAuthenticatedUserId(): string | null {
  if (!accessToken) return null;
  try {
    const parts = accessToken.split(".");
    if (parts.length !== 3) return null;
    const payload = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
    return typeof payload.sub === "string" ? payload.sub : null;
  } catch {
    return null;
  }
}

export async function adminRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  const send = () => {
    const headers = new Headers(init.headers);
    if (!(init.body instanceof FormData)) headers.set("Content-Type", "application/json");
    if (accessToken) headers.set("Authorization", `Bearer ${accessToken}`);
    return fetchWithReliability(`${API_BASE_URL}${path}`, {
    ...init,
    headers,
    cache: "no-store",
    credentials: "include",
    });
  };
  return sendAuthenticatedRequest<T>(send);
}

export async function getTranslationResources(filters: {
  module?: string;
  status?: string;
  locale?: string;
  search?: string;
} = {}): Promise<TranslationResource[]> {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value) params.set(key, value);
  });
  const suffix = params.size ? `?${params.toString()}` : "";
  return adminRequest<TranslationResource[]>(`/admin/translations${suffix}`);
}

export async function getTranslationDashboard(): Promise<TranslationDashboard> {
  return adminRequest<TranslationDashboard>("/admin/translations/dashboard");
}

export async function getTranslationGlossary(): Promise<TranslationGlossaryTerm[]> {
  return adminRequest<TranslationGlossaryTerm[]>("/admin/translations/glossary");
}

export async function getTranslationLanguages(): Promise<TranslationLanguage[]> {
  return adminRequest<TranslationLanguage[]>("/admin/translations/languages");
}

export async function saveTranslationLanguage(
  language: TranslationLanguage
): Promise<TranslationLanguage> {
  return adminRequest<TranslationLanguage>("/admin/translations/languages", {
    method: "PUT",
    body: JSON.stringify(language),
  });
}

export async function saveTranslationResource(resource: TranslationResource): Promise<TranslationResource> {
  return adminRequest<TranslationResource>("/admin/translations", {
    method: "PUT",
    body: JSON.stringify({
      translationKey: resource.translationKey,
      englishSource: resource.englishSource,
      translations: resource.translations,
      moduleName: resource.moduleName,
      translationStatus: resource.translationStatus,
      verificationStatus: resource.verificationStatus,
      reviewerId: resource.reviewerId,
      reviewerName: resource.reviewerName,
    }),
  });
}

export async function approveTranslation(
  key: string,
  comment?: string
): Promise<TranslationResource> {
  return adminRequest<TranslationResource>(`/admin/translations/${encodeURIComponent(key)}/approve`, {
    method: "POST",
    body: JSON.stringify({ comment }),
  });
}

export async function rejectTranslation(
  key: string,
  comment?: string
): Promise<TranslationResource> {
  return adminRequest<TranslationResource>(`/admin/translations/${encodeURIComponent(key)}/reject`, {
    method: "POST",
    body: JSON.stringify({ comment }),
  });
}

export async function getCustomerPortalOverview(): Promise<CustomerPortalOverview> {
  return adminRequest<CustomerPortalOverview>("/customer/portal");
}

export async function createCustomerSupportRequest(request: {
  category: "GENERAL" | "BOOKING" | "PAYMENT" | "PROFILE" | "DOCUMENT";
  subject: string;
  message: string;
  appointmentId?: string;
}): Promise<Record<string, unknown>> {
  return adminRequest<Record<string, unknown>>("/customer/portal/support", {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export async function createCustomerRescheduleRequest(request: {
  appointmentId: string;
  reason: string;
  remarks?: string;
}): Promise<Record<string, unknown>> {
  return adminRequest<Record<string, unknown>>(
    `/customer/appointments/${encodeURIComponent(request.appointmentId)}/reschedule-requests`,
    {
      method: "POST",
      body: JSON.stringify({ reason: request.reason, remarks: request.remarks }),
    },
  );
}

export async function createCustomerProfileChangeRequest(request: {
  changes: Record<string, string>;
  reason?: string;
}): Promise<Record<string, unknown>> {
  return adminRequest<Record<string, unknown>>("/customer/portal/profile-change-requests", {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export async function submitCustomerPortalFeedback(request: {
  caseEpisodeId?: string;
  therapySessionId?: string;
  language: "EN" | "TA" | "HI";
  message: string;
  consentAccepted: boolean;
}): Promise<Record<string, unknown>> {
  return adminRequest<Record<string, unknown>>("/customer/portal/feedback", {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export async function markCustomerNotificationRead(notificationId: string): Promise<void> {
  await adminRequest<void>(`/customer/portal/notifications/${encodeURIComponent(notificationId)}/read`, {
    method: "POST",
  });
}

export async function adminDownload(path: string, fileName: string): Promise<void> {
  const response = await sendAuthenticatedResponse(() => fetchWithReliability(`${API_BASE_URL}${path}`, {
    method: "GET",
    headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
    cache: "no-store",
    credentials: "include",
  }));
  if (!response.ok) throw new ApiError(response.status, "DOCUMENT_DOWNLOAD_FAILED", "Could not download the document.");
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}

export async function adminDocumentPreview(path: string): Promise<string> {
  const response = await sendAuthenticatedResponse(() => fetchWithReliability(`${API_BASE_URL}${path}`, {
    method: "GET",
    headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
    cache: "no-store",
    credentials: "include",
  }));
  if (!response.ok) throw new ApiError(response.status, "DOCUMENT_PREVIEW_FAILED", "Could not preview the document.");
  return URL.createObjectURL(await response.blob());
}

export async function healerRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  return adminRequest<T>(path, init);
}

export type VoiceFeedbackScope = "customer" | "healer" | "lead";

export async function uploadVoiceFeedback(
  form: FormData,
  idempotencyKey: string,
  scope: VoiceFeedbackScope = "customer",
  onProgress?: (percent: number) => void,
): Promise<{ id: string; transcriptionStatus: string; feedbackStatus: string }> {
  const send = () => new Promise<Response>((resolve, reject) => {
    const request = new XMLHttpRequest();
    request.open("POST", `${API_BASE_URL}/${scope}/voice-feedback`);
    request.withCredentials = true;
    request.timeout = 120_000;
    request.setRequestHeader("Idempotency-Key", idempotencyKey);
    if (accessToken) request.setRequestHeader("Authorization", `Bearer ${accessToken}`);
    request.upload.onprogress = (event) => {
      if (event.lengthComputable) onProgress?.(Math.round((event.loaded / event.total) * 100));
    };
    request.onerror = () => reject(new ApiError(0, "VOICE_FEEDBACK_UPLOAD_FAILED", "The upload could not reach AuraLife. Your recording is still available; check your connection and retry."));
    request.ontimeout = () => reject(new ApiError(408, "VOICE_FEEDBACK_UPLOAD_TIMEOUT", "The upload timed out. Your recording is still available; retry when connected."));
    request.onload = () => resolve(new Response(request.responseText, {
      status: request.status,
      statusText: request.statusText,
      headers: { "Content-Type": request.getResponseHeader("Content-Type") ?? "application/json" },
    }));
    onProgress?.(0);
    request.send(form);
  });
  const response = await sendAuthenticatedResponse(send);
  if (response.ok) onProgress?.(100);
  return decodeResponse<{ id: string; transcriptionStatus: string; feedbackStatus: string }>(response);
}

export async function downloadVoiceFeedback(path: string): Promise<Blob> {
  const response = await sendAuthenticatedResponse(() => fetchWithReliability(`${API_BASE_URL}${path}`, {
    method: "GET", headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
    cache: "no-store", credentials: "include",
  }));
  if (!response.ok) throw new ApiError(response.status, "VOICE_FEEDBACK_DOWNLOAD_FAILED", "The recording could not be loaded.");
  return response.blob();
}

export async function logout(): Promise<void> {
  const userId = getAuthenticatedUserId();
  clearAuthSession();
  try {
    clearDraftCacheForUser(userId);
  } catch {
    console.error("Could not clear this user's encrypted draft cache during sign out.");
  }
  announceSessionEnded();
  await withAuthSessionLock(async () => {
    const response = await fetchWithReliability(`${API_BASE_URL}/auth/logout`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({}),
      credentials: "include",
    });
    if (!response.ok && response.status !== 204) {
      throw new ApiError(response.status, "LOGOUT_FAILED", "Could not revoke the current refresh token.");
    }
  });
}
