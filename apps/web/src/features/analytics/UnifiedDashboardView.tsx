import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowDown,
  ArrowUp,
  Download,
  EyeOff,
  LayoutGrid,
  Plus,
  Sparkles,
  Trash2,
} from 'lucide-react';
import {
  createDashboard,
  createDashboardWidget,
  createReportExport,
  deleteDashboardWidget,
  fetchAnalyticsOverview,
  listDashboards,
  listDashboardTemplates,
  listReportExports,
  updateDashboardWidget,
  type AnalyticsOverview,
  type DashboardWidget,
  type TenantSummary,
} from '../../lib/api';

type SubTab = 'overview' | 'customize' | 'templates' | 'exports';

function renderWidgetBody(w: DashboardWidget, ov?: AnalyticsOverview) {
  if (!ov) return <p className="text-xs text-slate-400">Loading metrics...</p>;
  switch (w.metricKey) {
    case 'crm.customers':
      return (
        <div className="grid grid-cols-3 gap-2 text-xs">
          <div><span className="text-slate-500">Customers</span><p className="text-lg font-bold">{ov.crm.totalCustomers}</p></div>
          <div><span className="text-slate-500">Active</span><p className="text-lg font-bold">{ov.crm.activeCustomers}</p></div>
          <div><span className="text-slate-500">Leads</span><p className="text-lg font-bold">{ov.crm.totalLeads}</p></div>
        </div>
      );
    case 'crm.leads_by_status':
      return (
        <div className="flex flex-wrap gap-2 text-xs">
          {Object.keys(ov.crm.leadsByStatus).length === 0 ? (
            <span className="text-slate-500">No leads in range</span>
          ) : (
            Object.entries(ov.crm.leadsByStatus).map(([k, v]) => (
              <span key={k} className="rounded bg-slate-100 px-2 py-1 font-medium dark:bg-slate-800">
                {k}: <strong>{v}</strong>
              </span>
            ))
          )}
        </div>
      );
    case 'messaging.summary':
      return (
        <div className="grid grid-cols-3 gap-2 text-xs">
          <div><span className="text-slate-500">Chats</span><p className="text-lg font-bold">{ov.messaging.totalConversations}</p></div>
          <div><span className="text-slate-500">Inbound</span><p className="text-lg font-bold">{ov.messaging.inboundMessages}</p></div>
          <div><span className="text-slate-500">Suppressed</span><p className="text-lg font-bold">{ov.messaging.suppressedContacts}</p></div>
        </div>
      );
    case 'bookings.summary':
      return (
        <div className="grid grid-cols-3 gap-2 text-xs">
          <div><span className="text-slate-500">Bookings</span><p className="text-lg font-bold">{ov.bookings.totalBookings}</p></div>
          <div><span className="text-slate-500">Confirmed</span><p className="text-lg font-bold">{ov.bookings.confirmedBookings}</p></div>
          <div><span className="text-slate-500">Conv %</span><p className="text-lg font-bold">{ov.bookings.bookingConversionRatePercent ?? '—'}</p></div>
        </div>
      );
    case 'bookings.revenue': {
      const entries = Object.entries(ov.bookings.confirmedValueMinorByCurrency);
      return entries.length === 0 ? (
        <p className="text-xs text-slate-500">No confirmed booking revenue in range</p>
      ) : (
        <div className="space-y-1 text-sm font-semibold">
          {entries.map(([curr, amt]) => (
            <p key={curr}>{(amt / 100).toFixed(2)} {curr}</p>
          ))}
        </div>
      );
    }
    case 'broadcasts.summary':
      return (
        <div className="grid grid-cols-3 gap-2 text-xs">
          <div><span className="text-slate-500">Campaigns</span><p className="text-lg font-bold">{ov.broadcasts.totalCampaigns}</p></div>
          <div><span className="text-slate-500">Sent</span><p className="text-lg font-bold">{ov.broadcasts.sentMessages}</p></div>
          <div><span className="text-slate-500">Skipped</span><p className="text-lg font-bold">{ov.broadcasts.suppressedRecipients}</p></div>
        </div>
      );
    case 'ads.summary':
    case 'ads.roas':
    case 'ads.conversions':
      return ov.ads.byCurrency.length === 0 ? (
        <p className="text-xs text-slate-500">No ad data synced yet</p>
      ) : (
        <div className="space-y-1 text-xs">
          {ov.ads.byCurrency.map((r) => (
            <div key={r.currency} className="flex flex-wrap gap-3">
              <span>Spend: <strong>{(r.spendMinor / 100).toFixed(2)} {r.currency}</strong></span>
              <span>Leads: <strong>{r.attributedLeads}</strong></span>
              <span>Confirmed Rev: <strong>{(r.confirmedRevenueMinor / 100).toFixed(2)} {r.currency}</strong></span>
              <span>ROAS: <strong>{r.roas ?? '—'}x</strong></span>
            </div>
          ))}
        </div>
      );
    case 'agents.summary':
      return (
        <div className="grid grid-cols-3 gap-2 text-xs">
          <div><span className="text-slate-500">Runs</span><p className="text-lg font-bold">{ov.agents.totalExecutions}</p></div>
          <div><span className="text-slate-500">Pending App</span><p className="text-lg font-bold">{ov.agents.pendingApprovals}</p></div>
          <div><span className="text-slate-500">Tokens</span><p className="text-lg font-bold">{ov.agents.totalTokens}</p></div>
        </div>
      );
    default:
      return <p className="text-xs text-slate-500">{w.metricKey}</p>;
  }
}

export default function UnifiedDashboardView({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [subTab, setSubTab] = useState<SubTab>('overview');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [selectedDashId, setSelectedDashId] = useState<string | null>(null);
  const [newDashName, setNewDashName] = useState('');
  const [exportDomain, setExportDomain] = useState('OVERVIEW');
  const [newWidgetTitle, setNewWidgetTitle] = useState('');
  const [newWidgetMetric, setNewWidgetMetric] = useState('crm.customers');
  const [error, setError] = useState<string | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const overviewQuery = useQuery({
    queryKey: ['an-overview', tenant.id, fromDate, toDate],
    queryFn: () => fetchAnalyticsOverview(tenant.id, { fromDate: fromDate || undefined, toDate: toDate || undefined }),
  });
  const templatesQuery = useQuery({
    queryKey: ['an-templates', tenant.id],
    queryFn: () => listDashboardTemplates(tenant.id),
  });
  const dashboardsQuery = useQuery({
    queryKey: ['an-dashboards', tenant.id],
    queryFn: () => listDashboards(tenant.id),
  });
  const exportsQuery = useQuery({
    queryKey: ['an-exports', tenant.id],
    queryFn: () => listReportExports(tenant.id),
    enabled: subTab === 'exports',
  });

  const dashboards = dashboardsQuery.data ?? [];
  const activeDash = dashboards.find((d) => d.id === selectedDashId) ?? dashboards.find((d) => d.isDefault) ?? dashboards[0] ?? null;

  const createDashMutation = useMutation({
    mutationFn: ({ name, templateKey }: { name: string; templateKey?: string }) =>
      createDashboard(tenant.id, { name, templateKey, visibility: 'TENANT_SHARED', isDefault: dashboards.length === 0 }),
    onSuccess: async (created) => {
      setSelectedDashId(created.id);
      setNewDashName('');
      setSubTab('customize');
      setBanner(`Dashboard "${created.name}" created.`);
      setError(null);
      await qc.invalidateQueries({ queryKey: ['an-dashboards', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const moveWidgetMutation = useMutation({
    mutationFn: ({ dashboardId, widgetId, patch }: { dashboardId: string; widgetId: string; patch: { positionOrder?: number; colSpan?: number; visible?: boolean } }) =>
      updateDashboardWidget(tenant.id, dashboardId, widgetId, patch),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['an-dashboards', tenant.id] }),
    onError: (err: Error) => setError(err.message),
  });

  const addWidgetMutation = useMutation({
    mutationFn: () =>
      createDashboardWidget(tenant.id, activeDash!.id, {
        widgetType: 'KPI_CARD',
        title: newWidgetTitle.trim(),
        metricKey: newWidgetMetric,
        colSpan: 6,
      }),
    onSuccess: async () => {
      setNewWidgetTitle('');
      setError(null);
      await qc.invalidateQueries({ queryKey: ['an-dashboards', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const deleteWidgetMutation = useMutation({
    mutationFn: ({ dashboardId, widgetId }: { dashboardId: string; widgetId: string }) =>
      deleteDashboardWidget(tenant.id, dashboardId, widgetId),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['an-dashboards', tenant.id] }),
    onError: (err: Error) => setError(err.message),
  });

  const exportMutation = useMutation({
    mutationFn: () => createReportExport(tenant.id, { domain: exportDomain, fromDate: fromDate || undefined, toDate: toDate || undefined }),
    onSuccess: async (exp) => {
      setBanner(`Exported ${exp.rowCount} row(s) as CSV (${exp.domain}).`);
      setError(null);
      await qc.invalidateQueries({ queryKey: ['an-exports', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const ov = overviewQuery.data;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Unified Analytics &amp; Dashboards</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Cross-module KPIs in <strong>{ov?.metadata.businessTimezone ?? tenant.defaultTimezone}</strong> · works independently of AI.
          </p>
        </div>
        <div className="inline-flex flex-wrap rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900" role="tablist" aria-label="Analytics sections">
          {([
            { id: 'overview', label: 'Overview', icon: Sparkles },
            { id: 'customize', label: 'My Dashboards', icon: LayoutGrid },
            { id: 'templates', label: 'Templates', icon: Plus },
            { id: 'exports', label: 'Exports', icon: Download },
          ] as const).map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={subTab === id}
              onClick={() => setSubTab(id)}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium ${
                subTab === id ? 'bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300' : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs dark:border-slate-800 dark:bg-slate-900">
        <label className="flex items-center gap-1.5">
          From
          <input type="date" aria-label="From date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="rounded border border-slate-200 px-2 py-1 dark:border-slate-700 dark:bg-slate-950" />
        </label>
        <label className="flex items-center gap-1.5">
          To
          <input type="date" aria-label="To date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="rounded border border-slate-200 px-2 py-1 dark:border-slate-700 dark:bg-slate-950" />
        </label>
        {ov && <span className="ml-auto text-slate-500">Range: {ov.metadata.fromDate} → {ov.metadata.toDate} ({ov.metadata.businessTimezone})</span>}
      </div>

      {error && <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">{error}</div>}
      {banner && <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">{banner}</div>}

      {subTab === 'overview' && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <MetricCard title="CRM & Leads" value={ov ? `${ov.crm.totalCustomers} customers · ${ov.crm.totalLeads} leads` : '—'} detail={ov ? `${ov.crm.wonLeads} won · ${ov.crm.leadConversionRatePercent ?? 0}% conv` : ''} />
          <MetricCard title="WhatsApp Messaging" value={ov ? `${ov.messaging.totalConversations} chats` : '—'} detail={ov ? `${ov.messaging.inboundMessages} in · ${ov.messaging.outboundMessages} out · ${ov.messaging.suppressedContacts} opted out` : ''} />
          <MetricCard title="Bookings & Revenue" value={ov ? `${ov.bookings.totalBookings} bookings` : '—'} detail={ov ? `${ov.bookings.confirmedBookings} confirmed · ${Object.entries(ov.bookings.confirmedValueMinorByCurrency).map(([c, v]) => `${(v / 100).toFixed(2)} ${c}`).join(', ') || '0 revenue'}` : ''} />
          <MetricCard title="Broadcasts" value={ov ? `${ov.broadcasts.totalCampaigns} campaigns` : '—'} detail={ov ? `${ov.broadcasts.sentMessages} sent · ${ov.broadcasts.suppressedRecipients} suppressed` : ''} />
          <MetricCard title="Meta Ads & ROAS" value={ov && ov.ads.byCurrency.length > 0 ? ov.ads.byCurrency.map((r) => `${(r.spendMinor / 100).toFixed(2)} ${r.currency}`).join(' / ') : '0 spend'} detail={ov && ov.ads.byCurrency.length > 0 ? ov.ads.byCurrency.map((r) => `${r.attributedLeads} leads · ROAS ${r.roas ?? '—'}x`).join(' | ') : 'No synced insights'} />
          <MetricCard title="AI Agents & Approvals" value={ov ? `${ov.agents.totalExecutions} runs` : '—'} detail={ov ? `${ov.agents.pendingApprovals} pending · ${ov.agents.toolCalls} tool calls` : ''} />
        </div>
      )}

      {subTab === 'templates' && (
        <div className="space-y-4">
          <div className="flex flex-wrap gap-2">
            <input
              type="text"
              aria-label="New dashboard name"
              value={newDashName}
              onChange={(e) => setNewDashName(e.target.value)}
              placeholder="Optional custom name..."
              className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </div>
          <div className="grid gap-3 md:grid-cols-2">
            {(templatesQuery.data ?? []).map((tpl) => (
              <div key={tpl.id} className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-semibold">{tpl.name}</h3>
                  <span className="rounded bg-blue-50 px-2 py-0.5 text-[10px] font-semibold text-blue-700 dark:bg-blue-950/60 dark:text-blue-300">{tpl.businessType}</span>
                </div>
                <p className="text-xs text-slate-500">{tpl.description}</p>
                <p className="text-[11px] text-slate-400">{tpl.layoutJson.length} approved widgets</p>
                <button
                  type="button"
                  onClick={() => createDashMutation.mutate({ name: newDashName.trim() || `${tpl.name} Dashboard`, templateKey: tpl.templateKey })}
                  className="rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-700"
                >
                  Use Template
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {subTab === 'customize' && (
        <div className="space-y-4">
          {dashboards.length === 0 ? (
            <div className="rounded-xl border border-slate-200 bg-white p-4 text-xs text-slate-500 dark:border-slate-800 dark:bg-slate-900">
              No saved dashboards yet. Pick one from the <strong>Templates</strong> tab to get started.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center gap-2">
                <select
                  aria-label="Selected dashboard"
                  value={activeDash?.id ?? ''}
                  onChange={(e) => setSelectedDashId(e.target.value)}
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
                >
                  {dashboards.map((d) => <option key={d.id} value={d.id}>{d.name} ({d.visibility})</option>)}
                </select>
                {activeDash && <span className="text-xs text-slate-500">v{activeDash.version} · {activeDash.widgets.length} widget(s)</span>}
              </div>

              {activeDash && (
                <>
                  <form
                    onSubmit={(e: FormEvent) => { e.preventDefault(); if (newWidgetTitle.trim()) addWidgetMutation.mutate(); }}
                    className="flex flex-wrap gap-2 rounded-xl border border-slate-200 bg-white p-3 text-xs dark:border-slate-800 dark:bg-slate-900"
                  >
                    <input type="text" required placeholder="Widget title" value={newWidgetTitle} onChange={(e) => setNewWidgetTitle(e.target.value)} className="rounded border border-slate-200 px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-950" />
                    <select aria-label="Widget metric" value={newWidgetMetric} onChange={(e) => setNewWidgetMetric(e.target.value)} className="rounded border border-slate-200 px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-950">
                      <option value="crm.customers">crm.customers</option>
                      <option value="crm.leads_by_status">crm.leads_by_status</option>
                      <option value="messaging.summary">messaging.summary</option>
                      <option value="bookings.summary">bookings.summary</option>
                      <option value="bookings.revenue">bookings.revenue</option>
                      <option value="broadcasts.summary">broadcasts.summary</option>
                      <option value="ads.roas">ads.roas</option>
                      <option value="agents.summary">agents.summary</option>
                    </select>
                    <button type="submit" className="inline-flex items-center gap-1 rounded bg-blue-600 px-3 py-1.5 font-semibold text-white hover:bg-blue-700">
                      <Plus className="h-3 w-3" /> Add Widget
                    </button>
                  </form>

                  <div className="grid grid-cols-12 gap-3">
                    {activeDash.widgets.map((w, idx) => (
                      <div
                        key={w.id}
                        style={{ gridColumn: `span ${Math.min(12, Math.max(4, w.colSpan))} / span ${Math.min(12, Math.max(4, w.colSpan))}` }}
                        className={`rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900 ${w.visible ? '' : 'opacity-50'}`}
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div>
                            <h4 className="text-sm font-semibold">{w.title}</h4>
                            <p className="text-[10px] text-slate-400">{w.widgetType} · {w.metricKey} · span {w.colSpan}</p>
                          </div>
                          <div className="flex items-center gap-1">
                            <button type="button" aria-label={`Move ${w.title} up`} onClick={() => moveWidgetMutation.mutate({ dashboardId: activeDash.id, widgetId: w.id, patch: { positionOrder: Math.max(0, idx - 1) } })} className="rounded border border-slate-200 p-1 hover:bg-slate-50 dark:border-slate-700"><ArrowUp className="h-3 w-3" /></button>
                            <button type="button" aria-label={`Move ${w.title} down`} onClick={() => moveWidgetMutation.mutate({ dashboardId: activeDash.id, widgetId: w.id, patch: { positionOrder: idx + 1 } })} className="rounded border border-slate-200 p-1 hover:bg-slate-50 dark:border-slate-700"><ArrowDown className="h-3 w-3" /></button>
                            <button type="button" aria-label={`Resize ${w.title}`} onClick={() => moveWidgetMutation.mutate({ dashboardId: activeDash.id, widgetId: w.id, patch: { colSpan: w.colSpan === 12 ? 6 : 12 } })} className="rounded border border-slate-200 px-1.5 py-0.5 text-[10px] hover:bg-slate-50 dark:border-slate-700">{w.colSpan === 12 ? '½' : 'Full'}</button>
                            <button type="button" aria-label={`Toggle ${w.title} visibility`} onClick={() => moveWidgetMutation.mutate({ dashboardId: activeDash.id, widgetId: w.id, patch: { visible: !w.visible } })} className="rounded border border-slate-200 p-1 hover:bg-slate-50 dark:border-slate-700"><EyeOff className="h-3 w-3" /></button>
                            <button type="button" aria-label={`Delete ${w.title}`} onClick={() => deleteWidgetMutation.mutate({ dashboardId: activeDash.id, widgetId: w.id })} className="rounded border border-rose-200 p-1 text-rose-600 hover:bg-rose-50"><Trash2 className="h-3 w-3" /></button>
                          </div>
                        </div>
                        {renderWidgetBody(w, ov)}
                      </div>
                    ))}
                  </div>
                </>
              )}
            </>
          )}
        </div>
      )}

      {subTab === 'exports' && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center gap-2 rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
            <select aria-label="Export domain" value={exportDomain} onChange={(e) => setExportDomain(e.target.value)} className="rounded-lg border border-slate-200 px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950">
              <option value="OVERVIEW">OVERVIEW</option>
              <option value="CRM">CRM</option>
              <option value="MESSAGING">MESSAGING</option>
              <option value="BOOKINGS">BOOKINGS</option>
              <option value="BROADCASTS">BROADCASTS</option>
              <option value="ADS">ADS</option>
              <option value="AGENTS">AGENTS</option>
            </select>
            <button type="button" onClick={() => exportMutation.mutate()} disabled={exportMutation.isPending} className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50">
              <Download className="h-3.5 w-3.5" /> Generate CSV Export
            </button>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 text-xs dark:border-slate-800 dark:bg-slate-900">
            <h3 className="text-sm font-semibold">Export History (Zero Raw PII)</h3>
            {(exportsQuery.data ?? []).length === 0 ? (
              <p className="text-slate-500">No exports generated yet.</p>
            ) : (
              (exportsQuery.data ?? []).map((ex) => (
                <div key={ex.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 dark:border-slate-800">
                  <span><strong>{ex.domain}</strong> · {ex.rowCount} rows · {ex.businessTimezone}</span>
                  <span className="rounded bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-700">{ex.status}</span>
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function MetricCard({ title, value, detail }: { title: string; value: string; detail: string }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-1 dark:border-slate-800 dark:bg-slate-900">
      <p className="text-xs font-medium text-slate-500">{title}</p>
      <p className="text-lg font-bold">{value}</p>
      <p className="text-[11px] text-slate-500">{detail}</p>
    </div>
  );
}
