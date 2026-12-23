import { expect, test } from '@playwright/test';
import { API_URL, gestionnaireToken, seedClientWithPhone } from './helpers/customer-e2e-helper';
import { onboardCustomerViaUi, rewriteCustomerApi } from './helpers/customer-ui-auth';

test.describe('Layer 3 Customer-Space — OTP Onboarding, PIN Login, Dashboard & PayGate @layer-3', () => {
  test('renders customer-space shell and completes CheckPhone -> Real OTP -> Verify -> Setup PIN -> Login -> Dashboard', async ({
    page,
  }) => {
    await rewriteCustomerApi(page);
    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });

    const gesTok = await gestionnaireToken();
    const { phone } = await seedClientWithPhone(gesTok, '92');

    await onboardCustomerViaUi(page, phone, '2580', 'mobile');

    const dashRes = await fetch(`${API_URL}/api/customer/dashboard`, {
      headers: { Authorization: `Bearer ${await customerToken(phone, '2580')}` },
    });
    expect(dashRes.ok, `customer dashboard failed: ${dashRes.status}`).toBe(true);

    const paygateList = await fetch(`${API_URL}/api/e2e-control/paygate/payments`);
    expect(paygateList.ok).toBe(true);
  });

  test('rejects unauthenticated access to customer dashboard and wrong PIN login', async () => {
    const unauth = await fetch(`${API_URL}/api/customer/dashboard`);
    expect([401, 403]).toContain(unauth.status);

    const wrongPin = await fetch(`${API_URL}/api/customer/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone: '90000000', pin: '9999' }),
    });
    expect(wrongPin.status).toBeGreaterThanOrEqual(400);
  });
});

async function customerToken(phone: string, pin: string): Promise<string> {
  const loginRes = await fetch(`${API_URL}/api/customer/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone, pin }),
  });
  expect(loginRes.ok, `customer login failed: ${loginRes.status}`).toBe(true);
  const loginBody = (await loginRes.json()) as { accessToken?: string; token?: string; data?: { accessToken?: string } };
  return loginBody.accessToken ?? loginBody.token ?? loginBody.data?.accessToken ?? '';
}
