import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const ADMIN_PASS = process.env['E2E_ADMIN_PASSWORD'] ?? 'elykia_e2e_seed';

async function adminToken(): Promise<string> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'ges003', password: ADMIN_PASS }),
  });
  const body = (await res.json()) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return String(inner['accessToken'] ?? inner['token']);
}

async function seedClientWithPhone(token: string): Promise<{ clientId: number; phone: string }> {
  const rulesRes = await fetch(`${API_URL}/api/v1/clients/validation-rules`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const rulesBody = (await rulesRes.json()) as { data?: { idCardTypes?: Array<{ code: string; active?: boolean }> } };
  const cardType = rulesBody.data?.idCardTypes?.find((t) => t.active !== false)?.code ?? 'CNI';

  const locRes = await fetch(`${API_URL}/api/v1/localities/all`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const locBody = (await locRes.json()) as { data?: Array<{ name: string }> };
  let quarter = locBody.data?.[0]?.name;
  if (!quarter) {
    const cLoc = await fetch(`${API_URL}/api/v1/localities`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: `LOC_CUST_${Date.now().toString().slice(-4)}` }),
    });
    const cLocJson = (await cLoc.json()) as { data?: { name?: string }; name?: string };
    quarter = cLocJson.data?.name ?? cLocJson.name ?? 'Tokoin';
  }

  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  const randAlpha = (p: string) =>
    p + Array.from({ length: 5 }, () => letters[Math.floor(Math.random() * letters.length)]).join('');
  const phone = `92${String(Math.floor(100000 + Math.random() * 899999))}`;
  const cardID = `TG${Date.now().toString().slice(-7)}${Math.floor(10 + Math.random() * 89)}`;
  const tinyPng = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';

  const res = await fetch(`${API_URL}/api/v1/clients`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      firstname: randAlpha('Cust'),
      lastname: randAlpha('Space'),
      address: 'Tokoin, Lome',
      phone,
      cardID,
      cardType,
      dateOfBirth: '1992-06-10',
      IDDoc: tinyPng,
      profilPhoto: tinyPng,
      collector: 'ges003',
      tontineCollector: 'ges003',
      quarter,
      occupation: 'Commercant',
      clientType: 'CLIENT',
      phoneVerifiedWithClient: true,
      source: 'WEB',
      latitude: 6.1375,
      longitude: 1.2123,
    }),
  });
  const text = await res.text();
  expect(res.ok, `seed client failed: ${res.status} ${text}`).toBe(true);
  const created = JSON.parse(text) as { data?: { id: number }; id?: number };
  return { clientId: created.data?.id ?? created.id!, phone };
}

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

    const admTok = await adminToken();
    const { phone } = await seedClientWithPhone(admTok);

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
