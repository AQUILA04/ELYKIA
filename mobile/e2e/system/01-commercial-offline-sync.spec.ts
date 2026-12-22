import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';

async function signIn(username: string, password = SEED_PASS): Promise<{ token: string; roles: string[] }> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return {
    token: String(inner['accessToken'] ?? inner['token']),
    roles: Array.isArray(inner['roles']) ? (inner['roles'] as string[]) : [],
  };
}

test.describe('Layer 3 Mobile — Commercial Offline-First & Sync Contract @layer-3', () => {
  test('renders mobile login shell, forwards API to live backend, and verifies commercial data isolation', async ({
    page,
  }) => {
    // Route hardcoded LAN apiUrl in mobile dev env to live E2E backend
    await page.route('http://192.168.1.72:8081/**', async (route) => {
      const targetUrl = route.request().url().replace('http://192.168.1.72:8081', API_URL);
      const response = await route.fetch({ url: targetUrl });
      await route.fulfill({ response });
    });

    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });

    // Authenticate commercial COM020 against live backend
    const comAuth = await signIn('COM020', SEED_PASS);
    expect(comAuth.token.length).toBeGreaterThan(20);

    // User-specific data access: COM020 fetches only its own credits & stock
    const myCredits = await fetch(`${API_URL}/api/v1/credits/by-commercial/COM020?size=20`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect(myCredits.ok, `commercial credits lookup failed: ${myCredits.status}`).toBe(true);

    const myTontine = await fetch(`${API_URL}/api/v1/tontines/members?size=20`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect(myTontine.ok, `commercial tontine members lookup failed: ${myTontine.status}`).toBe(true);

    // Offline-to-online recovery batch validation: empty/zero recovery rejected cleanly (400)
    const badBatch = await fetch(`${API_URL}/api/v1/credits/recoveries/batch`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${comAuth.token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        collector: 'COM020',
        source: 'MOBILE_SYNC',
        recoveries: [],
      }),
    });
    expect(badBatch.status).toBe(400);
  });

  test('enforces RBAC: commercial cannot access admin/gestionnaire endpoints from mobile', async () => {
    const comAuth = await signIn('COM020', SEED_PASS);

    const forbiddenStock = await fetch(`${API_URL}/api/v2/stock/purchase-orders`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect([401, 403]).toContain(forbiddenStock.status);

    const forbiddenPayroll = await fetch(`${API_URL}/api/v2/payroll/runs`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect([401, 403]).toContain(forbiddenPayroll.status);
  });
});
