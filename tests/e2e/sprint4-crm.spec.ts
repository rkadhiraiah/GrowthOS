import { test, expect } from '@playwright/test';

test('Sprint 4 end-to-end CRM flow: auth -> onboarding -> customer -> note -> lead edit -> WON -> dashboard', async ({ page }) => {
  const unique = Date.now();
  const ownerEmail = `e2e-owner-${unique}@clinic.in`;

  // 1. Open app, verify backend health UP, register & auto sign in
  await page.goto('/');
  await expect(page.getByText('UP', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Register', exact: true }).click();
  await page.getByPlaceholder('Kavya Sharma').fill('Kavya E2E');
  await page.getByPlaceholder('owner@clinic.in').fill(ownerEmail);
  await page.getByPlaceholder('Minimum 10 characters').fill('StrongE2EPass!123');
  await page.getByRole('button', { name: /Create Account & Sign In/i }).click();

  // 2. Onboarding: create business workspace
  await expect(page.getByText(/Set up your business workspace/i)).toBeVisible();
  await page.getByPlaceholder('Smile Dental Clinic').fill(`E2E Clinic ${unique}`);
  await page.getByRole('button', { name: /Create Business Workspace/i }).click();

  await expect(page.getByText(/Active \/ Total Customers/i)).toBeVisible();
  await expect(page.getByText('0 / 0').first()).toBeVisible();
  await expect(page.getByText('0 / 0').nth(1)).toBeVisible();

  // 3. Create customer & add note
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByPlaceholder('First name *').fill('Priya');
  await page.getByPlaceholder('Last name').fill('Sharma');
  await page.getByPlaceholder('Email', { exact: true }).fill(`priya-${unique}@example.in`);
  await page.getByPlaceholder('Phone (+91...)', { exact: true }).fill('+919876543210');
  await page.getByPlaceholder('Company', { exact: true }).fill('Sharma Studio');
  await page.getByPlaceholder('Source (e.g. Instagram)', { exact: true }).fill('Instagram');
  await page.getByRole('button', { name: /Create Customer/i }).click();

  await expect(page.getByText('Customer created.')).toBeVisible();
  await page.getByPlaceholder('Add a customer note...').fill('Prefers weekend morning slot.');
  await page.getByRole('button', { name: /^Add$/i }).click();
  await expect(page.getByText('Prefers weekend morning slot.')).toBeVisible();

  // 4. Create lead linked to customer, EDIT title/description/value, then advance to WON
  await page.getByRole('button', { name: /^Leads$/i }).click();
  await page.getByPlaceholder('Lead title *', { exact: true }).fill('Initial Dental Consultation');
  await page.getByPlaceholder('Value', { exact: true }).fill('15000');
  await page.getByPlaceholder('Source (e.g. Meta Ad, Referral)', { exact: true }).fill('Instagram');
  await page.getByRole('button', { name: /Create Lead/i }).click();

  await expect(page.getByText('Lead created.')).toBeVisible();

  // Edit lead details from dashboard
  await page.getByRole('button', { name: /Edit Lead/i }).click();
  const editForm = page.getByRole('form', { name: /Edit lead form/i });
  await editForm.getByLabel(/Title \*/i).fill('Full Smile Makeover');
  await editForm.getByLabel(/Description/i).fill('Includes ceramic veneers and follow-up.');
  await editForm.getByLabel(/Estimated Value/i).fill('65000');
  await editForm.getByRole('button', { name: /Save Changes/i }).click();

  await expect(page.getByText('Lead updated.')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Full Smile Makeover' })).toBeVisible();
  await expect(page.getByText('Includes ceramic veneers and follow-up.')).toBeVisible();
  await expect(page.getByText('INR 65,000', { exact: true })).toBeVisible();

  // Progress pipeline NEW -> CONTACTED -> QUALIFIED -> PROPOSAL -> WON
  for (const stage of ['CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON']) {
    await page.getByRole('button', { name: `→ ${stage}` }).click();
    await expect(page.getByText(`Lead moved to ${stage}.`)).toBeVisible();
  }

  // Closed lead cannot be edited
  await expect(page.getByRole('button', { name: /Edit Lead/i })).toHaveCount(0);
  await expect(page.getByText(/Lead closed as WON/i)).toBeVisible();

  // 5. Verify CRM Dashboard reflects real persisted metrics
  await page.getByRole('button', { name: /CRM Dashboard/i }).click();
  await expect(page.getByText('1 / 1')).toBeVisible();
  await expect(page.getByText('1 / 0')).toBeVisible();
  await expect(page.getByText('100.00%')).toBeVisible();
});
