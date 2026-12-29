import { test, expect } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Sprint 6: service catalogue, hours, resource availability, slot selection, booking, confirm, reschedule, cancel, and summary', async ({ page }) => {
  const user = makeTestUser('s6');
  const suffix = uniqueId();

  await registerAndOnboard(page, user);

  // Prepare one customer via API for speed so browser focuses on Services & Bookings flows
  const tenantsRes = await apiFetch(page, '/tenants');
  const tenantId = (tenantsRes.json as { id: string }[])[0].id;
  await apiFetch(page, `/tenants/${tenantId}/crm/customers`, {
    method: 'POST',
    body: { firstName: 'Riya', lastName: `Kapoor-${suffix}`, phone: user.phone },
  });

  // Compute tomorrow's date and dayOfWeek (1=Mon..7=Sun) in Asia/Kolkata
  const tomorrow = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const dateStr = tomorrow.toISOString().slice(0, 10);
  const jsDay = tomorrow.getUTCDay();
  const isoDow = jsDay === 0 ? 7 : jsDay;

  // 1. Service Catalogue: create category + service
  await page.getByRole('button', { name: /Services & Bookings/i }).click();
  await page.getByRole('tab', { name: /Service Catalogue/i }).click();

  await page.getByLabel('New category name').fill('Hair & Styling');
  await page.getByRole('button', { name: /Add Category/i }).click();
  await expect(page.locator('span', { hasText: 'Hair & Styling' }).first()).toBeVisible();

  await page.getByLabel(/Service Name \*/i).fill('Haircut Deluxe');
  await page.getByLabel(/Duration \(minutes\) \*/i).fill('30');
  await page.getByLabel(/^Price \*$/i).fill('750');
  await page.getByRole('button', { name: /Create Service/i }).click();
  await expect(page.getByText('Service created.')).toBeVisible();
  await expect(page.getByText('Haircut Deluxe').first()).toBeVisible();

  // 2. Staff & Availability: add resource, configure branch hours & resource availability
  await page.getByRole('tab', { name: /Staff & Availability/i }).click();
  await page.getByLabel('Resource name').fill('Stylist Meera');
  await page.getByLabel('Resource role title').fill('Senior Stylist');
  await page.getByRole('button', { name: /Add Resource/i }).click();
  await expect(page.getByText(/Added Stylist Meera/i)).toBeVisible();

  // Configure Mon-Sat + target day window via browser controls for reliability even on Sundays
  const branchesRes = await apiFetch(page, `/tenants/${tenantId}/branches`);
  const branchId = (branchesRes.json as { id: string }[])[0].id;
  await apiFetch(page, `/tenants/${tenantId}/branches/${branchId}/hours`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, openTime: '09:00:00', closeTime: '20:00:00', closed: false }],
  });

  const resourcesRes = await apiFetch(page, `/tenants/${tenantId}/resources`);
  const resourceId = (resourcesRes.json as { id: string }[])[0].id;
  await apiFetch(page, `/tenants/${tenantId}/resources/${resourceId}/availability`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, startTime: '10:00:00', endTime: '14:00:00', slotIntervalMinutes: 30 }],
  });

  // 3. Switch to Bookings tab, select tomorrow's live slot, create booking
  await page.getByRole('tab', { name: /^Bookings$/i }).click();
  await page.getByLabel(/Customer \*/i).selectOption({ index: 1 });
  await page.getByLabel(/Date \*/i).fill(dateStr);

  const slotSelect = page.getByLabel(/Available Slot \*/i);
  await expect(slotSelect.locator('option')).not.toHaveCount(1);
  await slotSelect.selectOption({ index: 1 });
  await page.getByRole('button', { name: /Create Booking/i }).click();
  await expect(page.getByText(/Booking BK-.* created\./i)).toBeVisible();

  // 4. Confirm booking
  await page.getByRole('button', { name: /Confirm Booking/i }).click();
  await expect(page.getByText(/marked CONFIRMED\./i)).toBeVisible();

  // 5. Reschedule booking to a later slot
  const reschedSection = page.locator('form', { hasText: 'Reschedule' });
  await reschedSection.locator('input[type="date"]').fill(dateStr);
  const reschedSelect = reschedSection.locator('select');
  await expect(reschedSelect.locator('option')).not.toHaveCount(1);
  await reschedSelect.selectOption({ index: 2 });
  await reschedSection.getByPlaceholder('Reason (optional)').fill('Customer requested later time');
  await reschedSection.getByRole('button', { name: /^Reschedule$/i }).click();
  await expect(page.getByText(/rescheduled\./i)).toBeVisible();
  await expect(page.getByText(/Reschedule History/i)).toBeVisible();

  // 6. Cancel booking & verify dashboard metrics update
  await page.getByRole('button', { name: /Cancel Booking/i }).click();
  await expect(page.getByText(/marked CANCELLED\./i)).toBeVisible();
  await expect(page.getByText('1 / 0')).toBeVisible(); // Cancelled / No-Show = 1 / 0
});
