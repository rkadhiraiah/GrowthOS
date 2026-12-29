import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Activity, Wrench } from 'lucide-react';
import { listAgentExecutions, listExecutionToolCalls, type TenantSummary } from '../../lib/api';

interface ExecutionsPanelProps {
  tenant: TenantSummary;
}

export default function ExecutionsPanel({ tenant }: ExecutionsPanelProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const executionsQuery = useQuery({
    queryKey: ['ai-executions', tenant.id],
    queryFn: () => listAgentExecutions(tenant.id, 0, 30),
  });

  const executions = executionsQuery.data?.items ?? [];
  const active = executions.find((e) => e.id === selectedId) ?? executions[0] ?? null;

  const toolCallsQuery = useQuery({
    queryKey: ['ai-tool-calls', tenant.id, active?.id],
    queryFn: () => listExecutionToolCalls(tenant.id, active!.id),
    enabled: Boolean(active),
  });

  return (
    <div className="grid gap-4 lg:grid-cols-12">
      <section className="rounded-xl border border-slate-200 bg-white shadow-xs lg:col-span-5 dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center gap-1.5 border-b border-slate-200 px-4 py-2.5 text-xs font-semibold uppercase tracking-wide text-slate-500 dark:border-slate-800">
          <Activity className="h-3.5 w-3.5" /> Execution History
        </div>
        {executionsQuery.isLoading ? (
          <p className="p-4 text-xs text-slate-500">Loading executions...</p>
        ) : executions.length === 0 ? (
          <p className="p-6 text-center text-xs text-slate-500">No agent executions yet.</p>
        ) : (
          <ul className="divide-y divide-slate-100 max-h-[500px] overflow-y-auto dark:divide-slate-800">
            {executions.map((exec) => (
              <li key={exec.id}>
                <button
                  type="button"
                  onClick={() => setSelectedId(exec.id)}
                  className={`w-full px-4 py-3 text-left text-xs ${
                    active?.id === exec.id
                      ? 'bg-blue-50 dark:bg-blue-950/40'
                      : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold">{exec.agentKey}</span>
                    <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase dark:bg-slate-800">
                      {exec.status}
                    </span>
                  </div>
                  <p className="mt-0.5 truncate text-slate-600 dark:text-slate-300">{exec.userInputRedacted}</p>
                  <p className="mt-0.5 text-[10px] text-slate-400">
                    {exec.toolCallsCount} tool calls · {exec.totalTokens} tokens · {new Date(exec.startedAt).toLocaleString()}
                  </p>
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-7 dark:border-slate-800 dark:bg-slate-900">
        {!active ? (
          <p className="p-6 text-center text-xs text-slate-500">Select an execution to inspect tool calls.</p>
        ) : (
          <div className="space-y-3 text-xs">
            <div>
              <h4 className="text-sm font-semibold">{active.agentKey} · {active.status}</h4>
              <p className="mt-1 text-slate-600 dark:text-slate-300">{active.resultSummary || active.errorMessage || '—'}</p>
              <p className="mt-1 text-[11px] text-slate-500">
                Correlation ID: <code>{active.correlationId || 'n/a'}</code> · Provider: {active.modelProviderUsed} · Duration: {active.durationMs}ms
              </p>
            </div>

            <div className="border-t border-slate-200 pt-3 dark:border-slate-800">
              <h5 className="mb-2 flex items-center gap-1 font-semibold">
                <Wrench className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" /> Tool-Call History
              </h5>
              {toolCallsQuery.isLoading ? (
                <p className="text-slate-500">Loading tool calls...</p>
              ) : (toolCallsQuery.data ?? []).length === 0 ? (
                <p className="text-slate-500">No tool calls executed for this run.</p>
              ) : (
                <div className="space-y-2">
                  {(toolCallsQuery.data ?? []).map((tc) => (
                    <div key={tc.id} className="rounded-lg border border-slate-200 bg-slate-50/70 p-3 dark:border-slate-800 dark:bg-slate-800/40">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span>
                          <code className="font-semibold">{tc.toolName}</code>{' '}
                          <span className="text-[10px] text-slate-500">({tc.permissionLevel})</span>
                        </span>
                        <span
                          className={`rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                            tc.policyDecision === 'ALLOW'
                              ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                              : tc.policyDecision === 'REQUIRE_APPROVAL'
                              ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200'
                              : 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-200'
                          }`}
                        >
                          {tc.policyDecision} · {tc.executionStatus}
                        </span>
                      </div>
                      {tc.policyReason && <p className="mt-1 text-[11px] text-slate-500">{tc.policyReason}</p>}
                      <p className="mt-1 text-[10px] text-slate-400">
                        SHA-256: <code>{tc.argumentsSha256.slice(0, 16)}…</code> · {tc.latencyMs}ms
                      </p>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
