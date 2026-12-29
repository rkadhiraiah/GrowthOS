import { expect, test } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { registerAndOnboard } from '../helpers/api-client';

test('Sprint 9: Meta ads connection, sync, approval lifecycle, lead attribution, and organic social draft', async ({ page }) => {
  const user = makeTestUser('s9');
  const unique = uniqueId();

  await registerAndOnboard(page, user);

  // 1. Create a CRM customer + lead first (to attribute deterministically)
  await page.getByRole('button', { name: /^Customers$/i }).click();
  await page.getByPlaceholder('First name *').fill('Priya');
  await page.getByPlaceholder('Phone (+91...)', { exact: true }).fill(user.phone);
  await page.getByRole('button', { name: /Create Customer/i }).click();
  await expect(page.getByText('Customer created.')).toBeVisible();

  await page.getByRole('button', { name: /^Leads$/i }).click();
  await page.getByPlaceholder('Lead title *', { exact: true }).fill(`Ad Lead ${unique}`);
  await page.getByLabel('Link customer').selectOption({ index: 1 });
  await page.getByRole('button', { name: /Create Lead/i }).click();
  await expect(page.getByText(`Ad Lead ${unique}`).first()).toBeVisible();

  // 2. Open Meta Ads & Attribution -> verify Mock Mode banner
  await page.getByRole('button', { name: 'Meta Ads & Attribution' }).click();
  await expect(page.getByText(/Live Ad Spend Disabled/i)).toBeVisible();

  // 3. Connect MOCK_META_ADS account & sync demo account/campaign/insights
  await page.getByRole('tab', { name: 'Accounts & Sync' }).click();
  await page.getByLabel('Connection Key').fill(`meta-${unique}`);
  await page.getByLabel('Display Name').fill(`Demo Meta ${unique}`);
  await page.getByRole('button', { name: 'Connect Ad Account' }).click();
  await expect(page.getByText(`Demo Meta ${unique}`, { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Sync Now' }).click();
  await expect(page.getByText(/Sync SUCCEEDED/i)).toBeVisible();
  await expect(page.getByText('GrowthOS Demo Ad Account')).toBeVisible();

  // 4. Create campaign draft -> Submit -> Approve -> Activate -> Pause
  await page.getByRole('tab', { name: /Campaigns/i }).click();
  await page.getByLabel('Campaign Name').fill(`Festive Ads ${unique}`);
  await page.getByRole('button', { name: 'Create Ad Draft' }).click();
  await expect(page.getByText(`Festive Ads ${unique}`, { exact: true })).toBeVisible();

  const card = page.locator('div.rounded-lg.border.p-3', { hasText: `Festive Ads ${unique}` }).first();
  await card.getByRole('button', { name: 'Submit for Approval' }).click();
  await expect(card.getByRole('button', { name: 'Approve' })).toBeVisible();
  await card.getByRole('button', { name: 'Approve' }).click();
  await expect(card.getByRole('button', { name: 'Activate' })).toBeVisible();
  await card.getByRole('button', { name: 'Activate' }).click();
  await expect(card.getByText('ACTIVE', { exact: true })).toBeVisible();
  await card.getByRole('button', { name: 'Pause' }).click();
  await expect(card.getByText('PAUSED', { exact: true })).toBeVisible();

  // 5. Attribute lead deterministically with ctwa_clid -> CONFIRMED
  await page.getByRole('tab', { name: 'Attribution' }).click();
  await page.getByLabel(/CTWA Click ID/i).fill(`ctwa_${unique}`);
  await page.getByRole('button', { name: 'Attribute Lead' }).click();
  await expect(page.getByText(`ctwa_${unique}`)).toBeVisible();
  await expect(page.getByText('CONFIRMED', { exact: true }).first()).toBeVisible();

  // 6. Create organic social post draft (separate from paid spend)
  await page.getByRole('tab', { name: 'Organic Social' }).click();
  await page.getByLabel('Post Caption').fill(`Studio reel ${unique}`);
  await page.getByRole('button', { name: 'Save Organic Draft' }).click();
  await expect(page.getByText(`Studio reel ${unique}`)).toBeVisible();
});
