import { useQuery } from '@tanstack/react-query';
import { BarChart3, TrendingUp, Users, AlertCircle, Target } from 'lucide-react';
import { fetchCrmSummary, type LeadStatus } from '../../lib/api';

const STATUS_ORDER: LeadStatus[] = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON', 'LOST'];

interface CrmDashboardViewProps {
  tenantId: string;
}

export default function CrmDashboardView({ tenantId }: CrmDashboardViewProps) {
  const summaryQuery = useQuery({
    queryKey: ['crm-summary', tenantId],
    queryFn: () => fetchCrmSummary(tenantId),
  });

  if (summaryQuery.isLoading) {
    return (
      <div className="rounded-xl border border-slate-200 bg-white p-6 text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900">
        Loading CRM metrics...
      </div>
    );
  }

  if (summaryQuery.isError || !summaryQuery.data) {
    return (
      <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-200">
        <AlertCircle className="h-4 w-4" />
        <span>Unable to load CRM summary metrics.</span>
      </div>
    );
  }

  const data = summaryQuery.data;

  return (
    <div className="space-y-5">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <MetricCard icon={Users} label="Active / Total Customers" value={`${data.activeCustomers} / ${data.totalCustomers}`} />
        <MetricCard icon={Target} label="Total Leads" value={String(data.totalLeads)} />
        <MetricCard icon={BarChart3} label="Won / Lost" value={`${data.wonLeads} / ${data.lostLeads}`} />
        <MetricCard icon={TrendingUp} label="Conversion Rate" value={`${Number(data.conversionRatePercent).toFixed(2)}%`} />
      </div>

      <div className="grid gap-4 md:grid-cols-2">
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Leads by Pipeline Stage</h3>
          <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-3">
            {STATUS_ORDER.map((status) => (
              <div key={status} className="rounded-lg border border-slate-200 bg-slate-50 p-3 dark:border-slate-800 dark:bg-slate-800/60">
                <p className="text-[11px] font-medium text-slate-500 dark:text-slate-400">{status}</p>
                <p className="mt-1 text-lg font-semibold">{data.leadsByStatus[status] ?? 0}</p>
              </div>
            ))}
          </div>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Open Pipeline Value (By Currency)</h3>
          <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
            Currencies are never summed together without conversion.
          </p>
          {data.openPipelineByCurrency.length === 0 ? (
            <p className="mt-4 text-sm text-slate-500">No open valued leads yet.</p>
          ) : (
            <div className="mt-3 space-y-2">
              {data.openPipelineByCurrency.map((row) => (
                <div
                  key={row.currency}
                  className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2 text-sm dark:bg-slate-800/60"
                >
                  <span className="font-medium text-slate-600 dark:text-slate-300">{row.currency}</span>
                  <span className="font-semibold">
                    {row.currency} {Number(row.amount).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                  </span>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

function MetricCard({ icon: Icon, label, value }: { icon: typeof Users; label: string; value: string }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="flex items-center gap-2 text-xs font-medium text-slate-500 dark:text-slate-400">
        <Icon className="h-4 w-4 text-blue-600 dark:text-blue-400" />
        <span>{label}</span>
      </div>
      <p className="mt-2 text-2xl font-semibold tracking-tight">{value}</p>
    </div>
  );
}
