import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import AdsView from './AdsView';
import type { TenantSummary } from '../../lib/api';

vi.mock('../../lib/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../lib/api')>();
  return {
    ...actual,
    fetchAdsRuntime: vi.fn().mockResolvedValue({ liveSpendingEnabled: false, mode: 'MOCK_ONLY_DEFAULT' }),
    listAdApprovals: vi.fn().mockResolvedValue([]),
    listAdAccounts: vi.fn().mockResolvedValue([]),
    listAdCampaigns: vi.fn().mockResolvedValue([]),
    listAdConnections: vi.fn().mockResolvedValue([]),
    listAdSyncJobs: vi.fn().mockResolvedValue([]),
    fetchAdsAnalytics: vi.fn().mockResolvedValue({ liveSpendingEnabled: false, mode: 'MOCK_ONLY_DEFAULT', totalsByCurrency: [], campaigns: [] }),
    listLeads: vi.fn().mockResolvedValue({ items: [], page: 0, size: 50, totalItems: 0, totalPages: 0 }),
    listLeadAttributions: vi.fn().mockResolvedValue([]),
    listConversionEvents: vi.fn().mockResolvedValue([]),
    listSocialPosts: vi.fn().mockResolvedValue([]),
  };
});

const tenant: TenantSummary = {
  id: 't-1',
  name: 'Glow Studio',
  slug: 'glow-studio',
  businessCategory: 'Salon',
  defaultTimezone: 'Asia/Kolkata',
  defaultCurrency: 'INR',
  onboardingCompleted: true,
  role: 'OWNER',
  branchCount: 1,
};

describe('AdsView', () => {
  it('renders mock spend banner and switches between campaigns, accounts, attribution, and organic social tabs', async () => {
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <AdsView tenant={tenant} />
      </QueryClientProvider>,
    );

    expect(await screen.findByText(/Live Ad Spend Disabled/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Accounts & Sync' }));
    expect(await screen.findByText('Connect Meta Advertising Account')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Attribution' }));
    expect(await screen.findByText('Link CRM Lead to Ad Campaign')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Organic Social' }));
    expect(await screen.findByText(/Organic Social Post Draft/i)).toBeInTheDocument();
  });
});
