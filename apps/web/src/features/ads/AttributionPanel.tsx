import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Target } from 'lucide-react';
import {
  attributeLeadToCampaign,
  listAdCampaigns,
  listConversionEvents,
  listLeadAttributions,
  listLeads,
  type TenantSummary,
} from '../../lib/api';

export default function AttributionPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [campaignId, setCampaignId] = useState('');
  const [leadId, setLeadId] = useState('');
  const [ctwaClid, setCtwaClid] = useState('');
  const [error, setError] = useState<string | null>(null);

  const campaignsQuery = useQuery({ queryKey: ['ads-campaigns', tenant.id], queryFn: () => listAdCampaigns(tenant.id) });
  const leadsQuery = useQuery({ queryKey: ['crm-leads', tenant.id], queryFn: () => listLeads(tenant.id, { page: 0, size: 50 }) });
  const attrQuery = useQuery({ queryKey: ['ads-attributions', tenant.id], queryFn: () => listLeadAttributions(tenant.id) });
  const convQuery = useQuery({ queryKey: ['ads-conversions', tenant.id], queryFn: () => listConversionEvents(tenant.id) });

  const leads = leadsQuery.data?.items ?? [];
  const selectedLead = leads.find((l) => l.id === (leadId || leads[0]?.id));

  const mutate = useMutation({
    mutationFn: () =>
      attributeLeadToCampaign(tenant.id, {
        campaignId: campaignId || (campaignsQuery.data?.[0]?.id ?? ''),
        leadId: selectedLead!.id,
        customerId: selectedLead!.customerId!,
        referralSource: 'CLICK_TO_WHATSAPP',
        ctwaClid: ctwaClid.trim() || undefined,
      }),
    onSuccess: async () => {
      setCtwaClid('');
      setError(null);
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['ads-attributions', tenant.id] }),
        qc.invalidateQueries({ queryKey: ['ads-conversions', tenant.id] }),
        qc.invalidateQueries({ queryKey: ['ads-analytics', tenant.id] }),
      ]);
    },
    onError: (err: Error) => setError(err.message),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!selectedLead || !selectedLead.customerId) return;
    mutate.mutate();
  }

  return (
    <div className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">{error}</div>}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <Target className="h-4 w-4 text-blue-600" />
          Link CRM Lead to Ad Campaign
        </h3>
        <div className="grid gap-3 sm:grid-cols-3">
          <label className="block text-xs font-medium">
            Campaign
            <select
              value={campaignId || (campaignsQuery.data?.[0]?.id ?? '')}
              onChange={(e) => setCampaignId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {(campaignsQuery.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </label>
          <label className="block text-xs font-medium">
            CRM Lead
            <select
              value={leadId || (leads[0]?.id ?? '')}
              onChange={(e) => setLeadId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              {leads.map((l) => <option key={l.id} value={l.id}>{l.title}</option>)}
            </select>
          </label>
          <label className="block text-xs font-medium">
            CTWA Click ID (optional — makes CONFIRMED)
            <input
              type="text"
              value={ctwaClid}
              onChange={(e) => setCtwaClid(e.target.value)}
              placeholder="ctwa_clid_..."
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
        </div>
        <button
          type="submit"
          disabled={mutate.isPending || !selectedLead || (campaignsQuery.data ?? []).length === 0}
          className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          Attribute Lead
        </button>
      </form>

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Lead Attributions</h3>
          {(attrQuery.data ?? []).length === 0 ? (
            <p className="text-xs text-slate-500">No attributed leads yet.</p>
          ) : (
            (attrQuery.data ?? []).map((a) => (
              <div key={a.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-xs dark:border-slate-800">
                <div>
                  <p className="font-semibold">{a.campaignName}</p>
                  <p className="text-slate-500">{a.referralSource} {a.ctwaClid ? `· ${a.ctwaClid}` : ''}</p>
                </div>
                <span className="rounded bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300">
                  {a.attributionConfidence}
                </span>
              </div>
            ))
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Conversion Events</h3>
          {(convQuery.data ?? []).length === 0 ? (
            <p className="text-xs text-slate-500">No conversion events recorded yet.</p>
          ) : (
            (convQuery.data ?? []).map((e) => (
              <div key={e.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-xs dark:border-slate-800">
                <span><strong>{e.eventType}</strong> · {(e.revenueMinor / 100).toFixed(2)} {e.currency}</span>
                <span className="rounded bg-slate-100 px-2 py-0.5 font-semibold dark:bg-slate-800">{e.confirmationStatus}</span>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
