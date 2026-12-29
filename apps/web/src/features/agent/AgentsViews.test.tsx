import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, it, expect, vi, afterEach } from 'vitest';
import AgentsView from './AgentsView';

function wrap(ui: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

const ownerTenant = {
  id: 't1',
  slug: 'salon-a',
  name: 'Glow Salon A',
  defaultTimezone: 'Asia/Kolkata',
  defaultCurrency: 'INR',
  businessCategory: 'Salon',
  onboardingCompleted: true,
  role: 'BUSINESS_OWNER',
  branchCount: 1,
};

function mockAgentFetch() {
  return vi.fn().mockImplementation((url: string) => {
    if (url.includes('/agent-usage/summary')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          totalExecutions: 2,
          waitingApprovalExecutions: 1,
          completedExecutions: 1,
          failedExecutions: 0,
          pendingApprovals: 1,
          totalInputTokens: 60,
          totalOutputTokens: 52,
          totalEstimatedCostMicros: 0,
          currency: 'INR',
          mockMode: true,
        }),
      });
    }
    if (url.includes('/branches')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{ id: 'b1', name: 'Main Branch', code: 'HQ', timezone: 'Asia/Kolkata', phone: null, active: true }],
      });
    }
    if (url.includes('/crm/customers')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({ items: [{ id: 'c1', firstName: 'Riya', lastName: 'Sharma', phone: '+919876501122' }], page: 0, size: 100, totalItems: 1, totalPages: 1 }),
      });
    }
    if (url.includes('/approvals')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          id: 'ap1',
          executionId: 'ex1',
          toolCallId: 'tc1',
          agentKey: 'booking-agent',
          toolName: 'createBooking',
          permissionLevel: 'AUTHORIZED_WRITE',
          parametersJson: { serviceId: 's1', startAt: '2026-12-29T12:30:00Z' },
          parametersSha256: 'abcdef1234567890abcdef1234567890abcdef1234567890abcdef1234567890',
          requiredRole: 'MANAGER',
          status: 'PENDING',
          requestedByUserId: 'u1',
          decidedByUserId: null,
          decisionNote: null,
          executedOnce: false,
          expiresAt: '2026-12-28T16:00:00Z',
          decidedAt: null,
          executedAt: null,
          createdAt: '2026-12-28T15:00:00Z',
        }],
      });
    }
    if (url.includes('/agents')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          id: 'a1',
          agentKey: 'booking-agent',
          displayName: 'Booking Agent',
          description: 'Discovers services and prepares bookings.',
          autonomyLevel: 'L2',
          modelProvider: 'mock',
          modelName: 'mock-deterministic-v1',
          allowedTools: ['searchServices', 'getAvailableSlots', 'createBooking'],
          maxToolCalls: 8,
          maxModelCalls: 4,
          maxTokensPerRun: 4000,
          maxDurationSeconds: 30,
          requireApprovalWrites: true,
          enabled: true,
          mockMode: true,
          updatedAt: '2026-12-28T15:00:00Z',
        }],
      });
    }
    if (url.includes('/agent-tools')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          name: 'createBooking',
          description: 'Create booking through BookingAgentPort.',
          permissionLevel: 'AUTHORIZED_WRITE',
          requiresApprovalByDefault: true,
          inputSchema: {},
        }],
      });
    }
    if (url.includes('/agent-evaluations')) {
      return Promise.resolve({ ok: true, status: 200, json: async () => [] });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({ items: [] }) });
  });
}

describe('AI Agents Views', () => {
  afterEach(() => vi.restoreAllMocks());

  it('renders mock AI banner, usage summary, and Booking Agent demo form', async () => {
    vi.stubGlobal('fetch', mockAgentFetch());
    wrap(<AgentsView tenant={ownerTenant} />);

    await waitFor(() => {
      expect(screen.getByText(/Mock AI Mode Active/i)).toBeInTheDocument();
      expect(screen.getByText('112')).toBeInTheDocument(); // 60 + 52 tokens
      expect(screen.getByRole('button', { name: /Execute Booking Agent/i })).toBeInTheDocument();
    });
  });

  it('renders pending approvals with SHA-256 hash and hides approve button for SUPPORT_AGENT', async () => {
    vi.stubGlobal('fetch', mockAgentFetch());
    wrap(<AgentsView tenant={{ ...ownerTenant, role: 'SUPPORT_AGENT' }} />);

    fireEvent.click(screen.getByRole('tab', { name: /Approvals/i }));

    await waitFor(() => {
      expect(screen.getByText('createBooking')).toBeInTheDocument();
      expect(screen.getByText(/abcdef1234567890/i)).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /^Approve$/i })).not.toBeInTheDocument();
  });
});
