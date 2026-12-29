import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { GitBranch, Play, Plus } from 'lucide-react';
import {
  createWorkflow,
  listWorkflowExecutions,
  listWorkflows,
  toggleWorkflow,
  triggerWorkflowManual,
  type TenantSummary,
} from '../../lib/api';

const TRIGGERS = [
  'LEAD_CREATED',
  'LEAD_STATUS_CHANGED',
  'BOOKING_CREATED',
  'BOOKING_CONFIRMED',
  'BOOKING_CANCELLED',
  'CONSENT_WITHDRAWN',
];

const ACTIONS = [
  'CREATE_TASK',
  'RECORD_ACTIVITY',
  'PREPARE_MESSAGE',
  'REQUEST_APPROVAL',
  'SCHEDULE_NOTIFICATION',
];

export default function WorkflowsPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [triggerEvent, setTriggerEvent] = useState('BOOKING_CONFIRMED');
  const [actionType, setActionType] = useState('RECORD_ACTIVITY');
  const [actionNote, setActionNote] = useState('Follow up with guest');
  const [error, setError] = useState<string | null>(null);

  const workflowsQuery = useQuery({ queryKey: ['wf-defs', tenant.id], queryFn: () => listWorkflows(tenant.id) });
  const execsQuery = useQuery({ queryKey: ['wf-execs', tenant.id], queryFn: () => listWorkflowExecutions(tenant.id) });

  const createMutation = useMutation({
    mutationFn: () =>
      createWorkflow(tenant.id, {
        name: name.trim(),
        triggerEvent,
        actions: [{ type: actionType, note: actionNote.trim() || 'Deterministic step' }],
        enabled: true,
      }),
    onSuccess: async () => {
      setName('');
      setError(null);
      await qc.invalidateQueries({ queryKey: ['wf-defs', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const toggleMutation = useMutation({
    mutationFn: ({ id, enabled }: { id: string; enabled: boolean }) => toggleWorkflow(tenant.id, id, enabled),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['wf-defs', tenant.id] }),
    onError: (err: Error) => setError(err.message),
  });

  const runMutation = useMutation({
    mutationFn: (id: string) => triggerWorkflowManual(tenant.id, id, 'manual-ui'),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['wf-execs', tenant.id] }),
    onError: (err: Error) => setError(err.message),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!name.trim()) return;
    createMutation.mutate();
  }

  return (
    <div className="space-y-4">
      {error && (
        <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
          {error}
        </div>
      )}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <GitBranch className="h-4 w-4 text-blue-600" />
          New Deterministic Workflow
        </h3>
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="block text-xs font-medium">
            Workflow Name
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Booking Confirmation Follow-up"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Trigger Event
            <select
              value={triggerEvent}
              onChange={(e) => setTriggerEvent(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {TRIGGERS.map((t) => <option key={t} value={t}>{t}</option>)}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Deterministic Action
            <select
              value={actionType}
              onChange={(e) => setActionType(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {ACTIONS.map((a) => <option key={a} value={a}>{a}</option>)}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Action Note
            <input
              type="text"
              value={actionNote}
              onChange={(e) => setActionNote(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
        </div>
        <button
          type="submit"
          disabled={createMutation.isPending}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" /> Save Workflow
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Registered Workflows</h3>
        {(workflowsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No workflows configured yet.</p>
        ) : (
          (workflowsQuery.data ?? []).map((wf) => (
            <div key={wf.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-100 p-3 text-xs dark:border-slate-800">
              <div>
                <p className="text-sm font-medium">{wf.name}</p>
                <p className="text-slate-500">Trigger: <code>{wf.triggerEvent}</code> · Actions: {wf.actionsJson.map((a) => a.type).join(', ')}</p>
              </div>
              <div className="flex gap-1.5">
                <button
                  type="button"
                  onClick={() => runMutation.mutate(wf.id)}
                  className="inline-flex items-center gap-1 rounded bg-emerald-600 px-2 py-1 text-white hover:bg-emerald-700"
                >
                  <Play className="h-3 w-3" /> Test Run
                </button>
                <button
                  type="button"
                  onClick={() => toggleMutation.mutate({ id: wf.id, enabled: !wf.enabled })}
                  className="rounded border border-slate-200 px-2 py-1 hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                >
                  {wf.enabled ? 'Disable' : 'Enable'}
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Workflow Execution History</h3>
        {(execsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No workflow executions recorded yet.</p>
        ) : (
          <div className="space-y-1.5 text-xs">
            {(execsQuery.data ?? []).map((ex) => (
              <div key={ex.id} className="flex flex-wrap items-center justify-between rounded-lg border border-slate-100 px-3 py-2 dark:border-slate-800">
                <span><strong>{ex.triggerEvent}</strong> · {ex.summary}</span>
                <span className="rounded bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300">
                  {ex.status}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
