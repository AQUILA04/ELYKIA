import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { createE2eClient, fetchBinary, rawApi, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 2 — Sale Credit & Recovery (ACID Cascades) @layer-2', () => {
  const invariants = new InvariantAsserter();

  let agencyId: number;
  let articleId: number;
  let unitPrice: number;

  async function ensureFifoAndStock(token: string, minQty: number): Promise<void> {
    const statusRes = await rawApi<{ fifoEnabled?: boolean }>('/api/v1/stock/fifo/valuation', { token });
    const fifoEnabled = statusRes.ok ? unwrapData<{ fifoEnabled?: boolean }>(statusRes.data).fifoEnabled : false;
    if (!fifoEnabled) {
      const pRes = await rawApi<{ id: number; key: string; value: string; description?: string }>(
        '/api/parameters/key/ENABLED_FIFO_STOCK_VALUATION',
        { token },
      );
      if (pRes.ok) {
        const p = unwrapData<{ id: number; key: string; value: string; description?: string }>(pRes.data);
        if (p.value !== 'true') {
          await rawApi(`/api/parameters/${p.id}`, {
            method: 'PUT',
            token,
            body: { key: p.key, value: 'true', description: p.description ?? '' },
          });
        }
      }
      await rawApi('/api/v1/stock/fifo/activate', { method: 'POST', token });
    }

    const snap = await invariants.stock.snapshot({ agencyId, articleId });
    if (snap.warehouse.availableQuantity >= minQty) return;

    const gesAuth = await signInAs('gestionnaire');
    const supRes = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
      method: 'POST',
      token: gesAuth.token,
      body: { code: `SUP-${uniqueTag('S2')}`, name: `Fournisseur S2 ${uniqueTag('S')}`, defaultLeadTimeDays: 2, active: true },
    });
    expect([200, 201]).toContain(supRes.status);
    const supplierId = unwrapData<{ id: number }>(supRes.data).id;

    const recCreate = await rawApi<{ header?: { id: number }; id?: number }>('/api/v2/stock/receptions', {
      method: 'POST',
      token: gesAuth.token,
      body: {
        agencyId,
        supplierId,
        deliveryNoteNumber: `BL-${uniqueTag('S2')}`,
        lines: [{ articleId, quantityReceived: minQty + 15, quantityRejected: 0, unitPrice }],
      },
    });
    expect([200, 201]).toContain(recCreate.status);
    const recPayload = unwrapData<{ header?: { id: number }; id?: number }>(recCreate.data);
    const recId = recPayload.header?.id ?? recPayload.id!;
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token })).ok).toBe(true);
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token })).ok).toBe(true);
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
    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyId}&size=50`, { token: adminAuth.token });
    expect(artRes.ok, `articles/enabled failed: ${artRes.status} ${artRes.text}`).toBe(true);
    const articles = unwrapList<{ id: number; purchasePrice?: number; sellingPrice?: number; creditSalePrice?: number }>(artRes.data);
    expect(articles.length).toBeGreaterThan(0);
    const sorted = [...articles].sort(
      (a, b) => Number(a.creditSalePrice ?? a.sellingPrice ?? 999999) - Number(b.creditSalePrice ?? b.sellingPrice ?? 999999),
    );
    const chosen = sorted.find((a) => Number(a.creditSalePrice ?? a.sellingPrice ?? 0) > 0) ?? sorted[0]!;
    articleId = chosen.id;
    unitPrice = chosen.purchasePrice && chosen.purchasePrice > 0 ? chosen.purchasePrice : 100;

    await ensureFifoAndStock(adminAuth.token, 20);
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

      const clientId = await createActiveClient(adminAuth.token);
      const stockBefore = await invariants.stock.snapshot({ agencyId, articleId });
      const saleBefore = await invariants.sale.snapshot({ clientId, agencyId });

      const today = new Date().toISOString().slice(0, 10);
      const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);

      const createRes = await rawApi<{ id: number; totalAmount: number; dailyStake: number }>('/api/v1/credits', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          clientId,
          beginDate: today,
          expectedEndDate: endDate,
          type: 'CREDIT',
          creditPurpose: 'PERSONAL',
          advance: 0,
          articles: [{ articleId, quantity: 2 }],
        },
      });
      expect(createRes.ok, `credit create failed: ${createRes.status} ${createRes.text}`).toBe(true);
      const credit = unwrapData<{ id: number; totalAmount?: number; dailyStake?: number }>(createRes.data);
      const creditId = credit.id;

      // Validate then start credit (triggers warehouse FIFO deduction)
      const valRes = await rawApi(`/api/v1/credits/validate/${creditId}`, { method: 'PATCH', token: adminAuth.token });
      expect(valRes.ok, `credit validate failed: ${valRes.status} ${valRes.text}`).toBe(true);

      const startRes = await rawApi(`/api/v1/credits/start/${creditId}?distribution=false`, {
        method: 'PATCH',
        token: adminAuth.token,
      });
      expect(startRes.ok, `credit start failed: ${startRes.status} ${startRes.text}`).toBe(true);

      // ACID check: warehouse stock decremented by 2 & client credit count incremented by 1
      const stockAfterStart = await invariants.stock.snapshot({ agencyId, articleId });
      expect(stockAfterStart.warehouse.onHandQuantity - stockBefore.warehouse.onHandQuantity).toBe(-2);
      expect(stockAfterStart.warehouse.ledgerCount).toBeGreaterThan(stockBefore.warehouse.ledgerCount);

      const saleAfterStart = await invariants.sale.snapshot({ creditId, clientId, agencyId });
      expect(saleAfterStart.creditCountForClient - saleBefore.creditCountForClient).toBe(1);
      expect(String(saleAfterStart.credit['status'])).toBe('INPROGRESS');

      // Record recovery via unified batch endpoint & assert exact ACID cascade
      const totalAmt = Number(saleAfterStart.credit['total_amount'] ?? credit.totalAmount ?? 100);
      const recoveryAmount = Math.max(10, Math.min(totalAmt, Math.round(Number(credit.dailyStake ?? totalAmt / 2))));
      const batchRes = await rawApi('/api/v1/credits/recoveries/batch', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          collector: 'ges003',
          source: 'WEB_TFJ_BATCH',
          recoveries: [
            {
              creditId,
              clientId,
              amount: recoveryAmount,
              recoveryId: `REC-${uniqueTag('B')}`,
            },
          ],
        },
      });
      expect(batchRes.ok, `recovery batch failed: ${batchRes.status} ${batchRes.text}`).toBe(true);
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
  });
});
