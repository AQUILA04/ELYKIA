import { expect, test } from '@playwright/test';
import { randomUUID } from 'crypto';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';
const COMMERCIAL = process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020';
const RM_USER = process.env['E2E_RM_USERNAME'] ?? 'recov001';

async function signIn(username: string, password = SEED_PASS): Promise<string> {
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

async function v2Push(token: string, mutations: Array<Record<string, unknown>>) {
  const res = await fetch(`${API_URL}/api/v2/mobile/sync/push`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      syncConsentCode: null,
      deviceId: 'e2e-rm-sync-v2',
      mutations,
    }),
  });
  const text = await res.text();
  expect(res.ok, `push failed: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as { data?: { results?: any[] }; results?: any[] };
  return (body.data?.results ?? body.results ?? []) as Array<{
    mutationId: string;
    status: string;
    errorCode?: string | null;
    errorMessage?: string | null;
    serverId?: number | null;
    canonicalEntity?: { payload?: Record<string, unknown> } | null;
  }>;
}

test.describe('Mobile System — Lot 5 RM Sync Engine v2 Unified Outbox @layer-3', () => {
  test('commercial user cannot execute RM_CLOSE_CREDIT via /api/v2/mobile/sync/push (RBAC FORBIDDEN)', async () => {
    const comToken = await signIn(COMMERCIAL);
    const mutationId = randomUUID();
    const results = await v2Push(comToken, [
      {
        mutationId,
        aggregateType: 'RM_CLOSE_CREDIT',
        aggregateUid: randomUUID(),
        operation: 'CLOSE',
        payload: { creditId: 1, amount: 1000, isPartial: false, reference: 'RMO-E2E-FORBIDDEN' },
        dirtyFields: [],
        baseServerSeq: 0,
        operationConsentCode: null,
      },
    ]);

    expect(results).toHaveLength(1);
    expect(results[0].mutationId).toBe(mutationId);
    expect(results[0].status).toBe('REJECTED');
    expect(results[0].errorCode).toBe('FORBIDDEN');
  });

  test('recovery manager pushes RM_CLIENT_CONTACT via unified /api/v2/mobile/sync/push with idempotent receipt replay', async () => {
    const rmToken = await signIn(RM_USER);
    const comToken = await signIn(COMMERCIAL);

    // Bootstrap one client to obtain a real serverId for RM contact update
    const bootRes = await fetch(
      `${API_URL}/api/v2/mobile/sync/bootstrap?entityType=CLIENT&afterId=0&limit=5`,
      { headers: { Authorization: `Bearer ${comToken}` } }
    );
    const bootJson = (await bootRes.json()) as { data?: { items?: Array<{ serverId?: number; payload?: { quarter?: string } }> } };
    const clientId = bootJson.data?.items?.[0]?.serverId;
    test.skip(!clientId, 'No seeded client available for RM contact test');

    // La modification de contact exige un plan terrain actif pour aujourd'hui.
    const plan = await fetch(`${API_URL}/api/v1/recovery-manager/field-plans`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${rmToken}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ planDate: new Date().toISOString().slice(0, 10), commercialUsernames: [COMMERCIAL], quarters: [bootJson.data?.items?.[0]?.payload?.quarter || 'Tokoin'] }),
    });
    expect([200, 201], await plan.text()).toContain(plan.status);

    const mutationId = randomUUID();
    const aggregateUid = randomUUID();
    const phone = `90${String(Date.now()).slice(-6)}`;
    const mutation = {
      mutationId,
      aggregateType: 'RM_CLIENT_CONTACT',
      aggregateUid,
      operation: 'UPDATE',
      payload: {
        clientId,
        phone,
        reference: `RCC-E2E-${String(Date.now()).slice(-8)}`,
      },
      dirtyFields: [],
      baseServerSeq: 0,
      operationConsentCode: null,
    };

    const first = await v2Push(rmToken, [mutation]);
    expect(first).toHaveLength(1);
    expect(first[0].status).toBe('APPLIED');
    expect(first[0].serverId).toBe(clientId);

    // Exact replay of the same mutationId must return the cached idempotent receipt
    const replay = await v2Push(rmToken, [mutation]);
    expect(replay).toHaveLength(1);
    expect(replay[0].mutationId).toBe(mutationId);
    expect(replay[0].status).toBe('APPLIED');
    expect(replay[0].serverId).toBe(clientId);
  });
});
