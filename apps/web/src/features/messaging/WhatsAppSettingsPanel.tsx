import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, FileText, FlaskConical, KeyRound, Plus, Radio } from 'lucide-react';
import {
  ApiError,
  createMessageTemplate,
  createWhatsAppChannel,
  listMessageTemplates,
  listWhatsAppChannels,
  updateWhatsAppChannel,
  type ChannelProvider,
  type MessageCategory,
  type TenantSummary,
} from '../../lib/api';

interface WhatsAppSettingsPanelProps {
  tenant: TenantSummary;
}

const MANAGER_ROLES = new Set(['BUSINESS_OWNER', 'BUSINESS_ADMIN', 'MARKETING_MANAGER', 'BRANCH_MANAGER']);

export default function WhatsAppSettingsPanel({ tenant }: WhatsAppSettingsPanelProps) {
  const queryClient = useQueryClient();
  const canManage = MANAGER_ROLES.has(tenant.role);

  const [channelKey, setChannelKey] = useState('');
  const [provider, setProvider] = useState<ChannelProvider>('MOCK_WHATSAPP');
  const [displayName, setDisplayName] = useState('');
  const [phoneNumberId, setPhoneNumberId] = useState('');
  const [displayPhone, setDisplayPhone] = useState('');
  const [wabaId, setWabaId] = useState('');
  const [apiVersion, setApiVersion] = useState('v22.0');
  const [accessToken, setAccessToken] = useState('');
  const [appSecret, setAppSecret] = useState('');
  const [verifyToken, setVerifyToken] = useState('');
  const [autoCreateLead, setAutoCreateLead] = useState(true);
  const [channelFeedback, setChannelFeedback] = useState<string | null>(null);
  const [channelError, setChannelError] = useState<string | null>(null);

  const [tplChannelId, setTplChannelId] = useState('');
  const [tplName, setTplName] = useState('');
  const [tplLang, setTplLang] = useState('en');
  const [tplCategory, setTplCategory] = useState<MessageCategory>('UTILITY');
  const [tplApproval, setTplApproval] = useState<'DRAFT' | 'PENDING' | 'APPROVED'>('APPROVED');
  const [tplCostMinor, setTplCostMinor] = useState('12');
  const [tplBody, setTplBody] = useState('');
  const [tplFeedback, setTplFeedback] = useState<string | null>(null);
  const [tplError, setTplError] = useState<string | null>(null);

  const channelsQuery = useQuery({
    queryKey: ['wa-channels', tenant.id],
    queryFn: () => listWhatsAppChannels(tenant.id),
  });

  const templatesQuery = useQuery({
    queryKey: ['wa-templates', tenant.id],
    queryFn: () => listMessageTemplates(tenant.id),
  });

  const channels = channelsQuery.data ?? [];
  const templates = templatesQuery.data ?? [];

  const createChannelMutation = useMutation({
    mutationFn: () =>
      createWhatsAppChannel(tenant.id, {
        channelKey: channelKey.trim(),
        provider,
        displayName: displayName.trim(),
        phoneNumberId: phoneNumberId.trim(),
        displayPhone: displayPhone.trim() || undefined,
        wabaId: wabaId.trim() || undefined,
        apiVersion: apiVersion.trim() || 'v22.0',
        accessToken: accessToken.trim() || undefined,
        appSecret: appSecret.trim() || undefined,
        verifyToken: verifyToken.trim() || undefined,
        autoCreateLead,
      }),
    onSuccess: async () => {
      setChannelKey('');
      setDisplayName('');
      setPhoneNumberId('');
      setDisplayPhone('');
      setWabaId('');
      setAccessToken('');
      setAppSecret('');
      setVerifyToken('');
      setChannelError(null);
      setChannelFeedback('Channel connected. Secrets are stored encrypted and never displayed back.');
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['wa-channels', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['wa-summary', tenant.id] }),
      ]);
    },
    onError: (err) => {
      setChannelFeedback(null);
      setChannelError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to connect channel.');
    },
  });

  const toggleChannelMutation = useMutation({
    mutationFn: ({ id, status, nextAutoLead }: { id: string; status?: 'ACTIVE' | 'PAUSED'; nextAutoLead?: boolean }) =>
      updateWhatsAppChannel(tenant.id, id, { status, autoCreateLead: nextAutoLead }),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['wa-channels', tenant.id] }),
        queryClient.invalidateQueries({ queryKey: ['wa-summary', tenant.id] }),
      ]);
    },
  });

  const createTemplateMutation = useMutation({
    mutationFn: () =>
      createMessageTemplate(tenant.id, {
        channelConnectionId: tplChannelId || channels[0]?.id || '',
        templateName: tplName.trim(),
        language: tplLang.trim() || 'en',
        category: tplCategory,
        approvalStatus: tplApproval,
        estimatedUnitCostMinor: Number(tplCostMinor) || 0,
        currency: tenant.defaultCurrency || 'INR',
        bodyTemplate: tplBody.trim(),
      }),
    onSuccess: async () => {
      setTplName('');
      setTplBody('');
      setTplError(null);
      setTplFeedback('Template saved.');
      await queryClient.invalidateQueries({ queryKey: ['wa-templates', tenant.id] });
    },
    onError: (err) => {
      setTplFeedback(null);
      setTplError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to save template.');
    },
  });

  return (
    <div className="space-y-6">
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold">Connected WhatsApp Channels</h3>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Credentials are write-only and AES-256-GCM encrypted at rest. Only presence flags are returned by the API.
            </p>
          </div>
        </div>

        {channelsQuery.isLoading ? (
          <p className="mt-4 text-xs text-slate-500">Loading channels...</p>
        ) : channels.length === 0 ? (
          <p className="mt-4 text-xs text-slate-500">No WhatsApp channels connected yet.</p>
        ) : (
          <div className="mt-4 grid gap-3 md:grid-cols-2">
            {channels.map((ch) => (
              <div
                key={ch.id}
                className="rounded-lg border border-slate-200 bg-slate-50/70 p-3.5 text-xs dark:border-slate-800 dark:bg-slate-800/40"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex flex-wrap items-center gap-1.5">
                      <Radio className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
                      <span className="font-semibold">{ch.displayName}</span>
                      {ch.mockMode && (
                        <span className="inline-flex items-center gap-1 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800 dark:bg-amber-900/60 dark:text-amber-200">
                          <FlaskConical className="h-2.5 w-2.5" /> MOCK MODE
                        </span>
                      )}
                    </div>
                    <p className="mt-0.5 text-[11px] text-slate-500">
                      key: <code>{ch.channelKey}</code> · {ch.provider} · {ch.apiVersion || 'v22.0'}
                    </p>
                  </div>
                  <span
                    className={`rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                      ch.status === 'ACTIVE'
                        ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                        : 'bg-slate-200 text-slate-700 dark:bg-slate-700 dark:text-slate-200'
                    }`}
                  >
                    {ch.status}
                  </span>
                </div>

                <div className="mt-2 flex flex-wrap gap-3 text-[11px] text-slate-600 dark:text-slate-300">
                  <span className="inline-flex items-center gap-1">
                    <KeyRound className="h-3 w-3" />
                    Token: {ch.hasAccessToken ? 'Configured' : 'Not set'}
                  </span>
                  <span>App Secret: {ch.hasAppSecret ? 'Configured' : 'Not set'}</span>
                  <span>Auto-lead: {ch.autoCreateLead ? 'ON' : 'OFF'}</span>
                </div>

                {canManage && (
                  <div className="mt-3 flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        toggleChannelMutation.mutate({
                          id: ch.id,
                          status: ch.status === 'ACTIVE' ? 'PAUSED' : 'ACTIVE',
                        })
                      }
                      className="rounded-md border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:hover:bg-slate-800"
                    >
                      {ch.status === 'ACTIVE' ? 'Pause Channel' : 'Activate Channel'}
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        toggleChannelMutation.mutate({
                          id: ch.id,
                          nextAutoLead: !ch.autoCreateLead,
                        })
                      }
                      className="rounded-md border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:hover:bg-slate-800"
                    >
                      {ch.autoCreateLead ? 'Disable Auto-Lead' : 'Enable Auto-Lead'}
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}

        {canManage ? (
          <form
            className="mt-5 space-y-3 border-t border-slate-200 pt-4 dark:border-slate-800"
            onSubmit={(e) => {
              e.preventDefault();
              createChannelMutation.mutate();
            }}
          >
            <h4 className="flex items-center gap-1.5 text-xs font-semibold">
              <Plus className="h-3.5 w-3.5" /> Connect WhatsApp Channel
            </h4>
            <div className="grid gap-3 sm:grid-cols-3">
              <label className="space-y-1 text-xs">
                <span className="font-medium">Channel Key *</span>
                <input
                  value={channelKey}
                  onChange={(e) => setChannelKey(e.target.value)}
                  placeholder="clinic-mock-wa"
                  required
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Display Name *</span>
                <input
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  placeholder="Main WhatsApp Desk"
                  required
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Provider *</span>
                <select
                  value={provider}
                  onChange={(e) => setProvider(e.target.value as ChannelProvider)}
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                >
                  <option value="MOCK_WHATSAPP">MOCK_WHATSAPP (Local Testing)</option>
                  <option value="META_CLOUD">META_CLOUD (Official Cloud API)</option>
                </select>
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Phone Number ID *</span>
                <input
                  value={phoneNumberId}
                  onChange={(e) => setPhoneNumberId(e.target.value)}
                  placeholder="100200300400"
                  required
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Display Phone</span>
                <input
                  value={displayPhone}
                  onChange={(e) => setDisplayPhone(e.target.value)}
                  placeholder="+919876500001"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Graph API Version</span>
                <input
                  value={apiVersion}
                  onChange={(e) => setApiVersion(e.target.value)}
                  placeholder="v22.0"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Access Token {provider === 'META_CLOUD' ? '*' : '(optional)'}</span>
                <input
                  type="password"
                  autoComplete="new-password"
                  value={accessToken}
                  onChange={(e) => setAccessToken(e.target.value)}
                  required={provider === 'META_CLOUD'}
                  placeholder="Write-only encrypted secret"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">App Secret {provider === 'META_CLOUD' ? '*' : '(optional)'}</span>
                <input
                  type="password"
                  autoComplete="new-password"
                  value={appSecret}
                  onChange={(e) => setAppSecret(e.target.value)}
                  required={provider === 'META_CLOUD'}
                  placeholder="For X-Hub-Signature-256"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
              <label className="space-y-1 text-xs">
                <span className="font-medium">Verify Token (optional)</span>
                <input
                  type="password"
                  autoComplete="new-password"
                  value={verifyToken}
                  onChange={(e) => setVerifyToken(e.target.value)}
                  placeholder="SHA-256 hashed on server"
                  className="w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900"
                />
              </label>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <label className="inline-flex items-center gap-2 text-xs">
                <input
                  type="checkbox"
                  checked={autoCreateLead}
                  onChange={(e) => setAutoCreateLead(e.target.checked)}
                />
                Automatically create CRM lead on new inbound conversation
              </label>
              <button
                type="submit"
                disabled={createChannelMutation.isPending}
                className="rounded-lg bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
              >
                {createChannelMutation.isPending ? 'Connecting...' : 'Connect Channel'}
              </button>
            </div>
            {channelError && (
              <p className="flex items-center gap-1 text-xs text-rose-600">
                <AlertCircle className="h-3.5 w-3.5" /> {channelError}
              </p>
            )}
            {channelFeedback && (
              <p className="flex items-center gap-1 text-xs text-emerald-700">
                <CheckCircle2 className="h-3.5 w-3.5" /> {channelFeedback}
              </p>
            )}
          </form>
        ) : (
          <p className="mt-4 border-t border-slate-200 pt-3 text-xs text-slate-500 dark:border-slate-800">
            Channel and template management requires a Business Owner, Admin, Marketing Manager, or Branch Manager role.
          </p>
        )}
      </section>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          <FileText className="h-4 w-4 text-blue-600 dark:text-blue-400" /> Message Templates
        </h3>
        <p className="text-xs text-slate-500 dark:text-slate-400">
          Required when replying outside the 24-hour WhatsApp service window or sending marketing messages (requires opt-in consent).
        </p>

        {templates.length === 0 ? (
          <p className="mt-3 text-xs text-slate-500">No templates configured yet.</p>
        ) : (
          <div className="mt-3 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 dark:border-slate-800">
                <tr>
                  <th className="py-2 pr-3 font-medium">Name</th>
                  <th className="py-2 pr-3 font-medium">Category</th>
                  <th className="py-2 pr-3 font-medium">Language</th>
                  <th className="py-2 pr-3 font-medium">Approval</th>
                  <th className="py-2 pr-3 font-medium">Est. Unit Cost</th>
                  <th className="py-2 font-medium">Body Preview</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {templates.map((tpl) => (
                  <tr key={tpl.id}>
                    <td className="py-2 pr-3 font-medium">{tpl.templateName}</td>
                    <td className="py-2 pr-3">{tpl.category}</td>
                    <td className="py-2 pr-3">{tpl.language}</td>
                    <td className="py-2 pr-3">
                      <span
                        className={`rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                          tpl.approvalStatus === 'APPROVED'
                            ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                            : 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300'
                        }`}
                      >
                        {tpl.approvalStatus}
                      </span>
                    </td>
                    <td className="py-2 pr-3">
                      {tpl.currency} {(tpl.estimatedUnitCostMinor / 100).toFixed(2)}
                    </td>
                    <td className="max-w-xs truncate py-2 text-slate-500">{tpl.bodyTemplate}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {canManage && channels.length > 0 && (
          <form
            className="mt-4 space-y-3 border-t border-slate-200 pt-4 dark:border-slate-800"
            onSubmit={(e) => {
              e.preventDefault();
              createTemplateMutation.mutate();
            }}
          >
            <h4 className="text-xs font-semibold">Add Template</h4>
            <div className="grid gap-3 sm:grid-cols-4">
              <select
                aria-label="Template channel"
                value={tplChannelId || channels[0]?.id || ''}
                onChange={(e) => setTplChannelId(e.target.value)}
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              >
                {channels.map((ch) => (
                  <option key={ch.id} value={ch.id}>{ch.displayName}</option>
                ))}
              </select>
              <input
                aria-label="Template name"
                value={tplName}
                onChange={(e) => setTplName(e.target.value)}
                placeholder="booking_followup"
                required
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              />
              <select
                aria-label="Template category"
                value={tplCategory}
                onChange={(e) => setTplCategory(e.target.value as MessageCategory)}
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              >
                <option value="UTILITY">UTILITY</option>
                <option value="MARKETING">MARKETING</option>
                <option value="AUTHENTICATION">AUTHENTICATION</option>
              </select>
              <select
                aria-label="Template approval status"
                value={tplApproval}
                onChange={(e) => setTplApproval(e.target.value as 'DRAFT' | 'PENDING' | 'APPROVED')}
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              >
                <option value="APPROVED">APPROVED (Local Mock)</option>
                <option value="DRAFT">DRAFT</option>
                <option value="PENDING">PENDING</option>
              </select>
            </div>
            <div className="grid gap-3 sm:grid-cols-4">
              <input
                aria-label="Template language"
                value={tplLang}
                onChange={(e) => setTplLang(e.target.value)}
                placeholder="en"
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              />
              <input
                aria-label="Estimated unit cost minor units"
                type="number"
                min={0}
                value={tplCostMinor}
                onChange={(e) => setTplCostMinor(e.target.value)}
                placeholder="Cost (paise)"
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-900"
              />
              <input
                aria-label="Template body"
                value={tplBody}
                onChange={(e) => setTplBody(e.target.value)}
                placeholder="Hi! Thank you for contacting us..."
                required
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs sm:col-span-2 dark:border-slate-700 dark:bg-slate-900"
              />
            </div>
            <div className="flex items-center justify-between gap-2">
              <span className="text-[11px] text-rose-600">{tplError}</span>
              <span className="text-[11px] text-emerald-700">{tplFeedback}</span>
              <button
                type="submit"
                disabled={createTemplateMutation.isPending}
                className="rounded-lg bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
              >
                Save Template
              </button>
            </div>
          </form>
        )}
      </section>
    </div>
  );
}
