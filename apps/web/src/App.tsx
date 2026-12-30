import { useState, useEffect } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Activity,
  BarChart3,
  Bot,
  CalendarDays,
  CheckCircle2,
  LayoutDashboard,
  LayoutGrid,
  LogOut,
  Megaphone,
  Menu,
  MessageSquare,
  Moon,
  Plus,
  RefreshCw,
  Send,
  ShieldCheck,
  Sun,
  Target,
  Users,
  X,
  AlertCircle,
} from 'lucide-react';
import {
  API_BASE_URL,
  fetchBackendHealth,
  fetchCurrentUser,
  listTenants,
  logoutUser,
  switchTenant,
  type TenantSummary,
  type UserSummary,
} from './lib/api';
import AuthView from './features/auth/AuthView';
import OnboardingView from './features/tenant/OnboardingView';
import WorkspacePanel from './features/tenant/WorkspacePanel';
import CrmDashboardView from './features/crm/CrmDashboardView';
import CustomersView from './features/crm/CustomersView';
import LeadsView from './features/crm/LeadsView';
import MessagingView from './features/messaging/MessagingView';
import BookingView from './features/booking/BookingView';
import AgentsView from './features/agent/AgentsView';
import BroadcastsView from './features/broadcast/BroadcastsView';
import AdsView from './features/ads/AdsView';
import UnifiedDashboardView from './features/analytics/UnifiedDashboardView';

type ActiveTab = 'overview' | 'crm-dashboard' | 'customers' | 'leads' | 'conversations' | 'bookings' | 'agents' | 'broadcasts' | 'ads' | 'workspace';

const ACTIVE_NAV: { id: ActiveTab; label: string; icon: typeof Users }[] = [
  { id: 'overview', label: 'Unified Dashboard', icon: LayoutGrid },
  { id: 'crm-dashboard', label: 'CRM Dashboard', icon: BarChart3 },
  { id: 'customers', label: 'Customers', icon: Users },
  { id: 'leads', label: 'Leads', icon: Target },
  { id: 'conversations', label: 'Conversations', icon: MessageSquare },
  { id: 'bookings', label: 'Services & Bookings', icon: CalendarDays },
  { id: 'broadcasts', label: 'Broadcasts & Automation', icon: Send },
  { id: 'ads', label: 'Meta Ads & Attribution', icon: Megaphone },
  { id: 'agents', label: 'AI Agents & Approvals', icon: Bot },
  { id: 'workspace', label: 'Workspace & Team', icon: LayoutDashboard },
];

const UPCOMING_NAV: { label: string; icon: typeof Users; status: string }[] = [];

export default function App() {
  const queryClient = useQueryClient();
  const [dark, setDark] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [activeTenantId, setActiveTenantId] = useState<string | null>(() => {
    try { return sessionStorage.getItem('growthos.activeTenantId'); } catch { return null; }
  });
  const [showNewBusiness, setShowNewBusiness] = useState(false);
  const [activeTab, setActiveTab] = useState<ActiveTab>('crm-dashboard');

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
  }, [dark]);

  const healthQuery = useQuery({
    queryKey: ['backend-health'],
    queryFn: fetchBackendHealth,
  });

  const meQuery = useQuery({
    queryKey: ['auth-me'],
    queryFn: fetchCurrentUser,
    retry: false,
  });

  const user: UserSummary | null = meQuery.data ?? null;

  const tenantsQuery = useQuery({
    queryKey: ['tenants'],
    queryFn: listTenants,
    enabled: Boolean(user),
  });

  const tenants: TenantSummary[] = tenantsQuery.data ?? [];
  const activeTenant = tenants.find((t) => t.id === activeTenantId) ?? tenants[0] ?? null;

  async function handleAuthenticated(authenticatedUser: UserSummary) {
    queryClient.setQueryData(['auth-me'], authenticatedUser);
    await queryClient.invalidateQueries({ queryKey: ['tenants'] });
  }

  async function handleLogout() {
    try {
      await logoutUser();
    } finally {
      setActiveTenantId(null);
      setShowNewBusiness(false);
      try { sessionStorage.removeItem('growthos.activeTenantId'); } catch {}
      queryClient.clear();
      queryClient.setQueryData(['auth-me'], null);
      await queryClient.invalidateQueries({ queryKey: ['backend-health'] });
    }
  }

  async function handleSwitchTenant(tenantId: string) {
    await switchTenant(tenantId);
    setActiveTenantId(tenantId);
    try { sessionStorage.setItem('growthos.activeTenantId', tenantId); } catch {}
    setShowNewBusiness(false);
    // Drop all cached tenant-scoped queries on workspace switch (NFR-001).
    ['branches', 'memberships', 'audit-logs', 'crm-summary', 'crm-customers', 'crm-customers-options',
      'crm-customer-notes', 'crm-leads', 'crm-lead-activities', 'crm-lead-assignments', 'crm-assignees',
      'wa-channels', 'wa-conversations', 'wa-messages', 'wa-templates', 'wa-consents', 'wa-summary',
      'bk-summary', 'bk-categories', 'bk-services', 'bk-resources', 'bk-res-avail', 'bk-res-timeoff',
      'bk-branch-hours', 'bk-list', 'bk-slots', 'bk-resched-slots', 'bk-history', 'bk-reschedules',
      'ai-usage', 'ai-executions', 'ai-tool-calls', 'ai-approvals', 'ai-agents', 'ai-tools', 'ai-evals',
      'bc-runtime', 'bc-segments', 'bc-campaigns', 'bc-approvals', 'bc-analytics', 'bc-recipients', 'bc-dead-letters',
      'wf-defs', 'wf-execs',
      'ads-runtime', 'ads-connections', 'ads-accounts', 'ads-sync-jobs', 'ads-campaigns',
      'ads-approvals', 'ads-analytics', 'ads-attributions', 'ads-conversions', 'social-posts',
      'an-overview', 'an-templates', 'an-dashboards', 'an-exports']
      .forEach((key) => queryClient.removeQueries({ queryKey: [key] }));
  }

  async function handleBusinessCreated(created: TenantSummary) {
    setShowNewBusiness(false);
    setActiveTenantId(created.id);
    try { sessionStorage.setItem('growthos.activeTenantId', created.id); } catch {}
    setActiveTab('crm-dashboard');
    await queryClient.invalidateQueries({ queryKey: ['tenants'] });
  }

  return (
    <div className="min-h-screen flex bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      <aside
        className={`fixed inset-y-0 left-0 z-30 w-64 transform border-r border-slate-200 bg-white transition-transform dark:border-slate-800 dark:bg-slate-900 lg:static lg:translate-x-0 ${
          mobileMenuOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex h-16 items-center justify-between border-b border-slate-200 px-5 dark:border-slate-800">
          <span className="text-lg font-bold tracking-tight text-blue-600 dark:text-blue-400">
            GrowthOS
          </span>
          <button
            type="button"
            aria-label="Close navigation menu"
            className="rounded-md p-1 text-slate-500 hover:bg-slate-100 lg:hidden dark:hover:bg-slate-800"
            onClick={() => setMobileMenuOpen(false)}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav className="space-y-1 p-3" aria-label="Primary navigation">
          {ACTIVE_NAV.map(({ id, label, icon: Icon }) => (
            <button
              type="button"
              key={id}
              onClick={() => { setActiveTab(id); setShowNewBusiness(false); setMobileMenuOpen(false); }}
              className={`flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-sm font-medium ${
                activeTab === id && !showNewBusiness
                  ? 'bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300'
                  : 'text-slate-700 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
              }`}
            >
              <Icon className="h-4 w-4" />
              {label}
            </button>
          ))}

          <div className="my-2 border-t border-slate-200 pt-2 dark:border-slate-800">
            {UPCOMING_NAV.map(({ label, icon: Icon, status }) => (
              <div
                key={label}
                className="flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium text-slate-400"
              >
                <span className="flex items-center gap-2.5">
                  <Icon className="h-4 w-4" />
                  {label}
                </span>
                <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-slate-500 dark:bg-slate-800 dark:text-slate-400">
                  {status}
                </span>
              </div>
            ))}
          </div>
        </nav>

        {user && tenants.length > 0 && (
          <div className="border-t border-slate-200 p-3 dark:border-slate-800">
            <p className="mb-2 px-1 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
              Businesses
            </p>
            <select
              aria-label="Active business"
              value={activeTenant?.id ?? ''}
              onChange={(e) => handleSwitchTenant(e.target.value)}
              className="w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              {tenants.map((t) => (
                <option key={t.id} value={t.id}>{t.name}</option>
              ))}
            </select>
            <button
              type="button"
              onClick={() => setShowNewBusiness(true)}
              className="mt-2 inline-flex w-full items-center justify-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              <Plus className="h-3.5 w-3.5" /> New Business
            </button>
          </div>
        )}
      </aside>

      <div className="flex flex-1 flex-col min-w-0">
        <header className="flex h-16 items-center justify-between border-b border-slate-200 bg-white px-4 sm:px-6 dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center gap-3">
            <button
              type="button"
              aria-label="Open navigation menu"
              className="rounded-md p-1.5 text-slate-600 hover:bg-slate-100 lg:hidden dark:text-slate-300 dark:hover:bg-slate-800"
              onClick={() => setMobileMenuOpen(true)}
            >
              <Menu className="h-5 w-5" />
            </button>
            <div>
              <h1 className="text-base font-semibold sm:text-lg">
                GrowthOS Workspace
              </h1>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {user ? `Signed in as ${user.fullName} (${user.email})` : 'Sprint 10 · Unified Analytics & Dashboards'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {user && (
              <button
                type="button"
                onClick={handleLogout}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium hover:bg-slate-100 dark:border-slate-700 dark:hover:bg-slate-800"
              >
                <LogOut className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Sign Out</span>
              </button>
            )}
            <button
              type="button"
              aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'}
              onClick={() => setDark((prev) => !prev)}
              className="inline-flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium hover:bg-slate-100 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              {dark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
              <span className="hidden sm:inline">{dark ? 'Light' : 'Dark'}</span>
            </button>
          </div>
        </header>

        <main className="mx-auto w-full max-w-6xl flex-1 space-y-6 p-4 sm:p-6">
          <section className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <div className="flex items-center gap-2">
              <Activity className="h-4 w-4 text-blue-600 dark:text-blue-400" />
              {healthQuery.isLoading && <span className="text-slate-500">Checking {API_BASE_URL}/health...</span>}
              {healthQuery.isError && (
                <span className="inline-flex items-center gap-1.5 text-amber-700 dark:text-amber-300">
                  <AlertCircle className="h-4 w-4" />
                  Backend offline ({API_BASE_URL}/health)
                </span>
              )}
              {healthQuery.data && (
                <span className="inline-flex items-center gap-1.5 text-emerald-700 dark:text-emerald-400">
                  <CheckCircle2 className="h-4 w-4" />
                  <strong>{healthQuery.data.status}</strong> · {healthQuery.data.service} v{healthQuery.data.version} · profiles: {healthQuery.data.activeProfiles.join(', ')}
                </span>
              )}
            </div>
            <button
              type="button"
              onClick={() => healthQuery.refetch()}
              className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2 py-1 hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              <RefreshCw className={`h-3 w-3 ${healthQuery.isFetching ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </section>

          {!user ? (
            <AuthView onAuthenticated={handleAuthenticated} />
          ) : showNewBusiness || (!tenantsQuery.isLoading && tenants.length === 0) ? (
            <OnboardingView onCreated={handleBusinessCreated} />
          ) : activeTenant ? (
            activeTab === 'overview' ? (
              <UnifiedDashboardView tenant={activeTenant} />
            ) : activeTab === 'crm-dashboard' ? (
              <CrmDashboardView tenantId={activeTenant.id} />
            ) : activeTab === 'customers' ? (
              <CustomersView tenant={activeTenant} user={user} />
            ) : activeTab === 'leads' ? (
              <LeadsView tenant={activeTenant} />
            ) : activeTab === 'conversations' ? (
              <MessagingView tenant={activeTenant} />
            ) : activeTab === 'bookings' ? (
              <BookingView tenant={activeTenant} />
            ) : activeTab === 'broadcasts' ? (
              <BroadcastsView tenant={activeTenant} />
            ) : activeTab === 'ads' ? (
              <AdsView tenant={activeTenant} />
            ) : activeTab === 'agents' ? (
              <AgentsView tenant={activeTenant} />
            ) : (
              <WorkspacePanel
                tenant={activeTenant}
                onTenantUpdated={() => queryClient.invalidateQueries({ queryKey: ['tenants'] })}
              />
            )
          ) : (
            <div className="flex items-center gap-2 text-sm text-slate-500">
              <ShieldCheck className="h-4 w-4 animate-pulse" />
              Loading workspace...
            </div>
          )}
        </main>
      </div>
    </div>
  );
}
