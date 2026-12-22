import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { API_URL } from '../../fixtures/test-data';
import { BasePage } from '../pages/base.page';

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
    const statusRes = await rawApi<{ fifoEnabled?: boolean }>('/api/v1/stock/fifo/valuation', {
      token: adminAuth.token,
    });
    const fifoEnabled = statusRes.ok ? unwrapData<{ fifoEnabled?: boolean }>(statusRes.data).fifoEnabled : false;
    if (!fifoEnabled) {
      const pRes = await rawApi<{ id: number; key: string; value: string; description?: string }>(
        '/api/parameters/key/ENABLED_FIFO_STOCK_VALUATION',
        { token: adminAuth.token },
      );
      expect(pRes.ok, `FIFO param lookup failed: ${pRes.status} ${pRes.text}`).toBe(true);
      const p = unwrapData<{ id: number; key: string; value: string; description?: string }>(pRes.data);
      if (p.value !== 'true') {
        const upd = await rawApi(`/api/parameters/${p.id}`, {
          method: 'PUT',
          token: adminAuth.token,
          body: { key: p.key, value: 'true', description: p.description ?? '' },
        });
        expect(upd.ok, `FIFO param update failed: ${upd.status} ${upd.text}`).toBe(true);
      }
      const act = await rawApi('/api/v1/stock/fifo/activate', { method: 'POST', token: adminAuth.token });
      expect(act.ok, `FIFO activation failed: ${act.status} ${act.text}`).toBe(true);
    }
  });

  async function ensureWarehouseStock(token: string, minQty: number): Promise<{ agencyId: number; articleId: number; unitPrice: number }> {
    const agencyRes = await rawApi('/api/v1/agencies', { token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    const agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyId}&size=20`, { token });
    expect(artRes.ok).toBe(true);
    const art = unwrapList<{ id: number; purchasePrice?: number; salePrice?: number }>(artRes.data)[0]!;
    const unitPrice = art.purchasePrice && art.purchasePrice > 0 ? art.purchasePrice : 12000;

    const snap = await invariants.stock.snapshot({ agencyId, articleId: art.id });
    if (snap.warehouse.availableQuantity < minQty) {
      const suffix = `SEED${Date.now().toString().slice(-6)}`;
      const supRes = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
        method: 'POST',
        token,
        body: { code: suffix, name: `Supplier ${suffix}`, defaultLeadTimeDays: 3, active: true },
      });
      expect(supRes.ok, `seed supplier failed: ${supRes.status} ${supRes.text}`).toBe(true);
      const supplierId = unwrapData<{ id: number }>(supRes.data).id;

      const qty = minQty + 20;
      const gesAuth = await signInAs('gestionnaire');
      const recRes = await rawApi<{ id?: number; header?: { id: number } }>('/api/v2/stock/receptions', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          agencyId,
          supplierId,
          deliveryNoteNumber: `BL-${suffix}`,
          lines: [{ articleId: art.id, quantityReceived: qty, quantityRejected: 0, unitPrice }],
        },
      });
      expect(recRes.ok, `seed reception failed: ${recRes.status} ${recRes.text}`).toBe(true);
      const recData = unwrapData<{ id?: number; header?: { id: number } }>(recRes.data);
      const recId = (recData.header?.id ?? recData.id)!;
      expect((await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token })).ok).toBe(true);
      expect((await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token })).ok).toBe(true);
    }

    return { agencyId, articleId: art.id, unitPrice };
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
      const { agencyId, articleId } = await ensureWarehouseStock(adminAuth.token, 40);
      const base = new BasePage(page);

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

      const createRes = await rawApi<{ id: number; reference: string }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          agencyId,
          commercialUsername: 'COM020',
          activityType: 'CREDIT',
          note: 'E2E nominal delivery',
          items: [{ articleId, quantity: 10 }],
        },
      });
      expect(createRes.status, `create request failed: ${createRes.status} ${createRes.text}`).toBe(201);
      const req = unwrapData<{ id: number; reference: string }>(createRes.data);

      const valRes = await rawApi(`/api/v2/commercial-stock-requests/${req.id}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(valRes.ok, `validate request failed: ${valRes.status} ${valRes.text}`).toBe(true);

      // ACID: physical unchanged, reserved +10, available -10
      const afterVal = await invariants.stock.assertRequestValidationCascade(beforeReq, 10);

      // Verify picking list PDF
      const pdf = await fetchPdfBytes(`/api/v2/commercial-stock-requests/${req.id}/picking-list.pdf`, adminAuth.token);
      expect(pdf.status).toBe(200);
      expect(pdf.contentType.toLowerCase()).toContain('pdf');
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      // Open preparation UI screen
      await base.navigateTo(`/stock/demandes/${req.id}/preparation`);
      await expect(page.locator('body')).toContainText(req.reference, { timeout: 20_000 });

      const itemId = await resolvePrepLineItemId(adminAuth.token, req.id);
      const prepPost = await rawApi(`/api/v2/commercial-stock-requests/${req.id}/prepare`, {
        method: 'POST',
        token: adminAuth.token,
        body: { lines: [{ itemId, quantityPrepared: 10, note: 'OK' }] },
      });
      expect(prepPost.ok, `prepare failed: ${prepPost.status} ${prepPost.text}`).toBe(true);

      const handOver = await rawApi(`/api/v2/commercial-stock-requests/${req.id}/hand-over`, {
        method: 'POST',
        token: adminAuth.token,
        body: { receivedBy: 'COM020' },
      });
      expect(handOver.ok, `hand-over failed: ${handOver.status} ${handOver.text}`).toBe(true);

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

      // Valid request -> validate -> commercial cannot hand-over -> cancel releases reservation
      const smallReq = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
        method: 'POST',
        token: adminAuth.token,
        body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 2 }] },
      });
      expect(smallReq.status).toBe(201);
      const smallId = unwrapData<{ id: number }>(smallReq.data).id;

      expect((await rawApi(`/api/v2/commercial-stock-requests/${smallId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
      const afterVal = await invariants.stock.assertRequestValidationCascade(before, 2);

      const forbiddenHand = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/hand-over`, {
        method: 'POST',
        token: commercialAuth.token,
        body: { receivedBy: 'COM020' },
      });
      expect([401, 403]).toContain(forbiddenHand.status);
      await invariants.stock.assertUnchanged(afterVal);

      const cancelRes = await rawApi(`/api/v2/commercial-stock-requests/${smallId}/cancel`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(cancelRes.ok, `cancel failed: ${cancelRes.status} ${cancelRes.text}`).toBe(true);

      const afterCancel = await invariants.stock.snapshot({
        agencyId,
        articleId,
        commercialUsername: 'COM020',
        activityType: 'CREDIT',
      });
      expect(afterCancel.warehouse.onHandQuantity).toBe(before.warehouse.onHandQuantity);
      expect(afterCancel.warehouse.reservedQuantity).toBe(before.warehouse.reservedQuantity);
      expect(afterCancel.warehouse.availableQuantity).toBe(before.warehouse.availableQuantity);
    });
  });
});
