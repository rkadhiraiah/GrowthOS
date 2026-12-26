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
