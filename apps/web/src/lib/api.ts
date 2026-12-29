export interface HealthResponse {
  status: string;
  service: string;
  version: string;
  activeProfiles: string[];
  aiEnabled: boolean;
  adapters: Record<string, string>;
  timestamp: string;
}

export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
}

export interface TenantSummary {
  id: string;
  slug: string;
  name: string;
  defaultTimezone: string;
  defaultCurrency: string;
  businessCategory: string | null;
  onboardingCompleted: boolean;
  role: string;
  branchCount: number;
}

export interface Branch {
  id: string;
  name: string;
  code: string;
  timezone: string;
  phone: string | null;
  active: boolean;
}

export interface Membership {
  id: string;
  userId: string;
  email: string;
  fullName: string;
  roleCode: string;
  branchScope: string[];
  status: string;
}

export interface AuditRecord {
  id: string;
  actorType: string;
  actorId: string;
  action: string;
  resourceType: string;
  resourceId: string | null;
  metadata: Record<string, unknown>;
  createdAt: string;
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL?.replace(/\/$/, '') || '/api/v1';

let cachedCsrf: { headerName: string; token: string } | null = null;

function readCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp(`(?:^|; )${name}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

async function ensureCsrf(): Promise<{ headerName: string; token: string }> {
  const fromCookie = readCookie('XSRF-TOKEN');
  if (fromCookie) {
    return { headerName: 'X-XSRF-TOKEN', token: fromCookie };
  }
  if (cachedCsrf) {
    return cachedCsrf;
  }
  const res = await fetch(`${API_BASE_URL}/auth/csrf`, {
    method: 'GET',
    credentials: 'include',
    headers: { Accept: 'application/json' },
  });
  if (!res.ok) {
    throw new ApiError(res.status, 'Unable to initialize CSRF protection.');
  }
  const data = (await res.json()) as { headerName: string; token: string };
  cachedCsrf = data;
  return data;
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const method = (options.method || 'GET').toUpperCase();
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...((options.headers as Record<string, string>) || {}),
  };

  if (options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }

  if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
    const csrf = await ensureCsrf();
    headers[csrf.headerName] = csrf.token;
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    method,
    headers,
    credentials: 'include',
  });

  if (response.status === 204) {
    return undefined as T;
  }

  if (!response.ok) {
    let detail = `Request failed (${response.status})`;
    try {
      const problem = (await response.json()) as { detail?: string; title?: string };
      detail = problem.detail || problem.title || detail;
    } catch {
      // ignore non-JSON error body
    }
    throw new ApiError(response.status, detail);
  }

  return response.json() as Promise<T>;
}

export const fetchBackendHealth = () => request<HealthResponse>('/health');
export const fetchCurrentUser = () => request<UserSummary>('/auth/me');

export const registerUser = (payload: { email: string; password: string; fullName: string }) =>
  request<UserSummary>('/auth/register', { method: 'POST', body: JSON.stringify(payload) });

export async function loginUser(payload: { email: string; password: string }): Promise<UserSummary> {
  cachedCsrf = null;
  const user = await request<UserSummary>('/auth/login', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
  cachedCsrf = null;
  return user;
}

export async function logoutUser(): Promise<void> {
  await request<void>('/auth/logout', { method: 'POST' });
  cachedCsrf = null;
}

export const listTenants = () => request<TenantSummary[]>('/tenants');

export const createBusiness = (payload: {
  name: string;
  businessCategory?: string;
  defaultBranchName?: string;
  defaultTimezone?: string;
  defaultCurrency?: string;
}) => request<TenantSummary>('/tenants', { method: 'POST', body: JSON.stringify(payload) });

export const switchTenant = (tenantId: string) =>
  request<TenantSummary>('/tenants/switch', { method: 'POST', body: JSON.stringify({ tenantId }) });

export const updateOnboarding = (
  tenantId: string,
  payload: {
    name?: string;
    defaultTimezone?: string;
    defaultCurrency?: string;
    businessCategory?: string;
    onboardingCompleted: boolean;
  },
) =>
  request<TenantSummary>(`/tenants/${tenantId}/onboarding`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const listBranches = (tenantId: string) => request<Branch[]>(`/tenants/${tenantId}/branches`);

export const createBranch = (
  tenantId: string,
  payload: { name: string; code: string; timezone?: string; phone?: string },
) =>
  request<Branch>(`/tenants/${tenantId}/branches`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listMemberships = (tenantId: string) =>
  request<Membership[]>(`/tenants/${tenantId}/memberships`);

export const addMembership = (
  tenantId: string,
  payload: { email: string; roleCode: string; branchScope?: string[] },
) =>
  request<Membership>(`/tenants/${tenantId}/memberships`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateMembership = (
  tenantId: string,
  membershipId: string,
  payload: { roleCode?: string; status?: string },
) =>
  request<Membership>(`/tenants/${tenantId}/memberships/${membershipId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const listAuditLogs = (tenantId: string, limit = 25) =>
  request<AuditRecord[]>(`/tenants/${tenantId}/audit-logs?limit=${limit}`);

// === Sprint 4: CRM & Lead Management ===

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Customer {
  id: string;
  tenantId: string;
  firstName: string;
  lastName: string | null;
  email: string | null;
  phone: string | null;
  companyName: string | null;
  source: string | null;
  status: 'ACTIVE' | 'ARCHIVED';
  createdAt: string;
  updatedAt: string;
  archivedAt: string | null;
}

export interface CustomerNote {
  id: string;
  customerId: string;
  authorUserId: string;
  authorName: string;
  body: string;
  createdAt: string;
  updatedAt: string;
  archivedAt: string | null;
}

export type LeadStatus = 'NEW' | 'CONTACTED' | 'QUALIFIED' | 'PROPOSAL' | 'WON' | 'LOST';

export interface Lead {
  id: string;
  tenantId: string;
  customerId: string | null;
  customerName: string | null;
  title: string;
  description: string | null;
  status: LeadStatus;
  source: string | null;
  estimatedValue: number | null;
  currency: string;
  assignedTo: string | null;
  assigneeName: string | null;
  createdAt: string;
  updatedAt: string;
  closedAt: string | null;
}

export interface LeadActivity {
  id: string;
  leadId: string;
  activityType: string;
  actorUserId: string;
  actorName: string;
  summary: string;
  previousValue: string | null;
  newValue: string | null;
  createdAt: string;
}

export interface LeadAssignmentRecord {
  id: string;
  leadId: string;
  previousAssigneeId: string | null;
  previousAssigneeName: string | null;
  newAssigneeId: string | null;
  newAssigneeName: string | null;
  assignedByUserId: string;
  assignedByName: string;
  createdAt: string;
}

export interface AssigneeOption {
  userId: string;
  email: string;
  fullName: string;
  roleCode: string;
}

export interface CrmSummary {
  totalCustomers: number;
  activeCustomers: number;
  totalLeads: number;
  leadsByStatus: Record<LeadStatus, number>;
  wonLeads: number;
  lostLeads: number;
  openPipelineByCurrency: { currency: string; amount: number }[];
  conversionRatePercent: number;
}

function buildQuery(params: Record<string, string | number | boolean | undefined>) {
  const qs = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== '') qs.set(k, String(v));
  });
  const str = qs.toString();
  return str ? `?${str}` : '';
}

export const fetchCrmSummary = (tenantId: string) =>
  request<CrmSummary>(`/tenants/${tenantId}/crm/summary`);

export const listAssignees = (tenantId: string) =>
  request<AssigneeOption[]>(`/tenants/${tenantId}/crm/assignees`);

export const listCustomers = (
  tenantId: string,
  params: { q?: string; status?: string; source?: string; page?: number; size?: number } = {},
) => request<PageResponse<Customer>>(`/tenants/${tenantId}/crm/customers${buildQuery(params)}`);

export const createCustomer = (
  tenantId: string,
  payload: {
    firstName: string;
    lastName?: string;
    email?: string;
    phone?: string;
    companyName?: string;
    source?: string;
  },
) => request<Customer>(`/tenants/${tenantId}/crm/customers`, { method: 'POST', body: JSON.stringify(payload) });

export const updateCustomer = (
  tenantId: string,
  customerId: string,
  payload: {
    firstName: string;
    lastName?: string;
    email?: string;
    phone?: string;
    companyName?: string;
    source?: string;
  },
) =>
  request<Customer>(`/tenants/${tenantId}/crm/customers/${customerId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const archiveCustomer = (tenantId: string, customerId: string) =>
  request<Customer>(`/tenants/${tenantId}/crm/customers/${customerId}/archive`, { method: 'POST' });

export const listCustomerNotes = (tenantId: string, customerId: string, page = 0, size = 20) =>
  request<PageResponse<CustomerNote>>(
    `/tenants/${tenantId}/crm/customers/${customerId}/notes${buildQuery({ page, size })}`,
  );

export const addCustomerNote = (tenantId: string, customerId: string, body: string) =>
  request<CustomerNote>(`/tenants/${tenantId}/crm/customers/${customerId}/notes`, {
    method: 'POST',
    body: JSON.stringify({ body }),
  });

export const editCustomerNote = (tenantId: string, customerId: string, noteId: string, body: string) =>
  request<CustomerNote>(`/tenants/${tenantId}/crm/customers/${customerId}/notes/${noteId}`, {
    method: 'PATCH',
    body: JSON.stringify({ body }),
  });

export const archiveCustomerNote = (tenantId: string, customerId: string, noteId: string) =>
  request<CustomerNote>(`/tenants/${tenantId}/crm/customers/${customerId}/notes/${noteId}/archive`, {
    method: 'POST',
  });

export const listLeads = (
  tenantId: string,
  params: { q?: string; status?: string; assigneeId?: string; source?: string; page?: number; size?: number } = {},
) => request<PageResponse<Lead>>(`/tenants/${tenantId}/crm/leads${buildQuery(params)}`);

export const createLead = (
  tenantId: string,
  payload: {
    customerId?: string;
    title: string;
    description?: string;
    source?: string;
    estimatedValue?: number;
    currency?: string;
    assignedTo?: string;
  },
) => request<Lead>(`/tenants/${tenantId}/crm/leads`, { method: 'POST', body: JSON.stringify(payload) });

export const updateLead = (
  tenantId: string,
  leadId: string,
  payload: {
    customerId?: string;
    title: string;
    description?: string;
    source?: string;
    estimatedValue?: number;
    currency?: string;
  },
) =>
  request<Lead>(`/tenants/${tenantId}/crm/leads/${leadId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const changeLeadStatus = (tenantId: string, leadId: string, status: LeadStatus) =>
  request<Lead>(`/tenants/${tenantId}/crm/leads/${leadId}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  });

export const assignLead = (tenantId: string, leadId: string, assigneeUserId: string | null) =>
  request<Lead>(`/tenants/${tenantId}/crm/leads/${leadId}/assign`, {
    method: 'PATCH',
    body: JSON.stringify({ assigneeUserId }),
  });

export const listLeadActivities = (tenantId: string, leadId: string, page = 0, size = 20) =>
  request<PageResponse<LeadActivity>>(
    `/tenants/${tenantId}/crm/leads/${leadId}/activities${buildQuery({ page, size })}`,
  );

export const listLeadAssignments = (tenantId: string, leadId: string, page = 0, size = 20) =>
  request<PageResponse<LeadAssignmentRecord>>(
    `/tenants/${tenantId}/crm/leads/${leadId}/assignments${buildQuery({ page, size })}`,
  );

// === Sprint 5: WhatsApp Business Integration & Consent ===

export type ChannelProvider = 'MOCK_WHATSAPP' | 'META_CLOUD';
export type ChannelStatus = 'ACTIVE' | 'PAUSED' | 'DISCONNECTED';
export type ConversationStatus = 'OPEN' | 'PENDING' | 'HANDED_OFF' | 'RESOLVED';
export type MessageDirection = 'INBOUND' | 'OUTBOUND';
export type MessageType = 'TEXT' | 'TEMPLATE' | 'INTERACTIVE';
export type MessageCategory = 'SERVICE' | 'UTILITY' | 'MARKETING' | 'AUTHENTICATION';
export type ConsentCategory = 'MARKETING' | 'UTILITY';
export type ConsentChannel = 'WHATSAPP' | 'SMS' | 'EMAIL';
export type MessageDeliveryStatus = 'QUEUED' | 'SENT' | 'DELIVERED' | 'READ' | 'FAILED';
export type ConsentStatus = 'OPTED_IN' | 'WITHDRAWN' | 'OPTED_OUT';

export interface WhatsAppChannel {
  id: string;
  channelKey: string;
  provider: ChannelProvider;
  displayName: string;
  wabaId: string | null;
  phoneNumberId: string;
  displayPhone: string | null;
  apiVersion: string | null;
  hasAccessToken: boolean;
  hasAppSecret: boolean;
  autoCreateLead: boolean;
  status: ChannelStatus;
  mockMode: boolean;
  createdAt: string;
}

export interface Conversation {
  id: string;
  channelConnectionId: string;
  channelName: string;
  provider: ChannelProvider;
  customerId: string;
  customerName: string;
  customerPhone: string | null;
  customerEmail: string | null;
  leadId: string | null;
  status: ConversationStatus;
  lastCustomerMessageAt: string | null;
  lastMessageAt: string | null;
  lastMessagePreview: string | null;
  unreadCount: number;
  withinServiceWindow: boolean;
  marketingConsentActive: boolean;
}

export interface ChatMessage {
  id: string;
  conversationId: string;
  direction: MessageDirection;
  providerMessageId: string | null;
  messageType: MessageType;
  category: MessageCategory;
  templateName: string | null;
  bodyText: string | null;
  status: MessageDeliveryStatus;
  errorCode: string | null;
  errorMessage: string | null;
  sentByUserId: string | null;
  createdAt: string;
}

export interface MessageTemplate {
  id: string;
  channelConnectionId: string;
  templateName: string;
  language: string;
  category: MessageCategory;
  bodyTemplate: string;
  approvalStatus: 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED';
  estimatedUnitCostMinor: number;
  currency: string;
}

export interface CustomerConsent {
  id: string;
  customerId: string;
  customerName: string;
  channel: string;
  category: MessageCategory;
  status: ConsentStatus;
  suppressed: boolean;
  source: string;
  evidenceNote: string | null;
  recordedByUserId: string | null;
  recordedAt: string;
}

export interface CurrencyCostTotal {
  currency: string;
  totalMinor: number;
  estimated: boolean;
}

export interface MessagingSummary {
  activeChannels: number;
  openConversations: number;
  handedOffConversations: number;
  inboundMessages: number;
  outboundMessages: number;
  deliveredMessages: number;
  failedMessages: number;
  suppressedMarketingContacts: number;
  estimatedCostByCurrency: CurrencyCostTotal[];
}

export const fetchMessagingSummary = (tenantId: string) =>
  request<MessagingSummary>(`/tenants/${tenantId}/messaging/summary`);

export const listWhatsAppChannels = (tenantId: string) =>
  request<WhatsAppChannel[]>(`/tenants/${tenantId}/messaging/channels`);

export const createWhatsAppChannel = (
  tenantId: string,
  payload: {
    channelKey: string;
    provider: ChannelProvider;
    displayName: string;
    wabaId?: string;
    phoneNumberId: string;
    displayPhone?: string;
    apiVersion?: string;
    accessToken?: string;
    appSecret?: string;
    verifyToken?: string;
    autoCreateLead?: boolean;
  },
) =>
  request<WhatsAppChannel>(`/tenants/${tenantId}/messaging/channels`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateWhatsAppChannel = (
  tenantId: string,
  channelId: string,
  payload: {
    displayName?: string;
    status?: ChannelStatus;
    autoCreateLead?: boolean;
    accessToken?: string;
    appSecret?: string;
  },
) =>
  request<WhatsAppChannel>(`/tenants/${tenantId}/messaging/channels/${channelId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const simulateMockInboundMessage = (
  tenantId: string,
  channelId: string,
  payload: { fromPhone: string; senderName?: string; textBody: string },
) =>
  request<ChatMessage>(`/tenants/${tenantId}/messaging/channels/${channelId}/simulate-inbound`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listConversations = (
  tenantId: string,
  params: { status?: string; page?: number; size?: number } = {},
) =>
  request<PageResponse<Conversation>>(
    `/tenants/${tenantId}/messaging/conversations${buildQuery(params)}`,
  );

export const getConversation = (tenantId: string, conversationId: string) =>
  request<Conversation>(`/tenants/${tenantId}/messaging/conversations/${conversationId}`);

export const updateConversationStatus = (
  tenantId: string,
  conversationId: string,
  status: ConversationStatus,
) =>
  request<Conversation>(`/tenants/${tenantId}/messaging/conversations/${conversationId}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  });

export const listMessages = (
  tenantId: string,
  conversationId: string,
  page = 0,
  size = 50,
) =>
  request<PageResponse<ChatMessage>>(
    `/tenants/${tenantId}/messaging/conversations/${conversationId}/messages${buildQuery({ page, size })}`,
  );

export const sendConversationMessage = (
  tenantId: string,
  conversationId: string,
  payload: {
    messageType: MessageType;
    category: MessageCategory;
    bodyText?: string;
    templateName?: string;
    templateLanguage?: string;
  },
  idempotencyKey?: string,
) =>
  request<ChatMessage>(`/tenants/${tenantId}/messaging/conversations/${conversationId}/messages`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    body: JSON.stringify(payload),
  });

export const listMessageTemplates = (tenantId: string) =>
  request<MessageTemplate[]>(`/tenants/${tenantId}/messaging/templates`);

export const createMessageTemplate = (
  tenantId: string,
  payload: {
    channelConnectionId: string;
    templateName: string;
    language?: string;
    category: MessageCategory;
    bodyTemplate: string;
    approvalStatus?: 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED';
    estimatedUnitCostMinor?: number;
    currency?: string;
  },
) =>
  request<MessageTemplate>(`/tenants/${tenantId}/messaging/templates`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listConsents = (tenantId: string, page = 0, size = 20) =>
  request<PageResponse<CustomerConsent>>(
    `/tenants/${tenantId}/messaging/consents${buildQuery({ page, size })}`,
  );

export const recordCustomerConsent = (
  tenantId: string,
  payload: {
    customerId: string;
    channel: string;
    category: MessageCategory;
    status: ConsentStatus;
    source: string;
    evidenceNote?: string;
  },
) =>
  request<CustomerConsent>(`/tenants/${tenantId}/messaging/consents`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listCustomerConsentHistory = (tenantId: string, customerId: string) =>
  request<CustomerConsent[]>(
    `/tenants/${tenantId}/messaging/customers/${customerId}/consents/history`,
  );

// === Sprint 6: Service Catalogue, Resource Availability & Booking Engine ===

export type BookingStatus = 'PENDING' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW';

export interface ServiceCategory {
  id: string;
  name: string;
  description: string | null;
  sortOrder: number;
  active: boolean;
  createdAt: string;
  archivedAt: string | null;
}

export interface BranchAvailabilityView {
  branchId: string;
  branchName: string;
  available: boolean;
  overridePriceMinorUnits: number | null;
}

export interface ServiceItem {
  id: string;
  tenantId: string;
  categoryId: string | null;
  categoryName: string | null;
  name: string;
  description: string | null;
  durationMinutes: number;
  bufferMinutes: number;
  priceMinorUnits: number;
  currency: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  archivedAt: string | null;
  branches: BranchAvailabilityView[];
}

export interface BranchHours {
  id: string;
  branchId: string;
  dayOfWeek: number;
  openTime: string;
  closeTime: string;
  closed: boolean;
}

export interface StaffResource {
  id: string;
  tenantId: string;
  branchId: string;
  branchName: string;
  userId: string | null;
  name: string;
  roleTitle: string | null;
  active: boolean;
  serviceIds: string[];
  createdAt: string;
  archivedAt: string | null;
}

export interface ResourceAvailability {
  id: string;
  resourceId: string;
  dayOfWeek: number;
  startTime: string;
  endTime: string;
  slotIntervalMinutes: number;
  active: boolean;
}

export interface ResourceTimeOff {
  id: string;
  resourceId: string;
  startAt: string;
  endAt: string;
  reason: string | null;
  createdAt: string;
}

export interface AvailableSlot {
  resourceId: string;
  resourceName: string;
  branchId: string;
  branchTimezone: string;
  localDate: string;
  startAt: string;
  endAt: string;
  localStartTime: string;
  localEndTime: string;
  priceMinorUnits: number;
  currency: string;
}

export interface Booking {
  id: string;
  tenantId: string;
  bookingRef: string;
  branchId: string;
  branchName: string;
  branchTimezone: string;
  customerId: string;
  customerName: string;
  customerPhone: string | null;
  serviceId: string;
  serviceName: string;
  durationMinutes: number;
  resourceId: string;
  resourceName: string;
  startAt: string;
  endAt: string;
  status: BookingStatus;
  priceMinorUnits: number;
  currency: string;
  notes: string | null;
  createdByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface BookingStatusHistory {
  id: string;
  previousStatus: string | null;
  newStatus: string;
  actorUserId: string;
  reason: string | null;
  createdAt: string;
}

export interface BookingRescheduleHistory {
  id: string;
  previousResourceId: string;
  newResourceId: string;
  previousStartAt: string;
  previousEndAt: string;
  newStartAt: string;
  newEndAt: string;
  actorUserId: string;
  reason: string | null;
  createdAt: string;
}

export interface BookingSummary {
  totalBookings: number;
  countByStatus: Record<BookingStatus, number>;
  pendingBookings: number;
  confirmedBookings: number;
  completedBookings: number;
  cancelledBookings: number;
  noShowBookings: number;
  confirmedRevenueByCurrency: { currency: string; amountMinorUnits: number }[];
}

export const listServiceCategories = (tenantId: string, includeArchived = false) =>
  request<ServiceCategory[]>(
    `/tenants/${tenantId}/service-categories${buildQuery({ includeArchived })}`,
  );

export const createServiceCategory = (
  tenantId: string,
  payload: { name: string; description?: string; sortOrder?: number },
) =>
  request<ServiceCategory>(`/tenants/${tenantId}/service-categories`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const archiveServiceCategory = (tenantId: string, categoryId: string) =>
  request<ServiceCategory>(`/tenants/${tenantId}/service-categories/${categoryId}/archive`, {
    method: 'POST',
  });

export const listServices = (
  tenantId: string,
  params: { q?: string; categoryId?: string; branchId?: string; includeArchived?: boolean } = {},
) => request<ServiceItem[]>(`/tenants/${tenantId}/services${buildQuery(params)}`);

export const createService = (
  tenantId: string,
  payload: {
    categoryId?: string;
    name: string;
    description?: string;
    durationMinutes: number;
    bufferMinutes?: number;
    priceMinorUnits: number;
    currency?: string;
    branchIds?: string[];
  },
) =>
  request<ServiceItem>(`/tenants/${tenantId}/services`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateService = (
  tenantId: string,
  serviceId: string,
  payload: {
    categoryId?: string;
    name: string;
    description?: string;
    durationMinutes: number;
    bufferMinutes?: number;
    priceMinorUnits: number;
    currency?: string;
  },
) =>
  request<ServiceItem>(`/tenants/${tenantId}/services/${serviceId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const archiveService = (tenantId: string, serviceId: string) =>
  request<ServiceItem>(`/tenants/${tenantId}/services/${serviceId}/archive`, { method: 'POST' });

export const getBranchHours = (tenantId: string, branchId: string) =>
  request<BranchHours[]>(`/tenants/${tenantId}/branches/${branchId}/hours`);

export const upsertBranchHours = (
  tenantId: string,
  branchId: string,
  entries: { dayOfWeek: number; openTime: string; closeTime: string; closed: boolean }[],
) =>
  request<BranchHours[]>(`/tenants/${tenantId}/branches/${branchId}/hours`, {
    method: 'PUT',
    body: JSON.stringify(entries),
  });

export const listResources = (tenantId: string, branchId?: string) =>
  request<StaffResource[]>(`/tenants/${tenantId}/resources${buildQuery({ branchId })}`);

export const createResource = (
  tenantId: string,
  payload: { branchId: string; userId?: string; name: string; roleTitle?: string; serviceIds?: string[] },
) =>
  request<StaffResource>(`/tenants/${tenantId}/resources`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const getResourceAvailability = (tenantId: string, resourceId: string) =>
  request<ResourceAvailability[]>(`/tenants/${tenantId}/resources/${resourceId}/availability`);

export const replaceResourceAvailability = (
  tenantId: string,
  resourceId: string,
  windows: { dayOfWeek: number; startTime: string; endTime: string; slotIntervalMinutes: number }[],
) =>
  request<ResourceAvailability[]>(`/tenants/${tenantId}/resources/${resourceId}/availability`, {
    method: 'PUT',
    body: JSON.stringify(windows),
  });

export const listResourceTimeOff = (tenantId: string, resourceId: string) =>
  request<ResourceTimeOff[]>(`/tenants/${tenantId}/resources/${resourceId}/time-off`);

export const addResourceTimeOff = (
  tenantId: string,
  resourceId: string,
  payload: { startAt: string; endAt: string; reason?: string },
) =>
  request<ResourceTimeOff>(`/tenants/${tenantId}/resources/${resourceId}/time-off`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const fetchAvailableSlots = (
  tenantId: string,
  params: { branchId: string; serviceId: string; date: string; resourceId?: string },
) => request<AvailableSlot[]>(`/tenants/${tenantId}/availability${buildQuery(params)}`);

export const fetchBookingSummary = (tenantId: string) =>
  request<BookingSummary>(`/tenants/${tenantId}/bookings/summary`);

export const listBookings = (
  tenantId: string,
  params: { branchId?: string; resourceId?: string; status?: string; page?: number; size?: number } = {},
) => request<PageResponse<Booking>>(`/tenants/${tenantId}/bookings${buildQuery(params)}`);

export const createBooking = (
  tenantId: string,
  payload: {
    branchId: string;
    customerId: string;
    serviceId: string;
    resourceId: string;
    startAt: string;
    notes?: string;
  },
  idempotencyKey?: string,
) =>
  request<Booking>(`/tenants/${tenantId}/bookings`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    body: JSON.stringify(payload),
  });

export const updateBookingStatus = (
  tenantId: string,
  bookingId: string,
  status: BookingStatus,
  reason?: string,
) =>
  request<Booking>(`/tenants/${tenantId}/bookings/${bookingId}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status, reason }),
  });

export const rescheduleBooking = (
  tenantId: string,
  bookingId: string,
  payload: { resourceId?: string; newStartAt: string; reason?: string },
) =>
  request<Booking>(`/tenants/${tenantId}/bookings/${bookingId}/reschedule`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const cancelBooking = (tenantId: string, bookingId: string, reason?: string) =>
  request<Booking>(`/tenants/${tenantId}/bookings/${bookingId}/cancel`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });

export const listBookingHistory = (tenantId: string, bookingId: string) =>
  request<BookingStatusHistory[]>(`/tenants/${tenantId}/bookings/${bookingId}/history`);

export const listBookingReschedules = (tenantId: string, bookingId: string) =>
  request<BookingRescheduleHistory[]>(`/tenants/${tenantId}/bookings/${bookingId}/reschedules`);

// === Sprint 7: Agentic AI Foundation ===

export type AgentExecutionStatus =
  | 'CREATED'
  | 'RUNNING'
  | 'WAITING_FOR_APPROVAL'
  | 'COMPLETED'
  | 'FAILED'
  | 'CANCELLED';

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'EXPIRED';

export interface AgentDefinition {
  id: string;
  agentKey: string;
  displayName: string;
  description: string | null;
  autonomyLevel: string;
  modelProvider: string;
  modelName: string;
  allowedTools: string[];
  maxToolCalls: number;
  maxModelCalls: number;
  maxTokensPerRun: number;
  maxDurationSeconds: number;
  requireApprovalWrites: boolean;
  enabled: boolean;
  mockMode: boolean;
  updatedAt: string;
}

export interface AgentToolDescriptor {
  name: string;
  description: string;
  permissionLevel: string;
  requiresApprovalByDefault: boolean;
  inputSchema: Record<string, unknown>;
}

export interface AgentExecution {
  id: string;
  agentDefinitionId: string;
  agentKey: string;
  actorUserId: string;
  conversationId: string | null;
  correlationId: string | null;
  status: AgentExecutionStatus;
  userInputRedacted: string;
  resultSummary: string | null;
  errorCode: string | null;
  errorMessage: string | null;
  modelProviderUsed: string;
  modelCallsCount: number;
  toolCallsCount: number;
  totalTokens: number;
  durationMs: number;
  startedAt: string;
  completedAt: string | null;
  pendingApprovalId: string | null;
}

export interface AgentToolCall {
  id: string;
  executionId: string;
  toolName: string;
  permissionLevel: string;
  argumentsJson: Record<string, unknown>;
  argumentsSha256: string;
  policyDecision: 'ALLOW' | 'REQUIRE_APPROVAL' | 'DENY';
  policyReason: string | null;
  executionStatus: string;
  resultSummaryJson: Record<string, unknown> | null;
  errorMessage: string | null;
  latencyMs: number;
  createdAt: string;
}

export interface AgentApproval {
  id: string;
  executionId: string;
  toolCallId: string | null;
  agentKey: string;
  toolName: string;
  permissionLevel: string;
  parametersJson: Record<string, unknown>;
  parametersSha256: string;
  requiredRole: string;
  status: ApprovalStatus;
  requestedByUserId: string;
  decidedByUserId: string | null;
  decisionNote: string | null;
  executedOnce: boolean;
  expiresAt: string;
  decidedAt: string | null;
  executedAt: string | null;
  createdAt: string;
}

export interface AgentUsageSummary {
  totalExecutions: number;
  waitingApprovalExecutions: number;
  completedExecutions: number;
  failedExecutions: number;
  pendingApprovals: number;
  totalInputTokens: number;
  totalOutputTokens: number;
  totalEstimatedCostMicros: number;
  currency: string;
  mockMode: boolean;
}

export interface AgentEvaluationResult {
  id: string;
  agentKey: string;
  caseKey: string;
  scenarioName: string;
  inputPrompt: string;
  expectedStatus: string;
  actualStatus: string;
  passed: boolean;
  detailsJson: Record<string, unknown>;
  createdAt: string;
}

export const listAgents = (tenantId: string) =>
  request<AgentDefinition[]>(`/tenants/${tenantId}/agents`);

export const updateAgentConfig = (
  tenantId: string,
  agentId: string,
  payload: {
    enabled?: boolean;
    autonomyLevel?: string;
    requireApprovalWrites?: boolean;
    maxToolCalls?: number;
    maxTokensPerRun?: number;
  },
) =>
  request<AgentDefinition>(`/tenants/${tenantId}/agents/${agentId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const listAgentTools = (tenantId: string) =>
  request<AgentToolDescriptor[]>(`/tenants/${tenantId}/agent-tools`);

export const executeAgent = (
  tenantId: string,
  payload: {
    agentKey?: string;
    input: string;
    branchId?: string;
    customerId?: string;
    conversationId?: string;
    bookingId?: string;
  },
  idempotencyKey?: string,
) =>
  request<AgentExecution>(`/tenants/${tenantId}/agents/execute`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    body: JSON.stringify(payload),
  });

export const listAgentExecutions = (tenantId: string, page = 0, size = 20) =>
  request<PageResponse<AgentExecution>>(
    `/tenants/${tenantId}/agent-executions${buildQuery({ page, size })}`,
  );

export const listExecutionToolCalls = (tenantId: string, executionId: string) =>
  request<AgentToolCall[]>(`/tenants/${tenantId}/agent-executions/${executionId}/tool-calls`);

export const fetchAgentUsageSummary = (tenantId: string) =>
  request<AgentUsageSummary>(`/tenants/${tenantId}/agent-usage/summary`);

export const listAgentApprovals = (tenantId: string, status?: string) =>
  request<AgentApproval[]>(`/tenants/${tenantId}/approvals${buildQuery({ status })}`);

export const decideAgentApproval = (
  tenantId: string,
  approvalId: string,
  payload: { decision: 'APPROVE' | 'REJECT'; note?: string },
) =>
  request<AgentApproval>(`/tenants/${tenantId}/approvals/${approvalId}/decision`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const runAgentEvaluations = (tenantId: string) =>
  request<AgentEvaluationResult[]>(`/tenants/${tenantId}/agent-evaluations/run`, {
    method: 'POST',
  });

export const listAgentEvaluations = (tenantId: string) =>
  request<AgentEvaluationResult[]>(`/tenants/${tenantId}/agent-evaluations`);

// === Sprint 8: Consent-Based Broadcasts & Workflow Automation ===

export type BroadcastStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'REJECTED'
  | 'SCHEDULED'
  | 'RUNNING'
  | 'PAUSED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'FAILED';

export interface BroadcastRuntimeInfo {
  liveSendingEnabled: boolean;
  mode: string;
}

export interface AudienceSegment {
  id: string;
  name: string;
  description: string | null;
  filtersJson: Record<string, string>;
  createdAt: string;
}

export interface RecipientPreviewRow {
  customerId: string;
  customerName: string;
  phone: string | null;
  eligible: boolean;
  exclusionReason: string | null;
}

export interface AudiencePreview {
  totalMatched: number;
  eligibleCount: number;
  excludedNoConsent: number;
  excludedNoPhone: number;
  excludedArchived: number;
  estimatedCostMinor: number;
  currency: string;
  sample: RecipientPreviewRow[];
}

export interface BroadcastCampaign {
  id: string;
  name: string;
  description: string | null;
  segmentId: string | null;
  channelConnectionId: string;
  templateId: string;
  templateParamsJson: Record<string, string>;
  status: BroadcastStatus;
  maxRecipients: number;
  rateLimitPerMinute: number;
  spendingLimitMinor: number;
  estimatedRecipientCount: number;
  estimatedCostMinor: number;
  currency: string;
  scheduledAt: string | null;
  approvalSnapshotSha256: string | null;
  approvedAt: string | null;
  startedAt: string | null;
  completedAt: string | null;
  createdAt: string;
}

export interface BroadcastApproval {
  id: string;
  campaignId: string;
  snapshotJson: Record<string, unknown>;
  snapshotSha256: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'INVALIDATED' | 'EXPIRED';
  requestedBy: string;
  decidedBy: string | null;
  decisionNote: string | null;
  expiresAt: string;
  decidedAt: string | null;
  createdAt: string;
}

export interface BroadcastRecipient {
  id: string;
  customerId: string;
  customerName: string;
  phoneNormalized: string | null;
  status: string;
  skipReason: string | null;
  idempotencyKey: string;
  messageId: string | null;
  providerMessageId: string | null;
  estimatedCostMinor: number;
  dispatchedAt: string | null;
}

export interface BroadcastAnalytics {
  campaignId: string;
  status: BroadcastStatus;
  totalRecipients: number;
  queued: number;
  sent: number;
  delivered: number;
  read: number;
  failed: number;
  skippedConsent: number;
  skippedNoPhone: number;
  skippedLimit: number;
  pendingReconciliation: number;
  deadLetterCount: number;
  estimatedCostMinor: number;
  committedCostMinor: number;
  currency: string;
}

export interface DispatchRunResult {
  claimed: number;
  sent: number;
  skippedConsent: number;
  retried: number;
  deadLettered: number;
  pendingReconciliation: number;
}

export interface DeadLetterJob {
  id: string;
  campaignId: string;
  jobId: string;
  recipientId: string;
  reasonCode: string;
  errorSummary: string | null;
  attemptCount: number;
  resolved: boolean;
  resolutionNote: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface WorkflowDefinition {
  id: string;
  name: string;
  description: string | null;
  triggerEvent: string;
  conditionsJson: Record<string, string>;
  actionsJson: Record<string, string>[];
  enabled: boolean;
  createdAt: string;
}

export interface WorkflowExecution {
  id: string;
  workflowId: string;
  triggerEvent: string;
  sourceRef: string | null;
  status: string;
  summary: string | null;
  startedAt: string;
  completedAt: string | null;
}

export interface WorkflowStep {
  id: string;
  executionId: string;
  stepIndex: number;
  actionType: string;
  status: string;
  detailsJson: Record<string, unknown>;
  errorMessage: string | null;
  executedAt: string;
}

export const fetchBroadcastRuntime = (tenantId: string) =>
  request<BroadcastRuntimeInfo>(`/tenants/${tenantId}/broadcast-runtime`);

export const listSegments = (tenantId: string) =>
  request<AudienceSegment[]>(`/tenants/${tenantId}/segments`);

export const createSegment = (
  tenantId: string,
  payload: { name: string; description?: string; filters: Record<string, string> },
) =>
  request<AudienceSegment>(`/tenants/${tenantId}/segments`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const previewSegment = (tenantId: string, segmentId: string, unitCostMinor = 80, currency = 'INR') =>
  request<AudiencePreview>(
    `/tenants/${tenantId}/segments/${segmentId}/preview${buildQuery({ unitCostMinor, currency })}`,
    { method: 'POST' },
  );

export const listBroadcasts = (tenantId: string) =>
  request<BroadcastCampaign[]>(`/tenants/${tenantId}/broadcasts`);

export const createBroadcast = (
  tenantId: string,
  payload: {
    name: string;
    description?: string;
    segmentId?: string;
    channelConnectionId: string;
    templateId: string;
    templateParams?: Record<string, string>;
    maxRecipients?: number;
    rateLimitPerMinute?: number;
    spendingLimitMinor?: number;
    currency?: string;
    scheduledAt?: string;
  },
) =>
  request<BroadcastCampaign>(`/tenants/${tenantId}/broadcasts`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const previewBroadcast = (tenantId: string, campaignId: string) =>
  request<AudiencePreview>(`/tenants/${tenantId}/broadcasts/${campaignId}/preview`, { method: 'POST' });

export const submitBroadcast = (tenantId: string, campaignId: string) =>
  request<BroadcastApproval>(`/tenants/${tenantId}/broadcasts/${campaignId}/submit`, { method: 'POST' });

export const decideBroadcastApproval = (
  tenantId: string,
  campaignId: string,
  payload: { approvalId: string; approve: boolean; note?: string },
) =>
  request<BroadcastApproval>(`/tenants/${tenantId}/broadcasts/${campaignId}/approve`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const scheduleBroadcast = (tenantId: string, campaignId: string, scheduledAt?: string) =>
  request<BroadcastCampaign>(`/tenants/${tenantId}/broadcasts/${campaignId}/schedule`, {
    method: 'POST',
    body: JSON.stringify(scheduledAt ? { scheduledAt } : {}),
  });

export const dispatchBroadcastNow = (tenantId: string, campaignId: string, batchSize = 25) =>
  request<DispatchRunResult>(
    `/tenants/${tenantId}/broadcasts/${campaignId}/dispatch-now${buildQuery({ batchSize })}`,
    { method: 'POST' },
  );

export const pauseBroadcast = (tenantId: string, campaignId: string) =>
  request<BroadcastCampaign>(`/tenants/${tenantId}/broadcasts/${campaignId}/pause`, { method: 'POST' });

export const resumeBroadcast = (tenantId: string, campaignId: string) =>
  request<BroadcastCampaign>(`/tenants/${tenantId}/broadcasts/${campaignId}/resume`, { method: 'POST' });

export const cancelBroadcast = (tenantId: string, campaignId: string) =>
  request<BroadcastCampaign>(`/tenants/${tenantId}/broadcasts/${campaignId}/cancel`, { method: 'POST' });

export const listBroadcastRecipients = (tenantId: string, campaignId: string) =>
  request<BroadcastRecipient[]>(`/tenants/${tenantId}/broadcasts/${campaignId}/recipients`);

export const listBroadcastApprovals = (tenantId: string) =>
  request<BroadcastApproval[]>(`/tenants/${tenantId}/broadcast-approvals`);

export const fetchBroadcastAnalytics = (tenantId: string, campaignId: string) =>
  request<BroadcastAnalytics>(`/tenants/${tenantId}/broadcasts/${campaignId}/analytics`);

export const listDeadLetters = (tenantId: string) =>
  request<DeadLetterJob[]>(`/tenants/${tenantId}/dead-letters`);

export const resolveDeadLetter = (tenantId: string, deadLetterId: string, note: string) =>
  request<DeadLetterJob>(`/tenants/${tenantId}/dead-letters/${deadLetterId}/resolve`, {
    method: 'POST',
    body: JSON.stringify({ note }),
  });

export const listWorkflows = (tenantId: string) =>
  request<WorkflowDefinition[]>(`/tenants/${tenantId}/workflows`);

export const createWorkflow = (
  tenantId: string,
  payload: {
    name: string;
    description?: string;
    triggerEvent: string;
    conditions?: Record<string, string>;
    actions: Record<string, string>[];
    enabled?: boolean;
  },
) =>
  request<WorkflowDefinition>(`/tenants/${tenantId}/workflows`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const toggleWorkflow = (tenantId: string, workflowId: string, enabled: boolean) =>
  request<WorkflowDefinition>(`/tenants/${tenantId}/workflows/${workflowId}/toggle`, {
    method: 'PATCH',
    body: JSON.stringify({ enabled }),
  });

export const triggerWorkflowManual = (tenantId: string, workflowId: string, sourceRef?: string) =>
  request<WorkflowExecution>(`/tenants/${tenantId}/workflows/${workflowId}/trigger`, {
    method: 'POST',
    body: JSON.stringify({ sourceRef: sourceRef || 'manual-ui' }),
  });

export const listWorkflowExecutions = (tenantId: string) =>
  request<WorkflowExecution[]>(`/tenants/${tenantId}/workflow-executions`);

export const listWorkflowSteps = (tenantId: string, executionId: string) =>
  request<WorkflowStep[]>(`/tenants/${tenantId}/workflow-executions/${executionId}/steps`);

// === Sprint 9: Meta Advertising Integration, Attribution & Organic Social Foundation ===

export type AdCampaignStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'PAUSED'
  | 'ACTIVE'
  | 'COMPLETED'
  | 'REJECTED'
  | 'FAILED'
  | 'CANCELLED';

export interface AdsRuntimeInfo {
  liveSpendingEnabled: boolean;
  mode: string;
}

export interface AdConnection {
  id: string;
  connectionKey: string;
  provider: string;
  displayName: string;
  businessId: string | null;
  apiVersion: string;
  hasAccessToken: boolean;
  hasAppSecret: boolean;
  mockMode: boolean;
  status: string;
  createdAt: string;
}

export interface AdAccount {
  id: string;
  connectionId: string;
  providerAccountId: string;
  accountName: string;
  currency: string;
  timezone: string;
  status: string;
  dailySpendCapMinor: number;
  lastSyncedAt: string | null;
  createdAt: string;
}

export interface AdCampaign {
  id: string;
  adAccountId: string;
  providerCampaignId: string | null;
  name: string;
  objective: string;
  status: AdCampaignStatus;
  budgetType: string;
  budgetMinor: number;
  currency: string;
  audienceJson: Record<string, unknown>;
  placementsJson: string[];
  creativeHeadline: string | null;
  creativeBody: string | null;
  creativeCta: string | null;
  destinationUrl: string | null;
  startAt: string | null;
  endAt: string | null;
  approvalSnapshotSha256: string | null;
  approvedAt: string | null;
  activatedAt: string | null;
  createdAt: string;
}

export interface AdApproval {
  id: string;
  campaignId: string;
  actionType: string;
  snapshotJson: Record<string, unknown>;
  snapshotSha256: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'INVALIDATED' | 'EXPIRED';
  requestedBy: string;
  decidedBy: string | null;
  decisionNote: string | null;
  expiresAt: string;
  decidedAt: string | null;
  createdAt: string;
}

export interface AdSyncJob {
  id: string;
  connectionId: string;
  idempotencyKey: string;
  status: string;
  accountsSynced: number;
  campaignsSynced: number;
  insightsSynced: number;
  errorMessage: string | null;
  startedAt: string;
  completedAt: string | null;
}

export interface LeadAttribution {
  id: string;
  leadId: string;
  customerId: string;
  campaignId: string;
  campaignName: string;
  providerAdId: string | null;
  leadFormId: string | null;
  referralSource: string;
  utmSource: string | null;
  utmMedium: string | null;
  utmCampaign: string | null;
  ctwaClid: string | null;
  attributionConfidence: 'CONFIRMED' | 'ESTIMATED';
  attributedAt: string;
}

export interface ConversionEvent {
  id: string;
  campaignId: string;
  leadAttributionId: string | null;
  customerId: string;
  bookingId: string | null;
  eventType: string;
  confirmationStatus: 'CONFIRMED' | 'ESTIMATED';
  revenueMinor: number;
  currency: string;
  occurredAt: string;
}

export interface CurrencyAnalyticsRow {
  currency: string;
  impressions: number;
  clicks: number;
  spendMinor: number;
  ctrPercent: number | null;
  cpcMinor: number | null;
  attributedLeads: number;
  confirmedLeads: number;
  estimatedLeads: number;
  costPerLeadMinor: number | null;
  attributedBookings: number;
  costPerBookingMinor: number | null;
  confirmedRevenueMinor: number;
  estimatedRevenueMinor: number;
  roas: number | null;
  metricBasis: string;
}

export interface CampaignAnalyticsRow {
  campaignId: string;
  campaignName: string;
  status: AdCampaignStatus;
  currency: string;
  sourceKind: string;
  impressions: number;
  clicks: number;
  spendMinor: number;
  ctrPercent: number | null;
  cpcMinor: number | null;
  attributedLeads: number;
  costPerLeadMinor: number | null;
  attributedBookings: number;
  costPerBookingMinor: number | null;
  confirmedRevenueMinor: number;
  estimatedRevenueMinor: number;
  roas: number | null;
}

export interface AdsAnalyticsResponse {
  liveSpendingEnabled: boolean;
  mode: string;
  totalsByCurrency: CurrencyAnalyticsRow[];
  campaigns: CampaignAnalyticsRow[];
}

export interface SocialPostDraft {
  id: string;
  platform: 'INSTAGRAM' | 'FACEBOOK';
  caption: string;
  mediaUrl: string | null;
  status: string;
  scheduledAt: string | null;
  createdAt: string;
}

export const fetchAdsRuntime = (tenantId: string) =>
  request<AdsRuntimeInfo>(`/tenants/${tenantId}/ads/runtime`);

export const listAdConnections = (tenantId: string) =>
  request<AdConnection[]>(`/tenants/${tenantId}/ads/connections`);

export const createAdConnection = (
  tenantId: string,
  payload: {
    connectionKey: string;
    provider: string;
    displayName: string;
    businessId?: string;
    apiVersion?: string;
    accessToken?: string;
    appSecret?: string;
  },
) =>
  request<AdConnection>(`/tenants/${tenantId}/ads/connections`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listAdAccounts = (tenantId: string) =>
  request<AdAccount[]>(`/tenants/${tenantId}/ads/accounts`);

export const syncAdConnection = (tenantId: string, connectionId: string, idempotencyKey?: string) =>
  request<AdSyncJob>(`/tenants/${tenantId}/ads/sync`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    body: JSON.stringify({ connectionId }),
  });

export const listAdSyncJobs = (tenantId: string) =>
  request<AdSyncJob[]>(`/tenants/${tenantId}/ads/sync-jobs`);

export const listAdCampaigns = (tenantId: string) =>
  request<AdCampaign[]>(`/tenants/${tenantId}/ads/campaigns`);

export const createAdCampaign = (
  tenantId: string,
  payload: {
    adAccountId: string;
    name: string;
    objective: string;
    budgetType?: string;
    budgetMinor: number;
    currency?: string;
    creativeHeadline?: string;
    creativeBody?: string;
  },
) =>
  request<AdCampaign>(`/tenants/${tenantId}/ads/campaigns`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const submitAdCampaign = (tenantId: string, campaignId: string) =>
  request<AdApproval>(`/tenants/${tenantId}/ads/campaigns/${campaignId}/submit`, {
    method: 'POST',
    body: JSON.stringify({ actionType: 'ACTIVATE_CAMPAIGN' }),
  });

export const decideAdApproval = (
  tenantId: string,
  campaignId: string,
  payload: { approvalId: string; approve: boolean; note?: string },
) =>
  request<AdApproval>(`/tenants/${tenantId}/ads/campaigns/${campaignId}/approve`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listAdApprovals = (tenantId: string) =>
  request<AdApproval[]>(`/tenants/${tenantId}/ads/approvals`);

export const activateAdCampaign = (tenantId: string, campaignId: string) =>
  request<AdCampaign>(`/tenants/${tenantId}/ads/campaigns/${campaignId}/activate`, { method: 'POST' });

export const pauseAdCampaign = (tenantId: string, campaignId: string) =>
  request<AdCampaign>(`/tenants/${tenantId}/ads/campaigns/${campaignId}/pause`, { method: 'POST' });

export const fetchAdsAnalytics = (tenantId: string) =>
  request<AdsAnalyticsResponse>(`/tenants/${tenantId}/ads/analytics`);

export const attributeLeadToCampaign = (
  tenantId: string,
  payload: {
    campaignId: string;
    leadId: string;
    customerId: string;
    providerAdId?: string;
    referralSource?: string;
    ctwaClid?: string;
    utmSource?: string;
  },
) =>
  request<LeadAttribution>(`/tenants/${tenantId}/ads/attribution`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listLeadAttributions = (tenantId: string) =>
  request<LeadAttribution[]>(`/tenants/${tenantId}/ads/attribution`);

export const listConversionEvents = (tenantId: string) =>
  request<ConversionEvent[]>(`/tenants/${tenantId}/ads/conversions`);

export const listSocialPosts = (tenantId: string) =>
  request<SocialPostDraft[]>(`/tenants/${tenantId}/social/posts`);

export const createSocialPostDraft = (
  tenantId: string,
  payload: { platform: 'INSTAGRAM' | 'FACEBOOK'; caption: string; mediaUrl?: string },
) =>
  request<SocialPostDraft>(`/tenants/${tenantId}/social/posts`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

// === Sprint 10: Unified Analytics & Customizable Dashboards ===

export interface AnalyticsPeriodMetadata {
  tenantId: string;
  fromDate: string;
  toDate: string;
  fromInstant: string;
  toInstant: string;
  businessTimezone: string;
  computedAt: string;
  dataSource: string;
}

export interface AnalyticsOverview {
  metadata: AnalyticsPeriodMetadata;
  crm: {
    totalCustomers: number;
    activeCustomers: number;
    newCustomers: number;
    totalLeads: number;
    leadsByStatus: Record<string, number>;
    wonLeads: number;
    lostLeads: number;
    leadConversionRatePercent: number | null;
    openPipelineByCurrency: Record<string, number>;
  };
  messaging: {
    totalConversations: number;
    openConversations: number;
    inboundMessages: number;
    outboundMessages: number;
    deliveredMessages: number;
    failedMessages: number;
    suppressedContacts: number;
    estimatedCostMinorByCurrency: Record<string, number>;
  };
  bookings: {
    totalBookings: number;
    pendingBookings: number;
    confirmedBookings: number;
    completedBookings: number;
    cancelledBookings: number;
    noShowBookings: number;
    bookingConversionRatePercent: number | null;
    confirmedValueMinorByCurrency: Record<string, number>;
  };
  broadcasts: {
    totalCampaigns: number;
    scheduledCampaigns: number;
    completedCampaigns: number;
    eligibleRecipients: number;
    sentMessages: number;
    deliveredMessages: number;
    failedMessages: number;
    suppressedRecipients: number;
    estimatedCostMinorByCurrency: Record<string, number>;
  };
  ads: {
    byCurrency: {
      currency: string;
      impressions: number;
      clicks: number;
      spendMinor: number;
      ctrPercent: number | null;
      cpcMinor: number | null;
      attributedLeads: number;
      attributedBookings: number;
      confirmedRevenueMinor: number;
      estimatedRevenueMinor: number;
      roas: number | null;
    }[];
  };
  agents: {
    totalExecutions: number;
    successfulExecutions: number;
    failedExecutions: number;
    pendingApprovals: number;
    approvedActions: number;
    rejectedActions: number;
    toolCalls: number;
    totalTokens: number;
    estimatedCostMicrosByCurrency: Record<string, number>;
  };
}

export interface DashboardTemplate {
  id: string;
  templateKey: string;
  name: string;
  description: string;
  businessType: string;
  layoutJson: { widgetType: string; title: string; metricKey: string; colSpan: number; rowSpan: number }[];
}

export interface DashboardWidget {
  id: string;
  dashboardId: string;
  widgetType: string;
  title: string;
  metricKey: string;
  positionOrder: number;
  colSpan: number;
  rowSpan: number;
  visible: boolean;
  configJson: Record<string, unknown>;
  allowedRolesJson: string[];
}

export interface DashboardRecord {
  id: string;
  ownerUserId: string;
  templateKey: string | null;
  name: string;
  description: string | null;
  visibility: string;
  allowedRolesJson: string[];
  isDefault: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
  widgets: DashboardWidget[];
}

export interface ReportExportRecord {
  id: string;
  domain: string;
  format: string;
  periodFrom: string;
  periodTo: string;
  businessTimezone: string;
  status: string;
  rowCount: number;
  contentCsv: string | null;
  createdAt: string;
}

export const fetchAnalyticsOverview = (
  tenantId: string,
  params: { fromDate?: string; toDate?: string; timezone?: string } = {},
) => request<AnalyticsOverview>(`/tenants/${tenantId}/analytics/overview${buildQuery(params)}`);

export const listDashboardTemplates = (tenantId: string) =>
  request<DashboardTemplate[]>(`/tenants/${tenantId}/dashboards/templates`);

export const listDashboards = (tenantId: string) =>
  request<DashboardRecord[]>(`/tenants/${tenantId}/dashboards`);

export const createDashboard = (
  tenantId: string,
  payload: {
    name: string;
    description?: string;
    templateKey?: string;
    visibility?: string;
    isDefault?: boolean;
  },
) =>
  request<DashboardRecord>(`/tenants/${tenantId}/dashboards`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateDashboardWidget = (
  tenantId: string,
  dashboardId: string,
  widgetId: string,
  payload: { positionOrder?: number; colSpan?: number; rowSpan?: number; visible?: boolean; title?: string },
) =>
  request<DashboardWidget>(`/tenants/${tenantId}/dashboards/${dashboardId}/widgets/${widgetId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const createDashboardWidget = (
  tenantId: string,
  dashboardId: string,
  payload: { widgetType: string; title: string; metricKey: string; colSpan?: number; rowSpan?: number },
) =>
  request<DashboardWidget>(`/tenants/${tenantId}/dashboards/${dashboardId}/widgets`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const deleteDashboardWidget = (tenantId: string, dashboardId: string, widgetId: string) =>
  request<void>(`/tenants/${tenantId}/dashboards/${dashboardId}/widgets/${widgetId}`, {
    method: 'DELETE',
  });

export const createReportExport = (
  tenantId: string,
  payload: { domain: string; fromDate?: string; toDate?: string },
) =>
  request<ReportExportRecord>(`/tenants/${tenantId}/reports/exports`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const listReportExports = (tenantId: string) =>
  request<ReportExportRecord[]>(`/tenants/${tenantId}/reports/exports`);
