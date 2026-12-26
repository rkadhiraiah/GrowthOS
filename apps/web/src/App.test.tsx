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

describe('GrowthOS Dashboard Shell', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('renders live backend health when backend responds UP', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          status: 'UP',
          service: 'growthos-backend',
          version: '0.1.0-SNAPSHOT',
          activeProfiles: ['nodb'],
          aiEnabled: false,
          adapters: { whatsapp: 'mock', metaAds: 'mock', social: 'mock', ai: 'mock' },
          timestamp: '2026-12-27T00:00:00Z',
        }),
      }),
    );

    renderApp();

    expect(screen.getByText(/Sprint 2 Foundation Dashboard/i)).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText(/UP · growthos-backend/i)).toBeInTheDocument();
    });
    expect(screen.getByText(/Disabled \(deterministic\)/i)).toBeInTheDocument();
  });

  it('shows honest offline state when backend is unreachable', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Network error')));

    renderApp();

    await waitFor(() => {
      expect(screen.getByText(/Backend offline/i)).toBeInTheDocument();
    });
  });
});
