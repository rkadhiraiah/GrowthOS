import { test, expect } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { registerAndOnboard } from '../helpers/api-client';

test('Sprint 4: customer CRUD, explicit customer-lead link, lead edit, pipeline to WON, closed guard, archive, and dashboard', async ({ page }) => {
  const user = makeTestUser('s4');
  const suffix = uniqueId();
  const customerFirst = 'Priya';
  const customerLast = `Sharma-${suffix}`;

  await registerAndOnboard(page, user);

  // 1. Create customer with unique phone & email
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByPlaceholder('First name *').fill(customerFirst);
  await page.getByPlaceholder('Last name').fill(customerLast);
  await page.getByPlaceholder('Email', { exact: true }).fill(`priya-${suffix}@example.in`);
  await page.getByPlaceholder('Phone (+91...)', { exact: true }).fill(user.phone);
  await page.getByPlaceholder('Company', { exact: true }).fill('Sharma Studio');
  await page.getByPlaceholder('Source (e.g. Instagram)', { exact: true }).fill('Instagram');
  await page.getByRole('button', { name: /Create Customer/i }).click();
  await expect(page.getByText('Customer created.')).toBeVisible();

  // Edit customer
  await page.getByRole('button', { name: /^Edit$/i }).click();
  const editCustomerForm = page.locator('form', { hasText: 'Save' });
  await editCustomerForm.getByPlaceholder('Company', { exact: true }).fill('Sharma Design Studio');
  await editCustomerForm.getByRole('button', { name: /^Save$/i }).click();
  await expect(page.getByText('Customer updated.')).toBeVisible();
  await expect(page.getByText('Sharma Design Studio').first()).toBeVisible();

  // Add note
  await page.getByPlaceholder('Add a customer note...').fill('Prefers weekend morning slot.');
  await page.getByRole('button', { name: /^Add$/i }).click();
  await expect(page.getByText('Prefers weekend morning slot.')).toBeVisible();

  // 2. Create lead and EXPLICITLY link the newly created customer!
  await page.getByRole('button', { name: /^Leads$/i }).click();
  await page.getByPlaceholder('Lead title *', { exact: true }).fill('Initial Dental Consultation');
  await page.getByLabel('Link customer').selectOption({ label: `${customerFirst} ${customerLast}` });
  await page.getByPlaceholder('Value', { exact: true }).fill('15000');
  await page.getByPlaceholder('Source (e.g. Meta Ad, Referral)', { exact: true }).fill('Instagram');
  await page.getByRole('button', { name: /Create Lead/i }).click();
  await expect(page.getByText('Lead created.')).toBeVisible();

  // Explicitly assert customer-to-lead association is displayed
  await expect(page.locator('dd', { hasText: `${customerFirst} ${customerLast}` })).toBeVisible();

  // 3. Edit lead details from dashboard
  await page.getByRole('button', { name: /Edit Lead/i }).click();
  const editForm = page.getByRole('form', { name: /Edit lead form/i });
  await editForm.getByLabel(/Title \*/i).fill('Full Smile Makeover');
  await editForm.getByLabel(/Description/i).fill('Includes ceramic veneers and follow-up.');
  await editForm.getByLabel(/Estimated Value/i).fill('65000');
  await editForm.getByRole('button', { name: /Save Changes/i }).click();
  await expect(page.getByText('Lead updated.')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Full Smile Makeover' })).toBeVisible();
  await expect(page.getByText('INR 65,000', { exact: true })).toBeVisible();

  // Assign lead to self (owner)
  await page.getByLabel('Assign lead to team member').selectOption({ index: 1 });
  await expect(page.getByText('Lead assignment updated.')).toBeVisible();

  // 4. Advance pipeline NEW -> CONTACTED -> QUALIFIED -> PROPOSAL -> WON
  for (const stage of ['CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON']) {
    await page.getByRole('button', { name: `→ ${stage}` }).click();
    await expect(page.getByText(`Lead moved to ${stage}.`)).toBeVisible();
  }

  // Closed lead cannot be edited
  await expect(page.getByRole('button', { name: /Edit Lead/i })).toHaveCount(0);
  await expect(page.getByText(/Lead closed as WON/i)).toBeVisible();

  // Activity history records lifecycle
  await expect(page.getByText(/Activity History/i)).toBeVisible();
  await expect(page.getByText(/Assignment History/i)).toBeVisible();

  // 5. Verify CRM dashboard reflects persisted metrics
  await page.getByRole('button', { name: /CRM Dashboard/i }).click();
  await expect(page.getByText('1 / 1')).toBeVisible();
  await expect(page.getByText('1 / 0')).toBeVisible();
  await expect(page.getByText('100.00%')).toBeVisible();

  // 6. Archive customer and confirm active list excludes archived record
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByRole('button', { name: new RegExp(`${customerFirst} ${customerLast}`) }).click();
  await page.getByRole('button', { name: /^Archive$/i }).first().click();
  await expect(page.getByText('Customer archived.')).toBeVisible();
  await expect(page.getByText(/No customers found/i)).toBeVisible();
});
