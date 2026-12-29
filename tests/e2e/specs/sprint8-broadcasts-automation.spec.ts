import { expect, test } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { registerAndOnboard } from '../helpers/api-client';

test('Sprint 8: consent-based broadcast lifecycle and deterministic workflow automation', async ({ page }) => {
  const user = makeTestUser('s8');
  const unique = uniqueId();
  const key = `e2e-bc-${unique}`;
  const phoneId = String(200000000 + (parseInt(unique.replace(/[^0-9]/g, '2').slice(0, 8), 10) % 700000000));

  await registerAndOnboard(page, user);

  // 1. Connect MOCK_WHATSAPP channel + Approved MARKETING template + simulate inbound customer + record OPTED_IN consent
  await page.getByRole('button', { name: /^Conversations$/i }).click();
  await page.getByRole('tab', { name: /Channels & Templates/i }).click();

  await page.getByLabel(/Channel Key \*/i).fill(key);
  await page.getByLabel(/Display Name \*/i).fill(`Lotus WA ${unique}`);
  await page.getByLabel(/Phone Number ID \*/i).fill(phoneId);
  await page.getByLabel(/Display Phone/i).fill(user.phone);
  await page.getByRole('button', { name: /Connect Channel/i }).click();
  await expect(page.getByText(/Channel connected/i)).toBeVisible();

  await page.getByLabel('Template name').fill(`offer_${unique}`);
  await page.getByLabel('Template category').selectOption('MARKETING');
  await page.getByLabel('Template approval status').selectOption('APPROVED');
  await page.getByLabel('Estimated unit cost minor units').fill('80');
  await page.getByLabel('Template body').fill('Hello {{name}}, exclusive wellness offer!');
  await page.getByRole('button', { name: 'Save Template' }).click();
  await expect(page.getByText(`offer_${unique}`)).toBeVisible();

  await page.getByRole('tab', { name: /^Inbox$/i }).click();
  await page.getByRole('button', { name: /Simulate Inbound Message/i }).click();
  await page.getByLabel('Simulated sender phone').fill(user.phone);
  await page.getByLabel('Simulated sender name').fill('Asha Nair');
  await page.getByLabel('Simulated message text').fill('Interested in offers!');
  await page.getByRole('button', { name: /Send Mock Inbound/i }).click();
  await expect(page.getByText('Interested in offers!').first()).toBeVisible();

  await page.getByRole('tab', { name: /Consent & Opt-Outs/i }).click();
  await page.getByLabel(/Customer \*/i).selectOption({ index: 1 });
  await page.getByLabel(/Evidence Note/i).fill('Opted in during Sprint 8 E2E');
  await page.getByRole('button', { name: /Record Consent/i }).click();
  await expect(page.getByText(/Consent event appended/i)).toBeVisible();

  // 2. Broadcasts & Automation: Segment -> Draft -> Submit -> Approve -> Schedule -> Dispatch -> Analytics
  await page.getByRole('button', { name: 'Broadcasts & Automation' }).click();
  await expect(page.getByText(/Live Sending Disabled/i)).toBeVisible();

  await page.getByRole('tab', { name: 'Segments' }).click();
  await page.getByLabel('Segment Name').fill(`Active ${unique}`);
  await page.getByRole('button', { name: 'Save Segment' }).click();
  await expect(page.getByText(`Active ${unique}`)).toBeVisible();

  await page.getByRole('tab', { name: /Campaigns/i }).click();
  await page.getByLabel('Campaign Name').fill(`Festive ${unique}`);
  await page.getByRole('button', { name: 'Create Draft' }).click();
  await expect(page.getByText(`Festive ${unique}`, { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Submit for Approval' }).click();
  await expect(page.getByRole('button', { name: 'Approve' })).toBeVisible();
  await page.getByRole('button', { name: 'Approve' }).click();
  await expect(page.getByRole('button', { name: 'Schedule' })).toBeVisible();
  await page.getByRole('button', { name: 'Schedule' }).click();
  await expect(page.getByRole('button', { name: 'Dispatch Batch' })).toBeVisible();
  await page.getByRole('button', { name: 'Dispatch Batch' }).click();
  await expect(page.getByText('COMPLETED', { exact: true })).toBeVisible();
  await expect(page.getByText(/Delivery Analytics/i)).toBeVisible();

  // 3. Workflow Automation: create deterministic workflow & test run
  await page.getByRole('tab', { name: 'Workflows' }).click();
  await page.getByLabel('Workflow Name').fill(`Followup ${unique}`);
  await page.getByRole('button', { name: 'Save Workflow' }).click();
  await expect(page.getByText(`Followup ${unique}`)).toBeVisible();
  await page.getByRole('button', { name: 'Test Run' }).click();
  await expect(page.getByText('SUCCEEDED', { exact: true })).toBeVisible();
});
