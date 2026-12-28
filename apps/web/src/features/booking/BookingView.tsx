import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Briefcase, CalendarCheck, CalendarDays, CheckCircle2, Clock, Users, XCircle } from 'lucide-react';
import { fetchBookingSummary, type TenantSummary } from '../../lib/api';
import BookingsPanel from './BookingsPanel';
import ServiceCataloguePanel from './ServiceCataloguePanel';
import ResourcesPanel from './ResourcesPanel';

type SubTab = 'bookings' | 'services' | 'resources';

interface BookingViewProps {
  tenant: TenantSummary;
}

export default function BookingView({ tenant }: BookingViewProps) {
  const [subTab, setSubTab] = useState<SubTab>('bookings');

  const summaryQuery = useQuery({
    queryKey: ['bk-summary', tenant.id],
    queryFn: () => fetchBookingSummary(tenant.id),
  });

  const summary = summaryQuery.data;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Services &amp; Bookings</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Deterministic, concurrency-safe appointments connected to CRM customers and WhatsApp notifications.
          </p>
        </div>

        <div
          className="inline-flex rounded-lg border border-slate-200 bg-white p-1 dark:border-slate-800 dark:bg-slate-900"
          role="tablist"
          aria-label="Services and Bookings sections"
        >
          {([
            { id: 'bookings', label: 'Bookings', icon: CalendarDays },
            { id: 'services', label: 'Service Catalogue', icon: Briefcase },
            { id: 'resources', label: 'Staff & Availability', icon: Users },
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
          Unable to load booking summary metrics.
        </div>
      ) : (
        <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <MetricCard icon={CalendarDays} label="Total Bookings" value={summary ? String(summary.totalBookings) : '—'} />
          <MetricCard
            icon={Clock}
            label="Pending / Confirmed"
            value={summary ? `${summary.pendingBookings} / ${summary.confirmedBookings}` : '—'}
          />
          <MetricCard
            icon={CheckCircle2}
            label="Completed"
            value={summary ? String(summary.completedBookings) : '—'}
          />
          <MetricCard
            icon={summary && summary.cancelledBookings + summary.noShowBookings > 0 ? XCircle : CalendarCheck}
            label="Cancelled / No-Show"
            value={summary ? `${summary.cancelledBookings} / ${summary.noShowBookings}` : '—'}
            sub={
              summary && summary.confirmedRevenueByCurrency.length > 0
                ? `Booked rev: ${summary.confirmedRevenueByCurrency
                    .map((r) => `${r.currency} ${(r.amountMinorUnits / 100).toFixed(2)}`)
                    .join(' · ')}`
                : 'Booked rev: 0.00'
            }
          />
        </section>
      )}

      {subTab === 'bookings' && <BookingsPanel tenant={tenant} />}
      {subTab === 'services' && <ServiceCataloguePanel tenant={tenant} />}
      {subTab === 'resources' && <ResourcesPanel tenant={tenant} />}
    </div>
  );
}

function MetricCard({
  icon: Icon,
  label,
  value,
  sub,
}: {
  icon: typeof CalendarDays;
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
      {sub && <p className="mt-0.5 text-[10px] text-slate-500 dark:text-slate-400">{sub}</p>}
    </div>
  );
}
