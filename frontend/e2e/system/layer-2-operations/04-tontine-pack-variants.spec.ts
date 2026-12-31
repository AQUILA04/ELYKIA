import { expect, test } from '@playwright/test';
import { createE2eClient, rawApi, resolveDefaultAgencyAndArticle, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

interface Slot {
  packItemId: number;
  slotLabel: string;
  articleId: number;
  defaultArticleId: number;
  customized: boolean;
}
interface MemberPack {
  packId: number;
  editable: boolean;
  slots: Slot[];
}

test.describe('Layer 2 — Variantes d’articles des packs tontine @layer-2', () => {
  const PACK_PRICE = 20000;
  const UNIT_PRICE = 12000;
  let token: string;
  let main: number;
  let variant: number;
  let other: number;
  let sessionId: number;
  let packId: number;
  let riceItemId: number;

  async function setPrice(articleId: number, unitPrice: number): Promise<void> {
    const res = await rawApi('/api/v2/tontine/pricing', { method: 'POST', token, body: { articleId, unitPrice } });
    expect([200, 201], res.text).toContain(res.status);
  }

  async function memberPacks(memberId: number): Promise<MemberPack[]> {
    const res = await rawApi(`/api/v2/tontine/packs/members/${memberId}/packs`, { token });
    expect(res.ok, res.text).toBe(true);
    return unwrapData<MemberPack[]>(res.data);
  }

  async function enroll(body: Record<string, unknown> = {}): Promise<{ memberId: number; lastName: string }> {
    const client = await createE2eClient(token, 'ges003');
    const res = await rawApi<{ id: number }>('/api/v1/tontines/members', {
      method: 'POST',
      token,
      body: { clientId: client.id, sessionId, frequency: 'DAILY', amount: 1000, tontinePackId: packId, ...body },
    });
    expect([200, 201], `enroll failed: ${res.status} ${res.text}`).toContain(res.status);
    return { memberId: unwrapData<{ id: number }>(res.data).id, lastName: client.fullName.split(' ').slice(-1)[0]! };
  }

  function choose(memberId: number, articleId: number) {
    return rawApi(`/api/v2/tontine/packs/members/${memberId}/packs/${packId}/choices`, {
      method: 'PUT',
      token,
      body: { choices: [{ packId, packItemId: riceItemId, articleId }] },
    });
  }

  async function createOffer(tag: string): Promise<{ catalogId: number; offerId: number }> {
    const draft = await rawApi<{ id: number }>('/api/v2/stock/packs', {
      method: 'POST',
      token,
      body: {
        code: `VAR-${tag}`,
        name: `Pack variantes ${tag}`,
        usages: ['TONTINE'],
        items: [
          { articleId: main, quantity: 1, slotLabel: 'Riz', variants: [{ articleId: variant, sortOrder: 1 }] },
          { articleId: other, quantity: 1, slotLabel: 'Huile' },
        ],
      },
    });
    expect(draft.status, draft.text).toBe(201);
    const catalogId = unwrapData<{ id: number }>(draft.data).id;
    const activated = await rawApi(`/api/v2/stock/packs/${catalogId}/activate`, { method: 'POST', token });
    expect(activated.ok, activated.text).toBe(true);
    const offer = await rawApi<{ id: number }>('/api/v2/tontine/packs/offers', {
      method: 'POST',
      token,
      body: { tontineSessionId: sessionId, catalogPackId: catalogId, packPrice: PACK_PRICE, scopeAllAgencies: true },
    });
    expect(offer.status, offer.text).toBe(201);
    return { catalogId, offerId: unwrapData<{ id: number }>(offer.data).id };
  }

  test.beforeAll(async () => {
    const auth = await signInAs('admin');
    token = auth.token;
    const { agencyId } = await resolveDefaultAgencyAndArticle(token);
    const res = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyId}&size=50`, { token });
    const articles = unwrapList<{ id: number; creditSalePrice?: number; sellingPrice?: number }>(res.data);
    expect(articles.length).toBeGreaterThanOrEqual(3);
    const covering = articles.find((a) => Number(a.creditSalePrice || a.sellingPrice || 0) >= PACK_PRICE)!;
    main = covering.id;
    [variant, other] = articles.filter((a) => a.id !== main).map((a) => a.id);

    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10);
    const tag = uniqueTag('VAR');
    const session = await rawApi<{ id: number }>('/api/v2/tontine/sessions', {
      method: 'POST',
      token,
      body: { name: `Tontine Variantes ${tag}`, code: `V-${tag}`, startDate: today, endDate },
    });
    expect(session.status, session.text).toBe(201);
    sessionId = unwrapData<{ id: number }>(session.data).id;
  });

  test('publication refusée tant que les variantes ne sont pas au même prix', async () => {
    for (const id of [main, other]) {
      await setPrice(id, UNIT_PRICE);
    }
    await setPrice(variant, UNIT_PRICE + 1000);
    const refused = await createOffer(uniqueTag('KO'));
    const publish = await rawApi(`/api/v2/tontine/packs/${refused.offerId}/publish`, { method: 'POST', token });
    expect(publish.status, publish.text).toBe(400);

    await setPrice(variant, UNIT_PRICE);
  });

  test('offre figée, défaut enregistré, personnalisation, commande puis verrou', async ({ page }) => {
    const { catalogId, offerId } = await createOffer(uniqueTag('OK'));
    packId = offerId;
    const publish = await rawApi(`/api/v2/tontine/packs/${packId}/publish`, { method: 'POST', token });
    expect(publish.ok, publish.text).toBe(true);

    // Le catalogue change ensuite : l'offre publiée garde sa composition.
    const changed = await rawApi(`/api/v2/stock/packs/${catalogId}`, {
      method: 'PUT',
      token,
      body: {
        code: `VAR-${uniqueTag('UP')}`,
        name: 'Pack modifié',
        usages: ['TONTINE'],
        items: [{ articleId: main, quantity: 2 }, { articleId: other, quantity: 1 }],
      },
    });
    expect(changed.ok, changed.text).toBe(true);
    const offer = await rawApi(`/api/v2/tontine/packs/${packId}`, { token });
    const items = unwrapData<{ items: Array<{ id: number; slotLabel: string; variants: unknown[] }> }>(offer.data).items;
    const rice = items.find((item) => item.slotLabel === 'Riz')!;
    expect(rice.variants).toHaveLength(2);
    riceItemId = rice.id;

    // Jamais ouvert : le défaut est enregistré et affiché.
    const silent = await enroll();
    const [initial] = await memberPacks(silent.memberId);
    expect(initial.editable).toBe(true);
    expect(initial.slots).toHaveLength(2);
    expect(initial.slots.find((s) => s.packItemId === riceItemId)).toMatchObject({ articleId: main, customized: false });

    // Article hors liste : refusé, rien n'est enregistré.
    const invalid = await choose(silent.memberId, other);
    expect(invalid.status, invalid.text).toBe(400);
    expect((await memberPacks(silent.memberId))[0]!.slots.find((s) => s.packItemId === riceItemId)!.articleId).toBe(main);

    // Choix à l'adhésion, puis modification depuis la fiche (bouton « Personnaliser »).
    const chosen = await enroll({ packChoices: [{ packId, packItemId: riceItemId, articleId: variant }] });
    expect((await memberPacks(chosen.memberId))[0]!.slots.find((s) => s.packItemId === riceItemId)).toMatchObject({
      articleId: variant,
      customized: true,
    });

    await new BasePage(page).navigateTo(`/tontine/members/${silent.memberId}`);
    await page.getByTestId('e2e-pack-customize').first().click();
    await expect(page.getByTestId('e2e-pack-customize-dialog')).toBeVisible();
    await page.getByTestId(`e2e-pack-slot-${riceItemId}`).selectOption({ index: 1 });
    await page.getByTestId('e2e-pack-customize-save').click();
    await expect
      .poll(async () => (await memberPacks(silent.memberId))[0]!.slots.find((s) => s.packItemId === riceItemId)!.articleId)
      .toBe(variant);
    expect((await choose(silent.memberId, main)).ok).toBe(true);

    // Clôture : la commande porte l'article retenu, au prix du pack, puis le choix est figé.
    const close = await rawApi(`/api/v2/tontine/sessions/${sessionId}/close`, {
      method: 'POST',
      token,
      body: { reason: 'Clôture E2E variantes' },
    });
    expect(close.ok, close.text).toBe(true);

    for (const [memberId, expected] of [[silent.memberId, main], [chosen.memberId, variant]] as const) {
      const delivery = await rawApi(`/api/v1/tontines/deliveries/member/${memberId}`, { token });
      expect(delivery.ok, delivery.text).toBe(true);
      const order = unwrapData<{ totalAmount: number; items: Array<{ articleId: number; totalPrice: number }> }>(delivery.data);
      expect(order.items.map((item) => item.articleId).sort()).toEqual([expected, other].sort());
      expect(order.items.reduce((sum, item) => sum + Number(item.totalPrice), 0)).toBeCloseTo(PACK_PRICE, 0);

      const late = await choose(memberId, variant);
      expect(late.status, late.text).toBe(400);
      expect((await memberPacks(memberId))[0]!.editable).toBe(false);
    }
  });
});
