import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Pause, Play, Plus, ShieldCheck, XCircle } from 'lucide-react';
import {
  activateAdCampaign,
  createAdCampaign,
  decideAdApproval,
  fetchAdsAnalytics,
  listAdAccounts,
  listAdApprovals,
  listAdCampaigns,
  pauseAdCampaign,
  submitAdCampaign,
  type TenantSummary,
} from '../../lib/api';

export default function CampaignsAdsPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [accountId, setAccountId] = useState('');
  const [objective, setObjective] = useState('OUTCOME_LEADS');
  const [budgetMajor, setBudgetMajor] = useState('500');
  const [headline, setHeadline] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const accountsQuery = useQuery({ queryKey: ['ads-accounts', tenant.id], queryFn: () => listAdAccounts(tenant.id) });
  const campaignsQuery = useQuery({ queryKey: ['ads-campaigns', tenant.id], queryFn: () => listAdCampaigns(tenant.id) });
  const approvalsQuery = useQuery({ queryKey: ['ads-approvals', tenant.id], queryFn: () => listAdApprovals(tenant.id) });
  const analyticsQuery = useQuery({ queryKey: ['ads-analytics', tenant.id], queryFn: () => fetchAdsAnalytics(tenant.id) });

  async function refreshAll() {
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['ads-campaigns', tenant.id] }),
      qc.invalidateQueries({ queryKey: ['ads-approvals', tenant.id] }),
      qc.invalidateQueries({ queryKey: ['ads-analytics', tenant.id] }),
    ]);
  }

  const createMutation = useMutation({
    mutationFn: () =>
      createAdCampaign(tenant.id, {
        adAccountId: accountId || (accountsQuery.data?.[0]?.id ?? ''),
        name: name.trim(),
        objective,
        budgetMinor: Math.max(0, Math.round((Number(budgetMajor) || 0) * 100)),
        currency: tenant.defaultCurrency || 'INR',
        creativeHeadline: headline.trim() || undefined,
      }),
    onSuccess: async (created) => {
      setName('');
      setHeadline('');
      setBanner(`Draft "${created.name}" created.`);
      setError(null);
      await refreshAll();
    },
    onError: (err: Error) => setError(err.message),
  });

  const actionMutation = useMutation({
    mutationFn: async (a: { kind: string; id: string; approvalId?: string }) => {
      switch (a.kind) {
        case 'submit':
          await submitAdCampaign(tenant.id, a.id);
          return 'Submitted for human approval (immutable SHA-256 snapshot).';
        case 'approve':
          await decideAdApproval(tenant.id, a.id, { approvalId: a.approvalId!, approve: true, note: 'Approved in UI' });
          return 'Ad campaign approved.';
        case 'reject':
          await decideAdApproval(tenant.id, a.id, { approvalId: a.approvalId!, approve: false, note: 'Rejected in UI' });
          return 'Ad campaign rejected.';
        case 'activate':
          await activateAdCampaign(tenant.id, a.id);
          return 'Campaign activated (mock mode — zero real spend).';
        case 'pause':
          await pauseAdCampaign(tenant.id, a.id);
          return 'Campaign paused.';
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
      {error && <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">{error}</div>}
      {banner && <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">{banner}</div>}

      {(analyticsQuery.data?.totalsByCurrency ?? []).length > 0 && (
        <div className="space-y-2">
          {(analyticsQuery.data?.totalsByCurrency ?? []).map((row) => (
            <div key={row.currency} className="grid gap-2 rounded-xl border border-slate-200 bg-white p-4 text-xs sm:grid-cols-6 dark:border-slate-800 dark:bg-slate-900">
              <div><span className="text-slate-500">Impressions ({row.currency})</span><p className="text-base font-semibold">{row.impressions.toLocaleString()}</p></div>
              <div><span className="text-slate-500">Clicks / CTR</span><p className="text-base font-semibold">{row.clicks} ({row.ctrPercent ?? 0}%)</p></div>
              <div><span className="text-slate-500">Spend</span><p className="text-base font-semibold">{(row.spendMinor / 100).toFixed(2)} {row.currency}</p></div>
              <div><span className="text-slate-500">Attributed Leads</span><p className="text-base font-semibold">{row.attributedLeads}</p></div>
              <div><span className="text-slate-500">Confirmed Bookings</span><p className="text-base font-semibold">{row.attributedBookings}</p></div>
              <div><span className="text-slate-500">Confirmed Rev / ROAS</span><p className="text-base font-semibold">{(row.confirmedRevenueMinor / 100).toFixed(2)} ({row.roas ?? '—'}x)</p></div>
            </div>
          ))}
        </div>
      )}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">New Ad Campaign Draft</h3>
        <div className="grid gap-3 sm:grid-cols-4">
          <label className="block text-xs font-medium">
            Ad Account
            <select
              value={accountId || (accountsQuery.data?.[0]?.id ?? '')}
              onChange={(e) => setAccountId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {(accountsQuery.data ?? []).map((a) => (
                <option key={a.id} value={a.id}>{a.accountName} ({a.currency})</option>
              ))}
            </select>
          </label>
          <label className="block text-xs font-medium">
            Campaign Name
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Festive Haircut Ads"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Objective
            <select
              value={objective}
              onChange={(e) => setObjective(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              <option value="OUTCOME_LEADS">OUTCOME_LEADS</option>
              <option value="OUTCOME_TRAFFIC">OUTCOME_TRAFFIC</option>
              <option value="OUTCOME_SALES">OUTCOME_SALES</option>
            </select>
          </label>
          <label className="block text-xs font-medium">
            Daily Budget ({tenant.defaultCurrency || 'INR'})
            <input
              type="number"
              min={0}
              step="0.01"
              value={budgetMajor}
              onChange={(e) => setBudgetMajor(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
        </div>
        <label className="block text-xs font-medium">
          Creative Headline (optional)
          <input
            type="text"
            value={headline}
            onChange={(e) => setHeadline(e.target.value)}
            placeholder="Chat on WhatsApp for 20% off your first visit"
            className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
          />
        </label>
        <button
          type="submit"
          disabled={createMutation.isPending || (accountsQuery.data ?? []).length === 0}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" /> Create Ad Draft
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Campaigns &amp; Approval Queue</h3>
        {(campaignsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No ad campaigns yet.</p>
        ) : (
          (campaignsQuery.data ?? []).map((c) => {
            const pending = (approvalsQuery.data ?? []).find((a) => a.campaignId === c.id && a.status === 'PENDING');
            return (
              <div key={c.id} className="rounded-lg border border-slate-200 p-3 space-y-2 text-xs dark:border-slate-800">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <p className="text-sm font-semibold">{c.name}</p>
                    <p className="text-slate-500">{c.objective} · {(c.budgetMinor / 100).toFixed(2)} {c.currency}/{c.budgetType}</p>
                  </div>
                  <span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-semibold uppercase dark:bg-slate-800">
                    {c.status}
                  </span>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {(c.status === 'DRAFT' || c.status === 'REJECTED' || c.status === 'PAUSED') && (
                    <button
                      type="button"
                      onClick={() => actionMutation.mutate({ kind: 'submit', id: c.id })}
                      className="inline-flex items-center gap-1 rounded bg-indigo-600 px-2.5 py-1 font-medium text-white hover:bg-indigo-700"
                    >
                      <ShieldCheck className="h-3 w-3" /> Submit for Approval
                    </button>
                  )}
                  {c.status === 'PENDING_APPROVAL' && pending && (
                    <>
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'approve', id: c.id, approvalId: pending.id })}
                        className="inline-flex items-center gap-1 rounded bg-emerald-600 px-2.5 py-1 font-medium text-white hover:bg-emerald-700"
                      >
                        <CheckCircle2 className="h-3 w-3" /> Approve
                      </button>
                      <button
                        type="button"
                        onClick={() => actionMutation.mutate({ kind: 'reject', id: c.id, approvalId: pending.id })}
                        className="inline-flex items-center gap-1 rounded bg-rose-600 px-2.5 py-1 font-medium text-white hover:bg-rose-700"
                      >
                        <XCircle className="h-3 w-3" /> Reject
                      </button>
                    </>
                  )}
                  {c.status === 'APPROVED' && (
                    <button
                      type="button"
                      onClick={() => actionMutation.mutate({ kind: 'activate', id: c.id })}
                      className="inline-flex items-center gap-1 rounded bg-emerald-600 px-2.5 py-1 font-medium text-white hover:bg-emerald-700"
                    >
                      <Play className="h-3 w-3" /> Activate
                    </button>
                  )}
                  {c.status === 'ACTIVE' && (
                    <button
                      type="button"
                      onClick={() => actionMutation.mutate({ kind: 'pause', id: c.id })}
                      className="inline-flex items-center gap-1 rounded border border-amber-300 px-2.5 py-1 font-medium text-amber-800 hover:bg-amber-50"
                    >
                      <Pause className="h-3 w-3" /> Pause
                    </button>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}
