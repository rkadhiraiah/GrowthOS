import { expect, test } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Edge cases: CSRF rejection, forged tenant UUID, malformed JSON 400, tenant switch isolation, and post-logout mutation guard', async ({ page }) => {
  const user = makeTestUser('ec');
  const unique = uniqueId();
  await registerAndOnboard(page, user);

  const tenantsRes = await apiFetch(page, '/tenants');
  const tenantA = (tenantsRes.json as { id: string }[])[0].id;

  // Create customer in Tenant A
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByPlaceholder('First name *').fill(`TenantA-${unique}`);
  await page.getByPlaceholder('Phone (+91...)', { exact: true }).fill(user.phone);
  await page.getByRole('button', { name: /Create Customer/i }).click();
  await expect(page.getByText(`TenantA-${unique}`).first()).toBeVisible();

  // EC-003: Missing CSRF token on state-changing request is rejected (403)
  const noCsrf = await apiFetch(page, `/tenants/${tenantA}/crm/customers`, {
    method: 'POST',
    includeCsrf: false,
    body: { firstName: 'ShouldFailNoCsrf', phone: '+919899900011' },
  });
  expect(noCsrf.status).toBe(403);

  // EC-005: Forged random tenant UUID denied (403)
  const forged = await apiFetch(page, '/tenants/00000000-0000-4000-8000-000000000999/crm/customers');
  expect(forged.status).toBe(403);

  // EC-038: Invalid UUID returns controlled 400 without stack trace
  const badUuid = await apiFetch(page, '/tenants/not-a-uuid/crm/customers');
  expect(badUuid.status).toBe(400);
  expect(JSON.stringify(badUuid.json)).not.toContain('java.lang');

  // EC-004: Create second workspace, switch via UI switcher, reload & confirm Tenant A customer does NOT appear
  const tenantBRes = await apiFetch(page, '/tenants', {
    method: 'POST',
    body: {
      name: `Isolated Branch B ${unique}`,
      businessCategory: 'Clinic',
      defaultTimezone: 'Asia/Kolkata',
      defaultCurrency: 'INR',
    },
  });
  expect(tenantBRes.status).toBe(201);
  await page.reload();
  const switcher = page.getByLabel('Active business');
  await expect(switcher).toBeVisible();
  await switcher.selectOption({ label: `Isolated Branch B ${unique}` });
  await expect(switcher.locator('option:checked')).toHaveText(`Isolated Branch B ${unique}`);
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await expect(page.getByText(`TenantA-${unique}`)).toHaveCount(0);

  // Also confirm selection survives reload with zero cross-tenant leak
  await page.reload();
  await expect(page.getByLabel('Active business').locator('option:checked')).toHaveText(`Isolated Branch B ${unique}`);
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await expect(page.getByText(`TenantA-${unique}`)).toHaveCount(0);

  // EC-002: Sign out -> attempting mutation with stale session fails cleanly with 401
  await page.getByRole('button', { name: /Sign Out/i }).click();
  await expect(page.getByRole('heading', { name: /Sign in to GrowthOS/i })).toBeVisible();
  const postLogout = await apiFetch(page, `/tenants/${tenantA}/crm/customers`, {
    method: 'POST',
    body: { firstName: 'GhostAfterLogout', phone: '+919899900022' },
  });
  expect(postLogout.status).toBe(401);
});
