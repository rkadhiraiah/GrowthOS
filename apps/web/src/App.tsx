import { useState, useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  Bot,
  CalendarDays,
  CheckCircle2,
  Database,
  LayoutDashboard,
  Menu,
  MessageSquare,
  Moon,
  RefreshCw,
  ShieldCheck,
  Sun,
  Users,
  X,
  AlertCircle,
} from 'lucide-react';
import { API_BASE_URL, fetchBackendHealth } from './lib/api';

const NAV_ITEMS = [
  { label: 'Overview', icon: LayoutDashboard, status: 'Sprint 2', active: true },
  { label: 'Customers & Leads', icon: Users, status: 'Sprint 4', active: false },
  { label: 'Conversations', icon: MessageSquare, status: 'Sprint 5', active: false },
  { label: 'Services & Bookings', icon: CalendarDays, status: 'Sprint 6', active: false },
  { label: 'AI Agents & Approvals', icon: Bot, status: 'Sprint 7', active: false },
  { label: 'Security & Tenants', icon: ShieldCheck, status: 'Sprint 3', active: false },
];

const FOUNDATION_MODULES = [
  'identity',
  'tenant',
  'business',
  'crm',
  'messaging',
  'booking',
  'campaign',
  'analytics',
  'automation',
  'agent',
  'shared',
];

export default function App() {
  const [dark, setDark] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
  }, [dark]);

  const healthQuery = useQuery({
    queryKey: ['backend-health'],
    queryFn: fetchBackendHealth,
  });

  return (
    <div className="min-h-screen flex bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      {/* Sidebar */}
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
          {NAV_ITEMS.map(({ label, icon: Icon, status, active }) => (
            <div
              key={label}
              className={`flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium ${
                active
                  ? 'bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <span className="flex items-center gap-2.5">
                <Icon className="h-4 w-4" />
                {label}
              </span>
              <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                {status}
              </span>
            </div>
          ))}
        </nav>
      </aside>

      {/* Main Content */}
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
                Sprint 2 Foundation Dashboard
              </h1>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Lightweight modular monolith · Zero-cost local setup
              </p>
            </div>
          </div>

          <button
            type="button"
            aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'}
            onClick={() => setDark((prev) => !prev)}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium hover:bg-slate-100 dark:border-slate-700 dark:hover:bg-slate-800"
          >
            {dark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            <span className="hidden sm:inline">{dark ? 'Light' : 'Dark'}</span>
          </button>
        </header>

        <main className="mx-auto w-full max-w-5xl flex-1 space-y-6 p-4 sm:p-6">
          {/* Status Cards */}
          <div className="grid gap-4 md:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Activity className="h-5 w-5 text-blue-600 dark:text-blue-400" />
                  <h2 className="text-sm font-semibold">Backend API Status</h2>
                </div>
                <button
                  type="button"
                  onClick={() => healthQuery.refetch()}
                  className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${healthQuery.isFetching ? 'animate-spin' : ''}`} />
                  Refresh
                </button>
              </div>

              <div className="mt-4">
                {healthQuery.isLoading && (
                  <p className="text-sm text-slate-500">Checking {API_BASE_URL}/health...</p>
                )}

                {healthQuery.isError && (
                  <div className="flex items-start gap-2 rounded-lg bg-amber-50 p-3 text-sm text-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                    <div>
                      <p className="font-medium">Backend offline</p>
                      <p className="mt-0.5 text-xs opacity-90">
                        Start the Spring Boot backend at <code>{API_BASE_URL}/health</code> to inspect live status.
                      </p>
                    </div>
                  </div>
                )}

                {healthQuery.data && (
                  <div className="space-y-3">
                    <div className="flex items-center gap-2 text-emerald-700 dark:text-emerald-400">
                      <CheckCircle2 className="h-5 w-5" />
                      <span className="text-sm font-semibold">
                        {healthQuery.data.status} · {healthQuery.data.service} v{healthQuery.data.version}
                      </span>
                    </div>
                    <dl className="grid grid-cols-2 gap-2 text-xs">
                      <div className="rounded-lg bg-slate-50 p-2.5 dark:bg-slate-800/70">
                        <dt className="text-slate-500 dark:text-slate-400">Profiles</dt>
                        <dd className="mt-0.5 font-medium">
                          {healthQuery.data.activeProfiles.join(', ')}
                        </dd>
                      </div>
                      <div className="rounded-lg bg-slate-50 p-2.5 dark:bg-slate-800/70">
                        <dt className="text-slate-500 dark:text-slate-400">AI Core Mode</dt>
                        <dd className="mt-0.5 font-medium">
                          {healthQuery.data.aiEnabled ? 'Enabled' : 'Disabled (deterministic)'}
                        </dd>
                      </div>
                      {Object.entries(healthQuery.data.adapters).map(([key, value]) => (
                        <div key={key} className="rounded-lg bg-slate-50 p-2.5 dark:bg-slate-800/70">
                          <dt className="capitalize text-slate-500 dark:text-slate-400">{key} adapter</dt>
                          <dd className="mt-0.5 font-medium">{value}</dd>
                        </div>
                      ))}
                    </dl>
                  </div>
                )}
              </div>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center gap-2">
                <Database className="h-5 w-5 text-blue-600 dark:text-blue-400" />
                <h2 className="text-sm font-semibold">Environment &amp; Database</h2>
              </div>
              <ul className="mt-4 space-y-2 text-sm text-slate-600 dark:text-slate-300">
                <li>• PostgreSQL + Flyway V1 schema prepared for multi-tenant isolation.</li>
                <li>• Local Docker Compose defaults to PostgreSQL only (512 MB cap).</li>
                <li>• Core business operations require zero paid APIs or AI inference.</li>
                <li>• Sprint 3+ features (Auth, CRM, WhatsApp, Booking) intentionally pending.</li>
              </ul>
            </section>
          </div>

          {/* Modular Monolith Packages */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <h2 className="text-sm font-semibold">Backend Modules (Spring Modulith Boundaries)</h2>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Canonical packages scaffolded under <code>com.growthos.*</code> in <code>services/backend</code>.
            </p>
            <div className="mt-4 flex flex-wrap gap-2">
              {FOUNDATION_MODULES.map((mod) => (
                <span
                  key={mod}
                  className="rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-medium text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
                >
                  {mod}
                </span>
              ))}
            </div>
          </section>
        </main>
      </div>
    </div>
  );
}
