import { expect, test } from '@playwright/test';
import { randomUUID } from 'crypto';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';
const COMMERCIAL = process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020';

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

async function v2Api<T>(path: string, token: string, init: RequestInit = {}): Promise<{ ok: boolean; status: number; data: T; text: string }> {
  const res = await fetch(`${API_URL}${path}`, {
    ...init,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(init.body ? { 'Content-Type': 'application/json' } : {}),
      ...(init.headers ?? {}),
    },
  });
  const text = await res.text();
  let parsed: any = null;
  try {
    parsed = text ? JSON.parse(text) : null;
  } catch {
    parsed = text;
  }
  const data = parsed && typeof parsed === 'object' && 'data' in parsed ? parsed.data : parsed;
  return { ok: res.ok, status: res.status, data: data as T, text };
}

test.describe('Mobile System — Sync Engine v2 (capabilities, bootstrap, cascade push without id_mappings, delta pull) @layer-3', () => {
  test('unauthenticated requests to /api/v2/mobile/sync/* are rejected', async () => {
    const res = await fetch(`${API_URL}/api/v2/mobile/sync/capabilities`);
    expect([401, 403]).toContain(res.status);
  });

  test('commercial runs capabilities, bootstrap page, cascade push with permanent sync_uid + idempotent replay, and incremental delta pull', async () => {
    const token = await signIn(COMMERCIAL);

    // 1. Capabilities
    const caps = await v2Api<{
      protocolVersion: number;
      retentionDays: number;
      latestCursor: number;
      bootstrapOrder: string[];
    }>('/api/v2/mobile/sync/capabilities', token);
    expect(caps.ok, caps.text).toBe(true);
    expect(caps.data.protocolVersion).toBe(2);
    expect(caps.data.retentionDays).toBe(35);
    expect(caps.data.bootstrapOrder).toContain('CLIENT');

    const startCursor = caps.data.latestCursor;

    // 2. Resumable bootstrap page (LOCALITY)
    const boot = await v2Api<{
      entityType: string;
      snapshotCursor: number;
      items: Array<{ uid: string; entityType: string }>;
    }>(`/api/v2/mobile/sync/bootstrap?entityType=LOCALITY&afterId=0&limit=50&snapshotCursor=${startCursor}`, token);
    expect(boot.ok, boot.text).toBe(true);
    expect(boot.data.entityType).toBe('LOCALITY');

    // 3. Cascade push (LOCALITY -> CLIENT -> ACCOUNT) purely by client-generated UUIDs (zero id_mappings)
    const locUid = randomUUID();
    const clientUid = randomUUID();
    const accountUid = randomUUID();
    const suffix = String(Date.now()).slice(-6);
    const locName = `SyncV2Loc_${suffix}`;
    const m1 = randomUUID();
    const m2 = randomUUID();
    const m3 = randomUUID();

    const pushPayload = {
      syncConsentCode: null,
      deviceId: 'e2e-sync-v2',
      mutations: [
        {
          mutationId: m1,
          aggregateType: 'LOCALITY',
          aggregateUid: locUid,
          operation: 'CREATE',
          payload: { name: locName },
          dirtyFields: [],
          baseServerSeq: null,
          operationConsentCode: null,
        },
        {
          mutationId: m2,
          aggregateType: 'CLIENT',
          aggregateUid: clientUid,
          operation: 'CREATE',
          payload: {
            firstname: 'Sync',
            // Règles de fiche : lettres seulement, position et photo de pièce obligatoires.
            lastname: `Vdeux${suffix.replace(/\d/g, (d) => 'ABCDEFGHIJ'[Number(d)])}`,
            latitude: 6.1375,
            longitude: 1.2123,
            cardPhoto: 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
            address: 'Tokoin E2E',
            phone: `91${suffix}`,
            cardID: `SV2${suffix}`,
            cardType: 'CNI',
            dateOfBirth: '1992-04-10',
            quarter: locName,
            occupation: 'Commercant',
            clientType: 'CLIENT',
            phoneVerifiedWithClient: true,
          },
          dirtyFields: [],
          baseServerSeq: null,
          operationConsentCode: null,
        },
        {
          mutationId: m3,
          aggregateType: 'ACCOUNT',
          aggregateUid: accountUid,
          operation: 'CREATE',
          payload: {
            clientUid,
            accountNumber: `ACC-V2-${suffix}`,
            accountBalance: 0,
            status: 'ACTIF',
          },
          dirtyFields: [],
          baseServerSeq: null,
          operationConsentCode: null,
        },
      ],
    };

    const push1 = await v2Api<{
      latestCursor: number;
      results: Array<{ mutationId: string; status: string; uid: string; serverId: number }>;
    }>('/api/v2/mobile/sync/push', token, {
      method: 'POST',
      body: JSON.stringify(pushPayload),
    });
    expect(push1.ok, push1.text).toBe(true);
    expect(push1.data.results).toHaveLength(3);
    expect(push1.data.results.every((r) => r.status === 'APPLIED')).toBe(true);
    expect(push1.data.results[1]!.uid).toBe(clientUid);

    // 4. Idempotent replay of the exact same batch returns identical APPLIED receipts without duplicates
    const pushReplay = await v2Api<{
      results: Array<{ mutationId: string; status: string; uid: string; serverId: number }>;
    }>('/api/v2/mobile/sync/push', token, {
      method: 'POST',
      body: JSON.stringify(pushPayload),
    });
    expect(pushReplay.ok, pushReplay.text).toBe(true);
    expect(pushReplay.data.results[1]!.serverId).toBe(push1.data.results[1]!.serverId);

    // 5. Incremental delta pull from startCursor catches the pushed client, and subsequent pull is empty
    const delta1 = await v2Api<{
      nextCursor: number;
      upserts: Array<{ entityType: string; uid: string }>;
      deletes: Array<{ entityType: string; uid: string }>;
    }>(`/api/v2/mobile/sync/pull?cursor=${startCursor}&limit=300`, token);
    expect(delta1.ok, delta1.text).toBe(true);
    expect(delta1.data.nextCursor).toBeGreaterThan(startCursor);
    expect(delta1.data.upserts.some((u) => u.entityType === 'CLIENT' && u.uid === clientUid)).toBe(true);

    const delta2 = await v2Api<{
      nextCursor: number;
      upserts: Array<{ entityType: string; uid: string }>;
    }>(`/api/v2/mobile/sync/pull?cursor=${delta1.data.nextCursor}&limit=300`, token);
    expect(delta2.ok, delta2.text).toBe(true);
    expect(delta2.data.upserts.filter((u) => u.uid === clientUid)).toHaveLength(0);
  });

  test('un renouvellement refuse n empeche pas le push suivant de porter localRenewalAttemptId', async () => {
    const token = await signIn(COMMERCIAL);
    const clientUid = randomUUID();
    const distUid = randomUUID();
    const renew = await v2Api<{ results: Array<{ status: string }> }>(
      '/api/v2/mobile/sync/push',
      token,
      {
        method: 'POST',
        body: JSON.stringify({
          mutations: [{
            mutationId: randomUUID(),
            aggregateType: 'CLIENT',
            aggregateUid: clientUid,
            operation: 'RENEW',
            payload: { firstname: 'Afi', lastname: 'Koffi' },
          }],
        }),
      },
    );
    expect(renew.ok, renew.text).toBe(true);
    expect(renew.data.results[0].status).toBe('REJECTED');

    const sale = await v2Api<{ results: Array<{ status: string }> }>(
      '/api/v2/mobile/sync/push',
      token,
      {
        method: 'POST',
        headers: { 'X-Local-Renewal-Attempt-Id': 'attempt-e2e-e32' },
        body: JSON.stringify({
          mutations: [{
            mutationId: randomUUID(),
            aggregateType: 'DISTRIBUTION',
            aggregateUid: distUid,
            operation: 'CREATE',
            payload: {
              clientUid,
              localRenewalAttemptId: 'attempt-e2e-e32',
              totalAmount: 1000,
              items: [],
            },
          }],
        }),
      },
    );
    expect(sale.ok, sale.text).toBe(true);
    expect(sale.data.results).toHaveLength(1);
    expect(sale.data.results[0].status).toBe('REJECTED');
  });

  test('a 404 on sync v2 does not open a v1 write path', async () => {
    const token = await signIn(COMMERCIAL);
    const missing = await fetch(`${API_URL}/api/v2/mobile/sync/does-not-exist`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(missing.status).toBe(404);
    const caps = await v2Api<{ protocolVersion: number }>('/api/v2/mobile/sync/capabilities', token);
    expect(caps.ok, caps.text).toBe(true);
    expect(caps.data.protocolVersion).toBe(2);
  });
});

test.describe('Mobile System — demande de stock tontine renvoyée @layer-3', () => {
  test('deux envois avec la même clé ne créent qu’une demande', async () => {
    const token = await signIn(COMMERCIAL);
    const articles = await v2Api<any>('/api/v1/articles/enabled?page=0&size=1', token);
    expect(articles.ok, articles.text).toBe(true);
    const article = (articles.data.content ?? articles.data)[0];
    const body = JSON.stringify({
      commercialUsername: COMMERCIAL,
      activityType: 'TONTINE',
      items: [{ articleId: article.id, quantity: 1 }],
      clientRequestId: randomUUID(),
    });

    const first = await v2Api<{ id: number }>('/api/v2/commercial-stock-requests', token, { method: 'POST', body });
    expect(first.ok, first.text).toBe(true);
    const replay = await v2Api<{ id: number }>('/api/v2/commercial-stock-requests', token, { method: 'POST', body });
    expect(replay.ok, replay.text).toBe(true);
    expect(replay.data.id).toBe(first.data.id);
  });
});
