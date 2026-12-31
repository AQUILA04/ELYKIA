import { expect, test } from '@playwright/test';
import { workingAgencyHeader } from '../../../frontend/e2e/fixtures/working-agency';
import { API_URL, gestionnaireToken, onboardCustomerWithPin } from './helpers/customer-e2e-helper';

test.describe('Layer 3 Customer-Space — Pack à articles au choix @layer-3', () => {
  async function call<T = any>(
    token: string,
    path: string,
    method = 'GET',
    body?: unknown,
  ): Promise<{ status: number; data: T; text: string }> {
    const res = await fetch(`${API_URL}${path}`, {
      method,
      headers: {
        Authorization: `Bearer ${token}`,
        ...(body ? { 'Content-Type': 'application/json' } : {}),
        ...(method === 'GET' || path.startsWith('/api/customer') ? {} : await workingAgencyHeader(API_URL, token)),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    const json = text ? JSON.parse(text) : null;
    return { status: res.status, data: (json?.data ?? json) as T, text };
  }

  test('le client choisit son article à la demande et le modifie, sans voir de coût', async () => {
    const ges = await gestionnaireToken();
    const tag = `${Date.now()}`.slice(-7);
    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10);

    const list = await call(ges, '/api/v1/articles/enabled?size=50');
    const articles: Array<{ id: number; creditSalePrice?: number; sellingPrice?: number }> = list.data.content ?? list.data;
    const main = articles.find((a) => Number(a.creditSalePrice || a.sellingPrice || 0) >= 20000)!.id;
    const [variant, other] = articles.filter((a) => a.id !== main).map((a) => a.id);
    for (const articleId of [main, variant, other]) {
      const price = await call(ges, '/api/v2/tontine/pricing', 'POST', { articleId, unitPrice: 12000 });
      expect([200, 201], price.text).toContain(price.status);
    }

    const session = await call(ges, '/api/v2/tontine/sessions', 'POST', {
      name: `Tontine Choix ${tag}`, code: `CH-${tag}`, startDate: today, endDate,
    });
    expect(session.status, session.text).toBe(201);
    const catalog = await call(ges, '/api/v2/stock/packs', 'POST', {
      code: `CH-${tag}`,
      name: `Pack choix ${tag}`,
      usages: ['TONTINE'],
      items: [
        { articleId: main, quantity: 1, slotLabel: 'Riz', variants: [{ articleId: variant, sortOrder: 1 }] },
        { articleId: other, quantity: 1, slotLabel: 'Huile' },
      ],
    });
    expect(catalog.status, catalog.text).toBe(201);
    expect((await call(ges, `/api/v2/stock/packs/${catalog.data.id}/activate`, 'POST')).status).toBe(200);
    const offer = await call(ges, '/api/v2/tontine/packs/offers', 'POST', {
      tontineSessionId: session.data.id, catalogPackId: catalog.data.id, packPrice: 20000, scopeAllAgencies: true,
    });
    expect(offer.status, offer.text).toBe(201);
    const published = await call(ges, `/api/v2/tontine/packs/${offer.data.id}/publish`, 'POST');
    expect(published.status, published.text).toBe(200);

    const { token } = await onboardCustomerWithPin(ges, '1470');
    const packs = await call(token, `/api/customer/tontine/packs?sessionId=${session.data.id}`);
    const pack = packs.data.find((p: { id: number }) => p.id === offer.data.id);
    const rice = pack.items.find((i: { slotLabel: string }) => i.slotLabel === 'Riz');
    expect(rice.variants).toHaveLength(2);

    const join = await call(token, '/api/customer/tontine/join', 'POST', {
      sessionId: session.data.id,
      dailyStake: pack.associatedDailyStake,
      tontinePackId: pack.id,
      packChoices: [{ packId: pack.id, packItemId: rice.id, articleId: variant }],
    });
    expect([200, 201], join.text).toContain(join.status);

    const approved = await call(ges, `/api/v2/tontine/membership-requests/${join.data.requestId}/decision`, 'POST', {
      approve: true,
      assignedCommercialUsername: 'ges003',
    });
    expect(approved.status, approved.text).toBe(200);
    const memberId = approved.data.createdMemberId;
    expect(memberId, approved.text).toBeTruthy();

    const mine = await call(token, `/api/customer/tontine/members/${memberId}/packs`);
    expect(mine.status, mine.text).toBe(200);
    const slot = mine.data[0].slots.find((s: { slotLabel: string }) => s.slotLabel === 'Riz');
    expect(slot).toMatchObject({ articleId: variant, customized: true });
    expect(mine.data[0].editable).toBe(true);
    for (const forbidden of ['societyShare', 'estimatedCost', 'estimatedMargin', 'purchasePrice', 'tontineUnitPrice']) {
      expect(mine.text).not.toContain(forbidden);
    }

    const changed = await call(token, `/api/customer/tontine/members/${memberId}/packs/${pack.id}/choices`, 'PUT', {
      choices: [{ packId: pack.id, packItemId: rice.id, articleId: main }],
    });
    expect(changed.status, changed.text).toBe(200);
    const refused = await call(token, `/api/customer/tontine/members/${memberId}/packs/${pack.id}/choices`, 'PUT', {
      choices: [{ packId: pack.id, packItemId: rice.id, articleId: other }],
    });
    expect(refused.status, refused.text).toBe(400);

    const stranger = await onboardCustomerWithPin(ges, '1470');
    const foreign = await call(stranger.token, `/api/customer/tontine/members/${memberId}/packs`);
    expect([400, 403, 404]).toContain(foreign.status);
  });
});
