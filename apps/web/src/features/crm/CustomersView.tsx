import { useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Archive, Plus, Search, AlertCircle, CheckCircle2, MessageSquareText } from 'lucide-react';
import {
  addCustomerNote,
  archiveCustomer,
  archiveCustomerNote,
  createCustomer,
  editCustomerNote,
  listCustomerNotes,
  listCustomers,
  updateCustomer,
  type Customer,
  type TenantSummary,
  type UserSummary,
} from '../../lib/api';

interface CustomersViewProps {
  tenant: TenantSummary;
  user: UserSummary;
}

export default function CustomersView({ tenant, user }: CustomersViewProps) {
  const queryClient = useQueryClient();
  const isManager = tenant.role === 'BUSINESS_OWNER' || tenant.role === 'BUSINESS_ADMIN';
  const canWrite = tenant.role !== 'SUPPORT_AGENT';

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ACTIVE');
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{ kind: 'ok' | 'err'; msg: string } | null>(null);

  // Create form
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [companyName, setCompanyName] = useState('');
  const [source, setSource] = useState('');

  // Edit state
  const [editing, setEditing] = useState(false);
  const [editForm, setEditForm] = useState({ firstName: '', lastName: '', email: '', phone: '', companyName: '', source: '' });

  // Notes state
  const [noteBody, setNoteBody] = useState('');
  const [editingNoteId, setEditingNoteId] = useState<string | null>(null);
  const [editingNoteBody, setEditingNoteBody] = useState('');

  const customersQuery = useQuery({
    queryKey: ['crm-customers', tenant.id, search, statusFilter, page],
    queryFn: () => listCustomers(tenant.id, { q: search, status: statusFilter, page, size: 10 }),
  });

  const selected: Customer | null =
    customersQuery.data?.items.find((c) => c.id === selectedId) ?? null;

  const notesQuery = useQuery({
    queryKey: ['crm-customer-notes', tenant.id, selected?.id],
    queryFn: () => listCustomerNotes(tenant.id, selected!.id),
    enabled: Boolean(selected),
  });

  async function refreshAll() {
    await queryClient.invalidateQueries({ queryKey: ['crm-customers', tenant.id] });
    await queryClient.invalidateQueries({ queryKey: ['crm-summary', tenant.id] });
    await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
  }

  async function handleCreate(e: FormEvent) {
    e.preventDefault();
    setFeedback(null);
    try {
      const created = await createCustomer(tenant.id, {
        firstName,
        lastName: lastName || undefined,
        email: email || undefined,
        phone: phone || undefined,
        companyName: companyName || undefined,
        source: source || undefined,
      });
      setFirstName(''); setLastName(''); setEmail(''); setPhone(''); setCompanyName(''); setSource('');
      setSelectedId(created.id);
      await refreshAll();
      setFeedback({ kind: 'ok', msg: 'Customer created.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to create customer.' });
    }
  }

  function startEdit(c: Customer) {
    setEditForm({
      firstName: c.firstName,
      lastName: c.lastName || '',
      email: c.email || '',
      phone: c.phone || '',
      companyName: c.companyName || '',
      source: c.source || '',
    });
    setEditing(true);
  }

  async function handleUpdate(e: FormEvent) {
    e.preventDefault();
    if (!selected) return;
    setFeedback(null);
    try {
      await updateCustomer(tenant.id, selected.id, {
        firstName: editForm.firstName,
        lastName: editForm.lastName || undefined,
        email: editForm.email || undefined,
        phone: editForm.phone || undefined,
        companyName: editForm.companyName || undefined,
        source: editForm.source || undefined,
      });
      setEditing(false);
      await refreshAll();
      setFeedback({ kind: 'ok', msg: 'Customer updated.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to update customer.' });
    }
  }

  async function handleArchive(c: Customer) {
    setFeedback(null);
    try {
      await archiveCustomer(tenant.id, c.id);
      setEditing(false);
      await refreshAll();
      setFeedback({ kind: 'ok', msg: 'Customer archived.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to archive customer.' });
    }
  }

  async function handleAddNote(e: FormEvent) {
    e.preventDefault();
    if (!selected || !noteBody.trim()) return;
    setFeedback(null);
    try {
      await addCustomerNote(tenant.id, selected.id, noteBody);
      setNoteBody('');
      await queryClient.invalidateQueries({ queryKey: ['crm-customer-notes', tenant.id, selected.id] });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to add note.' });
    }
  }

  async function handleSaveNoteEdit(noteId: string) {
    if (!selected || !editingNoteBody.trim()) return;
    setFeedback(null);
    try {
      await editCustomerNote(tenant.id, selected.id, noteId, editingNoteBody);
      setEditingNoteId(null);
      await queryClient.invalidateQueries({ queryKey: ['crm-customer-notes', tenant.id, selected.id] });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to edit note.' });
    }
  }

  async function handleArchiveNote(noteId: string) {
    if (!selected) return;
    setFeedback(null);
    try {
      await archiveCustomerNote(tenant.id, selected.id, noteId);
      await queryClient.invalidateQueries({ queryKey: ['crm-customer-notes', tenant.id, selected.id] });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Unable to archive note.' });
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
          <h3 className="text-sm font-semibold">Add Customer</h3>
          <div className="mt-3 grid gap-2 sm:grid-cols-3">
            <input required placeholder="First name *" value={firstName} onChange={(e) => setFirstName(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input placeholder="Last name" value={lastName} onChange={(e) => setLastName(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input placeholder="Phone (+91...)" value={phone} onChange={(e) => setPhone(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input placeholder="Company" value={companyName} onChange={(e) => setCompanyName(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
            <input placeholder="Source (e.g. Instagram)" value={source} onChange={(e) => setSource(e.target.value)} className="rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700" />
          </div>
          <button type="submit" className="mt-3 inline-flex items-center gap-1 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-700">
            <Plus className="h-3.5 w-3.5" /> Create Customer
          </button>
        </form>
      )}

      <div className="grid gap-4 lg:grid-cols-5">
        <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-3 dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative flex-1 min-w-44">
              <Search className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-slate-400" />
              <input
                aria-label="Search customers"
                placeholder="Search name, email, phone..."
                value={search}
                onChange={(e) => { setSearch(e.target.value); setPage(0); }}
                className="w-full rounded-lg border border-slate-300 bg-transparent py-1.5 pl-8 pr-3 text-xs dark:border-slate-700"
              />
            </div>
            <select
              aria-label="Customer status filter"
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}
              className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="ACTIVE">Active</option>
              <option value="ARCHIVED">Archived</option>
              <option value="ALL">All</option>
            </select>
          </div>

          {customersQuery.isLoading ? (
            <p className="mt-4 text-xs text-slate-500">Loading customers...</p>
          ) : customersQuery.isError ? (
            <p className="mt-4 text-xs text-rose-600">Failed to load customers.</p>
          ) : customersQuery.data && customersQuery.data.items.length === 0 ? (
            <p className="mt-4 text-xs text-slate-500">No customers found.</p>
          ) : (
            <div className="mt-3 divide-y divide-slate-100 dark:divide-slate-800">
              {customersQuery.data?.items.map((c) => (
                <button
                  type="button"
                  key={c.id}
                  onClick={() => { setSelectedId(c.id); setEditing(false); }}
                  className={`flex w-full items-center justify-between px-2 py-2.5 text-left text-xs hover:bg-slate-50 dark:hover:bg-slate-800/60 ${selected?.id === c.id ? 'bg-blue-50/70 dark:bg-blue-950/30' : ''}`}
                >
                  <div>
                    <p className="font-semibold">{c.firstName} {c.lastName || ''}</p>
                    <p className="text-slate-500">{c.email || c.phone || 'No contact info'}{c.companyName ? ` · ${c.companyName}` : ''}</p>
                  </div>
                  <span className={`rounded px-2 py-0.5 text-[10px] font-semibold ${c.status === 'ACTIVE' ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' : 'bg-slate-100 text-slate-500 dark:bg-slate-800'}`}>
                    {c.status}
                  </span>
                </button>
              ))}
            </div>
          )}

          {customersQuery.data && customersQuery.data.totalPages > 1 && (
            <div className="mt-3 flex items-center justify-between text-xs">
              <button type="button" disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="rounded border px-2 py-1 disabled:opacity-40">Prev</button>
              <span>Page {page + 1} of {customersQuery.data.totalPages}</span>
              <button type="button" disabled={page + 1 >= customersQuery.data.totalPages} onClick={() => setPage((p) => p + 1)} className="rounded border px-2 py-1 disabled:opacity-40">Next</button>
            </div>
          )}
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-2 dark:border-slate-800 dark:bg-slate-900">
          {!selected ? (
            <p className="text-xs text-slate-500">Select a customer to view details and notes.</p>
          ) : (
            <div className="space-y-4">
              {!editing ? (
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-semibold">{selected.firstName} {selected.lastName || ''}</h3>
                      <p className="text-xs text-slate-500">{selected.status}{selected.source ? ` · ${selected.source}` : ''}</p>
                    </div>
                    <div className="flex gap-1.5">
                      {canWrite && selected.status === 'ACTIVE' && (
                        <button type="button" onClick={() => startEdit(selected)} className="rounded border border-slate-200 px-2 py-1 text-[11px] hover:bg-slate-50 dark:border-slate-700">Edit</button>
                      )}
                      {isManager && selected.status === 'ACTIVE' && (
                        <button type="button" onClick={() => handleArchive(selected)} className="inline-flex items-center gap-1 rounded border border-rose-200 px-2 py-1 text-[11px] text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300">
                          <Archive className="h-3 w-3" /> Archive
                        </button>
                      )}
                    </div>
                  </div>
                  <dl className="mt-3 space-y-1 text-xs">
                    <div><dt className="inline text-slate-500">Email: </dt><dd className="inline">{selected.email || '—'}</dd></div>
                    <div><dt className="inline text-slate-500">Phone: </dt><dd className="inline">{selected.phone || '—'}</dd></div>
                    <div><dt className="inline text-slate-500">Company: </dt><dd className="inline">{selected.companyName || '—'}</dd></div>
                  </dl>
                </div>
              ) : (
                <form onSubmit={handleUpdate} className="space-y-2">
                  <input required value={editForm.firstName} onChange={(e) => setEditForm({ ...editForm, firstName: e.target.value })} placeholder="First name" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <input value={editForm.lastName} onChange={(e) => setEditForm({ ...editForm, lastName: e.target.value })} placeholder="Last name" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <input type="email" value={editForm.email} onChange={(e) => setEditForm({ ...editForm, email: e.target.value })} placeholder="Email" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <input value={editForm.phone} onChange={(e) => setEditForm({ ...editForm, phone: e.target.value })} placeholder="Phone" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <input value={editForm.companyName} onChange={(e) => setEditForm({ ...editForm, companyName: e.target.value })} placeholder="Company" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <input value={editForm.source} onChange={(e) => setEditForm({ ...editForm, source: e.target.value })} placeholder="Source" className="w-full rounded border px-2.5 py-1 text-xs dark:border-slate-700 dark:bg-transparent" />
                  <div className="flex gap-2">
                    <button type="submit" className="rounded bg-blue-600 px-3 py-1 text-xs font-medium text-white">Save</button>
                    <button type="button" onClick={() => setEditing(false)} className="rounded border px-3 py-1 text-xs">Cancel</button>
                  </div>
                </form>
              )}

              <div className="border-t border-slate-200 pt-3 dark:border-slate-800">
                <div className="flex items-center gap-1.5 text-xs font-semibold">
                  <MessageSquareText className="h-3.5 w-3.5 text-blue-600" />
                  <span>Notes</span>
                </div>
                {selected.status === 'ACTIVE' && (
                  <form onSubmit={handleAddNote} className="mt-2 flex gap-1.5">
                    <input
                      placeholder="Add a customer note..."
                      value={noteBody}
                      onChange={(e) => setNoteBody(e.target.value)}
                      className="flex-1 rounded border border-slate-300 bg-transparent px-2.5 py-1 text-xs dark:border-slate-700"
                    />
                    <button type="submit" className="rounded bg-slate-900 px-2.5 py-1 text-xs font-medium text-white dark:bg-slate-100 dark:text-slate-900">Add</button>
                  </form>
                )}
                <div className="mt-2 space-y-2">
                  {(notesQuery.data?.items || []).map((n) => {
                    const canManageNote = isManager || n.authorUserId === user.id;
                    return (
                      <div key={n.id} className="rounded-lg bg-slate-50 p-2.5 text-xs dark:bg-slate-800/60">
                        {editingNoteId === n.id ? (
                          <div className="space-y-1.5">
                            <input value={editingNoteBody} onChange={(e) => setEditingNoteBody(e.target.value)} className="w-full rounded border px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-900" />
                            <div className="flex gap-1.5">
                              <button type="button" onClick={() => handleSaveNoteEdit(n.id)} className="rounded bg-blue-600 px-2 py-0.5 text-[11px] text-white">Save</button>
                              <button type="button" onClick={() => setEditingNoteId(null)} className="rounded border px-2 py-0.5 text-[11px]">Cancel</button>
                            </div>
                          </div>
                        ) : (
                          <>
                            <p>{n.body}</p>
                            <div className="mt-1 flex items-center justify-between text-[10px] text-slate-500">
                              <span>{n.authorName} · {new Date(n.createdAt).toLocaleString()}</span>
                              {canManageNote && (
                                <span className="flex gap-2">
                                  <button type="button" onClick={() => { setEditingNoteId(n.id); setEditingNoteBody(n.body); }} className="hover:underline">Edit</button>
                                  <button type="button" onClick={() => handleArchiveNote(n.id)} className="text-rose-600 hover:underline">Archive</button>
                                </span>
                              )}
                            </div>
                          </>
                        )}
                      </div>
                    );
                  })}
                  {notesQuery.data?.items.length === 0 && (
                    <p className="text-[11px] text-slate-500">No notes yet.</p>
                  )}
                </div>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
