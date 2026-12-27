import { useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Search, AlertCircle, CheckCircle2, History } from 'lucide-react';
import {
  assignLead,
  changeLeadStatus,
  createLead,
  listAssignees,
  listCustomers,
  listLeadActivities,
  listLeadAssignments,
  listLeads,
  updateLead,
  type Lead,
  type LeadStatus,
  type TenantSummary,
} from '../../lib/api';

const ALL_STATUSES: LeadStatus[] = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON', 'LOST'];

const ALLOWED_NEXT: Record<LeadStatus, LeadStatus[]> = {
  NEW: ['CONTACTED', 'QUALIFIED', 'LOST'],
  CONTACTED: ['QUALIFIED', 'PROPOSAL', 'LOST'],
  QUALIFIED: ['PROPOSAL', 'WON', 'LOST'],
  PROPOSAL: ['WON', 'LOST'],
  WON: [],
  LOST: [],
};

interface LeadsViewProps {
  tenant: TenantSummary;
}

export default function LeadsView({ tenant }: LeadsViewProps) {
  const queryClient = useQueryClient();
  const isManager = tenant.role === 'BUSINESS_OWNER' || tenant.role === 'BUSINESS_ADMIN';
  const canWrite = tenant.role !== 'SUPPORT_AGENT';

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [assigneeFilter, setAssigneeFilter] = useState('');
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{ kind: 'ok' | 'err'; msg: string } | null>(null);

  // Create form
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [customerId, setCustomerId] = useState('');
  const [source, setSource] = useState('');
  const [estimatedValue, setEstimatedValue] = useState('');
  const [currency, setCurrency] = useState(tenant.defaultCurrency || 'INR');

  // Edit form
  const [editingLead, setEditingLead] = useState(false);
  const [savingEdit, setSavingEdit] = useState(false);
  const [editForm, setEditForm] = useState({
    title: '',
    description: '',
    customerId: '',
    source: '',
    estimatedValue: '',
    currency: 'INR',
  });

  const leadsQuery = useQuery({
    queryKey: ['crm-leads', tenant.id, search, statusFilter, assigneeFilter, page],
    queryFn: () => listLeads(tenant.id, { q: search, status: statusFilter, assigneeId: assigneeFilter, page, size: 10 }),
  });

  const customersQuery = useQuery({
    queryKey: ['crm-customers-options', tenant.id],
    queryFn: () => listCustomers(tenant.id, { status: 'ACTIVE', size: 50 }),
    enabled: canWrite,
  });

  const assigneesQuery = useQuery({
    queryKey: ['crm-assignees', tenant.id],
    queryFn: () => listAssignees(tenant.id),
  });

  const selected: Lead | null = leadsQuery.data?.items.find((l) => l.id === selectedId) ?? null;

  const activitiesQuery = useQuery({
    queryKey: ['crm-lead-activities', tenant.id, selected?.id],
    queryFn: () => listLeadActivities(tenant.id, selected!.id),
    enabled: Boolean(selected),
  });

  const assignmentsQuery = useQuery({
    queryKey: ['crm-lead-assignments', tenant.id, selected?.id],
    queryFn: () => listLeadAssignments(tenant.id, selected!.id),
    enabled: Boolean(selected),
  });

  async function refreshLeadViews(leadId?: string) {
    await queryClient.invalidateQueries({ queryKey: ['crm-leads', tenant.id] });
    await queryClient.invalidateQueries({ queryKey: ['crm-summary', tenant.id] });
    await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
    if (leadId) {
      await queryClient.invalidateQueries({ queryKey: ['crm-lead-activities', tenant.id, leadId] });
      await queryClient.invalidateQueries({ queryKey: ['crm-lead-assignments', tenant.id, leadId] });
    }
  }

  async function handleCreate(e: FormEvent) {
    e.preventDefault();
    setFeedback(null);
    try {
      const created = await createLead(tenant.id, {
        title,
        description: description || undefined,
        customerId: customerId || undefined,
        source: source || undefined,
        estimatedValue: estimatedValue ? Number(estimatedValue) : undefined,
        currency,
      });
      setTitle(''); setDescription(''); setCustomerId(''); setSource(''); setEstimatedValue('');
      setSelectedId(created.id);
      setEditingLead(false);
      await refreshLeadViews(created.id);
      setFeedback({ kind: 'ok', msg: 'Lead created.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to create lead.' });
    }
  }

  function startEditLead(lead: Lead) {
    setEditForm({
      title: lead.title,
      description: lead.description || '',
      customerId: lead.customerId || '',
      source: lead.source || '',
      estimatedValue: lead.estimatedValue != null ? String(lead.estimatedValue) : '',
      currency: lead.currency || 'INR',
    });
    setEditingLead(true);
    setFeedback(null);
  }

  async function handleUpdateLead(e: FormEvent) {
    e.preventDefault();
    if (!selected) return;
    if (editForm.estimatedValue && Number(editForm.estimatedValue) < 0) {
      setFeedback({ kind: 'err', msg: 'Estimated value must be zero or positive.' });
      return;
    }
    setFeedback(null);
    setSavingEdit(true);
    try {
      await updateLead(tenant.id, selected.id, {
        title: editForm.title,
        description: editForm.description || undefined,
        customerId: editForm.customerId || undefined,
        source: editForm.source || undefined,
        estimatedValue: editForm.estimatedValue ? Number(editForm.estimatedValue) : undefined,
        currency: editForm.currency,
      });
      setEditingLead(false);
      await refreshLeadViews(selected.id);
      setFeedback({ kind: 'ok', msg: 'Lead updated.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to update lead.' });
    } finally {
      setSavingEdit(false);
    }
  }

  async function handleStatus(leadId: string, nextStatus: LeadStatus) {
    setFeedback(null);
    try {
      await changeLeadStatus(tenant.id, leadId, nextStatus);
      await refreshLeadViews(leadId);
      setFeedback({ kind: 'ok', msg: `Lead moved to ${nextStatus}.` });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to change lead status.' });
    }
  }

  async function handleAssign(leadId: string, nextAssigneeId: string) {
    setFeedback(null);
    try {
      await assignLead(tenant.id, leadId, nextAssigneeId || null);
      await refreshLeadViews(leadId);
      setFeedback({ kind: 'ok', msg: 'Lead assignment updated.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to assign lead.' });
    }
  }

  return (
    <div className="space-y-5">
      {feedback && (
        <div className={`flex items-center gap-2 rounded-lg p-3 text-xs ${feedback.kind === 'ok' ? 'bg-emerald-50 text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200' : 'bg-rose-50 text-rose-700 dark:bg-rose-950/50 dark:text-rose-200'}`}>
          {feedback.kind === 'ok' ? <CheckCircle2 className="h-4 w-4" /> : <AlertCircle className="h-4 w-4" />}
          <span>{feedback.msg}</span>
        </div>
      )}

      {canWrite && (
        <form onSubmit={handleCreate} className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-sm font-semibold">Create Lead</h3>
          <div className="mt-3 grid gap-2 sm:grid-cols-5">
            <input required placeholder="Lead title *" value={title} onChange={(e) => setTitle(e.target.value)} className="sm:col-span-2 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <select value={customerId} onChange={(e) => setCustomerId(e.target.value)} aria-label="Link customer" className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900">
              <option value="">No customer linked</option>
              {(customersQuery.data?.items || []).map((c) => (
                <option key={c.id} value={c.id}>{c.firstName} {c.lastName || ''}</option>
              ))}
            </select>
            <input type="number" min="0" step="0.01" placeholder="Value" value={estimatedValue} onChange={(e) => setEstimatedValue(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input maxLength={3} minLength={3} placeholder="INR" value={currency} onChange={(e) => setCurrency(e.target.value.toUpperCase())} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
          </div>
          <div className="mt-2 grid gap-2 sm:grid-cols-5">
            <input placeholder="Description (optional)" value={description} onChange={(e) => setDescription(e.target.value)} className="sm:col-span-2 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input placeholder="Source (e.g. Meta Ad, Referral)" value={source} onChange={(e) => setSource(e.target.value)} className="sm:col-span-2 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <button type="submit" className="inline-flex items-center justify-center gap-1 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-700">
              <Plus className="h-3.5 w-3.5" /> Create Lead
            </button>
          </div>
        </form>
      )}

      <div className="grid gap-4 lg:grid-cols-5">
        <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-3 dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative flex-1 min-w-40">
              <Search className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-slate-400" />
              <input
                aria-label="Search leads"
                placeholder="Search title, source..."
                value={search}
                onChange={(e) => { setSearch(e.target.value); setPage(0); }}
                className="w-full rounded-lg border border-slate-300 bg-transparent py-1.5 pl-8 pr-3 text-xs dark:border-slate-700"
              />
            </div>
            <select aria-label="Filter by lead status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900">
              <option value="">All statuses</option>
              {ALL_STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
            <select aria-label="Filter by assignee" value={assigneeFilter} onChange={(e) => { setAssigneeFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900">
              <option value="">All assignees</option>
              {(assigneesQuery.data || []).map((a) => <option key={a.userId} value={a.userId}>{a.fullName}</option>)}
            </select>
          </div>

          {leadsQuery.isLoading ? (
            <p className="mt-4 text-xs text-slate-500">Loading leads...</p>
          ) : leadsQuery.isError ? (
            <p className="mt-4 text-xs text-rose-600">Failed to load leads.</p>
          ) : leadsQuery.data && leadsQuery.data.items.length === 0 ? (
            <p className="mt-4 text-xs text-slate-500">No leads found.</p>
          ) : (
            <div className="mt-3 divide-y divide-slate-100 dark:divide-slate-800">
              {leadsQuery.data?.items.map((l) => (
                <button
                  type="button"
                  key={l.id}
                  onClick={() => { setSelectedId(l.id); setEditingLead(false); }}
                  className={`flex w-full items-center justify-between px-2 py-2.5 text-left text-xs hover:bg-slate-50 dark:hover:bg-slate-800/60 ${selected?.id === l.id ? 'bg-blue-50/70 dark:bg-blue-950/30' : ''}`}
                >
                  <div>
                    <p className="font-semibold">{l.title}</p>
                    <p className="text-slate-500">
                      {l.customerName || 'No customer'} · {l.assigneeName || 'Unassigned'}
                      {l.estimatedValue != null ? ` · ${l.currency} ${Number(l.estimatedValue).toLocaleString()}` : ''}
                    </p>
                  </div>
                  <span className="rounded bg-slate-100 px-2 py-0.5 text-[10px] font-semibold dark:bg-slate-800">{l.status}</span>
                </button>
              ))}
            </div>
          )}

          {leadsQuery.data && leadsQuery.data.totalPages > 1 && (
            <div className="mt-3 flex items-center justify-between text-xs">
              <button type="button" disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="rounded border px-2 py-1 disabled:opacity-40">Prev</button>
              <span>Page {page + 1} of {leadsQuery.data.totalPages}</span>
              <button type="button" disabled={page + 1 >= leadsQuery.data.totalPages} onClick={() => setPage((p) => p + 1)} className="rounded border px-2 py-1 disabled:opacity-40">Next</button>
            </div>
          )}
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-2 dark:border-slate-800 dark:bg-slate-900">
          {!selected ? (
            <p className="text-xs text-slate-500">Select a lead to update stage, assign, or inspect activity.</p>
          ) : (
            <div className="space-y-4">
              {!editingLead ? (
                <div className="space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-semibold">{selected.title}</h3>
                      <p className="text-xs text-slate-500">
                        Stage: <strong>{selected.status}</strong>
                        {selected.closedAt ? ` · Closed ${new Date(selected.closedAt).toLocaleDateString()}` : ''}
                      </p>
                    </div>
                    {canWrite && !selected.closedAt && (
                      <button
                        type="button"
                        onClick={() => startEditLead(selected)}
                        className="rounded border border-slate-200 px-2 py-1 text-[11px] font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                      >
                        Edit Lead
                      </button>
                    )}
                  </div>
                  <dl className="space-y-1 text-xs">
                    <div><dt className="inline text-slate-500">Description: </dt><dd className="inline">{selected.description || '—'}</dd></div>
                    <div><dt className="inline text-slate-500">Source: </dt><dd className="inline">{selected.source || '—'}</dd></div>
                    <div>
                      <dt className="inline text-slate-500">Estimated Value: </dt>
                      <dd className="inline font-medium">
                        {selected.estimatedValue != null ? `${selected.currency} ${Number(selected.estimatedValue).toLocaleString()}` : '—'}
                      </dd>
                    </div>
                    <div><dt className="inline text-slate-500">Customer: </dt><dd className="inline">{selected.customerName || 'None linked'}</dd></div>
                  </dl>
                </div>
              ) : (
                <form onSubmit={handleUpdateLead} className="space-y-2" aria-label="Edit lead form">
                  <h3 className="text-sm font-semibold">Edit Lead</h3>
                  <label className="block text-[11px] font-medium text-slate-500">
                    Title *
                    <input
                      required
                      minLength={2}
                      maxLength={200}
                      value={editForm.title}
                      onChange={(e) => setEditForm({ ...editForm, title: e.target.value })}
                      className="mt-0.5 w-full rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:text-slate-100"
                    />
                  </label>
                  <label className="block text-[11px] font-medium text-slate-500">
                    Description
                    <textarea
                      rows={3}
                      maxLength={5000}
                      value={editForm.description}
                      onChange={(e) => setEditForm({ ...editForm, description: e.target.value })}
                      className="mt-0.5 w-full rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:text-slate-100"
                    />
                  </label>
                  <div className="grid grid-cols-2 gap-2">
                    <label className="block text-[11px] font-medium text-slate-500">
                      Estimated Value
                      <input
                        type="number"
                        min="0"
                        step="0.01"
                        value={editForm.estimatedValue}
                        onChange={(e) => setEditForm({ ...editForm, estimatedValue: e.target.value })}
                        className="mt-0.5 w-full rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:text-slate-100"
                      />
                    </label>
                    <label className="block text-[11px] font-medium text-slate-500">
                      Currency
                      <input
                        required
                        minLength={3}
                        maxLength={3}
                        value={editForm.currency}
                        onChange={(e) => setEditForm({ ...editForm, currency: e.target.value.toUpperCase() })}
                        className="mt-0.5 w-full rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:text-slate-100"
                      />
                    </label>
                  </div>
                  <label className="block text-[11px] font-medium text-slate-500">
                    Source
                    <input
                      maxLength={80}
                      value={editForm.source}
                      onChange={(e) => setEditForm({ ...editForm, source: e.target.value })}
                      className="mt-0.5 w-full rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:text-slate-100"
                    />
                  </label>
                  <label className="block text-[11px] font-medium text-slate-500">
                    Customer
                    <select
                      value={editForm.customerId}
                      onChange={(e) => setEditForm({ ...editForm, customerId: e.target.value })}
                      className="mt-0.5 w-full rounded border border-slate-300 bg-white px-2.5 py-1 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                    >
                      <option value="">No customer linked</option>
                      {(customersQuery.data?.items || []).map((c) => (
                        <option key={c.id} value={c.id}>{c.firstName} {c.lastName || ''}</option>
                      ))}
                    </select>
                  </label>
                  <div className="flex gap-2 pt-1">
                    <button
                      type="submit"
                      disabled={savingEdit}
                      className="rounded bg-blue-600 px-3 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
                    >
                      {savingEdit ? 'Saving...' : 'Save Changes'}
                    </button>
                    <button
                      type="button"
                      onClick={() => setEditingLead(false)}
                      className="rounded border border-slate-300 px-3 py-1 text-xs dark:border-slate-700"
                    >
                      Cancel
                    </button>
                  </div>
                </form>
              )}

              {canWrite && ALLOWED_NEXT[selected.status].length > 0 && (
                <div>
                  <p className="mb-1.5 text-[11px] font-medium text-slate-500">Advance Status</p>
                  <div className="flex flex-wrap gap-1.5">
                    {ALLOWED_NEXT[selected.status].map((next) => (
                      <button
                        type="button"
                        key={next}
                        onClick={() => handleStatus(selected.id, next)}
                        className="rounded-md border border-blue-200 bg-blue-50 px-2.5 py-1 text-[11px] font-medium text-blue-700 hover:bg-blue-100 dark:border-blue-900 dark:bg-blue-950/50 dark:text-blue-300"
                      >
                        → {next}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {isManager && !selected.closedAt && (
                <label className="block text-[11px] font-medium text-slate-500">
                  Assigned To
                  <select
                    aria-label="Assign lead to team member"
                    value={selected.assignedTo || ''}
                    onChange={(e) => handleAssign(selected.id, e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                  >
                    <option value="">Unassigned</option>
                    {(assigneesQuery.data || []).map((a) => (
                      <option key={a.userId} value={a.userId}>{a.fullName} ({a.roleCode})</option>
                    ))}
                  </select>
                </label>
              )}

              <div className="border-t border-slate-200 pt-3 dark:border-slate-800">
                <div className="flex items-center gap-1.5 text-xs font-semibold">
                  <History className="h-3.5 w-3.5 text-blue-600" />
                  <span>Activity History</span>
                </div>
                <div className="mt-2 space-y-1.5 text-[11px]">
                  {(activitiesQuery.data?.items || []).map((a) => (
                    <div key={a.id} className="rounded bg-slate-50 px-2.5 py-1.5 dark:bg-slate-800/60">
                      <p className="font-medium">{a.summary}</p>
                      <p className="text-[10px] text-slate-500">{a.actorName} · {new Date(a.createdAt).toLocaleString()}</p>
                    </div>
                  ))}
                </div>
              </div>

              {(assignmentsQuery.data?.items.length || 0) > 0 && (
                <div className="border-t border-slate-200 pt-3 dark:border-slate-800">
                  <p className="text-xs font-semibold">Assignment History</p>
                  <div className="mt-1.5 space-y-1 text-[11px] text-slate-600 dark:text-slate-300">
                    {assignmentsQuery.data?.items.map((h) => (
                      <p key={h.id}>
                        {h.previousAssigneeName || 'Unassigned'} → <strong>{h.newAssigneeName || 'Unassigned'}</strong> (by {h.assignedByName})
                      </p>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
