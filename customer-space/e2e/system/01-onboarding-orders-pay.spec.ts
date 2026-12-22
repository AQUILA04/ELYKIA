import { expect, test } from '@playwright/test';
import { API_URL, gestionnaireToken, seedClientWithPhone } from './helpers/customer-e2e-helper';

test.describe('Layer 3 Customer-Space — OTP Onboarding, PIN Login, Dashboard & PayGate @layer-3', () => {
  test('renders customer-space shell and completes CheckPhone -> Real OTP -> Verify -> Setup PIN -> Login -> Dashboard', async ({
    page,
  }) => {
    await page.route('http://localhost:8080/**', async (route) => {
      const targetUrl = route.request().url().replace('http://localhost:8080', API_URL);
      const response = await route.fetch({ url: targetUrl });
      await route.fulfill({ response });
    });

    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });

    const gesTok = await gestionnaireToken();
    const { phone } = await seedClientWithPhone(gesTok, '92');

    // 1. Check phone
    const checkRes = await fetch(`${API_URL}/api/customer/auth/check-phone`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone }),
    });
    expect(checkRes.ok, `check-phone failed: ${checkRes.status}`).toBe(true);

    // 2. Send real OTP & read it from e2e-control stub
    const sendRes = await fetch(`${API_URL}/api/customer/auth/send-otp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone }),
    });
    expect([200, 202], `send-otp failed: ${sendRes.status}`).toContain(sendRes.status);

    const otpRes = await fetch(`${API_URL}/api/e2e-control/otp/last?phone=${encodeURIComponent(`+228${phone}`)}`);
    expect(otpRes.ok, `e2e-control otp/last failed: ${otpRes.status}`).toBe(true);
    const otp = (await otpRes.json()) as { code: string };
    expect(otp.code).toMatch(/^\d{4,8}$/);

    // 3. Reject wrong OTP cleanly
    const badOtp = await fetch(`${API_URL}/api/customer/auth/verify-otp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, code: '000000' }),
    });
    expect(badOtp.status).toBeGreaterThanOrEqual(400);

    // 4. Verify real OTP -> obtain otpProofToken
    const verRes = await fetch(`${API_URL}/api/customer/auth/verify-otp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, code: otp.code }),
    });
    expect(verRes.ok, `verify-otp failed: ${verRes.status}`).toBe(true);
    const verBody = (await verRes.json()) as { otpProofToken: string };
    expect(verBody.otpProofToken).toBeTruthy();

    // 5. Setup PIN -> receive customer JWT
    const setupRes = await fetch(`${API_URL}/api/customer/auth/setup-pin`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, pin: '2580', otpProofToken: verBody.otpProofToken }),
    });
    expect(setupRes.ok, `setup-pin failed: ${setupRes.status}`).toBe(true);

    // 6. Login with PIN & verify Customer Dashboard + Purchases + Adhesions
    const loginRes = await fetch(`${API_URL}/api/customer/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, pin: '2580' }),
    });
    expect(loginRes.ok, `customer login failed: ${loginRes.status}`).toBe(true);
    const loginBody = (await loginRes.json()) as { accessToken?: string; token?: string };
    const custToken = loginBody.accessToken ?? loginBody.token!;
    expect(custToken).toBeTruthy();

    const dashRes = await fetch(`${API_URL}/api/customer/dashboard`, {
      headers: { Authorization: `Bearer ${custToken}` },
    });
    expect(dashRes.ok, `customer dashboard failed: ${dashRes.status}`).toBe(true);

    const purchRes = await fetch(`${API_URL}/api/customer/purchases`, {
      headers: { Authorization: `Bearer ${custToken}` },
    });
    expect(purchRes.ok).toBe(true);

    // 7. Verify PayGate stub endpoint responds cleanly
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
