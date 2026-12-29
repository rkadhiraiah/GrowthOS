import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link2, Plus, RefreshCw } from 'lucide-react';
import {
  createAdConnection,
  listAdAccounts,
  listAdConnections,
  listAdSyncJobs,
  syncAdConnection,
  type TenantSummary,
} from '../../lib/api';

export default function AccountsSyncPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [connectionKey, setConnectionKey] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [provider, setProvider] = useState('MOCK_META_ADS');
  const [error, setError] = useState<string | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const connsQuery = useQuery({ queryKey: ['ads-connections', tenant.id], queryFn: () => listAdConnections(tenant.id) });
  const accountsQuery = useQuery({ queryKey: ['ads-accounts', tenant.id], queryFn: () => listAdAccounts(tenant.id) });
  const syncJobsQuery = useQuery({ queryKey: ['ads-sync-jobs', tenant.id], queryFn: () => listAdSyncJobs(tenant.id) });

  const createMutation = useMutation({
    mutationFn: () =>
      createAdConnection(tenant.id, {
        connectionKey: connectionKey.trim(),
        provider,
        displayName: displayName.trim(),
      }),
    onSuccess: async (created) => {
      setConnectionKey('');
      setDisplayName('');
      setBanner(`Connected "${created.displayName}" (${created.provider}).`);
      setError(null);
      await qc.invalidateQueries({ queryKey: ['ads-connections', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const syncMutation = useMutation({
    mutationFn: (connectionId: string) => syncAdConnection(tenant.id, connectionId),
    onSuccess: async (job) => {
      setBanner(`Sync ${job.status}: ${job.accountsSynced} account(s), ${job.campaignsSynced} campaign(s), ${job.insightsSynced} insight(s).`);
      setError(null);
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['ads-accounts', tenant.id] }),
        qc.invalidateQueries({ queryKey: ['ads-campaigns', tenant.id] }),
        qc.invalidateQueries({ queryKey: ['ads-sync-jobs', tenant.id] }),
        qc.invalidateQueries({ queryKey: ['ads-analytics', tenant.id] }),
      ]);
    },
    onError: (err: Error) => setError(err.message),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!connectionKey.trim() || !displayName.trim()) return;
    createMutation.mutate();
  }

  return (
    <div className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">{error}</div>}
      {banner && <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">{banner}</div>}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <Link2 className="h-4 w-4 text-blue-600" />
          Connect Meta Advertising Account
        </h3>
        <div className="grid gap-3 sm:grid-cols-3">
          <label className="block text-xs font-medium">
            Connection Key
            <input
              type="text"
              required
              value={connectionKey}
              onChange={(e) => setConnectionKey(e.target.value)}
              placeholder="meta-demo-1"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Display Name
            <input
              type="text"
              required
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="GrowthOS Demo Ads"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Provider
            <select
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              <option value="MOCK_META_ADS">MOCK_META_ADS (Local Mock)</option>
              <option value="META_CLOUD_ADS">META_CLOUD_ADS (Live Disabled)</option>
            </select>
          </label>
        </div>
        <button
          type="submit"
          disabled={createMutation.isPending}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" /> Connect Ad Account
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Connections &amp; Sync</h3>
        {(connsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No advertising connections yet.</p>
        ) : (
          (connsQuery.data ?? []).map((conn) => (
            <div key={conn.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-100 p-3 text-xs dark:border-slate-800">
              <div>
                <p className="text-sm font-medium">{conn.displayName}</p>
                <p className="text-slate-500">
                  {conn.provider} · key: <code>{conn.connectionKey}</code> · {conn.mockMode ? 'MOCK MODE' : 'LIVE PROVIDER'}
                </p>
              </div>
              <button
                type="button"
                onClick={() => syncMutation.mutate(conn.id)}
                disabled={syncMutation.isPending}
                className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3 py-1.5 font-medium text-white hover:bg-emerald-700 disabled:opacity-50"
              >
                <RefreshCw className="h-3.5 w-3.5" /> Sync Now
              </button>
            </div>
          ))
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Synced Ad Accounts</h3>
          {(accountsQuery.data ?? []).length === 0 ? (
            <p className="text-xs text-slate-500">Click Sync Now to import demo ad accounts.</p>
          ) : (
            (accountsQuery.data ?? []).map((a) => (
              <div key={a.id} className="rounded-lg border border-slate-100 p-2.5 text-xs dark:border-slate-800">
                <p className="font-semibold">{a.accountName}</p>
                <p className="text-slate-500">
                  {a.providerAccountId} · {a.currency} · Cap: {(a.dailySpendCapMinor / 100).toFixed(2)} {a.currency}/day
                </p>
              </div>
            ))
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Sync History</h3>
          {(syncJobsQuery.data ?? []).length === 0 ? (
            <p className="text-xs text-slate-500">No sync jobs run yet.</p>
          ) : (
            (syncJobsQuery.data ?? []).map((j) => (
              <div key={j.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-xs dark:border-slate-800">
                <span>{j.accountsSynced} acc / {j.campaignsSynced} cmp / {j.insightsSynced} ins</span>
                <span className="rounded bg-slate-100 px-2 py-0.5 font-semibold dark:bg-slate-800">{j.status}</span>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
