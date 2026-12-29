import { test, expect } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { registerAndOnboard } from '../helpers/api-client';

test('Sprint 5: mock WhatsApp channel, inbound simulation, CRM auto-lead, reply, consent opt-in, and STOP opt-out suppression', async ({ page }) => {
  const user = makeTestUser('s5');
  const key = `e2e-wa-${uniqueId()}`;
  const phoneId = String(100000000 + (parseInt(uniqueId().replace(/[^0-9]/g, '1').slice(0, 8), 10) % 800000000));

  await registerAndOnboard(page, user);

  // 1. Open Conversations -> Channels & Templates and connect a MOCK_WHATSAPP channel
  await page.getByRole('button', { name: /^Conversations$/i }).click();
  await page.getByRole('tab', { name: /Channels & Templates/i }).click();

  await page.getByLabel(/Channel Key \*/i).fill(key);
  await page.getByLabel(/Display Name \*/i).fill('E2E Mock Desk');
  await page.getByLabel(/Phone Number ID \*/i).fill(phoneId);
  await page.getByLabel(/Display Phone/i).fill(user.phone);
  await page.getByRole('button', { name: /Connect Channel/i }).click();
  await expect(page.getByText(/Channel connected/i)).toBeVisible();
  await expect(page.getByText('MOCK MODE')).toBeVisible();

  // 2. Switch to Inbox, simulate inbound message from a customer
  await page.getByRole('tab', { name: /^Inbox$/i }).click();
  await expect(page.getByText(/Mock Mode Active/i)).toBeVisible();
  await page.getByRole('button', { name: /Simulate Inbound Message/i }).click();

  await page.getByLabel('Simulated sender phone').fill(user.phone);
  await page.getByLabel('Simulated sender name').fill('Asha Nair');
  await page.getByLabel('Simulated message text').fill('Hello, I need a cleaning quote.');
  await page.getByRole('button', { name: /Send Mock Inbound/i }).click();

  await expect(page.getByText('Hello, I need a cleaning quote.').first()).toBeVisible();
  // Verify CRM customer & auto-lead link
  await expect(page.getByText('Linked', { exact: true })).toBeVisible();
  await expect(page.locator('span', { hasText: /^OPEN$/ }).first()).toBeVisible();
  await expect(page.getByText('SUPPRESSED', { exact: true })).toBeVisible();

  // 3. Send outbound reply inside 24h window via mock adapter
  await page.getByLabel('Message body').fill('Sure Asha! Our cleaning starts at INR 800.');
  await page.getByRole('button', { name: /^Send$/i }).click();
  await expect(page.getByText('Message sent.')).toBeVisible();
  await expect(page.getByText('Sure Asha! Our cleaning starts at INR 800.').first()).toBeVisible();

  // 4. Verify auto-created WhatsApp lead appeared in CRM Leads
  await page.getByRole('button', { name: /^Leads$/i }).click();
  await expect(page.getByText(/WhatsApp enquiry from Asha Nair/i)).toBeVisible();

  // 5. Return to Conversations, record explicit marketing OPTED_IN consent
  await page.getByRole('button', { name: /^Conversations$/i }).click();
  await page.getByRole('tab', { name: /Consent & Opt-Outs/i }).click();
  await page.getByLabel(/Customer \*/i).selectOption({ index: 1 });
  await page.getByLabel(/Evidence Note/i).fill('Accepted checkbox at intake');
  await page.getByRole('button', { name: /Record Consent/i }).click();
  await expect(page.getByText(/Consent event appended/i)).toBeVisible();
  await expect(page.locator('span', { hasText: /OPTED_IN/ }).first()).toBeVisible();

  // 6. Simulate STOP keyword -> deterministic opt-out suppression
  await page.getByRole('tab', { name: /^Inbox$/i }).click();
  await page.getByRole('button', { name: /Simulate Inbound Message/i }).click();
  await page.getByLabel('Simulated sender phone').fill(user.phone);
  await page.getByLabel('Simulated message text').fill('STOP');
  await page.getByRole('button', { name: /Send Mock Inbound/i }).click();

  await page.getByRole('tab', { name: /Consent & Opt-Outs/i }).click();
  await expect(page.getByText(/OPTED_OUT · SUPPRESSED/i)).toBeVisible();
  await expect(page.getByText('WHATSAPP_INBOUND_KEYWORD')).toBeVisible();
});
