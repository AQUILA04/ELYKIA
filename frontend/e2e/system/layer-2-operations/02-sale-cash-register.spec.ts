import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { ensureFifoEnabled, rawApi, restockWarehouse, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';
import { PosPage } from '../pages/pos.page';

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
    await ensureFifoEnabled(token);
    const snap = await invariants.stock.snapshot({ agencyId, articleId });
    if (snap.warehouse.availableQuantity < minQty) {
      await restockWarehouse(token, agencyId, articleId, minQty + 10, Math.round(unitPrice * 0.8), 'POS');
    }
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
      browser,
    }) => {
      const secAuth = await signInAs('secretaire');
      const base = new BasePage(page);

      for (const route of ['/sales/pos', '/sales/deliveries']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const qty = 2;
      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const posArt = await rawApi<PosArticle[]>(`/api/v2/cash-sales/articles?q=a`, { token: secAuth.token });
      const posArticles = unwrapList<PosArticle>(posArt.data);
      const posArticle = posArticles.find((a) => a.id === articleId) ?? posArticles[0]!;
      const articleQuery = (posArticle.name ?? String(articleId)).slice(0, 12);
      const sold = await withProfilePage(browser, 'secretaire', (secPage) =>
        new PosPage(secPage).sellWalkIn(articleQuery, qty, `Client Comptoir ${uniqueTag('C')}`),
      );
      expect(sold.reference).toBeTruthy();
      expect(sold.authenticityCode).toMatch(/^ELY-/);

      const listed = await rawApi('/api/v2/cash-sales/deliveries?size=20', { token: secAuth.token });
      expect(listed.ok, `deliveries lookup failed: ${listed.status} ${listed.text}`).toBe(true);
      const sale = unwrapList<{ saleId: number; reference?: string; authenticityCode?: string }>(listed.data)
        .find((row) => row.reference === sold.reference);
      expect(sale?.saleId, `vente ${sold.reference} introuvable`).toBeTruthy();
      expect(sale!.authenticityCode).toBeTruthy();

      // ACID after sale (before warehouse handover): reserved +qty, available -qty, onHand unchanged
      const afterSell = await invariants.stock.snapshot({ agencyId, articleId });
      expect(afterSell.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
      expect(afterSell.warehouse.reservedQuantity - before.warehouse.reservedQuantity).toBe(qty);
      expect(afterSell.warehouse.availableQuantity - before.warehouse.availableQuantity).toBe(-qty);

      // Verify authenticity code
      const verifyRes = await rawApi(`/api/v2/cash-sales/verify?code=${encodeURIComponent(sale!.authenticityCode)}`, {
        token: secAuth.token,
      });
      expect(verifyRes.ok, `POS verify failed: ${verifyRes.status} ${verifyRes.text}`).toBe(true);

      // Warehouse handover: FIFO stock release
      await new PosPage(page).deliver(sale!.reference);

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
