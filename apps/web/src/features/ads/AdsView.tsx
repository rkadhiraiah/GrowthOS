import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { FlaskConical, Link2, Megaphone, Share2, ShieldCheck, Target } from 'lucide-react';
import { fetchAdsRuntime, listAdApprovals, type TenantSummary } from '../../lib/api';
import AccountsSyncPanel from './AccountsSyncPanel';
import CampaignsAdsPanel from './CampaignsAdsPanel';
import AttributionPanel from './AttributionPanel';
import SocialPostsPanel from './SocialPostsPanel';

type SubTab = 'campaigns' | 'accounts' | 'attribution' | 'social';

export default function AdsView({ tenant }: { tenant: TenantSummary }) {
  const [subTab, setSubTab] = useState<SubTab>('campaigns');

  const runtimeQuery = useQuery({ queryKey: ['ads-runtime', tenant.id], queryFn: () => fetchAdsRuntime(tenant.id) });
  const approvalsQuery = useQuery({ queryKey: ['ads-approvals', tenant.id], queryFn: () => listAdApprovals(tenant.id) });
  const pendingCount = (approvalsQuery.data ?? []).filter((a) => a.status === 'PENDING').length;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Meta Ads &amp; Attribution</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Track Ad Spend → WhatsApp Enquiry → CRM Lead → Booking → Revenue with human-approved activation.
          </p>
        </div>
        <div
          className="inline-flex flex-wrap rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900"
          role="tablist"
          aria-label="Meta ads sections"
        >
          {([
            { id: 'campaigns', label: pendingCount > 0 ? `Campaigns (${pendingCount} pending)` : 'Campaigns', icon: Megaphone },
            { id: 'accounts', label: 'Accounts & Sync', icon: Link2 },
            { id: 'attribution', label: 'Attribution', icon: Target },
            { id: 'social', label: 'Organic Social', icon: Share2 },
          ] as const).map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={subTab === id}
              onClick={() => setSubTab(id)}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium ${
                subTab === id
                  ? 'bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300'
                  : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="flex items-center gap-2 rounded-xl border border-amber-200 bg-amber-50/70 px-3.5 py-2.5 text-xs text-amber-900 dark:border-amber-900/70 dark:bg-amber-950/40 dark:text-amber-200">
        {runtimeQuery.data?.liveSpendingEnabled ? (
          <ShieldCheck className="h-4 w-4 shrink-0" />
        ) : (
          <FlaskConical className="h-4 w-4 shrink-0" />
        )}
        <span>
          <strong>{runtimeQuery.data?.liveSpendingEnabled ? 'Live Ad Spend Allowed' : 'Live Ad Spend Disabled (Mock Mode)'}</strong>
          {' — '}campaigns require immutable human approval before activation; metrics stay separated by currency and distinguish <code>CONFIRMED</code> vs <code>ESTIMATED</code> attribution.
        </span>
      </div>

      {subTab === 'campaigns' && <CampaignsAdsPanel tenant={tenant} />}
      {subTab === 'accounts' && <AccountsSyncPanel tenant={tenant} />}
      {subTab === 'attribution' && <AttributionPanel tenant={tenant} />}
      {subTab === 'social' && <SocialPostsPanel tenant={tenant} />}
    </div>
  );
}
