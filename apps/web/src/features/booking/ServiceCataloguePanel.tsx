import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Archive, Briefcase, CheckCircle2, Edit3, FolderPlus, Plus, Search, AlertCircle } from 'lucide-react';
import {
  ApiError,
  archiveService,
  archiveServiceCategory,
  createService,
  createServiceCategory,
  listBranches,
  listServiceCategories,
  listServices,
  updateService,
  type ServiceItem,
  type TenantSummary,
} from '../../lib/api';

interface ServiceCataloguePanelProps {
  tenant: TenantSummary;
}

const MANAGER_ROLES = new Set(['BUSINESS_OWNER', 'BUSINESS_ADMIN', 'MARKETING_MANAGER', 'BRANCH_MANAGER']);

export default function ServiceCataloguePanel({ tenant }: ServiceCataloguePanelProps) {
  const queryClient = useQueryClient();
  const canManage = MANAGER_ROLES.has(tenant.role);

  const [search, setSearch] = useState('');
  const [catFilter, setCatFilter] = useState('');
  const [branchFilter, setBranchFilter] = useState('');
  const [catName, setCatName] = useState('');

  const [editingId, setEditingId] = useState<string | null>(null);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [durationMinutes, setDurationMinutes] = useState('30');
  const [bufferMinutes, setBufferMinutes] = useState('0');
  const [priceUnits, setPriceUnits] = useState('500');
  const [currency, setCurrency] = useState(tenant.defaultCurrency || 'INR');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const categoriesQuery = useQuery({
    queryKey: ['bk-categories', tenant.id],
    queryFn: () => listServiceCategories(tenant.id),
  });

  const branchesQuery = useQuery({
    queryKey: ['branches', tenant.id],
    queryFn: () => listBranches(tenant.id),
  });

  const servicesQuery = useQuery({
    queryKey: ['bk-services', tenant.id, search, catFilter, branchFilter],
    queryFn: () =>
      listServices(tenant.id, {
        q: search.trim() || undefined,
        categoryId: catFilter || undefined,
        branchId: branchFilter || undefined,
      }),
  });

  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['bk-categories', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['bk-services', tenant.id] }),
    ]);

  const createCatMutation = useMutation({
    mutationFn: () => createServiceCategory(tenant.id, { name: catName.trim() }),
    onSuccess: async () => {
      setCatName('');
      setError(null);
      await refresh();
    },
    onError: (err) => setError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to create category.'),
  });

  const archiveCatMutation = useMutation({
    mutationFn: (id: string) => archiveServiceCategory(tenant.id, id),
    onSuccess: refresh,
  });

  const saveServiceMutation = useMutation({
    mutationFn: () => {
      const priceMinor = Math.round((Number(priceUnits) || 0) * 100);
      const payload = {
        categoryId: categoryId || undefined,
        name: name.trim(),
        description: description.trim() || undefined,
        durationMinutes: Number(durationMinutes) || 30,
        bufferMinutes: Number(bufferMinutes) || 0,
        priceMinorUnits: priceMinor,
        currency: currency.trim().toUpperCase() || 'INR',
      };
      return editingId
        ? updateService(tenant.id, editingId, payload)
        : createService(tenant.id, payload);
    },
    onSuccess: async () => {
      resetForm();
      setError(null);
      setFeedback(editingId ? 'Service updated.' : 'Service created.');
      await refresh();
    },
    onError: (err) => {
      setFeedback(null);
      setError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to save service.');
    },
  });

  const archiveServiceMutation = useMutation({
    mutationFn: (id: string) => archiveService(tenant.id, id),
    onSuccess: refresh,
  });

  function startEdit(s: ServiceItem) {
    setEditingId(s.id);
    setName(s.name);
    setDescription(s.description || '');
    setCategoryId(s.categoryId || '');
    setDurationMinutes(String(s.durationMinutes));
    setBufferMinutes(String(s.bufferMinutes));
    setPriceUnits((s.priceMinorUnits / 100).toFixed(2));
    setCurrency(s.currency);
    setFeedback(null);
    setError(null);
  }

  function resetForm() {
    setEditingId(null);
    setName('');
    setDescription('');
    setCategoryId('');
    setDurationMinutes('30');
    setBufferMinutes('0');
    setPriceUnits('500');
    setCurrency(tenant.defaultCurrency || 'INR');
  }

  const categories = categoriesQuery.data ?? [];
  const branches = branchesQuery.data ?? [];
  const services = servicesQuery.data ?? [];

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="flex items-center gap-1.5 text-sm font-semibold">
            <Briefcase className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Services
          </h3>
          <div className="flex flex-wrap gap-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-2 top-2 h-3.5 w-3.5 text-slate-400" />
              <input
                aria-label="Search services"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search..."
                className="rounded-md border border-slate-200 bg-white pl-7 pr-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              />
            </div>
            <select
              aria-label="Filter by category"
              value={catFilter}
              onChange={(e) => setCatFilter(e.target.value)}
              className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">All categories</option>
              {categories.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
            <select
              aria-label="Filter by branch"
              value={branchFilter}
              onChange={(e) => setBranchFilter(e.target.value)}
              className="rounded-md border border-slate-200 bg-white px-2 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">All branches</option>
              {branches.map((b) => (
                <option key={b.id} value={b.id}>{b.name}</option>
              ))}
            </select>
          </div>
        </div>

        {servicesQuery.isLoading ? (
          <p className="mt-4 text-xs text-slate-500">Loading services...</p>
        ) : services.length === 0 ? (
          <p className="mt-4 text-xs text-slate-500">No services found. Add your first service below.</p>
        ) : (
          <div className="mt-4 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                <tr>
                  <th className="py-2 pr-3 font-medium">Service</th>
                  <th className="py-2 pr-3 font-medium">Category</th>
                  <th className="py-2 pr-3 font-medium">Duration</th>
                  <th className="py-2 pr-3 font-medium">Price</th>
                  <th className="py-2 pr-3 font-medium">Branches</th>
                  {canManage && <th className="py-2 text-right font-medium">Actions</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {services.map((s) => (
                  <tr key={s.id}>
                    <td className="py-2 pr-3">
                      <p className="font-medium">{s.name}</p>
                      {s.description && <p className="text-[11px] text-slate-500">{s.description}</p>}
                    </td>
                    <td className="py-2 pr-3 text-slate-600 dark:text-slate-300">{s.categoryName || '—'}</td>
                    <td className="py-2 pr-3">{s.durationMinutes} min{s.bufferMinutes > 0 ? ` (+${s.bufferMinutes})` : ''}</td>
                    <td className="py-2 pr-3 font-medium">
                      {s.currency} {(s.priceMinorUnits / 100).toFixed(2)}
                    </td>
                    <td className="py-2 pr-3 text-[11px] text-slate-500">
                      {s.branches.filter((b) => b.available).map((b) => b.branchName).join(', ') || 'None'}
                    </td>
                    {canManage && (
                      <td className="py-2 text-right space-x-2">
                        <button
                          type="button"
                          onClick={() => startEdit(s)}
                          className="inline-flex items-center gap-1 rounded border border-slate-200 px-2 py-1 text-[11px] hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                        >
                          <Edit3 className="h-3 w-3" /> Edit
                        </button>
                        <button
                          type="button"
                          onClick={() => archiveServiceMutation.mutate(s.id)}
                          className="inline-flex items-center gap-1 rounded border border-rose-200 px-2 py-1 text-[11px] text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300"
                        >
                          <Archive className="h-3 w-3" /> Archive
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {canManage && (
          <form
            className="mt-5 space-y-3 border-t border-slate-200 pt-4 dark:border-slate-800"
            onSubmit={(e) => {
              e.preventDefault();
              saveServiceMutation.mutate();
            }}
          >
            <div className="flex items-center justify-between">
              <h4 className="flex items-center gap-1.5 text-xs font-semibold">
                <Plus className="h-3.5 w-3.5" /> {editingId ? 'Edit Service' : 'Create Service'}
              </h4>
              {editingId && (
                <button type="button" onClick={resetForm} className="text-[11px] text-slate-500 hover:underline">
                  Cancel edit
                </button>
              )}
            </div>
            <div className="grid gap-3 sm:grid-cols-3">
              <label className="space-y-1 text-xs">
                <span className="font-medium">Service Name *</span>
                <input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  required
                  placeholder="Dental Consultation"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Category</span>
                <select
                  value={categoryId}
                  onChange={(e) => setCategoryId(e.target.value)}
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                >
                  <option value="">Uncategorized</option>
                  {categories.map((c) => (
                    <option key={c.id} value={c.id}>{c.name}</option>
                  ))}
                </select>
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Description</span>
                <input
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Brief service details"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Duration (minutes) *</span>
                <input
                  type="number"
                  min={1}
                  max={1440}
                  value={durationMinutes}
                  onChange={(e) => setDurationMinutes(e.target.value)}
                  required
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Buffer (minutes)</span>
                <input
                  type="number"
                  min={0}
                  max={240}
                  value={bufferMinutes}
                  onChange={(e) => setBufferMinutes(e.target.value)}
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <div className="grid grid-cols-3 gap-2">
                <label className="col-span-2 space-y-1 text-xs">
                  <span className="font-medium">Price *</span>
                  <input
                    type="number"
                    min={0}
                    step="0.01"
                    value={priceUnits}
                    onChange={(e) => setPriceUnits(e.target.value)}
                    required
                    className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                  />
                </label>
                <label className="space-y-1 text-xs">
                  <span className="font-medium">Currency</span>
                  <input
                    maxLength={3}
                    value={currency}
                    onChange={(e) => setCurrency(e.target.value.toUpperCase())}
                    className="w-full rounded-md border border-slate-200 bg-white px-2 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                  />
                </label>
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                {error && (
                  <span className="inline-flex items-center gap-1 text-xs text-rose-600">
                    <AlertCircle className="h-3.5 w-3.5" /> {error}
                  </span>
                )}
                {feedback && (
                  <span className="inline-flex items-center gap-1 text-xs text-emerald-700">
                    <CheckCircle2 className="h-3.5 w-3.5" /> {feedback}
                  </span>
                )}
              </div>
              <button
                type="submit"
                disabled={saveServiceMutation.isPending}
                className="rounded-lg bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
              >
                {editingId ? 'Save Changes' : 'Create Service'}
              </button>
            </div>
          </form>
        )}
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <FolderPlus className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Service Categories
        </h3>
        <div className="mt-3 flex flex-wrap gap-2">
          {categories.length === 0 ? (
            <p className="text-xs text-slate-500">No categories yet.</p>
          ) : (
            categories.map((cat) => (
              <span
                key={cat.id}
                className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-xs dark:border-slate-700 dark:bg-slate-800"
              >
                {cat.name}
                {canManage && (
                  <button
                    type="button"
                    aria-label={`Archive category ${cat.name}`}
                    onClick={() => archiveCatMutation.mutate(cat.id)}
                    className="text-slate-400 hover:text-rose-600"
                  >
                    ×
                  </button>
                )}
              </span>
            ))
          )}
        </div>
        {canManage && (
          <form
            className="mt-3 flex gap-2"
            onSubmit={(e) => {
              e.preventDefault();
              createCatMutation.mutate();
            }}
          >
            <input
              aria-label="New category name"
              value={catName}
              onChange={(e) => setCatName(e.target.value)}
              placeholder="New category name..."
              required
              className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            />
            <button
              type="submit"
              className="rounded-md border border-slate-200 px-3 py-1.5 text-xs font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              Add Category
            </button>
          </form>
        )}
      </section>
    </div>
  );
}
