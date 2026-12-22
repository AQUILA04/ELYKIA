import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

interface PosArticle {
  id: number;
  name?: string;
  sellingPrice?: number;
  cashPrice?: number;
  unitPrice?: number;
  availableQuantity?: number;
}

interface PosSaleResponse {
  id: number;
  reference: string;
  authenticityCode: string;
  totalAmount: number;
  clientName: string;
  awaitingDelivery: boolean;
}

test.describe('Layer 2 — POS Cash Register Sales & Warehouse Delivery (ACID) @layer-2', () => {
  const invariants = new InvariantAsserter();

  let agencyId: number;
  let articleId: number;
  let unitPrice: number;

  async function ensureWarehouseStock(token: string, minQty: number): Promise<void> {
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
      body: { code: `SUP-${uniqueTag('POS')}`, name: `Fournisseur POS ${uniqueTag('P')}`, defaultLeadTimeDays: 1, active: true },
    });
    expect([200, 201]).toContain(supRes.status);
    const supplierId = unwrapData<{ id: number }>(supRes.data).id;

    const recCreate = await rawApi<{ header?: { id: number }; id?: number }>('/api/v2/stock/receptions', {
      method: 'POST',
      token: gesAuth.token,
      body: {
        agencyId,
        supplierId,
        deliveryNoteNumber: `BL-${uniqueTag('POS')}`,
        lines: [{ articleId, quantityReceived: minQty + 10, quantityRejected: 0, unitPrice: Math.max(50, Math.round(unitPrice * 0.8)), priceComment: 'Réapprovisionnement E2E POS' }],
      },
    });
    expect([200, 201]).toContain(recCreate.status);
    const recPayload = unwrapData<{ header?: { id: number }; id?: number }>(recCreate.data);
    const recId = recPayload.header?.id ?? recPayload.id!;
    const subRes = await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token });
    expect(subRes.ok, `reception submit failed (recCreate=${recCreate.status} ${recCreate.text}): ${subRes.status} ${subRes.text}`).toBe(true);
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token })).ok).toBe(true);
  }

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    // Ensure accounting day and POS cash sales register session are open
    await rawApi('/api/v1/accounting-days/open', { token: adminAuth.token });
    const secAuthInit = await signInAs('secretaire');
    const curSess = await rawApi('/api/v1/cash-sales-register/current', { token: secAuthInit.token });
    if (curSess.status !== 200 || !curSess.data) {
      let openSess = await rawApi('/api/v1/cash-sales-register/open', {
        method: 'POST',
        token: secAuthInit.token,
        body: { openingFloat: 10000 },
      });
      if (!openSess.ok) {
        const gesAuthInit = await signInAs('gestionnaire');
        openSess = await rawApi('/api/v1/cash-sales-register/open', {
          method: 'POST',
          token: gesAuthInit.token,
          body: { openingFloat: 10000 },
        });
      }
      expect(openSess.ok, `open POS cash register failed: ${openSess.status} ${openSess.text}`).toBe(true);
    }

    const secAuth = await signInAs('secretaire');
    const posArtRes = await rawApi<PosArticle[]>('/api/v2/cash-sales/articles?q=a', { token: secAuth.token });
    expect(posArtRes.ok, `POS articles lookup failed: ${posArtRes.status} ${posArtRes.text}`).toBe(true);
    let posArticles = unwrapList<PosArticle>(posArtRes.data);
    if (posArticles.length === 0) {
      const fallback = await rawApi<PosArticle[]>('/api/v2/cash-sales/articles?q=e', { token: secAuth.token });
      posArticles = unwrapList<PosArticle>(fallback.data);
    }
    expect(posArticles.length).toBeGreaterThan(0);
    const chosen = posArticles.find((a) => (a.availableQuantity ?? 0) >= 15 && (a.cashPrice ?? a.sellingPrice ?? a.unitPrice ?? 0) > 0) ?? posArticles.find((a) => (a.cashPrice ?? a.sellingPrice ?? a.unitPrice ?? 0) > 0) ?? posArticles[0]!;
    articleId = chosen.id;
    unitPrice = Number(chosen.cashPrice ?? chosen.sellingPrice ?? chosen.unitPrice ?? 5000);

    await ensureWarehouseStock(adminAuth.token, 15);
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('renders POS & deliveries UI and executes Cash Sale -> Reservation -> Verify code -> Warehouse FIFO Delivery', async ({
      page,
    }) => {
      const secAuth = await signInAs('secretaire');
      const magAuth = await signInAs('magasinier');
      const base = new BasePage(page);

      for (const route of ['/sales/pos', '/sales/deliveries']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const qty = 2;
      const expectedTotal = unitPrice * qty;
      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const sellRes = await rawApi<PosSaleResponse>('/api/v2/cash-sales', {
        method: 'POST',
        token: secAuth.token,
        body: {
          counterCustomerName: `Client Comptoir ${uniqueTag('C')}`,
          counterCustomerPhone: '90112233',
          lines: [{ articleId, quantity: qty }],
          payments: [{ mode: 'CASH', amount: expectedTotal, externalReference: null }],
        },
      });
      expect(sellRes.ok, `POS cash sale failed: ${sellRes.status} ${sellRes.text}`).toBe(true);
      const sale = unwrapData<PosSaleResponse>(sellRes.data);
      expect(sale.id).toBeGreaterThan(0);
      expect(sale.authenticityCode).toBeTruthy();

      // ACID after sale (before warehouse handover): reserved +qty, available -qty, onHand unchanged
      const afterSell = await invariants.stock.snapshot({ agencyId, articleId });
      expect(afterSell.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
      expect(afterSell.warehouse.reservedQuantity - before.warehouse.reservedQuantity).toBe(qty);
      expect(afterSell.warehouse.availableQuantity - before.warehouse.availableQuantity).toBe(-qty);

      // Verify authenticity code
      const verifyRes = await rawApi(`/api/v2/cash-sales/verify?code=${encodeURIComponent(sale.authenticityCode)}`, {
        token: secAuth.token,
      });
      expect(verifyRes.ok, `POS verify failed: ${verifyRes.status} ${verifyRes.text}`).toBe(true);

      // Warehouse handover: FIFO stock release
      const deliverRes = await rawApi(`/api/v2/cash-sales/${sale.id}/deliver`, {
        method: 'POST',
        token: secAuth.token,
      });
      expect(deliverRes.ok, `POS deliver failed: ${deliverRes.status} ${deliverRes.text}`).toBe(true);

      const afterDeliver = await invariants.stock.snapshot({ agencyId, articleId });
      expect(afterDeliver.warehouse.onHandQuantity - before.warehouse.onHandQuantity).toBe(-qty);
      expect(afterDeliver.warehouse.reservedQuantity).toBe(before.warehouse.reservedQuantity);
      expect(afterDeliver.warehouse.availableQuantity - before.warehouse.availableQuantity).toBe(-qty);
      expect(afterDeliver.warehouse.ledgerCount).toBeGreaterThan(before.warehouse.ledgerCount);
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('supports mixed CASH + FLOOZ payment and cancels pending cash sale cleanly', async () => {
      const secAuth = await signInAs('secretaire');
      const qty = 2;
      const net = unitPrice * qty;
      const cashPart = Math.floor(net / 2);
      const floozPart = net - cashPart;

      const before = await invariants.stock.snapshot({ agencyId, articleId });
      const sellRes = await rawApi<PosSaleResponse>('/api/v2/cash-sales', {
        method: 'POST',
        token: secAuth.token,
        body: {
          counterCustomerName: `Client Mixte ${uniqueTag('M')}`,
          counterCustomerPhone: '90445566',
          lines: [{ articleId, quantity: qty }],
          payments: [
            { mode: 'CASH', amount: cashPart, externalReference: null },
            { mode: 'FLOOZ', amount: floozPart, externalReference: `FLZ-${uniqueTag('REF')}` },
          ],
        },
      });
      expect(sellRes.ok, `mixed POS sale failed: ${sellRes.status} ${sellRes.text}`).toBe(true);
      const sale = unwrapData<PosSaleResponse>(sellRes.data);

      // Cancel pending cash sale before delivery -> reservation must be released
      const cancelRes = await rawApi(`/api/v1/credits/${sale.id}/cancel-cash`, {
        method: 'PATCH',
        token: secAuth.token,
      });
      expect(cancelRes.ok, `cancel-cash failed: ${cancelRes.status} ${cancelRes.text}`).toBe(true);

      const afterCancel = await invariants.stock.snapshot({ agencyId, articleId });
      expect(afterCancel.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
      expect(afterCancel.warehouse.reservedQuantity).toBe(before.warehouse.reservedQuantity);
      expect(afterCancel.warehouse.availableQuantity).toBe(before.warehouse.availableQuantity);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects mobile money without reference, empty cart, and unauthorized discount with ACID assertUnchanged', async () => {
      const secAuth = await signInAs('secretaire');
      const before = await invariants.stock.snapshot({ agencyId, articleId });

      // 1. Empty cart -> 400
      const emptyCart = await rawApi('/api/v2/cash-sales', {
        method: 'POST',
        token: secAuth.token,
        body: { counterCustomerName: 'Vide', lines: [], payments: [] },
      });
      expect(emptyCart.status).toBe(400);

      // 2. FLOOZ without externalReference -> 400
      const missingRef = await rawApi('/api/v2/cash-sales', {
        method: 'POST',
        token: secAuth.token,
        body: {
          counterCustomerName: 'NoRef',
          lines: [{ articleId, quantity: 1 }],
          payments: [{ mode: 'FLOOZ', amount: unitPrice, externalReference: '' }],
        },
      });
      expect(missingRef.status).toBe(400);

      // 3. Unauthorized discount by user without ROLE_CASH_SALE_DISCOUNT -> 401/403/400
      const unauthDiscount = await rawApi('/api/v2/cash-sales', {
        method: 'POST',
        token: secAuth.token,
        body: {
          counterCustomerName: 'UnauthDisc',
          discountAmount: 100,
          discountReason: 'Tentative non autorisée',
          lines: [{ articleId, quantity: 1 }],
          payments: [{ mode: 'CASH', amount: Math.max(1, unitPrice - 100), externalReference: null }],
        },
      });
      expect([400, 401, 403]).toContain(unauthDiscount.status);

      await invariants.stock.assertUnchanged(before);
    });
  });
});
