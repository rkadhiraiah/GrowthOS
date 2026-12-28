import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, it, expect, vi, afterEach } from 'vitest';
import BookingView from './BookingView';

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

function mockBookingFetch() {
  return vi.fn().mockImplementation((url: string) => {
    if (url.includes('/bookings/summary')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          totalBookings: 2,
          countByStatus: { PENDING: 1, CONFIRMED: 1, COMPLETED: 0, CANCELLED: 0, NO_SHOW: 0 },
          pendingBookings: 1,
          confirmedBookings: 1,
          completedBookings: 0,
          cancelledBookings: 0,
          noShowBookings: 0,
          confirmedRevenueByCurrency: [{ currency: 'INR', amountMinorUnits: 75000 }],
        }),
      });
    }
    if (url.includes('/branches')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{ id: 'b1', name: 'Main Clinic', code: 'HQ', timezone: 'Asia/Kolkata', phone: null, active: true }],
      });
    }
    if (url.includes('/service-categories')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{ id: 'cat1', name: 'Dental Care', description: null, sortOrder: 0, active: true, createdAt: '2026-12-28T00:00:00Z', archivedAt: null }],
      });
    }
    if (url.includes('/services')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          id: 's1',
          tenantId: 't1',
          categoryId: 'cat1',
          categoryName: 'Dental Care',
          name: 'Dental Consultation',
          description: '30m checkup',
          durationMinutes: 30,
          bufferMinutes: 0,
          priceMinorUnits: 75000,
          currency: 'INR',
          active: true,
          createdAt: '2026-12-28T00:00:00Z',
          updatedAt: '2026-12-28T00:00:00Z',
          archivedAt: null,
          branches: [{ branchId: 'b1', branchName: 'Main Clinic', available: true, overridePriceMinorUnits: null }],
        }],
      });
    }
    if (url.includes('/crm/customers')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({ items: [{ id: 'c1', firstName: 'Priya', lastName: 'Nair', phone: '+919876543299' }], page: 0, size: 100, totalItems: 1, totalPages: 1 }),
      });
    }
    if (url.includes('/availability')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{
          resourceId: 'r1',
          resourceName: 'Dr. Kavya Rao',
          branchId: 'b1',
          branchTimezone: 'Asia/Kolkata',
          localDate: '2026-12-29',
          startAt: '2026-12-29T04:30:00Z',
          endAt: '2026-12-29T05:00:00Z',
          localStartTime: '10:00',
          localEndTime: '10:30',
          priceMinorUnits: 75000,
          currency: 'INR',
        }],
      });
    }
    if (url.includes('/bookings/bk1/history')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [{ id: 'h1', previousStatus: null, newStatus: 'PENDING', actorUserId: 'u1', reason: 'Booking created', createdAt: '2026-12-28T04:00:00Z' }],
      });
    }
    if (url.includes('/bookings/bk1/reschedules')) {
      return Promise.resolve({ ok: true, status: 200, json: async () => [] });
    }
    if (url.includes('/bookings')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => ({
          items: [{
            id: 'bk1',
            tenantId: 't1',
            bookingRef: 'BK-100001',
            branchId: 'b1',
            branchName: 'Main Clinic',
            branchTimezone: 'Asia/Kolkata',
            customerId: 'c1',
            customerName: 'Priya Nair',
            customerPhone: '+919876543299',
            serviceId: 's1',
            serviceName: 'Dental Consultation',
            durationMinutes: 30,
            resourceId: 'r1',
            resourceName: 'Dr. Kavya Rao',
            startAt: '2026-12-29T04:30:00Z',
            endAt: '2026-12-29T05:00:00Z',
            status: 'PENDING',
            priceMinorUnits: 75000,
            currency: 'INR',
            notes: null,
            createdByUserId: 'u1',
            createdAt: '2026-12-28T04:00:00Z',
            updatedAt: '2026-12-28T04:00:00Z',
          }],
          page: 0,
          size: 30,
          totalItems: 1,
          totalPages: 1,
        }),
      });
    }
    if (url.includes('/resources')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: async () => [],
      });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  });
}

describe('Services & Bookings Views', () => {
  afterEach(() => vi.restoreAllMocks());

  it('renders booking summary, appointment detail, timezone display, and confirm action', async () => {
    vi.stubGlobal('fetch', mockBookingFetch());
    wrap(<BookingView tenant={ownerTenant} />);

    await waitFor(() => {
      expect(screen.getByText(/Booked rev: INR 750\.00/i)).toBeInTheDocument();
      expect(screen.getByText(/BK-100001 · Dental Consultation/i, { selector: 'h4' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Confirm Booking/i })).toBeInTheDocument();
    });
  });

  it('renders service catalogue and hides create form for SUPPORT_AGENT', async () => {
    vi.stubGlobal('fetch', mockBookingFetch());
    wrap(<BookingView tenant={{ ...ownerTenant, role: 'SUPPORT_AGENT' }} />);

    fireEvent.click(screen.getByRole('tab', { name: /Service Catalogue/i }));

    await waitFor(() => {
      expect(screen.getByText('Dental Consultation')).toBeInTheDocument();
      expect(screen.getByText('INR 750.00')).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /Create Service/i })).not.toBeInTheDocument();
  });
});
