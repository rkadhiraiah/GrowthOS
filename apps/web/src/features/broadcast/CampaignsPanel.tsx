import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Pause, Play, Plus, Send, ShieldCheck, XCircle } from 'lucide-react';
import {
  cancelBroadcast,
  createBroadcast,
  decideBroadcastApproval,
  dispatchBroadcastNow,
  fetchBroadcastAnalytics,
  listBroadcastApprovals,
  listBroadcastRecipients,
  listBroadcasts,
  listMessageTemplates,
  listSegments,
  listWhatsAppChannels,
  pauseBroadcast,
  previewBroadcast,
  resumeBroadcast,
  scheduleBroadcast,
  submitBroadcast,
  type TenantSummary,
} from '../../lib/api';

export default function CampaignsPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [segmentId, setSegmentId] = useState('');
  const [channelId, setChannelId] = useState('');
  const [templateId, setTemplateId] = useState('');
  const [maxRecipients, setMaxRecipients] = useState('100');
  const [spendingLimitMajor, setSpendingLimitMajor] = useState('100');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const channelsQuery = useQuery({ queryKey: ['wa-channels', tenant.id], queryFn: () => listWhatsAppChannels(tenant.id) });
  const templatesQuery = useQuery({ queryKey: ['wa-templates', tenant.id], queryFn: () => listMessageTemplates(tenant.id) });
  const segmentsQuery = useQuery({ queryKey: ['bc-segments', tenant.id], queryFn: () => listSegments(tenant.id) });
  const campaignsQuery = useQuery({ queryKey: ['bc-campaigns', tenant.id], queryFn: () => listBroadcasts(tenant.id) });
  const approvalsQuery = useQuery({ queryKey: ['bc-approvals', tenant.id], queryFn: () => listBroadcastApprovals(tenant.id) });

  const analyticsQuery = useQuery({
    queryKey: ['bc-analytics', tenant.id, selectedId],
    queryFn: () => fetchBroadcastAnalytics(tenant.id, selectedId!),
    enabled: Boolean(selectedId),
  });
  const recipientsQuery = useQuery({
    queryKey: ['bc-recipients', tenant.id, selectedId],
    queryFn: () => listBroadcastRecipients(tenant.id, selectedId!),
    enabled: Boolean(selectedId),
  });

  const approvedTemplates = (templatesQuery.data ?? []).filter((t) => t.approvalStatus === 'APPROVED');

  async function refreshAll() {
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['bc-campaigns', tenant.id] }),
      qc.invalidateQueries({ queryKey: ['bc-approvals', tenant.id] }),
      selectedId ? qc.invalidateQueries({ queryKey: ['bc-analytics', tenant.id, selectedId] }) : Promise.resolve(),
      selectedId ? qc.invalidateQueries({ queryKey: ['bc-recipients', tenant.id, selectedId] }) : Promise.resolve(),
      qc.invalidateQueries({ queryKey: ['bc-dead-letters', tenant.id] }),
    ]);
  }

  const createMutation = useMutation({
    mutationFn: () =>
      createBroadcast(tenant.id, {
        name: name.trim(),
        segmentId: segmentId || undefined,
        channelConnectionId: channelId || (channelsQuery.data?.[0]?.id ?? ''),
        templateId: templateId || (approvedTemplates[0]?.id ?? ''),
        maxRecipients: Math.max(1, Number(maxRecipients) || 100),
        spendingLimitMinor: Math.max(0, Math.round((Number(spendingLimitMajor) || 0) * 100)),
        currency: tenant.defaultCurrency || 'INR',
      }),
    onSuccess: async (created) => {
      setName('');
      setSelectedId(created.id);
      setBanner(`Draft "${created.name}" created.`);
      setError(null);
      await refreshAll();
    },
    onError: (err: Error) => setError(err.message),
  });

  const actionMutation = useMutation({
    mutationFn: async (action: { kind: string; id: string; approvalId?: string }) => {
      switch (action.kind) {
        case 'preview': {
          const p = await previewBroadcast(tenant.id, action.id);
          return `Preview: ${p.eligibleCount} eligible / ${p.totalMatched} matched (est. ${(p.estimatedCostMinor / 100).toFixed(2)} ${p.currency}).`;
        }
        case 'submit':
          await submitBroadcast(tenant.id, action.id);
          return 'Submitted for manager approval with immutable SHA-256 snapshot.';
        case 'approve':
          await decideBroadcastApproval(tenant.id, action.id, { approvalId: action.approvalId!, approve: true, note: 'Approved from dashboard' });
          return 'Campaign approved.';
        case 'reject':
          await decideBroadcastApproval(tenant.id, action.id, { approvalId: action.approvalId!, approve: false, note: 'Rejected from dashboard' });
          return 'Campaign rejected.';
        case 'schedule':
          await scheduleBroadcast(tenant.id, action.id);
          return 'Campaign scheduled and durable jobs queued.';
        case 'dispatch': {
          const res = await dispatchBroadcastNow(tenant.id, action.id, 25);
          return `Dispatched batch: ${res.sent} sent, ${res.skippedConsent} skipped (consent), ${res.deadLettered} dead-lettered.`;
        }
        case 'pause':
          await pauseBroadcast(tenant.id, action.id);
          return 'Campaign paused.';
        case 'resume':
          await resumeBroadcast(tenant.id, action.id);
          return 'Campaign resumed.';
        case 'cancel':
          await cancelBroadcast(tenant.id, action.id);
          return 'Campaign cancelled.';
        default:
          return '';
      }
    },
    onSuccess: async (msg) => {
      setBanner(msg);
      setError(null);
      await refreshAll();
    },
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
        <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-200">
          {error}
        </div>
      )}
      {banner && (
        <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200">
          {banner}
        </div>
      )}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <Send className="h-4 w-4 text-blue-600" />
          Create Broadcast Draft
        </h3>
        <div className="grid gap-3 sm:grid-cols-3">
          <label className="block text-xs font-medium">
            Campaign Name
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Weekend Wellness Offer"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            WhatsApp Channel
            <select
              value={channelId || (channelsQuery.data?.[0]?.id ?? '')}
              onChange={(e) => setChannelId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {(channelsQuery.data ?? []).map((ch) => (
                <option key={ch.id} value={ch.id}>{ch.displayName} ({ch.provider})</option>
              ))}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Approved Template
            <select
              value={templateId || (approvedTemplates[0]?.id ?? '')}
              onChange={(e) => setTemplateId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {approvedTemplates.map((tpl) => (
                <option key={tpl.id} value={tpl.id}>{tpl.templateName} ({tpl.language})</option>
              ))}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Audience Segment
            <select
              value={segmentId}
              onChange={(e) => setSegmentId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              <option value="">All Active Consented Customers</option>
              {(segmentsQuery.data ?? []).map((s) => (
                <option key={s.id} value={s.id}>{s.name}</option>
              ))}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Max Recipients
            <input
              type="number"
              min={1}
              value={maxRecipients}
              onChange={(e) => setMaxRecipients(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Spending Limit ({tenant.defaultCurrency || 'INR'})
            <input
              type="number"
              min={0}
              step="0.01"
              value={spendingLimitMajor}
              onChange={(e) => setSpendingLimitMajor(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
        </div>
        <button
          type="submit"
          disabled={createMutation.isPending || approvedTemplates.length === 0 || (channelsQuery.data ?? []).length === 0}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" />
          Create Draft
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="mb-3 text-sm font-semibold">Broadcast Campaigns</h3>
        {(campaignsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No campaigns created yet.</p>
        ) : (
          <div className="space-y-3">
            {(campaignsQuery.data ?? []).map((c) => {
              const pendingApproval = (approvalsQuery.data ?? []).find((a) => a.campaignId === c.id && a.status === 'PENDING');
              return (
                <div
                  key={c.id}
                  className={`rounded-lg border p-3 space-y-2 ${
                    selectedId === c.id
                      ? 'border-blue-400 bg-blue-50/30 dark:border-blue-700 dark:bg-blue-950/20'
                      : 'border-slate-200 dark:border-slate-800'
                  }`}
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <button type="button" onClick={() => setSelectedId(c.id)} className="text-left">
                      <p className="text-sm font-semibold">{c.name}</p>
                      <p className="text-xs text-slate-500">
                        Est. {c.estimatedRecipientCount} recipients · {(c.estimatedCostMinor / 100).toFixed(2)} {c.currency} (cap {(c.spendingLimitMinor / 100).toFixed(2)})
                      </p>
                    </button>
                    <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold uppercase text-slate-700 dark:bg-slate-800 dark:text-slate-200">
                      {c.status}
                    </span>
                  </div>

                  <div className="flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      onClick={() => actionMutation.mutate({ kind: 'preview', id: c.id })}
                      className="rounded border border-slate-200 px-2 py-1 text-xs hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                    >
                      Preview
                    </button>
                    {(c.status === 'DRAFT' || c.status === 'REJECTED') && (
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'submit', id: c.id })}
                        className="inline-flex items-center gap-1 rounded bg-indigo-600 px-2 py-1 text-xs font-medium text-white hover:bg-indigo-700"
                      >
                        <ShieldCheck className="h-3 w-3" /> Submit for Approval
                      </button>
                    )}
                    {c.status === 'PENDING_APPROVAL' && pendingApproval && (
                      <>
                        <button
                          type="button"
                          onClick={() => actionMutation.mutate({ kind: 'approve', id: c.id, approvalId: pendingApproval.id })}
                          className="inline-flex items-center gap-1 rounded bg-emerald-600 px-2 py-1 text-xs font-medium text-white hover:bg-emerald-700"
                        >
                          <CheckCircle2 className="h-3 w-3" /> Approve
                        </button>
                        <button
                          type="button"
                          onClick={() => actionMutation.mutate({ kind: 'reject', id: c.id, approvalId: pendingApproval.id })}
                          className="inline-flex items-center gap-1 rounded bg-rose-600 px-2 py-1 text-xs font-medium text-white hover:bg-rose-700"
                        >
                          <XCircle className="h-3 w-3" /> Reject
                        </button>
                      </>
                    )}
                    {c.status === 'APPROVED' && (
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'schedule', id: c.id })}
                        className="inline-flex items-center gap-1 rounded bg-blue-600 px-2 py-1 text-xs font-medium text-white hover:bg-blue-700"
                      >
                        Schedule
                      </button>
                    )}
                    {(c.status === 'SCHEDULED' || c.status === 'RUNNING') && (
                      <>
                        <button
                          type="button"
                          onClick={() => actionMutation.mutate({ kind: 'dispatch', id: c.id })}
                          className="inline-flex items-center gap-1 rounded bg-emerald-600 px-2 py-1 text-xs font-medium text-white hover:bg-emerald-700"
                        >
                          <Play className="h-3 w-3" /> Dispatch Batch
                        </button>
                        <button
                          type="button"
                          onClick={() => actionMutation.mutate({ kind: 'pause', id: c.id })}
                          className="inline-flex items-center gap-1 rounded border border-amber-300 px-2 py-1 text-xs text-amber-800 hover:bg-amber-50 dark:border-amber-700 dark:text-amber-300"
                        >
                          <Pause className="h-3 w-3" /> Pause
                        </button>
                      </>
                    )}
                    {c.status === 'PAUSED' && (
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'resume', id: c.id })}
                        className="rounded border border-blue-300 px-2 py-1 text-xs text-blue-700 hover:bg-blue-50"
                      >
                        Resume
                      </button>
                    )}
                    {!['COMPLETED', 'CANCELLED'].includes(c.status) && (
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'cancel', id: c.id })}
                        className="rounded border border-slate-200 px-2 py-1 text-xs text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300"
                      >
                        Cancel
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {selectedId && analyticsQuery.data && (
        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
          <h4 className="text-sm font-semibold">Delivery Analytics</h4>
          <div className="grid gap-2 text-xs sm:grid-cols-6">
            <div>Total: <strong>{analyticsQuery.data.totalRecipients}</strong></div>
            <div>Sent: <strong className="text-emerald-700 dark:text-emerald-400">{analyticsQuery.data.sent}</strong></div>
            <div>Delivered: <strong>{analyticsQuery.data.delivered}</strong></div>
            <div>Skipped (Consent): <strong>{analyticsQuery.data.skippedConsent}</strong></div>
            <div>Dead-Letter: <strong>{analyticsQuery.data.deadLetterCount}</strong></div>
            <div>Committed Cost: <strong>{(analyticsQuery.data.committedCostMinor / 100).toFixed(2)} {analyticsQuery.data.currency}</strong></div>
          </div>
          {(recipientsQuery.data ?? []).length > 0 && (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                    <th className="py-1.5 pr-3">Customer</th>
                    <th className="py-1.5 pr-3">Phone</th>
                    <th className="py-1.5 pr-3">Status</th>
                    <th className="py-1.5">Note</th>
                  </tr>
                </thead>
                <tbody>
                  {(recipientsQuery.data ?? []).map((r) => (
                    <tr key={r.id} className="border-b border-slate-100 dark:border-slate-800/60">
                      <td className="py-1.5 pr-3 font-medium">{r.customerName}</td>
                      <td className="py-1.5 pr-3">{r.phoneNormalized ?? '—'}</td>
                      <td className="py-1.5 pr-3"><span>{r.status}</span></td>
                      <td className="py-1.5 text-slate-500">{r.skipReason ?? r.providerMessageId ?? '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
