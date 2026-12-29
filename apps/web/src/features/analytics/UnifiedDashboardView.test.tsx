import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import UnifiedDashboardView from './UnifiedDashboardView';
import type { TenantSummary } from '../../lib/api';

vi.mock('../../lib/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../lib/api')>();
  return {
    ...actual,
    fetchAnalyticsOverview: vi.fn().mockResolvedValue({
      metadata: { tenantId: 't-1', fromDate: '2026-12-01', toDate: '2026-12-30', fromInstant: '', toInstant: '', businessTimezone: 'Asia/Kolkata', computedAt: '', dataSource: 'MODULE_PORTS_REALTIME_DB' },
      crm: { totalCustomers: 5, activeCustomers: 4, newCustomers: 2, totalLeads: 3, leadsByStatus: { NEW: 2, WON: 1 }, wonLeads: 1, lostLeads: 0, leadConversionRatePercent: 33.33, openPipelineByCurrency: { INR: 1000 } },
      messaging: { totalConversations: 2, openConversations: 1, inboundMessages: 4, outboundMessages: 3, deliveredMessages: 3, failedMessages: 0, suppressedContacts: 0, estimatedCostMinorByCurrency: {} },
      bookings: { totalBookings: 2, pendingBookings: 0, confirmedBookings: 2, completedBookings: 0, cancelledBookings: 0, noShowBookings: 0, bookingConversionRatePercent: 100, confirmedValueMinorByCurrency: { INR: 120000 } },
      broadcasts: { totalCampaigns: 1, scheduledCampaigns: 0, completedCampaigns: 1, eligibleRecipients: 2, sentMessages: 2, deliveredMessages: 2, failedMessages: 0, suppressedRecipients: 0, estimatedCostMinorByCurrency: { INR: 160 } },
      ads: { byCurrency: [{ currency: 'INR', impressions: 20000, clicks: 600, spendMinor: 300000, ctrPercent: 3.0, cpcMinor: 500, attributedLeads: 1, attributedBookings: 1, confirmedRevenueMinor: 60000, estimatedRevenueMinor: 0, roas: 0.2 }] },
      agents: { totalExecutions: 1, successfulExecutions: 1, failedExecutions: 0, pendingApprovals: 0, approvedActions: 1, rejectedActions: 0, toolCalls: 3, totalTokens: 46, estimatedCostMicrosByCurrency: {} },
    }),
    listDashboardTemplates: vi.fn().mockResolvedValue([
      { id: 'tpl-1', templateKey: 'SERVICE_BUSINESS', name: 'Service Business', description: 'Salon metrics', businessType: 'SERVICE', layoutJson: [] },
    ]),
    listDashboards: vi.fn().mockResolvedValue([]),
    listReportExports: vi.fn().mockResolvedValue([]),
  };
});

const tenant: TenantSummary = {
  id: 't-1',
  name: 'Apex Salon',
  slug: 'apex-salon',
  businessCategory: 'Salon',
  defaultTimezone: 'Asia/Kolkata',
  defaultCurrency: 'INR',
  onboardingCompleted: true,
  role: 'OWNER',
  branchCount: 1,
};

describe('UnifiedDashboardView', () => {
  it('renders cross-module KPI overview and switches across templates, customization, and exports tabs', async () => {
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <UnifiedDashboardView tenant={tenant} />
      </QueryClientProvider>,
    );

    expect(await screen.findByText(/5 customers · 3 leads/i)).toBeInTheDocument();
    expect(await screen.findByText(/1200\.00 INR/i)).toBeInTheDocument();
    expect(await screen.findByText(/ROAS 0\.2x/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Templates' }));
    expect(await screen.findByText('Service Business')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: 'Exports' }));
    expect(await screen.findByText(/Generate CSV Export/i)).toBeInTheDocument();
  });
});
