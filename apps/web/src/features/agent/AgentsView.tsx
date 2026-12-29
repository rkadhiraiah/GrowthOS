import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertCircle,
  Bot,
  CheckCircle2,
  FlaskConical,
  ListChecks,
  ShieldCheck,
  Sparkles,
  Wrench,
} from 'lucide-react';
import { fetchAgentUsageSummary, type TenantSummary } from '../../lib/api';
import BookingAgentDemoPanel from './BookingAgentDemoPanel';
import ApprovalsPanel from './ApprovalsPanel';
import ExecutionsPanel from './ExecutionsPanel';
import RegistryEvalPanel from './RegistryEvalPanel';

type SubTab = 'demo' | 'approvals' | 'executions' | 'registry';

interface AgentsViewProps {
  tenant: TenantSummary;
}

export default function AgentsView({ tenant }: AgentsViewProps) {
  const [subTab, setSubTab] = useState<SubTab>('demo');

  const usageQuery = useQuery({
    queryKey: ['ai-usage', tenant.id],
    queryFn: () => fetchAgentUsageSummary(tenant.id),
  });

  const usage = usageQuery.data;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">AI Agents &amp; Approvals</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Policy-gated, tenant-isolated agent runtime executing authorized tools with human-in-the-loop approvals.
          </p>
        </div>

        <div
          className="inline-flex flex-wrap rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900"
          role="tablist"
          aria-label="AI Agents sections"
        >
          {([
            { id: 'demo', label: 'Booking Agent Demo', icon: Sparkles },
            { id: 'approvals', label: `Approvals${usage && usage.pendingApprovals > 0 ? ` (${usage.pendingApprovals})` : ''}`, icon: ShieldCheck },
            { id: 'executions', label: 'Executions & Tools', icon: Activity },
            { id: 'registry', label: 'Registry & Evals', icon: Wrench },
          ] as const).map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={subTab === id}
              onClick={() => setSubTab(id)}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium ${
                subTab === id
                  ? 'bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300'
                  : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="flex items-center gap-2 rounded-xl border border-amber-200 bg-amber-50/70 px-3.5 py-2.5 text-xs text-amber-900 dark:border-amber-900/70 dark:bg-amber-950/40 dark:text-amber-200">
        <FlaskConical className="h-4 w-4 shrink-0" />
        <span>
          <strong>Mock AI Mode Active</strong> — deterministic local <code>MockModelProvider</code> is running with zero paid API calls or model keys required. Core business workflows remain fully independent of AI.
        </span>
      </div>

      {usageQuery.isError ? (
        <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-200">
          <AlertCircle className="h-4 w-4" />
          Unable to load agent usage summary.
        </div>
      ) : (
        <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard icon={Bot} label="Total Executions" value={usage ? String(usage.totalExecutions) : '—'} />
          <StatCard
            icon={ShieldCheck}
            label="Pending Approvals"
            value={usage ? String(usage.pendingApprovals) : '—'}
          />
          <StatCard
            icon={CheckCircle2}
            label="Completed / Failed"
            value={usage ? `${usage.completedExecutions} / ${usage.failedExecutions}` : '—'}
          />
          <StatCard
            icon={ListChecks}
            label="Total Tokens (Est.)"
            value={usage ? String(usage.totalInputTokens + usage.totalOutputTokens) : '—'}
            sub={usage ? `Est. cost: ${usage.currency} ${(usage.totalEstimatedCostMicros / 1_000_000).toFixed(4)}` : undefined}
          />
        </section>
      )}

      {subTab === 'demo' && <BookingAgentDemoPanel tenant={tenant} onOpenApprovals={() => setSubTab('approvals')} />}
      {subTab === 'approvals' && <ApprovalsPanel tenant={tenant} />}
      {subTab === 'executions' && <ExecutionsPanel tenant={tenant} />}
      {subTab === 'registry' && <RegistryEvalPanel tenant={tenant} />}
    </div>
  );
}

function StatCard({
  icon: Icon,
  label,
  value,
  sub,
}: {
  icon: typeof Bot;
  label: string;
  value: string;
  sub?: string;
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-3.5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
        <Icon className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
        <span>{label}</span>
      </div>
      <p className="mt-1.5 text-xl font-semibold tracking-tight">{value}</p>
      {sub && <p className="mt-0.5 text-[10px] text-slate-500 dark:text-slate-400">{sub}</p>}
    </div>
  );
}
