import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, it, expect, vi, afterEach } from 'vitest';
import MessagingView from './MessagingView';

function wrap(ui: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

const ownerTenant = {
  id: 't1',
  slug: 'dental-a',
  name: 'Dental Care A',
  defaultTimezone: 'Asia/Kolkata',
  defaultCurrency: 'INR',
  businessCategory: 'Dental',
  onboardingCompleted: true,
  role: 'BUSINESS_OWNER',
  branchCount: 1,
};

function mockMessagingFetch() {
  return vi.fn().mockImplementation((url: string) => {
    if (url.includes('/messaging/summary')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          activeChannels: 1,
          openConversations: 1,
          handedOffConversations: 0,
          inboundMessages: 2,
          outboundMessages: 1,
          deliveredMessages: 1,
          failedMessages: 0,
          suppressedMarketingContacts: 1,
          estimatedCostByCurrency: [{ currency: 'INR', totalMinor: 86, estimated: true }],
        }),
      });
    }
    if (url.includes('/messaging/channels')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          id: 'ch1',
          channelKey: 'dental-mock',
          provider: 'MOCK_WHATSAPP',
          displayName: 'Mock Dental Desk',
          wabaId: null,
          phoneNumberId: '10001',
          displayPhone: '+919876500001',
          apiVersion: 'v22.0',
          hasAccessToken: false,
          hasAppSecret: true,
          autoCreateLead: true,
          status: 'ACTIVE',
          mockMode: true,
          createdAt: '2026-12-28T00:00:00Z',
        }],
      });
    }
    if (url.includes('/conversations/c1/messages')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [
            {
              id: 'm1',
              conversationId: 'c1',
              direction: 'INBOUND',
              providerMessageId: 'wamid.in.1',
              messageType: 'TEXT',
              category: 'SERVICE',
              templateName: null,
              bodyText: 'Need a cleaning appointment',
              status: 'DELIVERED',
              errorCode: null,
              errorMessage: null,
              sentByUserId: null,
              createdAt: '2026-12-28T04:00:00Z',
            },
            {
              id: 'm2',
              conversationId: 'c1',
              direction: 'OUTBOUND',
              providerMessageId: 'wamid.out.1',
              messageType: 'TEXT',
              category: 'SERVICE',
              templateName: null,
              bodyText: 'Happy to help! What day works best?',
              status: 'READ',
              errorCode: null,
              errorMessage: null,
              sentByUserId: 'u1',
              createdAt: '2026-12-28T04:05:00Z',
            },
          ],
          page: 0,
          size: 50,
          totalItems: 2,
          totalPages: 1,
        }),
      });
    }
    if (url.includes('/messaging/conversations')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'c1',
            channelConnectionId: 'ch1',
            channelName: 'Mock Dental Desk',
            provider: 'MOCK_WHATSAPP',
            customerId: 'cust1',
            customerName: 'Asha Rao',
            customerPhone: '+919876543210',
            customerEmail: 'asha@example.com',
            leadId: 'lead1',
            status: 'OPEN',
            lastCustomerMessageAt: '2026-12-28T04:00:00Z',
            lastMessageAt: '2026-12-28T04:05:00Z',
            lastMessagePreview: 'Happy to help! What day works best?',
            unreadCount: 1,
            withinServiceWindow: true,
            marketingConsentActive: false,
          }],
          page: 0,
          size: 30,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    }
    if (url.includes('/messaging/templates')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [],
      });
    }
    if (url.includes('/messaging/consents')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'con1',
            customerId: 'cust1',
            customerName: 'Asha Rao',
            channel: 'WHATSAPP',
            category: 'MARKETING',
            status: 'OPTED_OUT',
            suppressed: true,
            source: 'WHATSAPP_INBOUND_KEYWORD',
            evidenceNote: 'Customer sent opt-out keyword',
            recordedByUserId: null,
            recordedAt: '2026-12-28T04:10:00Z',
          }],
          page: 0,
          size: 50,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    }
    if (url.includes('/crm/customers')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({ items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 }),
      });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  });
}

describe('Messaging Views', () => {
  afterEach(() => vi.restoreAllMocks());

  it('renders summary metrics, mock mode banner, conversation detail, and suppressed consent badge', async () => {
    vi.stubGlobal('fetch', mockMessagingFetch());
    wrap(<MessagingView tenant={ownerTenant} />);

    await waitFor(() => {
      expect(screen.getByText(/Mock Mode Active/i)).toBeInTheDocument();
      expect(screen.getByText('Need a cleaning appointment')).toBeInTheDocument();
      expect(screen.getByText(/Est\. cost: INR 0\.86/i)).toBeInTheDocument();
      expect(screen.getByText('SUPPRESSED')).toBeInTheDocument();
      expect(screen.getByText('Linked')).toBeInTheDocument();
    });
  });

  it('shows channel settings without exposing secrets and hides management form for SUPPORT_AGENT', async () => {
    vi.stubGlobal('fetch', mockMessagingFetch());
    wrap(<MessagingView tenant={{ ...ownerTenant, role: 'SUPPORT_AGENT' }} />);

    fireEvent.click(screen.getByRole('tab', { name: /Channels & Templates/i }));

    await waitFor(() => {
      expect(screen.getByText('Mock Dental Desk')).toBeInTheDocument();
      expect(screen.getByText(/App Secret: Configured/i)).toBeInTheDocument();
      expect(screen.getByText(/requires a Business Owner/i)).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /Connect Channel/i })).not.toBeInTheDocument();
  });

  it('renders consent audit history with opt-out suppression state', async () => {
    vi.stubGlobal('fetch', mockMessagingFetch());
    wrap(<MessagingView tenant={ownerTenant} />);

    fireEvent.click(screen.getByRole('tab', { name: /Consent & Opt-Outs/i }));

    await waitFor(() => {
      expect(screen.getByText('Consent Audit History')).toBeInTheDocument();
      expect(screen.getByText(/OPTED_OUT · SUPPRESSED/i)).toBeInTheDocument();
      expect(screen.getByText('WHATSAPP_INBOUND_KEYWORD')).toBeInTheDocument();
    });
  });
});
