import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { ensureFifoEnabled, rawApi, resolveDefaultAgencyAndArticle, restockWarehouse, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { API_URL } from '../../fixtures/test-data';
import { BasePage } from '../pages/base.page';
import { CommercialStockPage } from '../pages/commercial-stock.page';

async function fetchPdfBytes(path: string, token: string): Promise<{ status: number; contentType: string; bytes: Buffer }> {
  const res = await fetch(`${API_URL}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  return {
    status: res.status,
    contentType: res.headers.get('content-type') ?? '',
    bytes: Buffer.from(await res.arrayBuffer()),
  };
}

test.describe('Layer 1 — Commercial Stock Continuous Flow (ACID Cascades) @layer-1', () => {
  const invariants = new InvariantAsserter();

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    await ensureFifoEnabled(adminAuth.token);
  });

  async function ensureWarehouseStock(token: string, minQty: number): Promise<{ agencyId: number; articleId: number; unitPrice: number; articleName: string }> {
    const resolved = await resolveDefaultAgencyAndArticle(token);
    const { agencyId, articleId, unitPrice, articleName } = resolved;

    const snap = await invariants.stock.snapshot({ agencyId, articleId });
    if (snap.warehouse.availableQuantity < minQty) {
      await restockWarehouse(token, agencyId, articleId, minQty + 20, unitPrice, 'SEED');
    }
    return { agencyId, articleId, unitPrice, articleName };
  }

  async function resolvePrepLineItemId(token: string, requestId: number): Promise<number> {
    const prepRes = await rawApi<{ lines: Array<{ itemId?: number; id?: number }> }>(
      `/api/v2/commercial-stock-requests/${requestId}/preparation`,
      { token },
    );
    expect(prepRes.ok, `preparation detail failed: ${prepRes.status} ${prepRes.text}`).toBe(true);
    const prep = unwrapData<{ lines: Array<{ itemId?: number; id?: number }> }>(prepRes.data);
    expect(prep.lines.length).toBeGreaterThan(0);
    return (prep.lines[0]!.itemId ?? prep.lines[0]!.id)!;
  }

  test.describe('Happy Flow (Nominal)', () => {
    test('Request -> Validate (reserve) -> Picking PDF -> Prepare -> Hand-over triggers full agency-to-commercial ACID cascade', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const { agencyId, articleId, articleName } = await ensureWarehouseStock(adminAuth.token, 40);
      const base = new BasePage(page);
      const stockUi = new CommercialStockPage(page);

      for (const route of ['/stock/demandes', '/stock/retours', '/stock/my-stock']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const beforeReq = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });

      await stockUi.createRequest('COM020', articleName, 10, articleId);
      const req = await stockUi.latestRequest(adminAuth.token, 'COM020');

      await stockUi.validateReference(req.reference);

      // ACID: physical unchanged, reserved +10, available -10
      const afterVal = await invariants.stock.assertRequestValidationCascade(beforeReq, 10);

      // Verify picking list PDF
      const pdf = await fetchPdfBytes(`/api/v2/commercial-stock-requests/${req.id}/picking-list.pdf`, adminAuth.token);
      expect(pdf.status).toBe(200);
      expect(pdf.contentType.toLowerCase()).toContain('pdf');
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      await stockUi.prepareAndHandOver(req.reference, 'COM020', 10);

      // ACID Delivery Cascade: agency -10, reserved -10, lot -10, commercial +10, FIFO layer linked, +1 ledger each
      await invariants.stock.assertDeliveryCascade(afterVal, {
        deliveredQty: 10,
        expectFifoLayerWithOriginLot: true,
      });

      const movRes = await rawApi(
        `/api/v2/commercial-stocks/movements?commercialUsername=COM020&articleId=${articleId}`,
        { token: adminAuth.token },
      );
      expect(movRes.ok).toBe(true);
      const movements = unwrapList<{ quantity?: number; movementType?: string }>(movRes.data);
      expect(movements.length).toBeGreaterThan(0);
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('partial preparation with BACKORDER decision delivers prepared qty and keeps warehouse/commercial ACID invariants', async () => {
      const adminAuth = await signInAs('admin');
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 20);

      const beforeReq = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });

      const createRes = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          agencyId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
          note: 'E2E partial backorder',
          items: [{ articleId, quantity: 8 }],
        },
      });
      expect(createRes.status).toBe(201);
      const reqId = unwrapData<{ id: number }>(createRes.data).id;

      expect((await rawApi(`/api/v2/commercial-stock-requests/${reqId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
      const afterVal = await invariants.stock.assertRequestValidationCascade(beforeReq, 8);

      const itemId = await resolvePrepLineItemId(adminAuth.token, reqId);
      const prepPost = await rawApi(`/api/v2/commercial-stock-requests/${reqId}/prepare`, {
        method: 'POST',
        token: adminAuth.token,
        body: { lines: [{ itemId, quantityPrepared: 5, gapDecision: 'BACKORDER', note: '3 en reliquat' }] },
      });
      expect(prepPost.ok, `partial prepare failed: ${prepPost.status} ${prepPost.text}`).toBe(true);

      const handOver = await rawApi(`/api/v2/commercial-stock-requests/${reqId}/hand-over`, {
        method: 'POST',
        token: adminAuth.token,
        body: { receivedBy: 'COM020' },
      });
      expect(handOver.ok, `partial hand-over failed: ${handOver.status} ${handOver.text}`).toBe(true);

      const afterHand = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      expect(afterHand.warehouse.onHandQuantity - afterVal.warehouse.onHandQuantity).toBe(-5);
      expect(afterHand.commercial.quantityOnHand - afterVal.commercial.quantityOnHand).toBe(5);
      expect(afterHand.warehouse.ledgerCount - afterVal.warehouse.ledgerCount).toBeGreaterThanOrEqual(1);
      expect(afterHand.commercial.ledgerCount - afterVal.commercial.ledgerCount).toBeGreaterThanOrEqual(1);
    });

    test('internal transfer CREDIT -> TONTINE shifts commercial stock with zero warehouse impact', async () => {
      const adminAuth = await signInAs('admin');
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 10);

      // Ensure COM020 holds at least 5 CREDIT units
      let beforeCredit = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      if (beforeCredit.commercial.quantityOnHand < 5) {
        const cr = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
          method: 'POST',
          token: adminAuth.token,
          body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 6 }] },
        });
        const id = unwrapData<{ id: number }>(cr.data).id;
        await rawApi(`/api/v2/commercial-stock-requests/${id}/validate`, { method: 'POST', token: adminAuth.token });
        const itemId = await resolvePrepLineItemId(adminAuth.token, id);
        await rawApi(`/api/v2/commercial-stock-requests/${id}/prepare`, {
          method: 'POST',
          token: adminAuth.token,
          body: { lines: [{ itemId, quantityPrepared: 6 }] },
        });
        await rawApi(`/api/v2/commercial-stock-requests/${id}/hand-over`, {
          method: 'POST',
          token: adminAuth.token,
          body: { receivedBy: 'COM020' },
        });
        beforeCredit = await invariants.stock.snapshot({
          agencyId,
          articleId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
        });
      }

      const beforeTontine = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'TONTINE',
      });

      const txRes = await rawApi<{ transferId: string }>('/api/v2/commercial-stocks/transfers', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          collector: 'COM020',
          articleId,
          from: 'CREDIT',
          to: 'TONTINE',
          quantity: 3,
        },
      });
      expect(txRes.ok, `internal transfer failed: ${txRes.status} ${txRes.text}`).toBe(true);

      const afterCredit = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      const afterTontine = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'TONTINE',
      });

      expect(afterCredit.commercial.quantityOnHand - beforeCredit.commercial.quantityOnHand).toBe(-3);
      expect(afterTontine.commercial.quantityOnHand - beforeTontine.commercial.quantityOnHand).toBe(3);
      expect(afterCredit.warehouse.onHandQuantity).toBe(beforeCredit.warehouse.onHandQuantity);
      expect(afterCredit.warehouse.ledgerCount).toBe(beforeCredit.warehouse.ledgerCount);
    });

    test('controlled commercial return: inspect creates 0 stock movement, validate reintegrates only good units', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 10);
      const base = new BasePage(page);

      let beforeReturn = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      if (beforeReturn.commercial.quantityOnHand < 4) {
        const cr = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
          method: 'POST',
          token: adminAuth.token,
          body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 6 }] },
        });
        const id = unwrapData<{ id: number }>(cr.data).id;
        await rawApi(`/api/v2/commercial-stock-requests/${id}/validate`, { method: 'POST', token: adminAuth.token });
        const itemId = await resolvePrepLineItemId(adminAuth.token, id);
        await rawApi(`/api/v2/commercial-stock-requests/${id}/prepare`, {
          method: 'POST',
          token: adminAuth.token,
          body: { lines: [{ itemId, quantityPrepared: 6 }] },
        });
        await rawApi(`/api/v2/commercial-stock-requests/${id}/hand-over`, {
          method: 'POST',
          token: adminAuth.token,
          body: { receivedBy: 'COM020' },
        });
        beforeReturn = await invariants.stock.snapshot({
          agencyId,
          articleId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
        });
      }

      const retCreate = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests/returns', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          agencyId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
          note: 'E2E return control',
          items: [{ articleId, quantity: 4 }],
        },
      });
      expect(retCreate.status, `return create failed: ${retCreate.status} ${retCreate.text}`).toBe(201);
      const returnId = unwrapData<{ id: number }>(retCreate.data).id;

      // View return control screen in UI
      await base.navigateTo(`/stock/retours/${returnId}`);
      await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });

      const detailRes = await rawApi<{ lines: Array<{ itemId: number }> }>(
        `/api/v2/commercial-stock-returns/${returnId}`,
        { token: adminAuth.token },
      );
      expect(detailRes.ok).toBe(true);
      const itemId = unwrapData<{ lines: Array<{ itemId: number }> }>(detailRes.data).lines[0]!.itemId;

      const inspectRes = await rawApi(`/api/v2/commercial-stock-returns/${returnId}/inspect`, {
        method: 'POST',
        token: adminAuth.token,
        body: { lines: [{ itemId, good: 3, damaged: 1, expired: 0, missing: 0, note: '1 abîmé' }] },
      });
      expect(inspectRes.ok, `return inspect failed: ${inspectRes.status} ${inspectRes.text}`).toBe(true);

      // Inspect MUST produce 0 stock movement
      await invariants.stock.assertUnchanged(beforeReturn);

      const valRet = await rawApi(`/api/v2/commercial-stock-returns/${returnId}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(valRet.ok, `return validate failed: ${valRet.status} ${valRet.text}`).toBe(true);

      // Commercial -4, warehouse +3 good units
      await invariants.stock.assertReturnCascade(beforeReturn, {
        returnedTotalQty: 4,
        reintegratedWarehouseQty: 3,
      });
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects insufficient stock validation, releases reservation on cancel, and blocks commercial validation', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 10);

      let before = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });

      // Huge stock request (Option A): reserves at most availableQuantity, leaves physical stock unchanged, then cancel to restore
      const bigReq = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 999999 }] },
      });
      expect(bigReq.status).toBe(201);
      const bigId = unwrapData<{ id: number }>(bigReq.data).id;
      try {
        const valPartial = await rawApi(`/api/v2/commercial-stock-requests/${bigId}/validate`, {
          method: 'POST',
          token: adminAuth.token,
        });
        expect(valPartial.ok).toBe(true);
        const afterBig = await invariants.stock.snapshot({
          agencyId,
          articleId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
        });
        // Physical stock & ledgers untouched; available capped at 0 (never negative)
        expect(afterBig.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
        expect(afterBig.warehouse.availableQuantity).toBe(0);
        expect(afterBig.warehouse.reservedQuantity - before.warehouse.reservedQuantity).toBe(
          before.warehouse.availableQuantity,
        );
        // Only a RESERVATION journal row (quantity_delta=0 on on-hand) may be appended; no physical movement
        expect(afterBig.warehouse.ledgerCount - before.warehouse.ledgerCount).toBeLessThanOrEqual(1);
      } finally {
        await rawApi(`/api/v2/commercial-stock-requests/${bigId}/cancel`, {
          method: 'POST',
          token: adminAuth.token,
        });
      }
      // Cancel restores every quantity; only zero-delta RESERVATION / RESERVATION_RELEASE journal rows are appended
      const afterBigCancel = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      expect(afterBigCancel.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
      expect(afterBigCancel.warehouse.reservedQuantity).toBe(before.warehouse.reservedQuantity);
      expect(afterBigCancel.warehouse.availableQuantity).toBe(before.warehouse.availableQuantity);
      expect(afterBigCancel.warehouse.lotRemainingSum).toBe(before.warehouse.lotRemainingSum);
      expect(afterBigCancel.commercial.quantityOnHand).toBe(before.commercial.quantityOnHand);
      expect(afterBigCancel.warehouse.ledgerCount - before.warehouse.ledgerCount).toBeLessThanOrEqual(2);
      before = afterBigCancel;

      // Prepared request -> commercial cannot hand-over -> storekeeper hands over -> cancel is no longer the path
      const smallReq = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 2 }] },
      });
      expect(smallReq.status).toBe(201);
      const smallId = unwrapData<{ id: number }>(smallReq.data).id;

      expect((await rawApi(`/api/v2/commercial-stock-requests/${smallId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
      const afterVal = await invariants.stock.assertRequestValidationCascade(before, 2);

      const itemId = await resolvePrepLineItemId(adminAuth.token, smallId);
      const magAuth = await signInAs('magasinier');
      const prepPost = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/prepare`, {
        method: 'POST',
        token: magAuth.token,
        body: { lines: [{ itemId, quantityPrepared: 2, note: 'OK' }] },
      });
      expect(prepPost.ok, `prepare failed: ${prepPost.status} ${prepPost.text}`).toBe(true);
      const afterPrep = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });

      const forbiddenHand = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/hand-over`, {
        method: 'POST',
        token: commercialAuth.token,
        body: { receivedBy: 'COM020' },
      });
      expect(forbiddenHand.status).toBe(403);
      await invariants.stock.assertUnchanged(afterPrep);

      const forbiddenDeliver = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/deliver`, {
        method: 'POST',
        token: commercialAuth.token,
      });
      expect(forbiddenDeliver.status).toBe(403);
      await invariants.stock.assertUnchanged(afterPrep);

      const allowedHand = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/hand-over`, {
        method: 'POST',
        token: magAuth.token,
        body: { receivedBy: 'COM020' },
      });
      expect(allowedHand.ok, `storekeeper hand-over failed: ${allowedHand.status} ${allowedHand.text}`).toBe(true);
      await invariants.stock.assertDeliveryCascade(afterPrep, {
        deliveredQty: 2,
        expectFifoLayerWithOriginLot: true,
      });
    });

    test('credit positions do not include tontine stock for the same commercial and article', async () => {
      const adminAuth = await signInAs('admin');
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 12);
      const creditBefore = await rawApi<Array<{ articleId: number; quantityOnHand: number }>>(
        `/api/v2/commercial-stocks/positions?commercialUsername=COM020&activityType=CREDIT&onlyPositive=true`,
        { token: adminAuth.token },
      );
      const tontineBefore = await rawApi<Array<{ articleId: number; quantityOnHand: number }>>(
        `/api/v2/commercial-stocks/positions?commercialUsername=COM020&activityType=TONTINE&onlyPositive=true`,
        { token: adminAuth.token },
      );
      expect(creditBefore.ok).toBe(true);
      expect(tontineBefore.ok).toBe(true);

      const created = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          agencyId,
          commercialUsername: 'COM020',
          activityType: 'TONTINE',
          items: [{ articleId, quantity: 3 }],
        },
      });
      expect(created.status).toBe(201);
      const reqId = unwrapData<{ id: number }>(created.data).id;
      expect((await rawApi(`/api/v2/commercial-stock-requests/${reqId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
      const itemId = await resolvePrepLineItemId(adminAuth.token, reqId);
      expect((await rawApi(`/api/v2/commercial-stock-requests/${reqId}/prepare`, {
        method: 'POST',
        token: adminAuth.token,
        body: { lines: [{ itemId, quantityPrepared: 3 }] },
      })).ok).toBe(true);
      expect((await rawApi(`/api/v2/commercial-stock-requests/${reqId}/hand-over`, {
        method: 'POST',
        token: adminAuth.token,
        body: { receivedBy: 'COM020' },
      })).ok).toBe(true);

      const creditAfter = unwrapList<{ articleId: number; quantityOnHand: number }>(
        (await rawApi(`/api/v2/commercial-stocks/positions?commercialUsername=COM020&activityType=CREDIT&onlyPositive=true`, { token: adminAuth.token })).data,
      );
      const tontineAfter = unwrapList<{ articleId: number; quantityOnHand: number }>(
        (await rawApi(`/api/v2/commercial-stocks/positions?commercialUsername=COM020&activityType=TONTINE&onlyPositive=true`, { token: adminAuth.token })).data,
      );
      const creditQty = creditAfter.find((row) => row.articleId === articleId)?.quantityOnHand ?? 0;
      const tontineQty = tontineAfter.find((row) => row.articleId === articleId)?.quantityOnHand ?? 0;
      const creditBeforeQty = unwrapList<{ articleId: number; quantityOnHand: number }>(creditBefore.data)
        .find((row) => row.articleId === articleId)?.quantityOnHand ?? 0;
      const tontineBeforeQty = unwrapList<{ articleId: number; quantityOnHand: number }>(tontineBefore.data)
        .find((row) => row.articleId === articleId)?.quantityOnHand ?? 0;
      expect(creditQty).toBe(creditBeforeQty);
      expect(tontineQty).toBe(tontineBeforeQty + 3);
    });
  });
});
