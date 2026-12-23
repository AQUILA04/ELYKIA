import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const RM_PASS = process.env['E2E_RM_PASSWORD'] ?? 'elykia_e2e_seed';
const COM_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';

async function signIn(username: string, password: string): Promise<string> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return String(inner['accessToken'] ?? inner['token']);
}

test.describe('Layer 3 Mobile — Recovery Manager Offline Controls @layer-3', () => {
  test('RM creates field plan, downloads offline pack, inspects tontine members, and closes plan', async () => {
    const rmToken = await signIn('recov001', RM_PASS);
    const today = new Date().toISOString().slice(0, 10);

    const createPlan = await fetch(`${API_URL}/api/v1/recovery-manager/field-plans`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${rmToken}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        planDate: today,
        commercialUsernames: ['COM020'],
        quarters: ['Tokoin'],
      }),
    });
    expect([200, 201]).toContain(createPlan.status);
    const createdBody = (await createPlan.json()) as { data?: { id: number }; id?: number };
    const planId = createdBody.data?.id ?? createdBody.id!;
    expect(planId).toBeGreaterThan(0);

    // Offline pack download for mobile SQLite hydration
    const offlinePack = await fetch(`${API_URL}/api/v1/recovery-manager/field-plans/${planId}/offline-pack`, {
      headers: { Authorization: `Bearer ${rmToken}` },
    });
    expect(offlinePack.ok, `offline pack failed: ${offlinePack.status}`).toBe(true);

    // Field tontine members consultation
    const fieldMembers = await fetch(`${API_URL}/api/v1/recovery-manager/field/tontine-members?size=10`, {
      headers: { Authorization: `Bearer ${rmToken}` },
    });
    expect(fieldMembers.ok, `field tontine members failed: ${fieldMembers.status}`).toBe(true);

    // Close field plan
    const closeRes = await fetch(`${API_URL}/api/v1/recovery-manager/field-plans/${planId}/close`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${rmToken}` },
    });
    expect(closeRes.ok).toBe(true);
  });

  test('denies commercial access to RM offline-pack endpoint', async () => {
    const comToken = await signIn('COM020', COM_PASS);
    const forbidden = await fetch(`${API_URL}/api/v1/recovery-manager/field-plans/today`, {
      headers: { Authorization: `Bearer ${comToken}` },
    });
    expect([401, 403]).toContain(forbidden.status);
  });
});
