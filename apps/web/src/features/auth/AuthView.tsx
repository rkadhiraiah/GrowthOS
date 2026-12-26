import { useState, type FormEvent } from 'react';
import { Lock, Mail, User, AlertCircle } from 'lucide-react';
import { loginUser, registerUser, type UserSummary } from '../../lib/api';

interface AuthViewProps {
  onAuthenticated: (user: UserSummary) => void;
}

export default function AuthView({ onAuthenticated }: AuthViewProps) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      if (mode === 'register') {
        await registerUser({ email, password, fullName });
      }
      const user = await loginUser({ email, password });
      onAuthenticated(user);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="mb-5">
        <h2 className="text-lg font-semibold">
          {mode === 'login' ? 'Sign in to GrowthOS' : 'Create your GrowthOS account'}
        </h2>
        <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
          Secured with BCrypt hashing, HTTP-only session cookies, and CSRF protection.
        </p>
      </div>

      <div className="mb-5 grid grid-cols-2 rounded-lg bg-slate-100 p-1 text-xs font-medium dark:bg-slate-800">
        <button
          type="button"
          onClick={() => { setMode('login'); setError(null); }}
          className={`rounded-md py-1.5 transition ${
            mode === 'login'
              ? 'bg-white text-slate-900 shadow-xs dark:bg-slate-900 dark:text-slate-100'
              : 'text-slate-500 dark:text-slate-400'
          }`}
        >
          Sign In
        </button>
        <button
          type="button"
          onClick={() => { setMode('register'); setError(null); }}
          className={`rounded-md py-1.5 transition ${
            mode === 'register'
              ? 'bg-white text-slate-900 shadow-xs dark:bg-slate-900 dark:text-slate-100'
              : 'text-slate-500 dark:text-slate-400'
          }`}
        >
          Register
        </button>
      </div>

      {error && (
        <div className="mb-4 flex items-start gap-2 rounded-lg bg-rose-50 p-3 text-xs text-rose-700 dark:bg-rose-950/50 dark:text-rose-200">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-4">
        {mode === 'register' && (
          <label className="block text-xs font-medium">
            Full Name
            <div className="relative mt-1">
              <User className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
              <input
                type="text"
                required
                minLength={2}
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Kavya Sharma"
                className="w-full rounded-lg border border-slate-300 bg-transparent py-2 pl-9 pr-3 text-sm focus:border-blue-500 focus:outline-none dark:border-slate-700"
              />
            </div>
          </label>
        )}

        <label className="block text-xs font-medium">
          Work Email
          <div className="relative mt-1">
            <Mail className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="owner@clinic.in"
              className="w-full rounded-lg border border-slate-300 bg-transparent py-2 pl-9 pr-3 text-sm focus:border-blue-500 focus:outline-none dark:border-slate-700"
            />
          </div>
        </label>

        <label className="block text-xs font-medium">
          Password
          <div className="relative mt-1">
            <Lock className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="password"
              required
              minLength={mode === 'register' ? 10 : 1}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder={mode === 'register' ? 'Minimum 10 characters' : 'Your password'}
              className="w-full rounded-lg border border-slate-300 bg-transparent py-2 pl-9 pr-3 text-sm focus:border-blue-500 focus:outline-none dark:border-slate-700"
            />
          </div>
        </label>

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white hover:bg-blue-700 disabled:opacity-60"
        >
          {submitting
            ? 'Please wait...'
            : mode === 'login'
              ? 'Sign In'
              : 'Create Account & Sign In'}
        </button>
      </form>
    </div>
  );
}
