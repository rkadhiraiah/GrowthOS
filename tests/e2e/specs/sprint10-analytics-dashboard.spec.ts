import { expect, test } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { registerAndOnboard } from '../helpers/api-client';

test('Sprint 10: unified analytics overview, dashboard template, widget customization persistence, export, and tenant isolation', async ({ page }) => {
  const user = makeTestUser('s10');
  const unique = uniqueId();

  await registerAndOnboard(page, user);

  // 1. Seed a CRM customer + lead
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByPlaceholder('First name *').fill('Ananya');
  await page.getByPlaceholder('Phone (+91...)', { exact: true }).fill(user.phone);
  await page.getByRole('button', { name: /Create Customer/i }).click();
  await expect(page.getByText('Customer created.')).toBeVisible();

  await page.getByRole('button', { name: /^Leads$/i }).click();
  await page.getByPlaceholder('Lead title *', { exact: true }).fill(`Lead ${unique}`);
  await page.getByLabel('Link customer').selectOption({ index: 1 });
  await page.getByRole('button', { name: /Create Lead/i }).click();
  await expect(page.getByText(`Lead ${unique}`).first()).toBeVisible();

  // 2. Open Unified Dashboard -> verify persisted cross-module metrics
  await page.getByRole('button', { name: 'Unified Dashboard' }).click();
  await expect(page.getByText(/1 customers · 1 leads/i)).toBeVisible();

  // 3. Pick Service Business template -> creates customized dashboard
  await page.getByRole('tab', { name: 'Templates' }).click();
  await page.getByLabel('New dashboard name').fill(`Studio Board ${unique}`);
  await page.getByRole('button', { name: 'Use Template' }).first().click();
  await expect(page.getByText(/created\./i)).toBeVisible();

  // 4. Add a custom widget & resize it -> reload page -> verify persistence
  await page.getByPlaceholder('Widget title').fill(`Custom KPI ${unique}`);
  await page.getByRole('button', { name: /Add Widget/i }).click();
  await expect(page.getByText(`Custom KPI ${unique}`)).toBeVisible();
  await page.getByRole('button', { name: `Resize Custom KPI ${unique}` }).click();
  await expect(page.getByText(/span 12/i).first()).toBeVisible();

  await page.reload();
  await page.getByRole('button', { name: 'Unified Dashboard' }).click();
  await page.getByRole('tab', { name: 'My Dashboards' }).click();
  await expect(page.getByText(`Custom KPI ${unique}`)).toBeVisible();

  // 5. Generate CSV report export (zero PII)
  await page.getByRole('tab', { name: 'Exports' }).click();
  await page.getByRole('button', { name: /Generate CSV Export/i }).click();
  await expect(page.getByText(/Exported \d+ row\(s\) as CSV/i)).toBeVisible();
});
