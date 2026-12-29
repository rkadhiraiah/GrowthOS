import { test, expect } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Sprint 3: register, onboarding, invalid login, logout, session guard, CSRF rejection, and tenant switch', async ({ page }) => {
  const user = makeTestUser('s3');
  const secondBizName = `BranchBiz ${uniqueId()}`;

  // 1. Unauthenticated protected API must return 401
  await page.goto('/');
  const unauth = await apiFetch(page, '/tenants');
  expect(unauth.status).toBe(401);

  // 2. Register + Onboard first workspace
  await registerAndOnboard(page, user);

  // 3. Create a second business workspace and verify tenant switcher toggles between them
  await page.getByRole('button', { name: /New Business/i }).click();
  await expect(page.getByText(/Set up your business workspace/i)).toBeVisible();
  await page.getByPlaceholder('Smile Dental Clinic').fill(secondBizName);
  await page.getByRole('button', { name: /Create Business Workspace/i }).click();
  await expect(page.getByText(/Active \/ Total Customers/i)).toBeVisible();

  const switcher = page.getByLabel('Active business');
  await expect(switcher).toBeVisible();
  await switcher.selectOption({ label: user.businessName });
  await expect(switcher.locator('option:checked')).toHaveText(user.businessName);

  // 4. Missing CSRF token on state-changing request must be rejected (403)
  const noCsrf = await apiFetch(page, '/tenants', {
    method: 'POST',
    includeCsrf: false,
    body: { name: 'Should Fail No CSRF' },
  });
  expect(noCsrf.status).toBe(403);

  // 5. Logout invalidates session
  await page.getByRole('button', { name: /Sign Out/i }).click();
  await expect(page.getByText(/Sign in to GrowthOS/i)).toBeVisible();
  const afterLogout = await apiFetch(page, '/auth/me');
  expect(afterLogout.status).toBe(401);

  // 6. Invalid credentials rejected with clear error message
  await page.getByLabel('Work Email').fill(user.email);
  await page.getByLabel('Password').fill('WrongPassword!999');
  await page.locator('form button[type="submit"]').click();
  await expect(page.getByText(/Invalid email or password|Authentication is required/i)).toBeVisible();

  // 7. Valid re-login succeeds and preserves workspace
  await page.getByLabel('Password').fill(user.password);
  await page.locator('form button[type="submit"]').click();
  await expect(page.getByLabel('Active business')).toBeVisible();
});
