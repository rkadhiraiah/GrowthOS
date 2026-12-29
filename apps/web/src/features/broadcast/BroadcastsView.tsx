import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, FlaskConical, GitBranch, Send, ShieldCheck, Users } from 'lucide-react';
import { fetchBroadcastRuntime, listBroadcastApprovals, type TenantSummary } from '../../lib/api';
import CampaignsPanel from './CampaignsPanel';
import SegmentsPanel from './SegmentsPanel';
import DeadLetterPanel from './DeadLetterPanel';
import WorkflowsPanel from './WorkflowsPanel';

type SubTab = 'campaigns' | 'segments' | 'dead-letters' | 'workflows';

export default function BroadcastsView({ tenant }: { tenant: TenantSummary }) {
  const [subTab, setSubTab] = useState<SubTab>('campaigns');

  const runtimeQuery = useQuery({
    queryKey: ['bc-runtime', tenant.id],
    queryFn: () => fetchBroadcastRuntime(tenant.id),
  });
  const approvalsQuery = useQuery({
    queryKey: ['bc-approvals', tenant.id],
    queryFn: () => listBroadcastApprovals(tenant.id),
  });
  const pendingCount = (approvalsQuery.data ?? []).filter((a) => a.status === 'PENDING').length;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Broadcasts &amp; Automation</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Consent-based WhatsApp campaigns with SHA-256 approval snapshots, durable dispatch, and deterministic workflows.
          </p>
        </div>
        <div
          className="inline-flex flex-wrap rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900"
          role="tablist"
          aria-label="Broadcasts and automation sections"
        >
          {([
            { id: 'campaigns', label: pendingCount > 0 ? `Campaigns (${pendingCount} pending)` : 'Campaigns', icon: Send },
            { id: 'segments', label: 'Segments', icon: Users },
            { id: 'dead-letters', label: 'Dead-Letter', icon: AlertTriangle },
            { id: 'workflows', label: 'Workflows', icon: GitBranch },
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
        {runtimeQuery.data?.liveSendingEnabled ? (
          <ShieldCheck className="h-4 w-4 shrink-0" />
        ) : (
          <FlaskConical className="h-4 w-4 shrink-0" />
        )}
        <span>
          <strong>{runtimeQuery.data?.liveSendingEnabled ? 'Live Sending Allowed' : 'Live Sending Disabled (Mock Mode)'}</strong>
          {' — '}every campaign requires an approved template, explicit manager approval, spending limit compliance, and a live marketing consent recheck immediately before dispatch.
        </span>
      </div>

      {subTab === 'campaigns' && <CampaignsPanel tenant={tenant} />}
      {subTab === 'segments' && <SegmentsPanel tenant={tenant} />}
      {subTab === 'dead-letters' && <DeadLetterPanel tenant={tenant} />}
      {subTab === 'workflows' && <WorkflowsPanel tenant={tenant} />}
    </div>
  );
}
