import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import BroadcastsView from './BroadcastsView';
import type { TenantSummary } from '../../lib/api';

vi.mock('../../lib/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../lib/api')>();
  return {
    ...actual,
    fetchBroadcastRuntime: vi.fn().mockResolvedValue({ liveSendingEnabled: false, mode: 'MOCK_ONLY_DEFAULT' }),
    listBroadcastApprovals: vi.fn().mockResolvedValue([
      {
        id: 'app-1',
        campaignId: 'camp-1',
        snapshotJson: {},
        snapshotSha256: 'abc123',
        status: 'PENDING',
        requestedBy: 'u1',
        decidedBy: null,
        decisionNote: null,
        expiresAt: '2027-01-01T00:00:00Z',
        decidedAt: null,
        createdAt: '2026-12-29T10:00:00Z',
      },
    ]),
    listWhatsAppChannels: vi.fn().mockResolvedValue([]),
    listMessageTemplates: vi.fn().mockResolvedValue([]),
    listSegments: vi.fn().mockResolvedValue([]),
    listBroadcasts: vi.fn().mockResolvedValue([]),
    listDeadLetters: vi.fn().mockResolvedValue([]),
    listWorkflows: vi.fn().mockResolvedValue([]),
    listWorkflowExecutions: vi.fn().mockResolvedValue([]),
  };
});

const tenant: TenantSummary = {
  id: 't-1',
  name: 'Lotus Wellness',
  slug: 'lotus-wellness',
  businessCategory: 'Wellness',
  defaultTimezone: 'Asia/Kolkata',
  defaultCurrency: 'INR',
  onboardingCompleted: true,
  role: 'OWNER',
  branchCount: 1,
};

describe('BroadcastsView', () => {
  it('renders live-disabled mock banner, pending approval badge, and switches tabs', async () => {
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <BroadcastsView tenant={tenant} />
      </QueryClientProvider>,
    );

    expect(await screen.findByText(/Live Sending Disabled/i)).toBeInTheDocument();
    expect(await screen.findByRole('tab', { name: /Campaigns \(1 pending\)/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Segments' }));
    expect(await screen.findByText('New Audience Segment')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Dead-Letter' }));
    expect(await screen.findByText('Dead-Letter Monitoring')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Workflows' }));
    expect(await screen.findByText('New Deterministic Workflow')).toBeInTheDocument();
  });
});
