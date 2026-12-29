import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, CheckCircle2 } from 'lucide-react';
import { listDeadLetters, resolveDeadLetter, type TenantSummary } from '../../lib/api';

export default function DeadLetterPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [noteById, setNoteById] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const query = useQuery({
    queryKey: ['bc-dead-letters', tenant.id],
    queryFn: () => listDeadLetters(tenant.id),
  });

  const resolveMutation = useMutation({
    mutationFn: ({ id, note }: { id: string; note: string }) => resolveDeadLetter(tenant.id, id, note),
    onSuccess: async () => {
      setError(null);
      await qc.invalidateQueries({ queryKey: ['bc-dead-letters', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
      <h3 className="flex items-center gap-2 text-sm font-semibold">
        <AlertTriangle className="h-4 w-4 text-amber-600" />
        Dead-Letter Monitoring
      </h3>
      {error && (
        <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
          {error}
        </div>
      )}
      {query.isLoading ? (
        <p className="text-xs text-slate-500">Loading dead-letter queue...</p>
      ) : (query.data ?? []).length === 0 ? (
        <p className="text-xs text-slate-500">No dead-lettered dispatch jobs.</p>
      ) : (
        <div className="space-y-2">
          {(query.data ?? []).map((item) => (
            <div key={item.id} className="rounded-lg border border-slate-200 p-3 space-y-2 text-xs dark:border-slate-800">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="font-semibold">{item.reasonCode}</span> · attempts: {item.attemptCount}
                  <p className="text-slate-500">{item.errorSummary || 'No summary'}</p>
                </div>
                {item.resolved ? (
                  <span className="inline-flex items-center gap-1 text-emerald-700 dark:text-emerald-400">
                    <CheckCircle2 className="h-3.5 w-3.5" /> Resolved
                  </span>
                ) : (
                  <div className="flex items-center gap-1.5">
                    <input
                      type="text"
                      placeholder="Resolution note"
                      value={noteById[item.id] ?? ''}
                      onChange={(e) => setNoteById((prev) => ({ ...prev, [item.id]: e.target.value }))}
                      className="rounded border border-slate-200 px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-950"
                    />
                    <button
                      type="button"
                      onClick={() => resolveMutation.mutate({ id: item.id, note: noteById[item.id]?.trim() || 'Reviewed by manager' })}
                      className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700"
                    >
                      Resolve
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
