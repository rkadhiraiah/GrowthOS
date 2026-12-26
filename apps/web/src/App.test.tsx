import { render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, it, expect, vi, afterEach } from 'vitest';
import App from './App';

function renderApp() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <App />
    </QueryClientProvider>,
  );
}

describe('GrowthOS Auth & Workspace Shell', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('shows sign-in form and live UP health when unauthenticated', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation((url: string) => {
        if (url.endsWith('/health')) {
          return Promise.resolve({
            ok: true,
            status: 200,
            json: async () => ({
              status: 'UP',
              service: 'growthos-backend',
              version: '0.1.0-SNAPSHOT',
              activeProfiles: ['dev'],
              aiEnabled: false,
              adapters: { whatsapp: 'mock' },
              timestamp: '2026-12-27T00:00:00Z',
            }),
          });
        }
        return Promise.resolve({
          ok: false,
          status: 401,
          json: async () => ({ detail: 'Authentication is required.' }),
        });
      }),
    );

    renderApp();

    await waitFor(() => {
      expect(screen.getByText(/UP/)).toBeInTheDocument();
      expect(screen.getByText(/Sign in to GrowthOS/i)).toBeInTheDocument();
    });
  });

  it('shows honest offline banner when backend is unreachable', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Network error')));

    renderApp();

    await waitFor(() => {
      expect(screen.getByText(/Backend offline/i)).toBeInTheDocument();
    });
  });

  it('shows onboarding wizard when authenticated user has no businesses', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation((url: string) => {
        if (url.endsWith('/health')) {
          return Promise.resolve({
            ok: true,
            status: 200,
            json: async () => ({
              status: 'UP',
              service: 'growthos-backend',
              version: '0.1.0-SNAPSHOT',
              activeProfiles: ['dev'],
              aiEnabled: false,
              adapters: {},
              timestamp: '2026-12-27T00:00:00Z',
            }),
          });
        }
        if (url.endsWith('/auth/me')) {
          return Promise.resolve({
            ok: true,
            status: 200,
            json: async () => ({ id: 'u1', email: 'owner@clinic.in', fullName: 'Owner A' }),
          });
        }
        if (url.endsWith('/tenants')) {
          return Promise.resolve({ ok: true, status: 200, json: async () => [] });
        }
        return Promise.resolve({ ok: false, status: 404, json: async () => ({}) });
      }),
    );

    renderApp();

    await waitFor(() => {
      expect(screen.getByText(/Set up your business workspace/i)).toBeInTheDocument();
      expect(screen.getByText(/Owner A/)).toBeInTheDocument();
    });
  });
});
