import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, ShieldAlert, ShieldCheck } from 'lucide-react';
import {
  ApiError,
  listConsents,
  listCustomers,
  recordCustomerConsent,
  type ConsentCategory,
  type ConsentChannel,
  type ConsentStatus,
  type TenantSummary,
} from '../../lib/api';

interface ConsentPanelProps {
  tenant: TenantSummary;
}

export default function ConsentPanel({ tenant }: ConsentPanelProps) {
  const queryClient = useQueryClient();
  const [customerId, setCustomerId] = useState('');
  const [channel, setChannel] = useState<ConsentChannel>('WHATSAPP');
  const [category, setCategory] = useState<ConsentCategory>('MARKETING');
  const [status, setStatus] = useState<ConsentStatus>('OPTED_IN');
  const [source, setSource] = useState('WEB_FORM');
  const [evidenceNote, setEvidenceNote] = useState('');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const consentsQuery = useQuery({
    queryKey: ['wa-consents', tenant.id],
    queryFn: () => listConsents(tenant.id, 0, 50),
  });

  const customersQuery = useQuery({
    queryKey: ['crm-customers-options', tenant.id],
    queryFn: () => listCustomers(tenant.id, { status: 'ACTIVE', page: 0, size: 100 }),
  });

  const customers = customersQuery.data?.items ?? [];
  const consents = consentsQuery.data?.items ?? [];

  const recordMutation = useMutation({
    mutationFn: () =>
      recordCustomerConsent(tenant.id, {
        customerId,
        channel,
        category,
        status,
        source: source.trim(),
        evidenceNote: evidenceNote.trim() || undefined,
      }),
    onSuccess: async () => {
      setEvidenceNote('');
      setError(null);
      setFeedback('Consent event appended to audit history.');
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['wa-consents', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['wa-conversations', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['wa-summary', tenant.id] }),
      ]);
    },
    onError: (err) => {
      setFeedback(null);
      setError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to record consent.');
    },
  });

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Record Customer Consent or Opt-Out</h3>
        <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
          Consent records are append-only for verifiable compliance. Inbound STOP/UNSUBSCRIBE keywords automatically suppress marketing.
        </p>

        <form
          className="mt-4 grid gap-3 sm:grid-cols-3"
          onSubmit={(e) => {
            e.preventDefault();
            recordMutation.mutate();
          }}
        >
          <label className="space-y-1 text-xs">
            <span className="font-medium">Customer *</span>
            <select
              value={customerId}
              onChange={(e) => setCustomerId(e.target.value)}
              required
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">Select customer...</option>
              {customers.map((c) => (
                <option key={c.id} value={c.id}>
                  {[c.firstName, c.lastName].filter(Boolean).join(' ')} {c.phone ? `(${c.phone})` : ''}
                </option>
              ))}
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Channel *</span>
            <select
              value={channel}
              onChange={(e) => setChannel(e.target.value as ConsentChannel)}
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="WHATSAPP">WHATSAPP</option>
              <option value="SMS">SMS</option>
              <option value="EMAIL">EMAIL</option>
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Category *</span>
            <select
              value={category}
              onChange={(e) => setCategory(e.target.value as ConsentCategory)}
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="MARKETING">MARKETING</option>
              <option value="UTILITY">UTILITY</option>
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Status *</span>
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as ConsentStatus)}
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="OPTED_IN">OPTED_IN</option>
              <option value="WITHDRAWN">WITHDRAWN</option>
              <option value="OPTED_OUT">OPTED_OUT</option>
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Source *</span>
            <input
              value={source}
              onChange={(e) => setSource(e.target.value)}
              placeholder="WEB_FORM / IN_STORE / WHATSAPP"
              required
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Evidence Note</span>
            <input
              value={evidenceNote}
              onChange={(e) => setEvidenceNote(e.target.value)}
              placeholder="Checkbox accepted at intake"
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
          <div className="flex flex-wrap items-center justify-between gap-2 sm:col-span-3">
            <div>
              {error && (
                <span className="inline-flex items-center gap-1 text-xs text-rose-600">
                  <AlertCircle className="h-3.5 w-3.5" /> {error}
                </span>
              )}
              {feedback && (
                <span className="inline-flex items-center gap-1 text-xs text-emerald-700">
                  <CheckCircle2 className="h-3.5 w-3.5" /> {feedback}
                </span>
              )}
            </div>
            <button
              type="submit"
              disabled={recordMutation.isPending}
              className="rounded-lg bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              {recordMutation.isPending ? 'Saving...' : 'Record Consent'}
            </button>
          </div>
        </form>
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Consent Audit History</h3>
        {consentsQuery.isLoading ? (
          <p className="mt-3 text-xs text-slate-500">Loading consent records...</p>
        ) : consents.length === 0 ? (
          <p className="mt-3 text-xs text-slate-500">No consent events recorded yet.</p>
        ) : (
          <div className="mt-3 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                <tr>
                  <th className="py-2 pr-3 font-medium">Customer</th>
                  <th className="py-2 pr-3 font-medium">Channel / Category</th>
                  <th className="py-2 pr-3 font-medium">Status</th>
                  <th className="py-2 pr-3 font-medium">Source</th>
                  <th className="py-2 pr-3 font-medium">Evidence</th>
                  <th className="py-2 font-medium">Recorded At</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {consents.map((row) => (
                  <tr key={row.id}>
                    <td className="py-2 pr-3 font-medium">{row.customerName}</td>
                    <td className="py-2 pr-3">{row.channel} · {row.category}</td>
                    <td className="py-2 pr-3">
                      <span
                        className={`inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                          row.suppressed
                            ? 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300'
                            : 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                        }`}
                      >
                        {row.suppressed ? <ShieldAlert className="h-3 w-3" /> : <ShieldCheck className="h-3 w-3" />}
                        {row.status} {row.suppressed ? '· SUPPRESSED' : ''}
                      </span>
                    </td>
                    <td className="py-2 pr-3">{row.source}</td>
                    <td className="max-w-xs truncate py-2 pr-3 text-slate-500">{row.evidenceNote || '—'}</td>
                    <td className="py-2 text-slate-500">{new Date(row.recordedAt).toLocaleString()}</td>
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
