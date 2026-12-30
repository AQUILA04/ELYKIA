import { randomInt } from 'node:crypto';
import { expect } from '@playwright/test';
import { workingAgencyHeader } from '../../../../frontend/e2e/fixtures/working-agency';

export const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const GES_PASS = process.env['E2E_GES003_PASSWORD'] ?? 'elykia_e2e_seed';

export async function gestionnaireToken(): Promise<string> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'ges003', password: GES_PASS }),
  });
  const body = (await res.json()) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return String(inner['accessToken'] ?? inner['token']);
}

export async function seedClientWithPhone(token: string, phonePrefix = '92'): Promise<{ clientId: number; phone: string }> {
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
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...(await workingAgencyHeader(API_URL, token)) },
      body: JSON.stringify({ name: `LOC_CUST_${Date.now().toString().slice(-4)}` }),
    });
    const cLocJson = (await cLoc.json()) as { data?: { name?: string }; name?: string };
    quarter = cLocJson.data?.name ?? cLocJson.name ?? 'Tokoin';
  }

  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  const randAlpha = (p: string) =>
    p + Array.from({ length: 5 }, () => letters[randomInt(0, letters.length)]).join('');
  const firstname = randAlpha('Cust');
  const lastname = randAlpha('Space');
  const phone = `${phonePrefix}${String(randomInt(100000, 999999))}`;
  const cardID = `TG${Date.now().toString().slice(-7)}${randomInt(10, 99)}`;
  const tinyPng = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';

  const res = await fetch(`${API_URL}/api/v1/clients`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...(await workingAgencyHeader(API_URL, token)) },
    body: JSON.stringify({
      firstname,
      lastname,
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
  const created = JSON.parse(text) as { data?: { id: number; activationStatus?: string }; id?: number; activationStatus?: string };
  const clientId = created.data?.id ?? created.id!;
  let activationStatus = created.data?.activationStatus ?? created.activationStatus;
  if (!activationStatus) {
    const got = await fetch(`${API_URL}/api/v1/clients/${clientId}`, { headers: { Authorization: `Bearer ${token}` } });
    const gotBody = (await got.json()) as { data?: { activationStatus?: string }; activationStatus?: string };
    activationStatus = gotBody.data?.activationStatus ?? gotBody.activationStatus;
  }
  // Après une bascule d'exercice, un client créé avant la coupure naît dormant.
  if (activationStatus === 'DORMANT') {
    const renew = await fetch(`${API_URL}/api/v1/clients/${clientId}/renew`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...(await workingAgencyHeader(API_URL, token)) },
      body: JSON.stringify({
        firstname,
        lastname,
        address: 'Tokoin, Lome',
        phone,
        cardID,
        cardType,
        dateOfBirth: '1992-06-10',
        quarter,
        occupation: 'Commercant',
        collector: 'ges003',
        tontineCollector: 'ges003',
        phoneVerifiedWithClient: true,
        profilPhoto: tinyPng,
        cardPhoto: tinyPng,
        source: 'WEB',
        latitude: 6.1375,
        longitude: 1.2123,
      }),
    });
    const renewText = await renew.text();
    expect(renew.ok, `client renew failed: ${renew.status} ${renewText}`).toBe(true);
  }
  return { clientId, phone };
}

export async function onboardCustomerWithPin(token: string, pin = '1470'): Promise<{ token: string; phone: string }> {
  const { phone } = await seedClientWithPhone(token, '93');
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
      body: JSON.stringify({ phone, pin, otpProofToken: ver.otpProofToken }),
    })
  ).json()) as { accessToken?: string; token?: string };

  return { token: setup.accessToken ?? setup.token!, phone };
}
