import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Eye, Plus, Users } from 'lucide-react';
import {
  createSegment,
  listSegments,
  previewSegment,
  type AudiencePreview,
  type TenantSummary,
} from '../../lib/api';

export default function SegmentsPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [customerStatus, setCustomerStatus] = useState('ACTIVE');
  const [leadStatus, setLeadStatus] = useState('');
  const [customerSource, setCustomerSource] = useState('');
  const [preview, setPreview] = useState<AudiencePreview | null>(null);
  const [error, setError] = useState<string | null>(null);

  const segmentsQuery = useQuery({
    queryKey: ['bc-segments', tenant.id],
    queryFn: () => listSegments(tenant.id),
  });

  const createMutation = useMutation({
    mutationFn: () => {
      const filters: Record<string, string> = {};
      if (customerStatus) filters.customerStatus = customerStatus;
      if (leadStatus) filters.leadStatus = leadStatus;
      if (customerSource.trim()) filters.customerSource = customerSource.trim();
      return createSegment(tenant.id, { name: name.trim(), description: description.trim() || undefined, filters });
    },
    onSuccess: async () => {
      setName('');
      setDescription('');
      setError(null);
      await qc.invalidateQueries({ queryKey: ['bc-segments', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  const previewMutation = useMutation({
    mutationFn: (segmentId: string) => previewSegment(tenant.id, segmentId, 80, tenant.defaultCurrency || 'INR'),
    onSuccess: (data) => {
      setPreview(data);
      setError(null);
    },
    onError: (err: Error) => setError(err.message),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!name.trim()) return;
    createMutation.mutate();
  }

  return (
    <div className="space-y-4">
      {error && (
        <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-200">
          {error}
        </div>
      )}

      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <Users className="h-4 w-4 text-blue-600" />
          New Audience Segment
        </h3>
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="block text-xs font-medium">
            Segment Name
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Active Consented Clients"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Description
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Optional description"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
          <label className="block text-xs font-medium">
            Customer Status
            <select
              value={customerStatus}
              onChange={(e) => setCustomerStatus(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              <option value="ACTIVE">ACTIVE</option>
              <option value="ARCHIVED">ARCHIVED</option>
              <option value="ALL">ALL</option>
            </select>
          </label>
          <label className="block text-xs font-medium">
            Lead Status (optional)
            <select
              value={leadStatus}
              onChange={(e) => setLeadStatus(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            >
              <option value="">Any</option>
              <option value="NEW">NEW</option>
              <option value="CONTACTED">CONTACTED</option>
              <option value="QUALIFIED">QUALIFIED</option>
              <option value="PROPOSAL">PROPOSAL</option>
              <option value="WON">WON</option>
            </select>
          </label>
          <label className="block text-xs font-medium">
            Customer Source (optional)
            <input
              type="text"
              value={customerSource}
              onChange={(e) => setCustomerSource(e.target.value)}
              placeholder="e.g. WHATSAPP"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
            />
          </label>
        </div>
        <button
          type="submit"
          disabled={createMutation.isPending}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" />
          Save Segment
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="mb-3 text-sm font-semibold">Saved Segments</h3>
        {segmentsQuery.isLoading ? (
          <p className="text-xs text-slate-500">Loading segments...</p>
        ) : (segmentsQuery.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No saved audience segments yet.</p>
        ) : (
          <div className="space-y-2">
            {(segmentsQuery.data ?? []).map((seg) => (
              <div key={seg.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-100 p-3 dark:border-slate-800">
                <div>
                  <p className="text-sm font-medium">{seg.name}</p>
                  <p className="text-xs text-slate-500">
                    {seg.description || 'Structured filter'} · {JSON.stringify(seg.filtersJson)}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => previewMutation.mutate(seg.id)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                >
                  <Eye className="h-3.5 w-3.5" /> Preview Eligible
                </button>
              </div>
            ))}
          </div>
        )}
      </div>

      {preview && (
        <div className="rounded-xl border border-blue-200 bg-blue-50/50 p-4 space-y-2 dark:border-blue-900 dark:bg-blue-950/30">
          <h4 className="text-sm font-semibold">Eligibility Preview</h4>
          <div className="grid gap-2 text-xs sm:grid-cols-5">
            <div>Matched: <strong>{preview.totalMatched}</strong></div>
            <div>Eligible: <strong className="text-emerald-700 dark:text-emerald-400">{preview.eligibleCount}</strong></div>
            <div>No consent: <strong>{preview.excludedNoConsent}</strong></div>
            <div>No phone: <strong>{preview.excludedNoPhone}</strong></div>
            <div>Est. cost: <strong>{(preview.estimatedCostMinor / 100).toFixed(2)} {preview.currency}</strong></div>
          </div>
        </div>
      )}
    </div>
  );
}
