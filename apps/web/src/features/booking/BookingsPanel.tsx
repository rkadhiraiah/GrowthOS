import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CalendarPlus, CheckCircle2, Clock, RefreshCw } from 'lucide-react';
import {
  ApiError,
  cancelBooking,
  createBooking,
  fetchAvailableSlots,
  listBookingHistory,
  listBookingReschedules,
  listBookings,
  listBranches,
  listCustomers,
  listServices,
  rescheduleBooking,
  updateBookingStatus,
  type Booking,
  type BookingStatus,
  type TenantSummary,
} from '../../lib/api';

interface BookingsPanelProps {
  tenant: TenantSummary;
}

const BOOKING_STATUSES: BookingStatus[] = ['PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'NO_SHOW'];

function formatInTz(iso: string, timezone: string) {
  try {
    return new Intl.DateTimeFormat(undefined, {
      dateStyle: 'medium',
      timeStyle: 'short',
      timeZone: timezone || 'UTC',
    }).format(new Date(iso));
  } catch {
    return new Date(iso).toLocaleString();
  }
}

function genIdemKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `bk-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`;
}

export default function BookingsPanel({ tenant }: BookingsPanelProps) {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState('');
  const [selectedId, setSelectedId] = useState<string | null>(null);

  // Create booking state
  const today = new Date().toISOString().slice(0, 10);
  const [branchId, setBranchId] = useState('');
  const [serviceId, setServiceId] = useState('');
  const [customerId, setCustomerId] = useState('');
  const [slotDate, setSlotDate] = useState(today);
  const [selectedSlotKey, setSelectedSlotKey] = useState('');
  const [notes, setNotes] = useState('');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  // Reschedule state
  const [reschedDate, setReschedDate] = useState(today);
  const [reschedSlotKey, setReschedSlotKey] = useState('');
  const [reschedReason, setReschedReason] = useState('');

  const branchesQuery = useQuery({ queryKey: ['branches', tenant.id], queryFn: () => listBranches(tenant.id) });
  const servicesQuery = useQuery({ queryKey: ['bk-services', tenant.id], queryFn: () => listServices(tenant.id) });
  const customersQuery = useQuery({
    queryKey: ['crm-customers-options', tenant.id],
    queryFn: () => listCustomers(tenant.id, { status: 'ACTIVE', page: 0, size: 100 }),
  });

  const bookingsQuery = useQuery({
    queryKey: ['bk-list', tenant.id, statusFilter],
    queryFn: () => listBookings(tenant.id, { status: statusFilter || undefined, page: 0, size: 30 }),
  });

  const branches = branchesQuery.data ?? [];
  const services = servicesQuery.data ?? [];
  const customers = customersQuery.data?.items ?? [];
  const bookings = bookingsQuery.data?.items ?? [];

  const effBranchId = branchId || branches[0]?.id || '';
  const effServiceId = serviceId || services[0]?.id || '';
  const activeBooking: Booking | null = bookings.find((b) => b.id === selectedId) ?? bookings[0] ?? null;

  const slotsQuery = useQuery({
    queryKey: ['bk-slots', tenant.id, effBranchId, effServiceId, slotDate],
    queryFn: () => fetchAvailableSlots(tenant.id, { branchId: effBranchId, serviceId: effServiceId, date: slotDate }),
    enabled: Boolean(effBranchId && effServiceId && slotDate),
  });

  const reschedSlotsQuery = useQuery({
    queryKey: ['bk-resched-slots', tenant.id, activeBooking?.branchId, activeBooking?.serviceId, reschedDate],
    queryFn: () =>
      fetchAvailableSlots(tenant.id, {
        branchId: activeBooking!.branchId,
        serviceId: activeBooking!.serviceId,
        date: reschedDate,
      }),
    enabled: Boolean(activeBooking && !['COMPLETED', 'CANCELLED', 'NO_SHOW'].includes(activeBooking.status) && reschedDate),
  });

  const historyQuery = useQuery({
    queryKey: ['bk-history', tenant.id, activeBooking?.id],
    queryFn: () => listBookingHistory(tenant.id, activeBooking!.id),
    enabled: Boolean(activeBooking),
  });

  const reschedulesQuery = useQuery({
    queryKey: ['bk-reschedules', tenant.id, activeBooking?.id],
    queryFn: () => listBookingReschedules(tenant.id, activeBooking!.id),
    enabled: Boolean(activeBooking),
  });

  const refreshAll = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['bk-list', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-summary', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-slots', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-resched-slots', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-history', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-reschedules', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['wa-messages', tenant.id] }),
    ]);

  const createMutation = useMutation({
    mutationFn: () => {
      const slot = (slotsQuery.data ?? []).find((s) => `${s.resourceId}|${s.startAt}` === selectedSlotKey);
      if (!slot) throw new Error('Select an available appointment slot.');
      return createBooking(
        tenant.id,
        {
          branchId: effBranchId,
          customerId,
          serviceId: effServiceId,
          resourceId: slot.resourceId,
          startAt: slot.startAt,
          notes: notes.trim() || undefined,
        },
        genIdemKey(),
      );
    },
    onSuccess: async (created) => {
      setSelectedId(created.id);
      setSelectedSlotKey('');
      setNotes('');
      setError(null);
      setFeedback(`Booking ${created.bookingRef} created.`);
      await refreshAll();
    },
    onError: (err) => {
      setFeedback(null);
      setError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to create booking.');
    },
  });

  const statusMutation = useMutation({
    mutationFn: ({ status, reason }: { status: BookingStatus; reason?: string }) =>
      status === 'CANCELLED'
        ? cancelBooking(tenant.id, activeBooking!.id, reason)
        : updateBookingStatus(tenant.id, activeBooking!.id, status, reason),
    onSuccess: async (updated) => {
      setError(null);
      setFeedback(`Booking ${updated.bookingRef} marked ${updated.status}.`);
      await refreshAll();
    },
    onError: (err) => setError(err instanceof ApiError || err instanceof Error ? err.message : 'Status update failed.'),
  });

  const rescheduleMutation = useMutation({
    mutationFn: () => {
      const slot = (reschedSlotsQuery.data ?? []).find((s) => `${s.resourceId}|${s.startAt}` === reschedSlotKey);
      if (!slot) throw new Error('Select a new available slot.');
      return rescheduleBooking(tenant.id, activeBooking!.id, {
        resourceId: slot.resourceId,
        newStartAt: slot.startAt,
        reason: reschedReason.trim() || undefined,
      });
    },
    onSuccess: async (updated) => {
      setReschedSlotKey('');
      setReschedReason('');
      setError(null);
      setFeedback(`Booking ${updated.bookingRef} rescheduled.`);
      await refreshAll();
    },
    onError: (err) => setError(err instanceof ApiError || err instanceof Error ? err.message : 'Reschedule failed.'),
  });

  const slots = slotsQuery.data ?? [];
  const reschedSlots = reschedSlotsQuery.data ?? [];
  const isTerminal = activeBooking ? ['COMPLETED', 'CANCELLED', 'NO_SHOW'].includes(activeBooking.status) : true;

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <CalendarPlus className="h-4 w-4 text-blue-600 dark:text-blue-400" /> New Appointment Booking
        </h3>
        <form
          className="mt-3 grid gap-3 sm:grid-cols-4"
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
        >
          <label className="space-y-1 text-xs">
            <span className="font-medium">Branch *</span>
            <select
              value={effBranchId}
              onChange={(e) => { setBranchId(e.target.value); setSelectedSlotKey(''); }}
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              {branches.map((b) => (
                <option key={b.id} value={b.id}>{b.name} ({b.timezone})</option>
              ))}
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Service *</span>
            <select
              value={effServiceId}
              onChange={(e) => { setServiceId(e.target.value); setSelectedSlotKey(''); }}
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              {services.length === 0 && <option value="">No services yet</option>}
              {services.map((s) => (
                <option key={s.id} value={s.id}>{s.name} ({s.durationMinutes}m)</option>
              ))}
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Customer *</span>
            <select
              value={customerId}
              onChange={(e) => setCustomerId(e.target.value)}
              required
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">Select CRM customer...</option>
              {customers.map((c) => (
                <option key={c.id} value={c.id}>
                  {[c.firstName, c.lastName].filter(Boolean).join(' ')} {c.phone ? `(${c.phone})` : ''}
                </option>
              ))}
            </select>
          </label>
          <label className="space-y-1 text-xs">
            <span className="font-medium">Date *</span>
            <input
              type="date"
              value={slotDate}
              onChange={(e) => { setSlotDate(e.target.value); setSelectedSlotKey(''); }}
              required
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>

          <label className="space-y-1 text-xs sm:col-span-2">
            <span className="font-medium">Available Slot *</span>
            <select
              value={selectedSlotKey}
              onChange={(e) => setSelectedSlotKey(e.target.value)}
              required
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">
                {slotsQuery.isLoading ? 'Loading slots...' : slots.length === 0 ? 'No slots available for this day' : 'Choose a slot...'}
              </option>
              {slots.map((s) => (
                <option key={`${s.resourceId}|${s.startAt}`} value={`${s.resourceId}|${s.startAt}`}>
                  {s.localStartTime}–{s.localEndTime} ({s.branchTimezone}) · {s.resourceName} · {s.currency} {(s.priceMinorUnits / 100).toFixed(2)}
                </option>
              ))}
            </select>
          </label>

          <label className="space-y-1 text-xs">
            <span className="font-medium">Notes</span>
            <input
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Optional booking notes"
              className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>

          <div className="flex items-end">
            <button
              type="submit"
              disabled={createMutation.isPending || !selectedSlotKey || !customerId}
              className="w-full rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              {createMutation.isPending ? 'Booking...' : 'Create Booking'}
            </button>
          </div>
        </form>
        {error && (
          <p className="mt-2 flex items-center gap-1 text-xs text-rose-600">
            <AlertCircle className="h-3.5 w-3.5" /> {error}
          </p>
        )}
        {feedback && (
          <p className="mt-2 flex items-center gap-1 text-xs text-emerald-700">
            <CheckCircle2 className="h-3.5 w-3.5" /> {feedback}
          </p>
        )}
      </section>

      <div className="grid gap-4 lg:grid-cols-12">
        <section className="rounded-xl border border-slate-200 bg-white shadow-xs lg:col-span-6 dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between border-b border-slate-200 px-4 py-2.5 dark:border-slate-800">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Appointments</h3>
            <select
              aria-label="Filter bookings by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="rounded-md border border-slate-200 bg-white px-2 py-1 text-[11px] dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">All statuses</option>
              {BOOKING_STATUSES.map((s) => (
                <option key={s} value={s}>{s}</option>
              ))}
            </select>
          </div>
          {bookingsQuery.isLoading ? (
            <p className="p-4 text-xs text-slate-500">Loading bookings...</p>
          ) : bookings.length === 0 ? (
            <p className="p-6 text-center text-xs text-slate-500">No bookings recorded yet.</p>
          ) : (
            <ul className="divide-y divide-slate-100 max-h-[480px] overflow-y-auto dark:divide-slate-800">
              {bookings.map((b) => (
                <li key={b.id}>
                  <button
                    type="button"
                    onClick={() => setSelectedId(b.id)}
                    className={`w-full px-4 py-3 text-left ${
                      activeBooking?.id === b.id
                        ? 'bg-blue-50 dark:bg-blue-950/40'
                        : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold">{b.bookingRef} · {b.serviceName}</span>
                      <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-slate-700 dark:bg-slate-800 dark:text-slate-200">
                        {b.status}
                      </span>
                    </div>
                    <p className="mt-0.5 text-xs text-slate-600 dark:text-slate-300">
                      {b.customerName} with {b.resourceName}
                    </p>
                    <p className="mt-0.5 flex items-center gap-1 text-[11px] text-slate-500">
                      <Clock className="h-3 w-3" /> {formatInTz(b.startAt, b.branchTimezone)} ({b.branchTimezone})
                    </p>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-6 dark:border-slate-800 dark:bg-slate-900">
          {!activeBooking ? (
            <p className="p-6 text-center text-xs text-slate-500">Select an appointment to manage lifecycle and rescheduling.</p>
          ) : (
            <div className="space-y-4 text-xs">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h4 className="text-sm font-semibold">{activeBooking.bookingRef} · {activeBooking.serviceName}</h4>
                  <p className="text-slate-500">
                    {activeBooking.customerName} {activeBooking.customerPhone ? `(${activeBooking.customerPhone})` : ''}
                  </p>
                  <p className="mt-0.5 text-slate-600 dark:text-slate-300">
                    {formatInTz(activeBooking.startAt, activeBooking.branchTimezone)} · {activeBooking.resourceName} · {activeBooking.currency} {(activeBooking.priceMinorUnits / 100).toFixed(2)}
                  </p>
                </div>
                <span className="rounded bg-blue-100 px-2 py-0.5 text-[10px] font-semibold uppercase text-blue-800 dark:bg-blue-950 dark:text-blue-200">
                  {activeBooking.status}
                </span>
              </div>

              {!isTerminal && (
                <div className="flex flex-wrap gap-2 border-t border-slate-200 pt-3 dark:border-slate-800">
                  {activeBooking.status === 'PENDING' && (
                    <button
                      type="button"
                      onClick={() => statusMutation.mutate({ status: 'CONFIRMED', reason: 'Confirmed by staff' })}
                      className="rounded-md bg-emerald-600 px-2.5 py-1 text-[11px] font-medium text-white hover:bg-emerald-700"
                    >
                      Confirm Booking
                    </button>
                  )}
                  {activeBooking.status === 'CONFIRMED' && (
                    <>
                      <button
                        type="button"
                        onClick={() => statusMutation.mutate({ status: 'COMPLETED' })}
                        className="rounded-md bg-blue-600 px-2.5 py-1 text-[11px] font-medium text-white hover:bg-blue-700"
                      >
                        Mark Completed
                      </button>
                      <button
                        type="button"
                        onClick={() => statusMutation.mutate({ status: 'NO_SHOW' })}
                        className="rounded-md border border-amber-300 px-2.5 py-1 text-[11px] font-medium text-amber-800 hover:bg-amber-50 dark:border-amber-800 dark:text-amber-300"
                      >
                        Mark No-Show
                      </button>
                    </>
                  )}
                  <button
                    type="button"
                    onClick={() => statusMutation.mutate({ status: 'CANCELLED', reason: 'Cancelled from dashboard' })}
                    className="rounded-md border border-rose-200 px-2.5 py-1 text-[11px] font-medium text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300"
                  >
                    Cancel Booking
                  </button>
                </div>
              )}

              {!isTerminal && (
                <form
                  className="space-y-2 border-t border-slate-200 pt-3 dark:border-slate-800"
                  onSubmit={(e) => {
                    e.preventDefault();
                    rescheduleMutation.mutate();
                  }}
                >
                  <h5 className="flex items-center gap-1 font-semibold">
                    <RefreshCw className="h-3 w-3" /> Reschedule
                  </h5>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <input
                      type="date"
                      value={reschedDate}
                      onChange={(e) => { setReschedDate(e.target.value); setReschedSlotKey(''); }}
                      className="rounded-md border border-slate-200 bg-white px-2 py-1 dark:border-slate-700 dark:bg-slate-900"
                    />
                    <select
                      value={reschedSlotKey}
                      onChange={(e) => setReschedSlotKey(e.target.value)}
                      className="rounded-md border border-slate-200 bg-white px-2 py-1 dark:border-slate-700 dark:bg-slate-900"
                    >
                      <option value="">Select new slot...</option>
                      {reschedSlots.map((s) => (
                        <option key={`${s.resourceId}|${s.startAt}`} value={`${s.resourceId}|${s.startAt}`}>
                          {s.localStartTime}–{s.localEndTime} · {s.resourceName}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="flex gap-2">
                    <input
                      value={reschedReason}
                      onChange={(e) => setReschedReason(e.target.value)}
                      placeholder="Reason (optional)"
                      className="flex-1 rounded-md border border-slate-200 bg-white px-2 py-1 dark:border-slate-700 dark:bg-slate-900"
                    />
                    <button
                      type="submit"
                      disabled={!reschedSlotKey || rescheduleMutation.isPending}
                      className="rounded-md bg-slate-800 px-3 py-1 text-[11px] font-medium text-white hover:bg-slate-900 disabled:opacity-50 dark:bg-slate-700"
                    >
                      Reschedule
                    </button>
                  </div>
                </form>
              )}

              <div className="space-y-1.5 border-t border-slate-200 pt-3 dark:border-slate-800">
                <h5 className="font-semibold">Status History</h5>
                {(historyQuery.data ?? []).map((h) => (
                  <p key={h.id} className="text-[11px] text-slate-600 dark:text-slate-300">
                    {h.previousStatus ? `${h.previousStatus} → ` : ''}{h.newStatus}
                    {h.reason ? ` (${h.reason})` : ''} · {new Date(h.createdAt).toLocaleString()}
                  </p>
                ))}
                {(reschedulesQuery.data ?? []).length > 0 && (
                  <>
                    <h5 className="pt-2 font-semibold">Reschedule History</h5>
                    {(reschedulesQuery.data ?? []).map((r) => (
                      <p key={r.id} className="text-[11px] text-slate-600 dark:text-slate-300">
                        {formatInTz(r.previousStartAt, activeBooking.branchTimezone)} → {formatInTz(r.newStartAt, activeBooking.branchTimezone)}
                        {r.reason ? ` (${r.reason})` : ''}
                      </p>
                    ))}
                  </>
                )}
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
