import { useState, type FormEvent } from 'react';
import { Building2, AlertCircle } from 'lucide-react';
import { createBusiness, type TenantSummary } from '../../lib/api';

interface OnboardingViewProps {
  onCreated: (tenant: TenantSummary) => void;
}

export default function OnboardingView({ onCreated }: OnboardingViewProps) {
  const [name, setName] = useState('');
  const [businessCategory, setBusinessCategory] = useState('Clinic / Healthcare');
  const [defaultBranchName, setDefaultBranchName] = useState('Main Branch');
  const [defaultTimezone, setDefaultTimezone] = useState('Asia/Kolkata');
  const [defaultCurrency, setDefaultCurrency] = useState('INR');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const tenant = await createBusiness({
        name,
        businessCategory,
        defaultBranchName,
        defaultTimezone,
        defaultCurrency,
      });
      onCreated(tenant);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to create business.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="mb-5 flex items-center gap-2.5">
        <Building2 className="h-5 w-5 text-blue-600 dark:text-blue-400" />
        <div>
          <h2 className="text-lg font-semibold">Set up your business workspace</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Creates an isolated tenant, your default branch, and assigns you as Business Owner.
          </p>
        </div>
      </div>

      {error && (
        <div className="mb-4 flex items-start gap-2 rounded-lg bg-rose-50 p-3 text-xs text-rose-700 dark:bg-rose-950/50 dark:text-rose-200">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-4">
        <label className="block text-xs font-medium">
          Business Name
          <input
            type="text"
            required
            minLength={2}
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Smile Dental Clinic"
            className="mt-1 w-full rounded-lg border border-slate-300 bg-transparent px-3 py-2 text-sm focus:border-blue-500 focus:outline-none dark:border-slate-700"
          />
        </label>

        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-xs font-medium">
            Category
            <select
              value={businessCategory}
              onChange={(e) => setBusinessCategory(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-900"
            >
              <option>Clinic / Healthcare</option>
              <option>Salon &amp; Spa</option>
              <option>Fitness &amp; Wellness</option>
              <option>Coaching / Consulting</option>
              <option>Other Service Business</option>
            </select>
          </label>

          <label className="block text-xs font-medium">
            Default Branch
            <input
              type="text"
              required
              value={defaultBranchName}
              onChange={(e) => setDefaultBranchName(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-transparent px-3 py-2 text-sm dark:border-slate-700"
            />
          </label>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-xs font-medium">
            Timezone
            <input
              type="text"
              required
              value={defaultTimezone}
              onChange={(e) => setDefaultTimezone(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-transparent px-3 py-2 text-sm dark:border-slate-700"
            />
          </label>

          <label className="block text-xs font-medium">
            Currency
            <input
              type="text"
              required
              minLength={3}
              maxLength={3}
              value={defaultCurrency}
              onChange={(e) => setDefaultCurrency(e.target.value.toUpperCase())}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-transparent px-3 py-2 text-sm dark:border-slate-700"
            />
          </label>
        </div>

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white hover:bg-blue-700 disabled:opacity-60"
        >
          {submitting ? 'Creating Workspace...' : 'Create Business Workspace'}
        </button>
      </form>
    </div>
  );
}
