import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, it, expect, vi, afterEach } from 'vitest';
import CrmDashboardView from './CrmDashboardView';
import CustomersView from './CustomersView';
import LeadsView from './LeadsView';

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

const ownerUser = { id: 'u1', email: 'owner@clinic.in', fullName: 'Owner A' };

describe('CRM Views', () => {
  afterEach(() => vi.restoreAllMocks());

  it('renders CRM summary with separated currency totals', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        totalCustomers: 4,
        activeCustomers: 3,
        totalLeads: 5,
        leadsByStatus: { NEW: 2, CONTACTED: 1, QUALIFIED: 0, PROPOSAL: 0, WON: 1, LOST: 1 },
        wonLeads: 1,
        lostLeads: 1,
        openPipelineByCurrency: [
          { currency: 'INR', amount: 25000 },
          { currency: 'USD', amount: 500 },
        ],
        conversionRatePercent: 50,
      }),
    }));

    wrap(<CrmDashboardView tenantId="t1" />);

    await waitFor(() => {
      expect(screen.getByText('3 / 4')).toBeInTheDocument();
      expect(screen.getByText('50.00%')).toBeInTheDocument();
      expect(screen.getByText(/INR 25,000\.00/)).toBeInTheDocument();
      expect(screen.getByText(/USD 500\.00/)).toBeInTheDocument();
    });
  });

  it('renders empty state cleanly for customer list', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 }),
    }));

    wrap(<CustomersView tenant={ownerTenant} user={ownerUser} />);

    await waitFor(() => {
      expect(screen.getByText(/No customers found/i)).toBeInTheDocument();
    });
  });

  it('renders leads list and hides create form for SUPPORT_AGENT', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
      if (url.includes('/assignees')) {
        return Promise.resolve({ ok: true, status: 200, json: async () => [] });
      }
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'l1',
            tenantId: 't1',
            customerId: null,
            customerName: null,
            title: 'Root Canal Enquiry',
            description: null,
            status: 'CONTACTED',
            source: 'Instagram',
            estimatedValue: 12000,
            currency: 'INR',
            assignedTo: null,
            assigneeName: null,
            createdAt: '2026-12-27T00:00:00Z',
            updatedAt: '2026-12-27T00:00:00Z',
            closedAt: null,
          }],
          page: 0,
          size: 10,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    }));

    wrap(<LeadsView tenant={{ ...ownerTenant, role: 'SUPPORT_AGENT' }} />);

    await waitFor(() => {
      expect(screen.getByText('Root Canal Enquiry')).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /Create Lead/i })).not.toBeInTheDocument();
  });

  it('allows editing an open lead title, description, and estimated value', async () => {
    const fetchMock = vi.fn().mockImplementation((url: string, init?: RequestInit) => {
      if (url.includes('/auth/csrf')) {
        return Promise.resolve({ ok: true, status: 200, json: async () => ({ headerName: 'X-XSRF-TOKEN', token: 'tok' }) });
      }
      if (url.includes('/assignees') || url.includes('/customers') || url.includes('/activities') || url.includes('/assignments')) {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: async () => (url.includes('/assignees') ? [] : { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
        });
      }
      if (init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body));
        return Promise.resolve({
          ok: true,
          status: 200,
          json: async () => ({
            id: 'l1',
            tenantId: 't1',
            customerId: null,
            customerName: null,
            title: body.title,
            description: body.description,
            status: 'NEW',
            source: body.source ?? 'Instagram',
            estimatedValue: body.estimatedValue,
            currency: body.currency,
            assignedTo: null,
            assigneeName: null,
            createdAt: '2026-12-27T00:00:00Z',
            updatedAt: '2026-12-27T00:00:00Z',
            closedAt: null,
          }),
        });
      }
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'l1',
            tenantId: 't1',
            customerId: null,
            customerName: null,
            title: 'Old Title',
            description: 'Initial note',
            status: 'NEW',
            source: 'Instagram',
            estimatedValue: 10000,
            currency: 'INR',
            assignedTo: null,
            assigneeName: null,
            createdAt: '2026-12-27T00:00:00Z',
            updatedAt: '2026-12-27T00:00:00Z',
            closedAt: null,
          }],
          page: 0,
          size: 10,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    });
    vi.stubGlobal('fetch', fetchMock);

    wrap(<LeadsView tenant={ownerTenant} />);

    await waitFor(() => expect(screen.getByText('Old Title')).toBeInTheDocument());
    fireEvent.click(screen.getByText('Old Title'));
    fireEvent.click(screen.getByRole('button', { name: /Edit Lead/i }));

    fireEvent.change(screen.getByLabelText(/Title \*/i), { target: { value: 'Updated Implant Package' } });
    fireEvent.change(screen.getByLabelText(/Description/i), { target: { value: 'Full ceramic crown quoted' } });
    fireEvent.change(screen.getByLabelText(/Estimated Value/i), { target: { value: '55000' } });
    fireEvent.click(screen.getByRole('button', { name: /Save Changes/i }));

    await waitFor(() => expect(screen.getByText('Lead updated.')).toBeInTheDocument());
    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH');
    expect(patchCall).toBeTruthy();
    const sent = JSON.parse(String(patchCall![1].body));
    expect(sent.title).toBe('Updated Implant Package');
    expect(sent.description).toBe('Full ceramic crown quoted');
    expect(sent.estimatedValue).toBe(55000);
  });

  it('hides Edit Lead button on closed leads', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
      if (url.includes('/assignees') || url.includes('/customers') || url.includes('/activities') || url.includes('/assignments')) {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: async () => (url.includes('/assignees') ? [] : { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
        });
      }
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'l2',
            tenantId: 't1',
            customerId: null,
            customerName: null,
            title: 'Closed Deal',
            description: 'Completed',
            status: 'WON',
            source: 'Referral',
            estimatedValue: 40000,
            currency: 'INR',
            assignedTo: null,
            assigneeName: null,
            createdAt: '2026-12-27T00:00:00Z',
            updatedAt: '2026-12-27T00:00:00Z',
            closedAt: '2026-12-27T01:00:00Z',
          }],
          page: 0,
          size: 10,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    }));

    wrap(<LeadsView tenant={ownerTenant} />);
    await waitFor(() => expect(screen.getByText('Closed Deal')).toBeInTheDocument());
    fireEvent.click(screen.getByText('Closed Deal'));
    expect(screen.queryByRole('button', { name: /Edit Lead/i })).not.toBeInTheDocument();
  });
});
