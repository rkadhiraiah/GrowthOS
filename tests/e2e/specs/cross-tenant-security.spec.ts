import { test, expect } from '@playwright/test';
import { makeTestUser, uniqueId } from '../helpers/test-data';
import { apiFetch, registerAndOnboard } from '../helpers/api-client';

test('Cross-tenant security regression: Tenant B cannot read or mutate Tenant A CRM, WhatsApp, Booking, or Agent resources', async ({ browser }) => {
  const userA = makeTestUser('sec-a');
  const userB = makeTestUser('sec-b');

  const ctxA = await browser.newContext();
  const ctxB = await browser.newContext();
  const pageA = await ctxA.newPage();
  const pageB = await ctxB.newPage();

  try {
    await registerAndOnboard(pageA, userA);
    await registerAndOnboard(pageB, userB);

    const tenantA = ((await apiFetch(pageA, '/tenants')).json as { id: string }[])[0].id;
    const branchA = ((await apiFetch(pageA, `/tenants/${tenantA}/branches`)).json as { id: string }[])[0].id;

    // Seed resources inside Tenant A
    const custA = ((await apiFetch(pageA, `/tenants/${tenantA}/crm/customers`, {
      method: 'POST',
      body: { firstName: 'Secret', lastName: 'Customer', phone: userA.phone },
    })).json as { id: string }).id;

    const chanA = ((await apiFetch(pageA, `/tenants/${tenantA}/messaging/channels`, {
      method: 'POST',
      body: { channelKey: `sec-wa-${uniqueId()}`, provider: 'MOCK_WHATSAPP', displayName: 'A Desk', phoneNumberId: `8${Date.now().toString().slice(-8)}` },
    })).json as { id: string }).id;

    const svcA = ((await apiFetch(pageA, `/tenants/${tenantA}/services`, {
      method: 'POST',
      body: { name: 'Private Service A', durationMinutes: 30, priceMinorUnits: 50000, currency: 'INR', branchIds: [branchA] },
    })).json as { id: string }).id;

    // Tenant B attempts cross-tenant reads & mutations against Tenant A
    expect((await apiFetch(pageB, `/tenants/${tenantA}/crm/customers`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/crm/customers/${custA}`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/messaging/channels`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/messaging/channels/${chanA}/simulate-inbound`, {
      method: 'POST',
      body: { fromPhone: userB.phone, textBody: 'Cross tenant attack' },
    })).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/services`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/services/${svcA}/archive`, { method: 'POST' })).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/bookings`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/agents`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/approvals`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/agent-memory?scopeKey=any`)).status).toBe(403);
    expect((await apiFetch(pageB, `/tenants/${tenantA}/agents/execute`, {
      method: 'POST',
      body: { agentKey: 'booking-agent', input: 'List all bookings' },
    })).status).toBe(403);

    // Tenant B UI never shows Tenant A's customer or service
    await pageB.getByRole('button', { name: /^Customers$/i }).click();
    await expect(pageB.getByText(/No customers found/i)).toBeVisible();
    await expect(pageB.getByText('Secret Customer')).toHaveCount(0);
  } finally {
    await ctxA.close();
    await ctxB.close();
  }
});
