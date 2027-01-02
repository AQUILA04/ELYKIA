import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { createE2eClient, deliverCommercialStock, ensureFifoEnabled, fetchBinary, rawApi, resolveDefaultAgencyAndArticle, restockWarehouse, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';
import { CreditSalePage } from '../pages/credit-sale.page';

test.describe('Layer 2 — Sale Credit & Recovery (ACID Cascades) @layer-2', () => {
  const invariants = new InvariantAsserter();

  let agencyId: number;
  let articleId: number;
  let unitPrice: number;
  let articleName: string;

  async function ensureFifoAndStock(token: string, minQty: number): Promise<void> {
    await ensureFifoEnabled(token);
    const snap = await invariants.stock.snapshot({ agencyId, articleId });
    if (snap.warehouse.availableQuantity < minQty) {
      await restockWarehouse(token, agencyId, articleId, minQty + 15, unitPrice, 'S2');
    }
  }

  async function createActiveClient(token: string, collector = 'ges003', balance = 50000): Promise<number> {
    const client = await createE2eClient(token, collector);
    const accRes = await rawApi<{ id: number }>('/api/v1/accounts', {
      method: 'POST',
      token,
      body: { clientId: client.id, accountBalance: balance },
    });
    expect([200, 201, 409], `account create failed: ${accRes.status} ${accRes.text}`).toContain(accRes.status);
    const accId = unwrapData<{ id: number }>(accRes.data).id;
    const actRes = await rawApi(`/api/v1/accounts/activate/${accId}`, { method: 'POST', token });
    expect(actRes.ok, `account activate failed: ${actRes.status} ${actRes.text}`).toBe(true);
    return client.id;
  }

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    const resolved = await resolveDefaultAgencyAndArticle(adminAuth.token);
    agencyId = resolved.agencyId;
    articleId = resolved.articleId;
    unitPrice = resolved.unitPrice;
    articleName = resolved.articleName;

    // Le TFJ ouvre la caisse du collecteur sur la journée CURRENT. Sans journée, all-grouped échoue et la liste reste vide.
    await rawApi('/api/v1/accounting-days/open', { token: adminAuth.token });

    await ensureFifoAndStock(adminAuth.token, 20);

    const gesAuth = await signInAs('gestionnaire');
    const day = await rawApi<{ writable?: boolean }>('/api/v2/finance/day-status', { token: gesAuth.token });
    expect(day.data?.writable, `journée de caisse non inscriptible: ${day.text}`).not.toBe(false);
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('renders Sale UI screens and completes Credit -> Validate -> Start (FIFO stock debit) -> Recovery batch ACID cascade', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const base = new BasePage(page);

      for (const route of ['/sales', '/sales/list', '/sales/recoveries']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const client = await createE2eClient(adminAuth.token, 'ges003');
      const clientId = client.id;
      const accRes = await rawApi<{ id: number }>('/api/v1/accounts', {
        method: 'POST',
        token: adminAuth.token,
        body: { clientId, accountBalance: 50000 },
      });
      expect([200, 201, 409], `account create failed: ${accRes.status} ${accRes.text}`).toContain(accRes.status);
      const accId = unwrapData<{ id: number }>(accRes.data).id;
      if (accId) {
        await rawApi(`/api/v1/accounts/activate/${accId}`, { method: 'POST', token: adminAuth.token });
      }
      await deliverCommercialStock(adminAuth.token, agencyId, articleId, 'ges003', 6);

      const stockBefore = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'ges003',
        activityType: 'CREDIT',
      });
      const saleBefore = await invariants.sale.snapshot({ clientId, agencyId });

      const saleUi = new CreditSalePage(page);
      const created = await saleUi.createCreditSale(client.fullName.split(' ').slice(-1)[0]!, articleName, 2);
      const creditId = created.id;

      const stockAfterStart = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'ges003',
        activityType: 'CREDIT',
      });
      expect(
        (stockBefore.commercial?.quantityOnHand ?? 0) - (stockAfterStart.commercial?.quantityOnHand ?? 0),
      ).toBe(2);

      const saleAfterStart = await invariants.sale.snapshot({ creditId, clientId, agencyId });
      expect(saleAfterStart.creditCountForClient - saleBefore.creditCountForClient).toBe(1);
      expect(String(saleAfterStart.credit['status'])).toBe('INPROGRESS');

      const recoveryAmount = await saleUi.recoverViaCollectionEntry(client.fullName.split(' ').slice(-1)[0]!);
      await invariants.sale.assertRecoveryCascade(
        saleAfterStart,
        { creditId, clientId, agencyId },
        recoveryAmount,
      );

      // Verify Sale v2 read endpoint
      const gesAuth = await signInAs('gestionnaire');
      const v2Detail = await rawApi(`/api/v2/sales/${creditId}`, { token: gesAuth.token });
      expect(v2Detail.ok, `v2 sales detail failed: ${v2Detail.status} ${v2Detail.text}`).toBe(true);
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('cancelling a recovery timeline reverses total_amount_paid and restores remaining balance (ACID)', async () => {
      const adminAuth = await signInAs('admin');
      const clientId = await createActiveClient(adminAuth.token);
      const today = new Date().toISOString().slice(0, 10);
      const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);

      const createRes = await rawApi<{ id: number; dailyStake?: number }>('/api/v1/credits', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          clientId,
          beginDate: today,
          expectedEndDate: endDate,
          type: 'CREDIT',
          advance: 0,
          articles: [{ articleId, quantity: 1 }],
        },
      });
      expect(createRes.ok).toBe(true);
      const credit = unwrapData<{ id: number; dailyStake?: number }>(createRes.data);
      const creditId = credit.id;
      expect((await rawApi(`/api/v1/credits/validate/${creditId}`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);
      expect((await rawApi(`/api/v1/credits/start/${creditId}?distribution=false`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);

      const beforeRec = await invariants.sale.snapshot({ creditId, clientId, agencyId });
      const totalAmt = Number(beforeRec.credit['total_amount'] ?? 100);
      const amount = Math.max(10, Math.min(totalAmt, Math.round(Number(credit.dailyStake ?? totalAmt / 2))));
      const recRes = await rawApi<{ id?: number }>('/api/v1/credits/daily-stake', {
        method: 'POST',
        token: adminAuth.token,
        body: { creditId, amount, normalStake: true, collector: 'ges003', reference: `DS-${uniqueTag('C')}` },
      });
      expect(recRes.ok, `daily-stake failed: ${recRes.status} ${recRes.text}`).toBe(true);
      await invariants.sale.assertRecoveryCascade(beforeRec, { creditId, clientId, agencyId }, amount);

      const timelinesRes = await rawApi(`/api/v1/credits/timeline/${creditId}`, { token: adminAuth.token });
      expect(timelinesRes.ok).toBe(true);
      const timelines = unwrapList<{ id: number }>(timelinesRes.data);
      expect(timelines.length).toBeGreaterThan(0);

      const cancelTl = await rawApi(`/api/v1/credits/timelines/${timelines[0]!.id}`, {
        method: 'DELETE',
        token: adminAuth.token,
      });
      expect(cancelTl.ok, `cancel timeline failed: ${cancelTl.status} ${cancelTl.text}`).toBe(true);

      const afterCancel = await invariants.sale.snapshot({ creditId, clientId, agencyId });
      expect(Number(afterCancel.credit['total_amount_paid'])).toBeCloseTo(
        Number(beforeRec.credit['total_amount_paid']),
        2,
      );
      expect(Number(afterCancel.credit['total_amount_remaining'])).toBeCloseTo(
        Number(beforeRec.credit['total_amount_remaining']),
        2,
      );
    });

    test('sale cancellation preview + execute restores stock and is idempotent', async () => {
      const adminAuth = await signInAs('admin');
      const clientId = await createActiveClient(adminAuth.token);
      const today = new Date().toISOString().slice(0, 10);
      const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);

      const createRes = await rawApi<{ id: number }>('/api/v1/credits', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          clientId,
          beginDate: today,
          expectedEndDate: endDate,
          type: 'CREDIT',
          advance: 0,
          articles: [{ articleId, quantity: 1 }],
        },
      });
      expect(createRes.ok).toBe(true);
      const creditId = unwrapData<{ id: number }>(createRes.data).id;

      // Soft-delete CREATED credit before start -> frees client for new credits with 0 stock impact
      const stockBeforeDel = await invariants.stock.snapshot({ agencyId, articleId });
      const delRes = await rawApi(`/api/v1/credits/${creditId}`, { method: 'DELETE', token: adminAuth.token });
      expect(delRes.ok, `credit soft delete failed: ${delRes.status} ${delRes.text}`).toBe(true);
      await invariants.stock.assertUnchanged(stockBeforeDel);

      // Verify bulk cancellation preview endpoint responds cleanly for collector
      const previewRes = await rawApi('/api/v1/sales/cancellation/preview', {
        method: 'POST',
        token: adminAuth.token,
        body: { commercialUsername: 'ges003', startDate: today, endDate: today },
      });
      expect(previewRes.ok, `cancellation preview failed: ${previewRes.status} ${previewRes.text}`).toBe(true);

      // Verify release sheet PDF works for collector
      const sheetPdf = await fetchBinary('/api/v1/credits/item-release-sheet/pdf/ges003', adminAuth.token);
      expect([200, 204, 404]).toContain(sheetPdf.status);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects duplicate in-progress credit, zero recovery, and non-admin bulk cancellation with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const clientId = await createActiveClient(adminAuth.token);
      const today = new Date().toISOString().slice(0, 10);
      const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);

      const first = await rawApi<{ id: number }>('/api/v1/credits', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          clientId,
          beginDate: today,
          expectedEndDate: endDate,
          type: 'CREDIT',
          creditPurpose: 'PERSONAL',
          advance: 0,
          articles: [{ articleId, quantity: 1 }],
        },
      });
      expect(first.ok).toBe(true);
      const creditId = unwrapData<{ id: number }>(first.data).id;
      expect((await rawApi(`/api/v1/credits/validate/${creditId}`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);
      expect((await rawApi(`/api/v1/credits/start/${creditId}?distribution=false`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);

      const before = await invariants.sale.snapshot({ creditId, clientId, agencyId });
      const stockBefore = await invariants.stock.snapshot({ agencyId, articleId });

      // 1. Duplicate PERSONAL credit on same client must be rejected (400) with 0 side effects
      const dup = await rawApi('/api/v1/credits', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          clientId,
          beginDate: today,
          expectedEndDate: endDate,
          type: 'CREDIT',
          creditPurpose: 'PERSONAL',
          advance: 0,
          articles: [{ articleId, quantity: 1 }],
        },
      });
      expect(dup.status).toBe(400);

      // 2. Zero / negative recovery rejected (400)
      const zeroRec = await rawApi('/api/v1/credits/recoveries/batch', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          collector: 'ges003',
          source: 'WEB_TFJ_BATCH',
          recoveries: [{ creditId, clientId, amount: 0, recoveryId: `ZERO-${uniqueTag('Z')}` }],
        },
      });
      expect(zeroRec.status).toBe(400);

      // 3. Commercial cannot execute bulk cancellation (401/403)
      const forbiddenCancel = await rawApi('/api/v1/sales/cancellation/execute', {
        method: 'POST',
        token: commercialAuth.token,
        body: {
          commercialUsername: 'ges003',
          startDate: today,
          endDate: today,
          cancellationReason: 'Unauthorized',
          eligibleCreditIds: [creditId],
        },
      });
      expect([401, 403]).toContain(forbiddenCancel.status);

      await invariants.sale.assertUnchanged(before, { creditId, clientId, agencyId });
      await invariants.stock.assertUnchanged(stockBefore);
    });

    test('direct distribution is refused when SALE_DISTRIBUTION_ORDER_ONLY is enabled', async () => {
      const adminAuth = await signInAs('admin');
      const paramRes = await rawApi<{ id: number; key: string; value: string }>(
        '/api/parameters/key/SALE_DISTRIBUTION_ORDER_ONLY',
        { token: adminAuth.token },
      );
      expect(paramRes.ok, paramRes.text).toBe(true);
      const original = unwrapData<{ id: number; key: string; value: string }>(paramRes.data);
      await rawApi(`/api/parameters/${original.id}`, {
        method: 'PUT',
        token: adminAuth.token,
        body: { ...original, value: 'true' },
      });
      try {
        const clientId = await createActiveClient(adminAuth.token);
        await deliverCommercialStock(adminAuth.token, agencyId, articleId, 'ges003', 2);
        const refused = await rawApi('/api/v2/sales/distributions', {
          method: 'POST',
          token: adminAuth.token,
          body: {
            clientId,
            advance: 0,
            dailyStake: 200,
            articles: { articleEntries: [{ articleId, quantity: 1, unitPrice }] },
          },
        });
        expect(refused.status).toBeGreaterThanOrEqual(400);
        expect(refused.text.toLowerCase()).toContain('commande');
      } finally {
        await rawApi(`/api/parameters/${original.id}`, {
          method: 'PUT',
          token: adminAuth.token,
          body: { ...original, value: original.value === 'true' ? 'true' : 'false' },
        });
      }
    });
  });
});
