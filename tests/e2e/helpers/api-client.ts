import { expect, type Page } from '@playwright/test';

export interface RegisteredWorkspace {
  email: string;
  password: string;
  fullName: string;
  businessName: string;
}

export async function registerAndOnboard(page: Page, user: RegisteredWorkspace) {
  await page.goto('/');
  await expect(page.getByText('UP', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Register', exact: true }).click();
  await page.getByPlaceholder('Kavya Sharma').fill(user.fullName);
  await page.getByPlaceholder('owner@clinic.in').fill(user.email);
  await page.getByPlaceholder('Minimum 10 characters').fill(user.password);
  await page.getByRole('button', { name: /Create Account & Sign In/i }).click();

  await expect(page.getByText(/Set up your business workspace/i)).toBeVisible();
  await page.getByPlaceholder('Smile Dental Clinic').fill(user.businessName);
  await page.getByRole('button', { name: /Create Business Workspace/i }).click();

  await expect(page.getByText(/Active \/ Total Customers/i)).toBeVisible();
}

export async function getCsrfHeader(page: Page): Promise<{ headerName: string; token: string }> {
  return page.evaluate(async () => {
    const res = await fetch('/api/v1/auth/csrf', { credentials: 'include' });
    return (await res.json()) as { headerName: string; token: string };
  });
}

export async function apiFetch(
  page: Page,
  path: string,
  init: { method?: string; body?: unknown; headers?: Record<string, string>; includeCsrf?: boolean } = {},
) {
  const method = (init.method || 'GET').toUpperCase();
  const headers: Record<string, string> = { Accept: 'application/json', ...(init.headers || {}) };
  if (init.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (init.includeCsrf !== false && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
    const csrf = await getCsrfHeader(page);
    headers[csrf.headerName] = csrf.token;
  }
  return page.evaluate(
    async ({ url, m, h, b }) => {
      const res = await fetch(url, {
        method: m,
        headers: h,
        body: b !== undefined ? JSON.stringify(b) : undefined,
        credentials: 'include',
      });
      const text = await res.text();
      let json: unknown = null;
      try {
        json = text ? JSON.parse(text) : null;
      } catch {
        json = text;
      }
      return { status: res.status, ok: res.ok, json };
    },
    { url: `/api/v1${path}`, m: method, h: headers, b: init.body },
  );
}
