import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  Check,
  CheckCheck,
  Clock,
  FlaskConical,
  Link2,
  Mail,
  Phone,
  Send,
  ShieldAlert,
  ShieldCheck,
  UserCheck,
  XCircle,
} from 'lucide-react';
import {
  ApiError,
  listConversations,
  listMessageTemplates,
  listMessages,
  listWhatsAppChannels,
  sendConversationMessage,
  simulateMockInboundMessage,
  updateConversationStatus,
  type ChatMessage,
  type ConversationStatus,
  type MessageDeliveryStatus,
  type MessageType,
  type TenantSummary,
} from '../../lib/api';

interface ConversationsInboxProps {
  tenant: TenantSummary;
}

const CONVERSATION_STATUSES: ConversationStatus[] = ['OPEN', 'PENDING', 'HANDED_OFF', 'RESOLVED'];

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `ui-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export default function ConversationsInbox({ tenant }: ConversationsInboxProps) {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [messageType, setMessageType] = useState<MessageType>('TEXT');
  const [bodyText, setBodyText] = useState('');
  const [selectedTemplateId, setSelectedTemplateId] = useState('');
  const [composerError, setComposerError] = useState<string | null>(null);
  const [composerSuccess, setComposerSuccess] = useState<string | null>(null);

  // Mock inbound simulator state
  const [showSim, setShowSim] = useState(false);
  const [simPhone, setSimPhone] = useState('+919876543210');
  const [simName, setSimName] = useState('');
  const [simText, setSimText] = useState('Hello, I would like to enquire about your services.');
  const [simStatus, setSimStatus] = useState<string | null>(null);

  const channelsQuery = useQuery({
    queryKey: ['wa-channels', tenant.id],
    queryFn: () => listWhatsAppChannels(tenant.id),
  });

  const mockChannels = (channelsQuery.data ?? []).filter((c) => c.mockMode && c.status === 'ACTIVE');

  const conversationsQuery = useQuery({
    queryKey: ['wa-conversations', tenant.id, statusFilter],
    queryFn: () => listConversations(tenant.id, { status: statusFilter || undefined, page: 0, size: 30 }),
  });

  const conversations = conversationsQuery.data?.items ?? [];
  const activeConversation = conversations.find((c) => c.id === selectedId) ?? conversations[0] ?? null;

  const messagesQuery = useQuery({
    queryKey: ['wa-messages', tenant.id, activeConversation?.id],
    queryFn: () => listMessages(tenant.id, activeConversation!.id, 0, 50),
    enabled: Boolean(activeConversation),
  });

  const templatesQuery = useQuery({
    queryKey: ['wa-templates', tenant.id],
    queryFn: () => listMessageTemplates(tenant.id),
  });

  const approvedTemplates = (templatesQuery.data ?? []).filter(
    (t) =>
      t.approvalStatus === 'APPROVED' &&
      (!activeConversation || t.channelConnectionId === activeConversation.channelConnectionId),
  );

  const refreshAll = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['wa-conversations', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['wa-messages', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['wa-summary', tenant.id] }),
      queryClient.invalidateQueries({ queryKey: ['wa-consents', tenant.id] }),
    ]);
  };

  const sendMutation = useMutation({
    mutationFn: async () => {
      if (!activeConversation) throw new Error('Select a conversation first.');
      if (messageType === 'TEMPLATE') {
        const tpl = approvedTemplates.find((t) => t.id === selectedTemplateId);
        if (!tpl) throw new Error('Select an approved template.');
        return sendConversationMessage(
          tenant.id,
          activeConversation.id,
          {
            messageType: 'TEMPLATE',
            category: tpl.category,
            templateName: tpl.templateName,
            templateLanguage: tpl.language,
            bodyText: bodyText.trim() || undefined,
          },
          generateIdempotencyKey(),
        );
      }
      return sendConversationMessage(
        tenant.id,
        activeConversation.id,
        {
          messageType: 'TEXT',
          category: 'SERVICE',
          bodyText: bodyText.trim(),
        },
        generateIdempotencyKey(),
      );
    },
    onSuccess: async (msg) => {
      setBodyText('');
      setComposerError(null);
      setComposerSuccess(
        msg.status === 'FAILED'
          ? `Provider rejected message (${msg.errorCode ?? 'ERROR'}): ${msg.errorMessage ?? 'Delivery failed.'}`
          : `Message ${msg.status.toLowerCase()}.`,
      );
      await refreshAll();
    },
    onError: (err) => {
      setComposerSuccess(null);
      setComposerError(err instanceof ApiError || err instanceof Error ? err.message : 'Unable to send message.');
    },
  });

  const statusMutation = useMutation({
    mutationFn: (status: ConversationStatus) =>
      updateConversationStatus(tenant.id, activeConversation!.id, status),
    onSuccess: refreshAll,
  });

  const simulateMutation = useMutation({
    mutationFn: () => {
      const targetChannel = mockChannels[0];
      if (!targetChannel) throw new Error('No active MOCK_WHATSAPP channel available.');
      return simulateMockInboundMessage(tenant.id, targetChannel.id, {
        fromPhone: simPhone.trim(),
        senderName: simName.trim() || undefined,
        textBody: simText.trim(),
      });
    },
    onSuccess: async (msg) => {
      setSimStatus(`Mock inbound message recorded (${msg.status}).`);
      setSelectedId(msg.conversationId);
      await refreshAll();
    },
    onError: (err) => {
      setSimStatus(err instanceof Error ? err.message : 'Simulation failed.');
    },
  });

  return (
    <div className="space-y-4">
      {mockChannels.length > 0 && (
        <div className="rounded-xl border border-amber-200 bg-amber-50/70 p-3 text-xs text-amber-900 dark:border-amber-900/70 dark:bg-amber-950/40 dark:text-amber-200">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="inline-flex items-center gap-1.5 font-medium">
              <FlaskConical className="h-4 w-4" />
              Mock Mode Active — messages on {mockChannels.map((c) => c.displayName).join(', ')} never leave your local environment.
            </span>
            <button
              type="button"
              onClick={() => setShowSim((v) => !v)}
              className="rounded-md border border-amber-300 bg-white px-2.5 py-1 text-[11px] font-medium text-amber-900 hover:bg-amber-100 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-100"
            >
              {showSim ? 'Hide Simulator' : 'Simulate Inbound Message'}
            </button>
          </div>
          {showSim && (
            <form
              className="mt-3 grid gap-2 sm:grid-cols-4"
              onSubmit={(e) => {
                e.preventDefault();
                simulateMutation.mutate();
              }}
            >
              <input
                aria-label="Simulated sender phone"
                value={simPhone}
                onChange={(e) => setSimPhone(e.target.value)}
                placeholder="+919876543210"
                required
                className="rounded-md border border-amber-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-amber-800 dark:bg-slate-900 dark:text-slate-100"
              />
              <input
                aria-label="Simulated sender name"
                value={simName}
                onChange={(e) => setSimName(e.target.value)}
                placeholder="Sender name (optional)"
                className="rounded-md border border-amber-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-amber-800 dark:bg-slate-900 dark:text-slate-100"
              />
              <input
                aria-label="Simulated message text"
                value={simText}
                onChange={(e) => setSimText(e.target.value)}
                placeholder="Message text (or STOP to test opt-out)"
                required
                className="rounded-md border border-amber-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-amber-800 dark:bg-slate-900 dark:text-slate-100"
              />
              <button
                type="submit"
                disabled={simulateMutation.isPending}
                className="rounded-md bg-amber-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-amber-700 disabled:opacity-60"
              >
                {simulateMutation.isPending ? 'Simulating...' : 'Send Mock Inbound'}
              </button>
              {simStatus && <p className="sm:col-span-4 text-[11px] font-medium">{simStatus}</p>}
            </form>
          )}
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-12">
        {/* Left: Conversation Inbox List */}
        <aside className="rounded-xl border border-slate-200 bg-white shadow-xs lg:col-span-4 dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between border-b border-slate-200 px-3.5 py-2.5 dark:border-slate-800">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Inbox</h3>
            <select
              aria-label="Filter conversations by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="rounded-md border border-slate-200 bg-white px-2 py-1 text-[11px] dark:border-slate-700 dark:bg-slate-900"
            >
              <option value="">All statuses</option>
              {CONVERSATION_STATUSES.map((s) => (
                <option key={s} value={s}>{s}</option>
              ))}
            </select>
          </div>

          {conversationsQuery.isLoading ? (
            <p className="p-4 text-xs text-slate-500">Loading conversations...</p>
          ) : conversationsQuery.isError ? (
            <p className="p-4 text-xs text-rose-600">Unable to load conversations.</p>
          ) : conversations.length === 0 ? (
            <div className="p-6 text-center text-xs text-slate-500">
              No conversations yet. Connect a channel under <strong>Channels &amp; Templates</strong> and receive or simulate an inbound message.
            </div>
          ) : (
            <ul className="divide-y divide-slate-100 max-h-[540px] overflow-y-auto dark:divide-slate-800">
              {conversations.map((conv) => (
                <li key={conv.id}>
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedId(conv.id);
                      setComposerError(null);
                      setComposerSuccess(null);
                    }}
                    className={`w-full px-3.5 py-3 text-left transition-colors ${
                      activeConversation?.id === conv.id
                        ? 'bg-blue-50 dark:bg-blue-950/40'
                        : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-sm font-medium">{conv.customerName}</span>
                      <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                        {conv.status}
                      </span>
                    </div>
                    <p className="mt-0.5 truncate text-xs text-slate-500 dark:text-slate-400">
                      {conv.lastMessagePreview || 'No messages yet'}
                    </p>
                    <div className="mt-1.5 flex items-center justify-between text-[10px] text-slate-400">
                      <span className="inline-flex items-center gap-1">
                        {conv.provider === 'MOCK_WHATSAPP' && (
                          <span className="rounded bg-amber-100 px-1 py-0.5 font-semibold text-amber-800 dark:bg-amber-900/60 dark:text-amber-200">
                            MOCK
                          </span>
                        )}
                        {conv.channelName}
                      </span>
                      {conv.unreadCount > 0 && (
                        <span className="rounded-full bg-blue-600 px-1.5 py-0.5 font-semibold text-white">
                          {conv.unreadCount}
                        </span>
                      )}
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </aside>

        {/* Center: Active Conversation Thread & Composer */}
        <section className="flex flex-col rounded-xl border border-slate-200 bg-white shadow-xs lg:col-span-5 dark:border-slate-800 dark:bg-slate-900">
          {!activeConversation ? (
            <div className="flex flex-1 items-center justify-center p-10 text-xs text-slate-500">
              Select a conversation to view history and reply.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-4 py-3 dark:border-slate-800">
                <div>
                  <h3 className="text-sm font-semibold">{activeConversation.customerName}</h3>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">
                    {activeConversation.customerPhone || 'No phone'} · {activeConversation.channelName}
                  </p>
                </div>
                <select
                  aria-label="Conversation status"
                  value={activeConversation.status}
                  disabled={statusMutation.isPending}
                  onChange={(e) => statusMutation.mutate(e.target.value as ConversationStatus)}
                  className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-900"
                >
                  {CONVERSATION_STATUSES.map((s) => (
                    <option key={s} value={s}>{s}</option>
                  ))}
                </select>
              </div>

              <div className="flex-1 space-y-2.5 overflow-y-auto p-4 max-h-[380px] min-h-[260px] bg-slate-50/50 dark:bg-slate-950/30">
                {messagesQuery.isLoading ? (
                  <p className="text-xs text-slate-500">Loading messages...</p>
                ) : (messagesQuery.data?.items ?? []).length === 0 ? (
                  <p className="text-xs text-slate-500">No messages in this thread yet.</p>
                ) : (
                  (messagesQuery.data?.items ?? []).map((msg) => (
                    <MessageBubble key={msg.id} message={msg} />
                  ))
                )}
              </div>

              <form
                className="space-y-2 border-t border-slate-200 p-3 dark:border-slate-800"
                onSubmit={(e) => {
                  e.preventDefault();
                  sendMutation.mutate();
                }}
              >
                <div className="flex flex-wrap items-center gap-2">
                  <select
                    aria-label="Message type"
                    value={messageType}
                    onChange={(e) => {
                      setMessageType(e.target.value as MessageType);
                      setComposerError(null);
                    }}
                    className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-900"
                  >
                    <option value="TEXT">Free-form (24h Window)</option>
                    <option value="TEMPLATE">Approved Template</option>
                  </select>

                  {messageType === 'TEMPLATE' && (
                    <select
                      aria-label="Approved template"
                      value={selectedTemplateId}
                      onChange={(e) => setSelectedTemplateId(e.target.value)}
                      required
                      className="flex-1 rounded-md border border-slate-200 bg-white px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-900"
                    >
                      <option value="">Select approved template...</option>
                      {approvedTemplates.map((tpl) => (
                        <option key={tpl.id} value={tpl.id}>
                          {tpl.templateName} ({tpl.category} · {tpl.language})
                        </option>
                      ))}
                    </select>
                  )}
                </div>

                {messageType === 'TEXT' && !activeConversation.withinServiceWindow && (
                  <p className="inline-flex items-center gap-1 text-[11px] text-amber-700 dark:text-amber-300">
                    <AlertCircle className="h-3.5 w-3.5" />
                    Outside 24-hour WhatsApp service window. Switch to an Approved Template.
                  </p>
                )}

                <div className="flex gap-2">
                  <input
                    aria-label="Message body"
                    value={bodyText}
                    onChange={(e) => setBodyText(e.target.value)}
                    placeholder={
                      messageType === 'TEMPLATE'
                        ? 'Optional override text (uses template body if blank)'
                        : 'Type a WhatsApp reply...'
                    }
                    required={messageType === 'TEXT'}
                    className="flex-1 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-900"
                  />
                  <button
                    type="submit"
                    disabled={sendMutation.isPending}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-2 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
                  >
                    <Send className="h-3.5 w-3.5" />
                    {sendMutation.isPending ? 'Sending...' : 'Send'}
                  </button>
                </div>

                {composerError && (
                  <p className="flex items-center gap-1 text-[11px] text-rose-600 dark:text-rose-400">
                    <XCircle className="h-3.5 w-3.5" /> {composerError}
                  </p>
                )}
                {composerSuccess && (
                  <p className="text-[11px] text-emerald-700 dark:text-emerald-400">{composerSuccess}</p>
                )}
              </form>
            </>
          )}
        </section>

        {/* Right: Customer Info & Compliance Panel */}
        <aside className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:col-span-3 dark:border-slate-800 dark:bg-slate-900">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Customer Context</h3>
          {!activeConversation ? (
            <p className="mt-3 text-xs text-slate-500">No conversation selected.</p>
          ) : (
            <div className="mt-3 space-y-3 text-xs">
              <div>
                <p className="text-sm font-semibold">{activeConversation.customerName}</p>
                <p className="mt-1 flex items-center gap-1.5 text-slate-600 dark:text-slate-300">
                  <Phone className="h-3.5 w-3.5 text-slate-400" />
                  {activeConversation.customerPhone || '—'}
                </p>
                <p className="mt-1 flex items-center gap-1.5 text-slate-600 dark:text-slate-300">
                  <Mail className="h-3.5 w-3.5 text-slate-400" />
                  {activeConversation.customerEmail || 'No email recorded'}
                </p>
              </div>

              <div className="space-y-2 border-t border-slate-200 pt-3 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="text-slate-500">24h Service Window</span>
                  <span
                    className={`inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                      activeConversation.withinServiceWindow
                        ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                        : 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-300'
                    }`}
                  >
                    <Clock className="h-3 w-3" />
                    {activeConversation.withinServiceWindow ? 'OPEN' : 'EXPIRED'}
                  </span>
                </div>

                <div className="flex items-center justify-between">
                  <span className="text-slate-500">Marketing Consent</span>
                  <span
                    className={`inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                      activeConversation.marketingConsentActive
                        ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                        : 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300'
                    }`}
                  >
                    {activeConversation.marketingConsentActive ? (
                      <>
                        <ShieldCheck className="h-3 w-3" /> OPTED IN
                      </>
                    ) : (
                      <>
                        <ShieldAlert className="h-3 w-3" /> SUPPRESSED
                      </>
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between">
                  <span className="text-slate-500">CRM Lead Link</span>
                  <span className="inline-flex items-center gap-1 text-[11px] font-medium text-slate-700 dark:text-slate-200">
                    {activeConversation.leadId ? (
                      <>
                        <Link2 className="h-3 w-3 text-blue-500" /> Linked
                      </>
                    ) : (
                      'None'
                    )}
                  </span>
                </div>

                <div className="flex items-center justify-between">
                  <span className="text-slate-500">CRM Customer</span>
                  <span className="inline-flex items-center gap-1 text-[11px] font-medium text-slate-700 dark:text-slate-200">
                    <UserCheck className="h-3 w-3 text-emerald-500" /> Verified
                  </span>
                </div>
              </div>
            </div>
          )}
        </aside>
      </div>
    </div>
  );
}

function MessageBubble({ message }: { message: ChatMessage }) {
  const isOutbound = message.direction === 'OUTBOUND';
  return (
    <div className={`flex ${isOutbound ? 'justify-end' : 'justify-start'}`}>
      <div
        className={`max-w-[85%] rounded-xl px-3 py-2 text-xs shadow-xs ${
          isOutbound
            ? 'bg-blue-600 text-white'
            : 'border border-slate-200 bg-white text-slate-900 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100'
        }`}
      >
        {message.templateName && (
          <p className={`mb-0.5 text-[10px] font-semibold uppercase ${isOutbound ? 'text-blue-100' : 'text-slate-400'}`}>
            Template: {message.templateName} ({message.category})
          </p>
        )}
        <p className="whitespace-pre-wrap break-words">{message.bodyText || '[empty message]'}</p>
        {message.status === 'FAILED' && (message.errorCode || message.errorMessage) && (
          <p className="mt-1 rounded bg-rose-500/20 px-1.5 py-0.5 text-[10px] text-rose-100">
            Error {message.errorCode ?? ''}: {message.errorMessage ?? 'Delivery failed'}
          </p>
        )}
        <div className={`mt-1 flex items-center justify-end gap-1 text-[10px] ${isOutbound ? 'text-blue-100' : 'text-slate-400'}`}>
          <span>{new Date(message.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
          {isOutbound && <DeliveryIcon status={message.status} />}
        </div>
      </div>
    </div>
  );
}

function DeliveryIcon({ status }: { status: MessageDeliveryStatus }) {
  switch (status) {
    case 'READ':
      return <span title="Read" aria-label="Read"><CheckCheck className="h-3.5 w-3.5 text-emerald-200" /></span>;
    case 'DELIVERED':
      return <span title="Delivered" aria-label="Delivered"><CheckCheck className="h-3.5 w-3.5" /></span>;
    case 'SENT':
      return <span title="Sent" aria-label="Sent"><Check className="h-3.5 w-3.5" /></span>;
    case 'FAILED':
      return <span title="Failed" aria-label="Failed"><XCircle className="h-3.5 w-3.5 text-rose-200" /></span>;
    default:
      return <span title="Queued" aria-label="Queued"><Clock className="h-3 w-3" /></span>;
  }
}
