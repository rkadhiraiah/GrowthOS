import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Share2 } from 'lucide-react';
import { createSocialPostDraft, listSocialPosts, type TenantSummary } from '../../lib/api';

export default function SocialPostsPanel({ tenant }: { tenant: TenantSummary }) {
  const qc = useQueryClient();
  const [platform, setPlatform] = useState<'INSTAGRAM' | 'FACEBOOK'>('INSTAGRAM');
  const [caption, setCaption] = useState('');
  const [error, setError] = useState<string | null>(null);

  const query = useQuery({ queryKey: ['social-posts', tenant.id], queryFn: () => listSocialPosts(tenant.id) });

  const mutate = useMutation({
    mutationFn: () => createSocialPostDraft(tenant.id, { platform, caption: caption.trim() }),
    onSuccess: async () => {
      setCaption('');
      setError(null);
      await qc.invalidateQueries({ queryKey: ['social-posts', tenant.id] });
    },
    onError: (err: Error) => setError(err.message),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!caption.trim()) return;
    mutate.mutate();
  }

  return (
    <div className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">{error}</div>}
      <form onSubmit={onSubmit} className="rounded-xl border border-slate-200 bg-white p-4 space-y-3 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-2 text-sm font-semibold">
          <Share2 className="h-4 w-4 text-blue-600" />
          Organic Social Post Draft (Separate from Paid Spend)
        </h3>
        <div className="grid gap-3 sm:grid-cols-4">
          <select
            aria-label="Social Platform"
            value={platform}
            onChange={(e) => setPlatform(e.target.value as 'INSTAGRAM' | 'FACEBOOK')}
            className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-950"
          >
            <option value="INSTAGRAM">INSTAGRAM</option>
            <option value="FACEBOOK">FACEBOOK</option>
          </select>
          <input
            aria-label="Post Caption"
            type="text"
            required
            value={caption}
            onChange={(e) => setCaption(e.target.value)}
            placeholder="Share a studio update..."
            className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm sm:col-span-3 dark:border-slate-700 dark:bg-slate-950"
          />
        </div>
        <button
          type="submit"
          disabled={mutate.isPending}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50"
        >
          <Plus className="h-3.5 w-3.5" /> Save Organic Draft
        </button>
      </form>

      <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2 dark:border-slate-800 dark:bg-slate-900">
        <h3 className="text-sm font-semibold">Social Drafts</h3>
        {(query.data ?? []).length === 0 ? (
          <p className="text-xs text-slate-500">No organic social drafts yet.</p>
        ) : (
          (query.data ?? []).map((p) => (
            <div key={p.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-xs dark:border-slate-800">
              <span><strong>{p.platform}</strong> · {p.caption}</span>
              <span className="rounded bg-slate-100 px-2 py-0.5 font-semibold dark:bg-slate-800">{p.status}</span>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
