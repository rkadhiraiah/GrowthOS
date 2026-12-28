import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  AlertCircle,
  Ban,
  CheckCheck,
  Inbox,
  MessageSquare,
  Send,
  Settings2,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { fetchMessagingSummary, type TenantSummary } from '../../lib/api';
import ConversationsInbox from './ConversationsInbox';
import WhatsAppSettingsPanel from './WhatsAppSettingsPanel';
import ConsentPanel from './ConsentPanel';

type SubTab = 'inbox' | 'channels' | 'consents';

interface MessagingViewProps {
  tenant: TenantSummary;
}

export default function MessagingView({ tenant }: MessagingViewProps) {
  const [subTab, setSubTab] = useState<SubTab>('inbox');

  const summaryQuery = useQuery({
    queryKey: ['wa-summary', tenant.id],
    queryFn: () => fetchMessagingSummary(tenant.id),
  });

  const summary = summaryQuery.data;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">WhatsApp Conversations</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Official Cloud API architecture with local Mock adapter, consent enforcement, and CRM linkage.
          </p>
        </div>

        <div className="inline-flex rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900" role="tablist" aria-label="Messaging sections">
          {([
            { id: 'inbox', label: 'Inbox', icon: Inbox },
            { id: 'channels', label: 'Channels & Templates', icon: Settings2 },
            { id: 'consents', label: 'Consent & Opt-Outs', icon: ShieldCheck },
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

      {summaryQuery.isError ? (
        <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-200">
          <AlertCircle className="h-4 w-4" />
          Unable to load messaging summary metrics.
        </div>
      ) : (
        <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <SummaryCard
            icon={MessageSquare}
            label="Active Channels"
            value={summary ? String(summary.activeChannels) : '—'}
          />
          <SummaryCard
            icon={Users}
            label="Open / Handed Off"
            value={summary ? `${summary.openConversations} / ${summary.handedOffConversations}` : '—'}
          />
          <SummaryCard
            icon={Send}
            label="Inbound / Outbound"
            value={summary ? `${summary.inboundMessages} / ${summary.outboundMessages}` : '—'}
          />
          <SummaryCard
            icon={CheckCheck}
            label="Delivered / Failed"
            value={summary ? `${summary.deliveredMessages} / ${summary.failedMessages}` : '—'}
          />
          <SummaryCard
            icon={Ban}
            label="Suppressed Contacts"
            value={summary ? String(summary.suppressedMarketingContacts) : '—'}
            sub={
              summary && summary.estimatedCostByCurrency.length > 0
                ? `Est. cost: ${summary.estimatedCostByCurrency
                    .map((c) => `${c.currency} ${(c.totalMinor / 100).toFixed(2)}`)
                    .join(' · ')}`
                : 'Est. cost: 0.00'
            }
          />
        </section>
      )}

      {subTab === 'inbox' && <ConversationsInbox tenant={tenant} />}
      {subTab === 'channels' && <WhatsAppSettingsPanel tenant={tenant} />}
      {subTab === 'consents' && <ConsentPanel tenant={tenant} />}
    </div>
  );
}

function SummaryCard({
  icon: Icon,
  label,
  value,
  sub,
}: {
  icon: typeof MessageSquare;
  label: string;
  value: string;
  sub?: string;
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-3.5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
        <Icon className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
        <span>{label}</span>
      </div>
      <p className="mt-1.5 text-xl font-semibold tracking-tight">{value}</p>
      {sub && (
        <p className="mt-0.5 text-[10px] text-slate-500 dark:text-slate-400" title="Estimated usage cost; actual Meta billing may differ.">
          {sub}
        </p>
      )}
    </div>
  );
}
