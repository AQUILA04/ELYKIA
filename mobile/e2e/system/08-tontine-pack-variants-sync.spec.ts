import { expect, test } from '@playwright/test';
import { randomUUID } from 'crypto';
import { workingAgencyHeader } from '../../../frontend/e2e/fixtures/working-agency';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';
const GES_PASS = process.env['E2E_GES003_PASSWORD'] ?? 'elykia_e2e_seed';
const COMMERCIAL = process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020';

async function signIn(username: string, password: string): Promise<string> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text);
  return String(body.data?.accessToken ?? body.accessToken ?? body.data?.token ?? body.token);
}

async function api<T = any>(token: string, path: string, method = 'GET', body?: unknown): Promise<{ status: number; data: T; text: string }> {
  const res = await fetch(`${API_URL}${path}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(method === 'GET' || path.startsWith('/api/v2/mobile') ? {} : await workingAgencyHeader(API_URL, token)),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  const json = text ? JSON.parse(text) : null;
  return { status: res.status, data: (json && typeof json === 'object' && 'data' in json ? json.data : json) as T, text };
}

async function bootstrapAll(token: string, entityType: string): Promise<Array<{ uid: string; serverId: number; payload: any }>> {
  const items: any[] = [];
  let afterId = 0;
  for (let page = 0; page < 40; page++) {
    const res = await api(token, `/api/v2/mobile/sync/bootstrap?entityType=${entityType}&afterId=${afterId}&limit=100&snapshotCursor=0`);
    expect(res.status, res.text).toBe(200);
    items.push(...res.data.items);
    if (res.data.items.length < 100) break;
    afterId = res.data.items[res.data.items.length - 1].serverId;
  }
  return items;
}

test.describe('Mobile System — Packs à articles au choix (synchro) @layer-3', () => {
  test('postes et variantes descendent ; le choix hors ligne remonte, se modifie et un article hors liste est refusé', async () => {
    const ges = await signIn('ges003', GES_PASS);
    const com = await signIn(COMMERCIAL, SEED_PASS);
    const tag = `${Date.now()}`.slice(-7);
    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10);

    const list = await api(ges, '/api/v1/articles/enabled?size=50');
    const articles: Array<{ id: number; creditSalePrice?: number; sellingPrice?: number }> = list.data.content ?? list.data;
    const main = articles.find((a) => Number(a.creditSalePrice || a.sellingPrice || 0) >= 20000)!.id;
    const [variant, other] = articles.filter((a) => a.id !== main).map((a) => a.id);
    for (const articleId of [main, variant, other]) {
      const price = await api(ges, '/api/v2/tontine/pricing', 'POST', { articleId, unitPrice: 12000 });
      expect([200, 201], price.text).toContain(price.status);
    }
    const session = await api(ges, '/api/v2/tontine/sessions', 'POST', {
      name: `Tontine Mobile ${tag}`, code: `MB-${tag}`, startDate: today, endDate,
    });
    expect(session.status, session.text).toBe(201);
    const catalog = await api(ges, '/api/v2/stock/packs', 'POST', {
      code: `MB-${tag}`,
      name: `Pack mobile ${tag}`,
      usages: ['TONTINE'],
      items: [
        { articleId: main, quantity: 1, slotLabel: 'Riz', variants: [{ articleId: variant, sortOrder: 1 }] },
        { articleId: other, quantity: 1, slotLabel: 'Huile' },
      ],
    });
    expect(catalog.status, catalog.text).toBe(201);
    expect((await api(ges, `/api/v2/stock/packs/${catalog.data.id}/activate`, 'POST')).status).toBe(200);
    const offer = await api(ges, '/api/v2/tontine/packs/offers', 'POST', {
      tontineSessionId: session.data.id, catalogPackId: catalog.data.id, packPrice: 20000, scopeAllAgencies: true,
    });
    expect(offer.status, offer.text).toBe(201);
    expect((await api(ges, `/api/v2/tontine/packs/${offer.data.id}/publish`, 'POST')).status).toBe(200);

    const pack = (await bootstrapAll(com, 'TONTINE_PACK')).find((p) => p.serverId === offer.data.id)!;
    expect(pack, 'pack absent du bootstrap').toBeTruthy();
    const rice = pack.payload.items.find((i: any) => i.slotLabel === 'Riz');
    expect(rice.variants.map((v: any) => v.articleServerId).sort()).toEqual([main, variant].sort());
    expect(rice.defaultArticleServerId).toBe(main);

    const sessionUid = (await bootstrapAll(com, 'TONTINE_SESSION')).find((s) => s.serverId === session.data.id)!.uid;
    // Un client neuf, affecté au commercial en crédit et en tontine : la base de test n'en garantit aucun.
    const png = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
    const rules = (await api(ges, '/api/v1/clients/validation-rules')).data;
    const cardType = rules.idCardTypes?.find((t: any) => t.active !== false)?.code ?? 'CNI';
    let quarter = (await api(ges, '/api/v1/localities/all')).data[0]?.name;
    if (!quarter) {
      quarter = (await api(ges, '/api/v1/localities', 'POST', { name: `LOC_VAR_${tag}` })).data.name;
    }
    const letters = [...tag].map((digit) => 'ABCDEFGHIJ'[Number(digit)]).join('');
    const client = await api(ges, '/api/v1/clients', 'POST', {
      firstname: 'Kofi', lastname: `Var${letters}`, address: 'Tokoin, Lome', phone: `91${tag.slice(-6)}`,
      cardID: `TG0${tag}`, cardType, dateOfBirth: '1990-05-15', IDDoc: png, profilPhoto: png,
      collector: COMMERCIAL, tontineCollector: COMMERCIAL, quarter, occupation: 'Commercant',
      clientType: 'CLIENT', phoneVerifiedWithClient: true, source: 'WEB', latitude: 6.1375, longitude: 1.2123,
    });
    expect([200, 201], client.text).toContain(client.status);
    const clientUid = (await bootstrapAll(com, 'CLIENT')).find((c) => c.serverId === client.data.id)!.uid;
    const memberUid = randomUUID();

    const push = async (operation: string, payload: Record<string, unknown>) => {
      const res = await api(com, '/api/v2/mobile/sync/push', 'POST', {
        syncConsentCode: null,
        deviceId: 'e2e-pack-variants',
        mutations: [{
          mutationId: randomUUID(), aggregateType: 'TONTINE_MEMBER', aggregateUid: memberUid, operation,
          payload, dirtyFields: [], baseServerSeq: null, operationConsentCode: null,
        }],
      });
      expect(res.status, res.text).toBe(200);
      return res.data.results[0];
    };
    const riceChoice = (articleId: number) => [{ tontinePackUid: pack.uid, packItemId: rice.serverId, articleId }];
    const chosenArticle = (result: any) =>
      result.canonicalEntity.payload.packs[0].choices.find((c: any) => c.packItemServerId === rice.serverId).articleServerId;

    const created = await push('CREATE', {
      clientUid, tontineSessionUid: sessionUid, frequency: 'DAILY', amount: offer.data.associatedDailyStake,
      membershipFeeAmount: 0, tontinePackUids: [pack.uid], packChoices: riceChoice(variant),
    });
    expect(created.status, JSON.stringify(created)).toBe('APPLIED');
    expect(chosenArticle(created)).toBe(variant);

    const changed = await push('UPDATE', { packChoicesOnly: true, packChoices: riceChoice(main) });
    expect(changed.status, JSON.stringify(changed)).toBe('APPLIED');
    expect(chosenArticle(changed)).toBe(main);

    const refused = await push('UPDATE', { packChoicesOnly: true, packChoices: riceChoice(other) });
    expect(refused.status).not.toBe('APPLIED');
    expect(JSON.stringify(refused)).toMatch(/article/i);
  });
});
