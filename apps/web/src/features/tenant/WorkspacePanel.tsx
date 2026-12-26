import { useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, CheckCircle2, ShieldAlert, Users, Plus, AlertCircle } from 'lucide-react';
import {
  addMembership,
  createBranch,
  listAuditLogs,
  listBranches,
  listMemberships,
  updateMembership,
  updateOnboarding,
  type TenantSummary,
} from '../../lib/api';

interface WorkspacePanelProps {
  tenant: TenantSummary;
  onTenantUpdated: () => void;
}

const ADMIN_ASSIGNABLE_ROLES = ['BRANCH_MANAGER', 'MARKETING_MANAGER', 'SALES_AGENT', 'SUPPORT_AGENT'];
const OWNER_ASSIGNABLE_ROLES = ['BUSINESS_OWNER', 'BUSINESS_ADMIN', ...ADMIN_ASSIGNABLE_ROLES];

export default function WorkspacePanel({ tenant, onTenantUpdated }: WorkspacePanelProps) {
  const queryClient = useQueryClient();
  const isOwner = tenant.role === 'BUSINESS_OWNER';
  const isManager = isOwner || tenant.role === 'BUSINESS_ADMIN';
  const assignableRoles = isOwner ? OWNER_ASSIGNABLE_ROLES : ADMIN_ASSIGNABLE_ROLES;

  const [branchName, setBranchName] = useState('');
  const [branchCode, setBranchCode] = useState('');
  const [memberEmail, setMemberEmail] = useState('');
  const [memberRole, setMemberRole] = useState('SUPPORT_AGENT');
  const [feedback, setFeedback] = useState<{ kind: 'ok' | 'err'; msg: string } | null>(null);

  const branchesQuery = useQuery({
    queryKey: ['branches', tenant.id],
    queryFn: () => listBranches(tenant.id),
  });

  const membershipsQuery = useQuery({
    queryKey: ['memberships', tenant.id],
    queryFn: () => listMemberships(tenant.id),
    enabled: isManager,
  });

  const auditQuery = useQuery({
    queryKey: ['audit-logs', tenant.id],
    queryFn: () => listAuditLogs(tenant.id, 20),
    enabled: isManager,
  });

  async function handleCompleteOnboarding() {
    setFeedback(null);
    try {
      await updateOnboarding(tenant.id, { onboardingCompleted: true });
      await queryClient.invalidateQueries({ queryKey: ['tenants'] });
      await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
      onTenantUpdated();
      setFeedback({ kind: 'ok', msg: 'Onboarding marked complete.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Failed to update onboarding.' });
    }
  }

  async function handleAddBranch(e: FormEvent) {
    e.preventDefault();
    setFeedback(null);
    try {
      await createBranch(tenant.id, { name: branchName, code: branchCode, timezone: tenant.defaultTimezone });
      setBranchName('');
      setBranchCode('');
      await queryClient.invalidateQueries({ queryKey: ['branches', tenant.id] });
      await queryClient.invalidateQueries({ queryKey: ['tenants'] });
      await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
      setFeedback({ kind: 'ok', msg: 'Branch created.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Failed to create branch.' });
    }
  }

  async function handleAddMember(e: FormEvent) {
    e.preventDefault();
    setFeedback(null);
    try {
      await addMembership(tenant.id, { email: memberEmail, roleCode: memberRole });
      setMemberEmail('');
      await queryClient.invalidateQueries({ queryKey: ['memberships', tenant.id] });
      await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
      setFeedback({ kind: 'ok', msg: 'Membership granted.' });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Failed to add member.' });
    }
  }

  async function handleToggleStatus(membershipId: string, currentStatus: string) {
    setFeedback(null);
    const nextStatus = currentStatus === 'ACTIVE' ? 'REVOKED' : 'ACTIVE';
    try {
      await updateMembership(tenant.id, membershipId, { status: nextStatus });
      await queryClient.invalidateQueries({ queryKey: ['memberships', tenant.id] });
      await queryClient.invalidateQueries({ queryKey: ['audit-logs', tenant.id] });
      setFeedback({ kind: 'ok', msg: `Membership set to ${nextStatus}.` });
    } catch (err) {
      setFeedback({ kind: 'err', msg: err instanceof Error ? err.message : 'Failed to update membership.' });
    }
  }

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`flex items-center gap-2 rounded-lg p-3 text-xs ${
            feedback.kind === 'ok'
              ? 'bg-emerald-50 text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200'
              : 'bg-rose-50 text-rose-700 dark:bg-rose-950/50 dark:text-rose-200'
          }`}
        >
          {feedback.kind === 'ok' ? <CheckCircle2 className="h-4 w-4" /> : <AlertCircle className="h-4 w-4" />}
          <span>{feedback.msg}</span>
        </div>
      )}

      {/* Business Summary & Onboarding */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold">{tenant.name}</h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Slug: <code>{tenant.slug}</code> · Role: <strong>{tenant.role}</strong> · {tenant.defaultTimezone} · {tenant.defaultCurrency}
            </p>
          </div>
          {tenant.onboardingCompleted ? (
            <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
              <CheckCircle2 className="h-3.5 w-3.5" />
              Onboarding Complete
            </span>
          ) : (
            isManager && (
              <button
                type="button"
                onClick={handleCompleteOnboarding}
                className="rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-700"
              >
                Mark Onboarding Complete
              </button>
            )
          )}
        </div>
      </section>

      {/* Branches */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center gap-2">
          <Building2 className="h-4 w-4 text-blue-600 dark:text-blue-400" />
          <h3 className="text-sm font-semibold">Branches</h3>
        </div>
        <div className="mt-3 grid gap-2 sm:grid-cols-2">
          {(branchesQuery.data || []).map((b) => (
            <div key={b.id} className="rounded-lg border border-slate-200 p-3 text-xs dark:border-slate-800">
              <p className="font-semibold">{b.name} <span className="text-slate-400">({b.code})</span></p>
              <p className="mt-0.5 text-slate-500">{b.timezone}</p>
            </div>
          ))}
        </div>
        {isManager && (
          <form onSubmit={handleAddBranch} className="mt-4 flex flex-wrap gap-2">
            <input
              required
              placeholder="Branch name"
              value={branchName}
              onChange={(e) => setBranchName(e.target.value)}
              className="flex-1 min-w-40 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700"
            />
            <input
              required
              placeholder="Code (e.g. KOR)"
              value={branchCode}
              onChange={(e) => setBranchCode(e.target.value.toUpperCase())}
              className="w-32 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700"
            />
            <button type="submit" className="inline-flex items-center gap-1 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-medium text-white dark:bg-slate-100 dark:text-slate-900">
              <Plus className="h-3.5 w-3.5" /> Add Branch
            </button>
          </form>
        )}
      </section>

      {/* Memberships */}
      {isManager && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center gap-2">
            <Users className="h-4 w-4 text-blue-600 dark:text-blue-400" />
            <h3 className="text-sm font-semibold">Team Memberships (RBAC)</h3>
          </div>
          <div className="mt-3 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                <tr>
                  <th className="py-2 pr-3">Name</th>
                  <th className="py-2 pr-3">Email</th>
                  <th className="py-2 pr-3">Role</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
                {(membershipsQuery.data || []).map((m) => (
                  <tr key={m.id}>
                    <td className="py-2 pr-3 font-medium">{m.fullName}</td>
                    <td className="py-2 pr-3 text-slate-500">{m.email}</td>
                    <td className="py-2 pr-3"><code>{m.roleCode}</code></td>
                    <td className="py-2 pr-3">{m.status}</td>
                    <td className="py-2 text-right">
                      <button
                        type="button"
                        onClick={() => handleToggleStatus(m.id, m.status)}
                        className="rounded border border-slate-200 px-2 py-0.5 text-[11px] hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                      >
                        {m.status === 'ACTIVE' ? 'Revoke' : 'Restore'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <form onSubmit={handleAddMember} className="mt-4 flex flex-wrap gap-2">
            <input
              required
              type="email"
              placeholder="Registered user email"
              value={memberEmail}
              onChange={(e) => setMemberEmail(e.target.value)}
              className="flex-1 min-w-48 rounded-lg border border-slate-300 bg-transparent px-3 py-1.5 text-xs dark:border-slate-700"
            />
            <select
              value={memberRole}
              onChange={(e) => setMemberRole(e.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
            >
              {assignableRoles.map((r) => (
                <option key={r} value={r}>{r}</option>
              ))}
            </select>
            <button type="submit" className="inline-flex items-center gap-1 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-medium text-white dark:bg-slate-100 dark:text-slate-900">
              <Plus className="h-3.5 w-3.5" /> Grant Access
            </button>
          </form>
        </section>
      )}

      {/* Security Audit Logs */}
      {isManager && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center gap-2">
            <ShieldAlert className="h-4 w-4 text-blue-600 dark:text-blue-400" />
            <h3 className="text-sm font-semibold">Recent Security Audit Logs</h3>
          </div>
          <div className="mt-3 space-y-1.5 text-xs">
            {(auditQuery.data || []).map((a) => (
              <div key={a.id} className="flex flex-wrap items-center justify-between gap-2 rounded bg-slate-50 px-3 py-1.5 dark:bg-slate-800/60">
                <span><strong>{a.action}</strong> · {a.resourceType}</span>
                <span className="text-slate-500">{new Date(a.createdAt).toLocaleString()}</span>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
