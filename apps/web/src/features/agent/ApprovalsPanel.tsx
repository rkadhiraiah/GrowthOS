import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, ShieldCheck, XCircle } from 'lucide-react';
import {
  ApiError,
  decideAgentApproval,
  listAgentApprovals,
  type TenantSummary,
} from '../../lib/api';

interface ApprovalsPanelProps {
  tenant: TenantSummary;
}

const MANAGER_ROLES = new Set(['BUSINESS_OWNER', 'BUSINESS_ADMIN', 'MARKETING_MANAGER', 'BRANCH_MANAGER']);

export default function ApprovalsPanel({ tenant }: ApprovalsPanelProps) {
  const queryClient = useQueryClient();
  const canApprove = MANAGER_ROLES.has(tenant.role);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const approvalsQuery = useQuery({
    queryKey: ['ai-approvals', tenant.id],
    queryFn: () => listAgentApprovals(tenant.id),
  });

  const decideMutation = useMutation({
    mutationFn: ({ id, decision }: { id: string; decision: 'APPROVE' | 'REJECT' }) =>
      decideAgentApproval(tenant.id, id, { decision, note: 'Decision via Approvals Queue' }),
    onSuccess: async (res) => {
      setError(null);
      setFeedback(`Approval ${res.status.toLowerCase()} for ${res.toolName}.`);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['ai-approvals', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['ai-usage', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['ai-executions', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['bk-list', tenant.id] }),
      ]);
    },
    onError: (err) => {
      setFeedback(null);
      setError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to submit approval decision.');
    },
  });

  const approvals = approvalsQuery.data ?? [];

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <h3 className="text-sm font-semibold">Human Approval Requests</h3>
      <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
        Every approval binds immutably to a canonical SHA-256 hash of the proposed arguments. Replays and tampered parameters are rejected.
      </p>

      {error && (
        <p className="mt-3 flex items-center gap-1.5 text-xs text-rose-600">
          <AlertCircle className="h-4 w-4" /> {error}
        </p>
      )}
      {feedback && (
        <p className="mt-3 flex items-center gap-1.5 text-xs text-emerald-700">
          <CheckCircle2 className="h-4 w-4" /> {feedback}
        </p>
      )}

      {approvalsQuery.isLoading ? (
        <p className="mt-4 text-xs text-slate-500">Loading approvals...</p>
      ) : approvals.length === 0 ? (
        <p className="mt-4 text-xs text-slate-500">No approval requests recorded yet.</p>
      ) : (
        <div className="mt-4 space-y-3">
          {approvals.map((a) => (
            <div
              key={a.id}
              className="rounded-lg border border-slate-200 bg-slate-50/70 p-3.5 text-xs dark:border-slate-800 dark:bg-slate-800/40"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="font-semibold">{a.agentKey}</span> → <code>{a.toolName}</code>{' '}
                  <span className="rounded bg-slate-200 px-1.5 py-0.5 text-[10px] font-semibold dark:bg-slate-700">
                    {a.permissionLevel}
                  </span>
                </div>
                <span
                  className={`rounded px-2 py-0.5 text-[10px] font-semibold uppercase ${
                    a.status === 'PENDING'
                      ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200'
                      : a.status === 'APPROVED'
                      ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                      : 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-200'
                  }`}
                >
                  {a.status} {a.executedOnce ? '· EXECUTED ONCE' : ''}
                </span>
              </div>
              <pre className="mt-2 overflow-x-auto rounded bg-slate-900 p-2 text-[10px] text-slate-100">
                {JSON.stringify(a.parametersJson, null, 2)}
              </pre>
              <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500">
                <span>SHA-256: <code>{a.parametersSha256.slice(0, 16)}…</code> · Expires: {new Date(a.expiresAt).toLocaleString()}</span>
                {a.status === 'PENDING' && canApprove && (
                  <div className="flex gap-2">
                    <button
                      type="button"
                      disabled={decideMutation.isPending}
                      onClick={() => decideMutation.mutate({ id: a.id, decision: 'APPROVE' })}
                      className="inline-flex items-center gap-1 rounded-md bg-emerald-600 px-2.5 py-1 text-[11px] font-medium text-white hover:bg-emerald-700"
                    >
                      <ShieldCheck className="h-3.5 w-3.5" /> Approve
                    </button>
                    <button
                      type="button"
                      disabled={decideMutation.isPending}
                      onClick={() => decideMutation.mutate({ id: a.id, decision: 'REJECT' })}
                      className="inline-flex items-center gap-1 rounded-md border border-rose-200 px-2.5 py-1 text-[11px] font-medium text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Reject
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
