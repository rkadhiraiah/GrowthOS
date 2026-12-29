import { expect, test } from '@playwright/test';
import { businessDatePlusDays, makeTestUser, uniqueId } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Sprint 12 Pilot Journey: Meta ad -> WhatsApp enquiry -> CRM lead -> attribution -> booking -> confirmation -> unified dashboard -> logout', async ({ page }) => {
  const user = makeTestUser('s12');
  const unique = uniqueId();
  const waPhoneId = String(200000000 + (parseInt(unique.replace(/[^0-9]/g, '3').slice(0, 8), 10) % 700000000));
  const { dateStr, isoDow } = businessDatePlusDays('Asia/Kolkata', 1);

  // 1. Register & onboard pilot business workspace
  await registerAndOnboard(page, user);
  const tenantsRes = await apiFetch(page, '/tenants');
  const tenantId = (tenantsRes.json as { id: string }[])[0].id;
  const branchesRes = await apiFetch(page, `/tenants/${tenantId}/branches`);
  const branchId = (branchesRes.json as { id: string }[])[0].id;

  // 2. Connect mock Meta Ads account, sync demo campaign, create & approve draft (zero live spend)
  await page.getByRole('button', { name: 'Meta Ads & Attribution' }).click();
  await expect(page.getByText(/Live Ad Spend Disabled/i)).toBeVisible();
  await page.getByRole('tab', { name: 'Accounts & Sync' }).click();
  await page.getByLabel('Connection Key').fill(`pilot-meta-${unique}`);
  await page.getByLabel('Display Name').fill(`Pilot Meta ${unique}`);
  await page.getByRole('button', { name: 'Connect Ad Account' }).click();
  await expect(page.getByText(`Pilot Meta ${unique}`, { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Sync Now' }).click();
  await expect(page.getByText(/Sync SUCCEEDED/i)).toBeVisible();

  await page.getByRole('tab', { name: /Campaigns/i }).click();
  await page.getByLabel('Campaign Name').fill(`Pilot Launch ${unique}`);
  await page.getByRole('button', { name: 'Create Ad Draft' }).click();
  const card = page.locator('div.rounded-lg.border.p-3', { hasText: `Pilot Launch ${unique}` }).first();
  await card.getByRole('button', { name: 'Submit for Approval' }).click();
  await card.getByRole('button', { name: 'Approve' }).click();
  await expect(card.getByRole('button', { name: 'Activate' })).toBeVisible();

  // 3. Connect mock WhatsApp channel & simulate inbound customer enquiry (auto-creates CRM customer + lead)
  await page.getByRole('button', { name: /^Conversations$/i }).click();
  await page.getByRole('tab', { name: /Channels & Templates/i }).click();
  await page.getByLabel(/Channel Key \*/i).fill(`pilot-wa-${unique}`);
  await page.getByLabel(/Display Name \*/i).fill('Pilot WhatsApp Desk');
  await page.getByLabel(/Phone Number ID \*/i).fill(waPhoneId);
  await page.getByLabel(/Display Phone/i).fill(user.phone);
  await page.getByRole('button', { name: /Connect Channel/i }).click();
  await expect(page.getByText('MOCK MODE')).toBeVisible();

  await page.getByRole('tab', { name: /^Inbox$/i }).click();
  await page.getByRole('button', { name: /Simulate Inbound Message/i }).click();
  await page.getByLabel('Simulated sender phone').fill(user.phone);
  await page.getByLabel('Simulated sender name').fill('Neha Rao');
  await page.getByLabel('Simulated message text').fill('Hi, saw your Instagram ad and want to book a haircut tomorrow.');
  await page.getByRole('button', { name: /Send Mock Inbound/i }).click();
  await expect(page.getByText(/saw your Instagram ad/i).first()).toBeVisible();
  await expect(page.getByText('Linked', { exact: true })).toBeVisible();

  // 4. Verify CRM lead auto-captured & attribute deterministically to Meta Ads campaign via ctwa_clid
  await page.getByRole('button', { name: /^Leads$/i }).click();
  await expect(page.getByText(/WhatsApp enquiry from Neha Rao/i)).toBeVisible();

  await page.getByRole('button', { name: 'Meta Ads & Attribution' }).click();
  await page.getByRole('tab', { name: 'Attribution' }).click();
  await page.getByLabel(/CTWA Click ID/i).fill(`ctwa_pilot_${unique}`);
  await page.getByRole('button', { name: 'Attribute Lead' }).click();
  await expect(page.getByText(`ctwa_pilot_${unique}`)).toBeVisible();
  await expect(page.getByText('CONFIRMED', { exact: true }).first()).toBeVisible();

  // 5. Configure service, staff resource, branch hours & availability -> book & confirm appointment
  await page.getByRole('button', { name: /Services & Bookings/i }).click();
  await page.getByRole('tab', { name: /Service Catalogue/i }).click();
  await page.getByLabel('New category name').fill('Salon');
  await page.getByRole('button', { name: /Add Category/i }).click();
  await page.getByLabel(/Service Name \*/i).fill('Pilot Haircut');
  await page.getByLabel(/Duration \(minutes\) \*/i).fill('30');
  await page.getByLabel(/^Price \*$/i).fill('800');
  await page.getByRole('button', { name: /Create Service/i }).click();
  await expect(page.getByText('Service created.')).toBeVisible();

  await page.getByRole('tab', { name: /Staff & Availability/i }).click();
  await page.getByLabel('Resource name').fill('Stylist Arjun');
  await page.getByRole('button', { name: /Add Resource/i }).click();
  await expect(page.getByText(/Added Stylist Arjun/i)).toBeVisible();

  await apiFetch(page, `/tenants/${tenantId}/branches/${branchId}/hours`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, openTime: '09:00:00', closeTime: '20:00:00', closed: false }],
  });
  const resourcesRes = await apiFetch(page, `/tenants/${tenantId}/resources`);
  const resourceId = (resourcesRes.json as { id: string }[])[0].id;
  await apiFetch(page, `/tenants/${tenantId}/resources/${resourceId}/availability`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, startTime: '10:00:00', endTime: '16:00:00', slotIntervalMinutes: 30 }],
  });

  await page.getByRole('tab', { name: /^Bookings$/i }).click();
  await page.getByLabel(/Customer \*/i).selectOption({ index: 1 });
  await page.getByLabel(/Date \*/i).fill(dateStr);
  const slotSelect = page.getByLabel(/Available Slot \*/i);
  await expect(slotSelect.locator('option')).not.toHaveCount(1);
  await slotSelect.selectOption({ index: 1 });
  await page.getByRole('button', { name: /Create Booking/i }).click();
  await expect(page.getByText(/Booking BK-.* created\./i)).toBeVisible();

  await page.getByRole('button', { name: /Confirm Booking/i }).click();
  await expect(page.getByText(/marked CONFIRMED\./i)).toBeVisible();

  // 6. Verify Unified Dashboard aggregates CRM + Messaging + Booking + Ads in one view & exports CSV
  await page.getByRole('button', { name: 'Unified Dashboard' }).click();
  await expect(page.getByText(/1 customers · 1 leads/i)).toBeVisible();
  await page.getByRole('tab', { name: 'Exports' }).click();
  await page.getByRole('button', { name: /Generate CSV Export/i }).click();
  await expect(page.getByText(/Exported \d+ row\(s\) as CSV/i)).toBeVisible();

  // 7. Logout & confirm session is invalidated server-side (401 on protected endpoint)
  await page.getByRole('button', { name: /Sign out/i }).click();
  await expect(page.getByRole('heading', { name: /Sign in to GrowthOS/i })).toBeVisible();
  const afterLogout = await apiFetch(page, `/tenants/${tenantId}/analytics/overview`);
  expect(afterLogout.status).toBe(401);
});
