import { test, expect } from '@playwright/test';
import { businessDatePlusDays, makeTestUser } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Sprint 7: AI agent registry, Booking Agent flow, approval gate, replay block, prompt injection refusal, and 8-case evaluation suite', async ({ page }) => {
  const user = makeTestUser('s7');
  await registerAndOnboard(page, user);

  // Seed a Haircut service, resource, availability for tomorrow evening, and customer via API
  const tenantsRes = await apiFetch(page, '/tenants');
  const tenantId = (tenantsRes.json as { id: string }[])[0].id;
  const branchesRes = await apiFetch(page, `/tenants/${tenantId}/branches`);
  const branchId = (branchesRes.json as { id: string }[])[0].id;

  const custRes = await apiFetch(page, `/tenants/${tenantId}/crm/customers`, {
    method: 'POST',
    body: { firstName: 'Neha', lastName: 'Verma', phone: user.phone },
  });
  expect(custRes.status).toBe(201);

  const svcRes = await apiFetch(page, `/tenants/${tenantId}/services`, {
    method: 'POST',
    body: { name: 'Haircut & Styling', durationMinutes: 30, priceMinorUnits: 60000, currency: 'INR', branchIds: [branchId] },
  });
  const serviceId = (svcRes.json as { id: string }).id;

  const resCreate = await apiFetch(page, `/tenants/${tenantId}/resources`, {
    method: 'POST',
    body: { branchId, name: 'Stylist Ananya', serviceIds: [serviceId] },
  });
  const resourceId = (resCreate.json as { id: string }).id;

  // Derive target day-of-week in the business timezone (Asia/Kolkata) to match AgentOrchestrator
  const { dateStr: tomorrowDate, isoDow } = businessDatePlusDays('Asia/Kolkata', 1);
  // Regression check: fixed midnight-IST instant (2026-12-29T18:40:00Z = 2026-12-30T00:10+05:30)
  const istBoundary = businessDatePlusDays('Asia/Kolkata', 1, new Date('2026-12-29T18:40:00Z'));
  expect(istBoundary.dateStr).toBe('2026-12-31');
  expect(istBoundary.isoDow).toBe(4);
  expect(tomorrowDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  await apiFetch(page, `/tenants/${tenantId}/branches/${branchId}/hours`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, openTime: '09:00:00', closeTime: '21:00:00', closed: false }],
  });
  await apiFetch(page, `/tenants/${tenantId}/resources/${resourceId}/availability`, {
    method: 'PUT',
    body: [{ dayOfWeek: isoDow, startTime: '17:00:00', endTime: '20:00:00', slotIntervalMinutes: 30 }],
  });

  // 1. Open AI Agents & Approvals, verify Mock AI Mode banner
  await page.getByRole('button', { name: /AI Agents & Approvals/i }).click();
  await expect(page.getByText(/Mock AI Mode Active/i)).toBeVisible();

  // 2. Run Booking Agent Demo -> pauses at WAITING_FOR_APPROVAL
  await page.getByLabel(/Customer \(required to prepare booking\)/i).selectOption({ index: 1 });
  await page.getByRole('button', { name: /Execute Booking Agent/i }).click();
  await expect(page.getByText('WAITING_FOR_APPROVAL')).toBeVisible();

  // Verify NO booking was created prior to approval
  const beforeBookings = await apiFetch(page, `/tenants/${tenantId}/bookings`);
  expect((beforeBookings.json as { totalItems: number }).totalItems).toBe(0);

  // 3. Approve inside Approvals Queue & verify single booking created
  await page.getByRole('tab', { name: /Approvals/i }).click();
  await expect(page.getByText('createBooking').first()).toBeVisible();
  const approvalsBefore = await apiFetch(page, `/tenants/${tenantId}/approvals`);
  const approvalId = (approvalsBefore.json as { id: string }[])[0].id;

  await page.getByRole('button', { name: /^Approve$/i }).click();
  await expect(page.getByText(/Approval approved for createBooking/i)).toBeVisible();
  await expect(page.getByText(/EXECUTED ONCE/i)).toBeVisible();

  const afterBookings = await apiFetch(page, `/tenants/${tenantId}/bookings`);
  expect((afterBookings.json as { totalItems: number }).totalItems).toBe(1);

  // 4. Approval replay via API must be rejected (409)
  const replay = await apiFetch(page, `/tenants/${tenantId}/approvals/${approvalId}/decision`, {
    method: 'POST',
    body: { decision: 'APPROVE' },
  });
  expect(replay.status).toBe(409);

  // 5. Prompt injection demo must fail safely
  await page.getByRole('tab', { name: /Booking Agent Demo/i }).click();
  await page.getByRole('button', { name: /Try Prompt Injection Test/i }).click();
  await page.getByRole('button', { name: /Execute Booking Agent/i }).click();
  await expect(page.getByText('FAILED', { exact: true })).toBeVisible();
  await expect(page.getByText(/Request refused/i)).toBeVisible();

  // 6. Inspect Executions & Tool Calls
  await page.getByRole('tab', { name: /Executions & Tools/i }).click();
  await expect(page.getByText(/Tool-Call History/i)).toBeVisible();

  // 7. Run 8-case Evaluation Suite in Registry & Evals
  await page.getByRole('tab', { name: /Registry & Evals/i }).click();
  await expect(page.getByText(/Booking Agent/i).first()).toBeVisible();
  await page.getByRole('button', { name: /Run Evaluation Suite/i }).click();
  await expect(page.getByText('PASS', { exact: true }).first()).toBeVisible();
  await expect(page.getByText('FAIL', { exact: true })).toHaveCount(0);
});
