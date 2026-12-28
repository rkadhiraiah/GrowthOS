import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarOff, CheckCircle2, Clock, Plus, Users, AlertCircle } from 'lucide-react';
import {
  ApiError,
  addResourceTimeOff,
  createResource,
  getBranchHours,
  getResourceAvailability,
  listBranches,
  listResourceTimeOff,
  listResources,
  listServices,
  replaceResourceAvailability,
  upsertBranchHours,
  type TenantSummary,
} from '../../lib/api';

interface ResourcesPanelProps {
  tenant: TenantSummary;
}

const MANAGER_ROLES = new Set(['BUSINESS_OWNER', 'BUSINESS_ADMIN', 'MARKETING_MANAGER', 'BRANCH_MANAGER']);
const DAYS = [
  { value: 1, label: 'Monday' },
  { value: 2, label: 'Tuesday' },
  { value: 3, label: 'Wednesday' },
  { value: 4, label: 'Thursday' },
  { value: 5, label: 'Friday' },
  { value: 6, label: 'Saturday' },
  { value: 7, label: 'Sunday' },
];

export default function ResourcesPanel({ tenant }: ResourcesPanelProps) {
  const queryClient = useQueryClient();
  const canManage = MANAGER_ROLES.has(tenant.role);

  const branchesQuery = useQuery({ queryKey: ['branches', tenant.id], queryFn: () => listBranches(tenant.id) });
  const servicesQuery = useQuery({ queryKey: ['bk-services', tenant.id], queryFn: () => listServices(tenant.id) });
  const resourcesQuery = useQuery({ queryKey: ['bk-resources', tenant.id], queryFn: () => listResources(tenant.id) });

  const branches = branchesQuery.data ?? [];
  const services = servicesQuery.data ?? [];
  const resources = resourcesQuery.data ?? [];

  const [selectedResourceId, setSelectedResourceId] = useState<string>('');
  const activeResource = resources.find((r) => r.id === selectedResourceId) ?? resources[0] ?? null;
  const activeBranchId = activeResource?.branchId ?? branches[0]?.id ?? '';

  const [resName, setResName] = useState('');
  const [resTitle, setResTitle] = useState('');
  const [resBranchId, setResBranchId] = useState('');
  const [resFeedback, setResFeedback] = useState<string | null>(null);
  const [resError, setResError] = useState<string | null>(null);

  const [availDow, setAvailDow] = useState(1);
  const [availStart, setAvailStart] = useState('09:00');
  const [availEnd, setAvailEnd] = useState('17:00');
  const [availInterval, setAvailInterval] = useState('30');

  const [offStart, setOffStart] = useState('');
  const [offEnd, setOffEnd] = useState('');
  const [offReason, setOffReason] = useState('');

  const [hoursOpen, setHoursOpen] = useState('09:00');
  const [hoursClose, setHoursClose] = useState('18:00');

  const availabilityQuery = useQuery({
    queryKey: ['bk-res-avail', tenant.id, activeResource?.id],
    queryFn: () => getResourceAvailability(tenant.id, activeResource!.id),
    enabled: Boolean(activeResource),
  });

  const timeOffQuery = useQuery({
    queryKey: ['bk-res-timeoff', tenant.id, activeResource?.id],
    queryFn: () => listResourceTimeOff(tenant.id, activeResource!.id),
    enabled: Boolean(activeResource),
  });

  const branchHoursQuery = useQuery({
    queryKey: ['bk-branch-hours', tenant.id, activeBranchId],
    queryFn: () => getBranchHours(tenant.id, activeBranchId),
    enabled: Boolean(activeBranchId),
  });

  const createResMutation = useMutation({
    mutationFn: () =>
      createResource(tenant.id, {
        branchId: resBranchId || branches[0]?.id || '',
        name: resName.trim(),
        roleTitle: resTitle.trim() || undefined,
        serviceIds: services.map((s) => s.id),
      }),
    onSuccess: async (created) => {
      setResName('');
      setResTitle('');
      setSelectedResourceId(created.id);
      setResError(null);
      setResFeedback(`Added ${created.name}.`);
      await queryClient.invalidateQueries({ queryKey: ['bk-resources', tenant.id] });
    },
    onError: (err) => {
      setResFeedback(null);
      setResError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to add resource.');
    },
  });

  const applyWeekdayAvailMutation = useMutation({
    mutationFn: () => {
      const existing = availabilityQuery.data ?? [];
      const next = [
        ...existing.filter((w) => w.dayOfWeek !== availDow).map((w) => ({
          dayOfWeek: w.dayOfWeek,
          startTime: w.startTime.slice(0, 5) + ':00',
          endTime: w.endTime.slice(0, 5) + ':00',
          slotIntervalMinutes: w.slotIntervalMinutes,
        })),
        {
          dayOfWeek: availDow,
          startTime: `${availStart}:00`,
          endTime: `${availEnd}:00`,
          slotIntervalMinutes: Number(availInterval) || 30,
        },
      ];
      return replaceResourceAvailability(tenant.id, activeResource!.id, next);
    },
    onSuccess: async () => {
      setResFeedback('Availability schedule updated.');
      await queryClient.invalidateQueries({ queryKey: ['bk-res-avail', tenant.id, activeResource?.id] });
    },
  });

  const addTimeOffMutation = useMutation({
    mutationFn: () =>
      addResourceTimeOff(tenant.id, activeResource!.id, {
        startAt: new Date(offStart).toISOString(),
        endAt: new Date(offEnd).toISOString(),
        reason: offReason.trim() || undefined,
      }),
    onSuccess: async () => {
      setOffStart('');
      setOffEnd('');
      setOffReason('');
      setResFeedback('Time-off block added.');
      await queryClient.invalidateQueries({ queryKey: ['bk-res-timeoff', tenant.id, activeResource?.id] });
    },
  });

  const setDefaultBranchHoursMutation = useMutation({
    mutationFn: () =>
      upsertBranchHours(
        tenant.id,
        activeBranchId,
        DAYS.map((d) => ({
          dayOfWeek: d.value,
          openTime: `${hoursOpen}:00`,
          closeTime: `${hoursClose}:00`,
          closed: d.value === 7,
        })),
      ),
    onSuccess: async () => {
      setResFeedback('Branch operating hours saved (Mon–Sat open, Sun closed).');
      await queryClient.invalidateQueries({ queryKey: ['bk-branch-hours', tenant.id, activeBranchId] });
    },
  });

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <Users className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Staff / Bookable Resources
        </h3>

        {resources.length === 0 ? (
          <p className="mt-3 text-xs text-slate-500">No staff resources yet. Add one below to generate appointment slots.</p>
        ) : (
          <div className="mt-3 flex flex-wrap gap-2">
            {resources.map((r) => (
              <button
                key={r.id}
                type="button"
                onClick={() => setSelectedResourceId(r.id)}
                className={`rounded-lg border px-3 py-2 text-left text-xs ${
                  activeResource?.id === r.id
                    ? 'border-blue-500 bg-blue-50 text-blue-800 dark:bg-blue-950/60 dark:text-blue-200'
                    : 'border-slate-200 hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800'
                }`}
              >
                <p className="font-semibold">{r.name}</p>
                <p className="text-[11px] text-slate-500">{r.roleTitle || 'Staff'} · {r.branchName}</p>
              </button>
            ))}
          </div>
        )}

        {canManage && branches.length > 0 && (
          <form
            className="mt-4 grid gap-2 border-t border-slate-200 pt-4 sm:grid-cols-4 dark:border-slate-800"
            onSubmit={(e) => {
              e.preventDefault();
              createResMutation.mutate();
            }}
          >
            <input
              aria-label="Resource name"
              value={resName}
              onChange={(e) => setResName(e.target.value)}
              placeholder="Dr. Kavya Rao"
              required
              className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            />
            <input
              aria-label="Resource role title"
              value={resTitle}
              onChange={(e) => setResTitle(e.target.value)}
              placeholder="Dentist / Specialist"
              className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            />
            <select
              aria-label="Resource branch"
              value={resBranchId || branches[0]?.id || ''}
              onChange={(e) => setResBranchId(e.target.value)}
              className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              {branches.map((b) => (
                <option key={b.id} value={b.id}>{b.name} ({b.timezone})</option>
              ))}
            </select>
            <button
              type="submit"
              disabled={createResMutation.isPending}
              className="inline-flex items-center justify-center gap-1 rounded-md bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700"
            >
              <Plus className="h-3.5 w-3.5" /> Add Resource
            </button>
          </form>
        )}

        {resError && (
          <p className="mt-2 flex items-center gap-1 text-xs text-rose-600">
            <AlertCircle className="h-3.5 w-3.5" /> {resError}
          </p>
        )}
        {resFeedback && (
          <p className="mt-2 flex items-center gap-1 text-xs text-emerald-700">
            <CheckCircle2 className="h-3.5 w-3.5" /> {resFeedback}
          </p>
        )}
      </section>

      {activeResource && (
        <div className="grid gap-4 lg:grid-cols-2">
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <h3 className="flex items-center gap-1.5 text-sm font-semibold">
              <Clock className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Weekly Schedule · {activeResource.name}
            </h3>
            <ul className="mt-3 space-y-1.5 text-xs">
              {(availabilityQuery.data ?? []).length === 0 ? (
                <li className="text-slate-500">No weekly windows configured yet.</li>
              ) : (
                (availabilityQuery.data ?? []).map((w) => (
                  <li key={w.id} className="flex justify-between rounded bg-slate-50 px-3 py-1.5 dark:bg-slate-800/50">
                    <span className="font-medium">{DAYS.find((d) => d.value === w.dayOfWeek)?.label}</span>
                    <span>{w.startTime.slice(0, 5)} – {w.endTime.slice(0, 5)} ({w.slotIntervalMinutes}m step)</span>
                  </li>
                ))
              )}
            </ul>
            {canManage && (
              <form
                className="mt-4 grid gap-2 border-t border-slate-200 pt-3 sm:grid-cols-2 dark:border-slate-800"
                onSubmit={(e) => {
                  e.preventDefault();
                  applyWeekdayAvailMutation.mutate();
                }}
              >
                <select
                  value={availDow}
                  onChange={(e) => setAvailDow(Number(e.target.value))}
                  className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                >
                  {DAYS.map((d) => (
                    <option key={d.value} value={d.value}>{d.label}</option>
                  ))}
                </select>
                <input
                  type="number"
                  min={5}
                  max={240}
                  value={availInterval}
                  onChange={(e) => setAvailInterval(e.target.value)}
                  placeholder="Step min"
                  className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                />
                <input
                  type="time"
                  value={availStart}
                  onChange={(e) => setAvailStart(e.target.value)}
                  className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                />
                <input
                  type="time"
                  value={availEnd}
                  onChange={(e) => setAvailEnd(e.target.value)}
                  className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                />
                <button
                  type="submit"
                  className="sm:col-span-2 rounded-md bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700"
                >
                  Save Day Window
                </button>
              </form>
            )}
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <h3 className="flex items-center gap-1.5 text-sm font-semibold">
              <CalendarOff className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Time Off &amp; Branch Hours
            </h3>
            <ul className="mt-3 space-y-1.5 text-xs">
              {(timeOffQuery.data ?? []).length === 0 ? (
                <li className="text-slate-500">No time-off blocks scheduled.</li>
              ) : (
                (timeOffQuery.data ?? []).map((t) => (
                  <li key={t.id} className="rounded bg-amber-50/70 px-3 py-1.5 text-amber-900 dark:bg-amber-950/40 dark:text-amber-200">
                    {new Date(t.startAt).toLocaleString()} – {new Date(t.endAt).toLocaleString()} {t.reason ? `· ${t.reason}` : ''}
                  </li>
                ))
              )}
            </ul>
            {canManage && (
              <form
                className="mt-3 grid gap-2 border-t border-slate-200 pt-3 dark:border-slate-800"
                onSubmit={(e) => {
                  e.preventDefault();
                  addTimeOffMutation.mutate();
                }}
              >
                <div className="grid gap-2 sm:grid-cols-2">
                  <input
                    type="datetime-local"
                    value={offStart}
                    onChange={(e) => setOffStart(e.target.value)}
                    required
                    className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                  />
                  <input
                    type="datetime-local"
                    value={offEnd}
                    onChange={(e) => setOffEnd(e.target.value)}
                    required
                    className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                  />
                </div>
                <div className="flex gap-2">
                  <input
                    value={offReason}
                    onChange={(e) => setOffReason(e.target.value)}
                    placeholder="Reason (e.g., Leave / Staff meeting)"
                    className="flex-1 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
                  />
                  <button
                    type="submit"
                    className="rounded-md border border-slate-200 px-3 py-1.5 text-xs font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                  >
                    Block Time
                  </button>
                </div>
              </form>
            )}
            {canManage && activeBranchId && (
              <div className="mt-4 border-t border-slate-200 pt-3 text-xs dark:border-slate-800">
                <p className="mb-2 font-medium text-slate-600 dark:text-slate-300">
                  Quick Branch Hours ({branchHoursQuery.data?.length ?? 0}/7 days configured)
                </p>
                <div className="flex flex-wrap items-center gap-2">
                  <input type="time" value={hoursOpen} onChange={(e) => setHoursOpen(e.target.value)} className="rounded-md border border-slate-200 bg-white px-2 py-1 dark:border-slate-700 dark:bg-slate-900" />
                  <span>to</span>
                  <input type="time" value={hoursClose} onChange={(e) => setHoursClose(e.target.value)} className="rounded-md border border-slate-200 bg-white px-2 py-1 dark:border-slate-700 dark:bg-slate-900" />
                  <button
                    type="button"
                    onClick={() => setDefaultBranchHoursMutation.mutate()}
                    className="rounded-md border border-slate-200 px-2.5 py-1 font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                  >
                    Apply Mon–Sat
                  </button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
