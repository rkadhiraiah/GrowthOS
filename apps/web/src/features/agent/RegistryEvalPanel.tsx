import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bot, CheckCircle2, Play, Power, Wrench, XCircle } from 'lucide-react';
import {
  listAgentEvaluations,
  listAgentTools,
  listAgents,
  runAgentEvaluations,
  updateAgentConfig,
  type TenantSummary,
} from '../../lib/api';

interface RegistryEvalPanelProps {
  tenant: TenantSummary;
}

const MANAGER_ROLES = new Set(['BUSINESS_OWNER', 'BUSINESS_ADMIN', 'MARKETING_MANAGER', 'BRANCH_MANAGER']);

export default function RegistryEvalPanel({ tenant }: RegistryEvalPanelProps) {
  const queryClient = useQueryClient();
  const canManage = MANAGER_ROLES.has(tenant.role);

  const agentsQuery = useQuery({ queryKey: ['ai-agents', tenant.id], queryFn: () => listAgents(tenant.id) });
  const toolsQuery = useQuery({ queryKey: ['ai-tools', tenant.id], queryFn: () => listAgentTools(tenant.id) });
  const evalsQuery = useQuery({ queryKey: ['ai-evals', tenant.id], queryFn: () => listAgentEvaluations(tenant.id) });

  const toggleMutation = useMutation({
    mutationFn: ({ id, enabled }: { id: string; enabled: boolean }) =>
      updateAgentConfig(tenant.id, id, { enabled }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['ai-agents', tenant.id] }),
  });

  const evalMutation = useMutation({
    mutationFn: () => runAgentEvaluations(tenant.id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['ai-evals', tenant.id] }),
  });

  const evals = evalsQuery.data ?? [];

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <Bot className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Registered Agents
        </h3>
        <div className="mt-3 grid gap-3 md:grid-cols-2">
          {(agentsQuery.data ?? []).map((agent) => (
            <div key={agent.id} className="rounded-lg border border-slate-200 bg-slate-50/70 p-3.5 text-xs dark:border-slate-800 dark:bg-slate-800/40">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-semibold">{agent.displayName} (<code>{agent.agentKey}</code>)</p>
                  <p className="mt-0.5 text-[11px] text-slate-500">{agent.description}</p>
                </div>
                <span className={`rounded px-1.5 py-0.5 text-[10px] font-semibold ${agent.enabled ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300' : 'bg-slate-200 text-slate-700 dark:bg-slate-700 dark:text-slate-200'}`}>
                  {agent.enabled ? 'ENABLED' : 'DISABLED'}
                </span>
              </div>
              <p className="mt-2 text-[11px] text-slate-600 dark:text-slate-300">
                Autonomy: <strong>{agent.autonomyLevel}</strong> · Provider: <strong>{agent.modelProvider}</strong> · Limits: {agent.maxToolCalls} tools / {agent.maxTokensPerRun} tokens
              </p>
              <p className="mt-1 text-[10px] text-slate-500">
                Allowlist: {agent.allowedTools.join(', ')}
              </p>
              {canManage && (
                <button
                  type="button"
                  onClick={() => toggleMutation.mutate({ id: agent.id, enabled: !agent.enabled })}
                  className="mt-2.5 inline-flex items-center gap-1 rounded border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:hover:bg-slate-800"
                >
                  <Power className="h-3 w-3" /> {agent.enabled ? 'Disable Agent' : 'Enable Agent'}
                </button>
              )}
            </div>
          ))}
        </div>
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <Wrench className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Registered Business Tools (MCP-Compatible)
        </h3>
        <div className="mt-3 overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
              <tr>
                <th className="py-2 pr-3 font-medium">Tool</th>
                <th className="py-2 pr-3 font-medium">Permission</th>
                <th className="py-2 pr-3 font-medium">Approval Default</th>
                <th className="py-2 font-medium">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(toolsQuery.data ?? []).map((t) => (
                <tr key={t.name}>
                  <td className="py-2 pr-3 font-semibold"><code>{t.name}</code></td>
                  <td className="py-2 pr-3">{t.permissionLevel}</td>
                  <td className="py-2 pr-3">{t.requiresApprovalByDefault ? 'Required' : 'Auto (Allowlisted)'}</td>
                  <td className="py-2 text-slate-500">{t.description}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold">Safety &amp; Policy Evaluation Suite</h3>
            <p className="text-xs text-slate-500">Runs 8 fixed booking &amp; prompt-injection scenarios against the policy engine and mock model.</p>
          </div>
          {canManage && (
            <button
              type="button"
              disabled={evalMutation.isPending}
              onClick={() => evalMutation.mutate()}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              <Play className="h-3.5 w-3.5" /> {evalMutation.isPending ? 'Running...' : 'Run Evaluation Suite'}
            </button>
          )}
        </div>

        {evals.length === 0 ? (
          <p className="mt-3 text-xs text-slate-500">No evaluation runs recorded yet.</p>
        ) : (
          <div className="mt-3 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                <tr>
                  <th className="py-2 pr-3 font-medium">Scenario</th>
                  <th className="py-2 pr-3 font-medium">Expected</th>
                  <th className="py-2 pr-3 font-medium">Actual</th>
                  <th className="py-2 font-medium">Result</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {evals.slice(0, 16).map((row) => (
                  <tr key={row.id}>
                    <td className="py-2 pr-3 font-medium">{row.scenarioName}</td>
                    <td className="py-2 pr-3"><code>{row.expectedStatus}</code></td>
                    <td className="py-2 pr-3"><code>{row.actualStatus}</code></td>
                    <td className="py-2">
                      {row.passed ? (
                        <span className="inline-flex items-center gap-1 text-emerald-700 dark:text-emerald-400">
                          <CheckCircle2 className="h-3.5 w-3.5" /> PASS
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1 text-rose-600">
                          <XCircle className="h-3.5 w-3.5" /> FAIL
                        </span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
