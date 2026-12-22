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

async function onboardCustomer(admTok: string): Promise<{ token: string; phone: string }> {
  const rulesRes = await fetch(`${API_URL}/api/v1/clients/validation-rules`, {
    headers: { Authorization: `Bearer ${admTok}` },
  });
  const rulesBody = (await rulesRes.json()) as { data?: { idCardTypes?: Array<{ code: string; active?: boolean }> } };
  const cardType = rulesBody.data?.idCardTypes?.find((t) => t.active !== false)?.code ?? 'CNI';

  const locRes = await fetch(`${API_URL}/api/v1/localities/all`, {
    headers: { Authorization: `Bearer ${admTok}` },
  });
  const locBody = (await locRes.json()) as { data?: Array<{ name: string }> };
  let quarter = locBody.data?.[0]?.name;
  if (!quarter) {
    const cLoc = await fetch(`${API_URL}/api/v1/localities`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${admTok}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: `LOC_CUST_${Date.now().toString().slice(-4)}` }),
    });
    const cLocJson = (await cLoc.json()) as { data?: { name?: string }; name?: string };
    quarter = cLocJson.data?.name ?? cLocJson.name ?? 'Tokoin';
  }

  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  const randAlpha = (p: string) =>
    p + Array.from({ length: 5 }, () => letters[Math.floor(Math.random() * letters.length)]).join('');
  const phone = `93${String(Math.floor(100000 + Math.random() * 899999))}`;
  const cardID = `TG${Date.now().toString().slice(-7)}${Math.floor(10 + Math.random() * 89)}`;
  const tinyPng = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';

  const createRes = await fetch(`${API_URL}/api/v1/clients`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${admTok}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      firstname: randAlpha('Tont'),
      lastname: randAlpha('Client'),
      address: 'Tokoin, Lome',
      phone,
      cardID,
      cardType,
      dateOfBirth: '1993-04-20',
      IDDoc: tinyPng,
      profilPhoto: tinyPng,
      collector: 'ges003',
      tontineCollector: 'ges003',
      quarter,
      occupation: 'Couturiere',
      clientType: 'CLIENT',
      phoneVerifiedWithClient: true,
      source: 'WEB',
      latitude: 6.1375,
      longitude: 1.2123,
    }),
  });
  expect(createRes.ok).toBe(true);

  await fetch(`${API_URL}/api/customer/auth/send-otp`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone }),
  });
  const otp = (await (await fetch(`${API_URL}/api/e2e-control/otp/last?phone=${encodeURIComponent(`+228${phone}`)}`)).json()) as {
    code: string;
  };
  const ver = (await (
    await fetch(`${API_URL}/api/customer/auth/verify-otp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, code: otp.code }),
    })
  ).json()) as { otpProofToken: string };
  const setup = (await (
    await fetch(`${API_URL}/api/customer/auth/setup-pin`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, pin: '1470', otpProofToken: ver.otpProofToken }),
    })
  ).json()) as { accessToken?: string; token?: string };

  return { token: setup.accessToken ?? setup.token!, phone };
}

test.describe('Layer 3 Customer-Space — Tontine Sessions, Packs & Client Isolation @layer-3', () => {
  test('consults tontine sessions, published packs, contributions, and payment collection options', async () => {
    const admTok = await adminToken();
    const { token } = await onboardCustomer(admTok);

    const sessionsRes = await fetch(`${API_URL}/api/customer/tontine/sessions`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(sessionsRes.ok, `customer tontine sessions failed: ${sessionsRes.status}`).toBe(true);

    const packsRes = await fetch(`${API_URL}/api/customer/tontine/packs`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(packsRes.ok, `customer tontine packs failed: ${packsRes.status}`).toBe(true);

    const contribRes = await fetch(`${API_URL}/api/customer/tontine/contributions`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(contribRes.ok, `customer tontine contributions failed: ${contribRes.status}`).toBe(true);

    const payOptsRes = await fetch(`${API_URL}/api/customer/payments/collection-options?amount=5000`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(payOptsRes.ok, `collection-options failed: ${payOptsRes.status}`).toBe(true);
  });

  test('enforces strict isolation: customer JWT cannot access admin backoffice endpoints', async () => {
    const admTok = await adminToken();
    const { token } = await onboardCustomer(admTok);

    const adminStock = await fetch(`${API_URL}/api/v2/stock/purchase-orders`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminStock.status);

    const adminPayroll = await fetch(`${API_URL}/api/v2/payroll/runs`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminPayroll.status);

    const adminFinance = await fetch(`${API_URL}/api/v2/finance/fiscal-years`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminFinance.status);
  });
});
