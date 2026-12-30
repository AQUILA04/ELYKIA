import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, uniqueAlphaName, uniqueTogoPhone, unwrapData, unwrapList } from '../helpers/api-helper';
import { API_URL } from '../../fixtures/test-data';
import { BasePage } from '../pages/base.page';
import { TransferPage } from '../pages/transfer.page';
import { resolveDefaultAgencyAndArticle } from '../helpers/api-helper';

async function fetchBinary(path: string, token: string): Promise<{ status: number; contentType: string; bytes: Buffer }> {
  const res = await fetch(`${API_URL}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  return {
    status: res.status,
    contentType: res.headers.get('content-type') ?? '',
    bytes: Buffer.from(await res.arrayBuffer()),
  };
}

test.describe('Layer 1 — Inter-Agency Transfers, Stock Counts & Period Close @layer-1', () => {
  const invariants = new InvariantAsserter();
  let agencyAId = 0;
  let agencyBId = 0;
  let articleId = 0;
  let unitPrice = 12000;

  async function ensureStockOnAgency(token: string, agencyId: number, targetArtId: number, minQty: number) {
    const snap = await invariants.stock.snapshot({ agencyId, articleId: targetArtId });
    if (snap.warehouse.availableQuantity >= minQty) return;
    const suffix = `TRF${Date.now().toString().slice(-6)}`;
    const sup = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
      method: 'POST',
      token,
      body: { code: suffix, name: `Supplier ${suffix}`, defaultLeadTimeDays: 2, active: true },
    });
    expect(sup.ok).toBe(true);
    const supplierId = unwrapData<{ id: number }>(sup.data).id;
    const qty = minQty + 15;
    const gesAuth = await signInAs('gestionnaire');
    const rec = await rawApi<{ id?: number; header?: { id: number } }>('/api/v2/stock/receptions', {
      method: 'POST',
      token: gesAuth.token,
      body: {
        agencyId,
        supplierId,
        deliveryNoteNumber: `BL-${suffix}`,
        lines: [{ articleId: targetArtId, quantityReceived: qty, quantityRejected: 0, unitPrice }],
      },
    });
    expect(rec.ok).toBe(true);
    const recData = unwrapData<{ id?: number; header?: { id: number } }>(rec.data);
    const recId = (recData.header?.id ?? recData.id)!;
    // La réception peut viser la seconde agence : elle doit être l'agence de travail (L4-02).
    const headers = { 'X-Agency-Id': String(agencyId) };
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token, headers })).ok).toBe(true);
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token, headers })).ok).toBe(true);
  }

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    agencyAId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    // Resolve articleId cleanly even if a secondary agency already exists on retry
    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyAId}&size=20`, { token: adminAuth.token });
    if (artRes.ok) {
      const art = unwrapList<{ id: number; purchasePrice?: number }>(artRes.data)[0]!;
      articleId = art.id;
      unitPrice = art.purchasePrice && art.purchasePrice > 0 ? art.purchasePrice : 12000;
    } else {
      const posRes = await rawApi(`/api/v2/stock/positions?agencyId=${agencyAId}&size=10`, { token: adminAuth.token });
      expect(posRes.ok, `stock positions fallback failed: ${posRes.status} ${posRes.text}`).toBe(true);
      const pos = unwrapList<{ articleId: number }>(posRes.data)[0]!;
      articleId = pos.articleId;
    }

    const existingB = agencies.find((a) => a.id !== agencyAId);
    if (existingB) {
      agencyBId = existingB.id;
    } else {
      const code = `B${Date.now().toString().slice(-5)}`;
      const createB = await rawApi<{ id: number }>('/api/v1/agencies', {
        method: 'POST',
        token: adminAuth.token,
        body: { name: `Agence E2E ${uniqueAlphaName('B')}`, code, phone: uniqueTogoPhone(61) },
      });
      expect(createB.ok, `agencyB create failed: ${createB.status} ${createB.text}`).toBe(true);
      agencyBId = unwrapData<{ id: number }>(createB.data).id;
    }

    await ensureStockOnAgency(adminAuth.token, agencyAId, articleId, 25);
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('renders Stock control UI pages and executes inter-agency transfer with strict ACID conservation and PDF', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const base = new BasePage(page);

      for (const route of ['/stock/transfers', '/stock/inventaires', '/stock/clotures']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const agenciesRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
      const agencies = unwrapList<{ id: number; name?: string }>(agenciesRes.data);
      const sourceName = agencies.find((a) => a.id === agencyAId)?.name ?? 'DEFAULT';
      const targetName = agencies.find((a) => a.id === agencyBId)?.name ?? '';
      const article = await resolveDefaultAgencyAndArticle(adminAuth.token);
      await ensureStockOnAgency(adminAuth.token, agencyAId, article.articleId, 25);
      const beforeA = await invariants.stock.snapshot({ agencyId: agencyAId, articleId: article.articleId });
      const beforeB = await invariants.stock.snapshot({ agencyId: agencyBId, articleId: article.articleId });
      const note = `E2E conservation ${Date.now().toString().slice(-5)}`;
      const transferUi = new TransferPage(page);
      const reference = await transferUi.create(sourceName, targetName, article.articleName, 6, note);
      await transferUi.advance(reference, 'Valider');
      await transferUi.advance(reference, 'Expédier');
      await transferUi.receive(reference);

      const listed = await rawApi(`/api/v2/warehouse-stocks/transfers?size=50`, { token: adminAuth.token });
      const transferId = unwrapList<{ id: number; reference?: string }>(listed.data).find((row) => row.reference === reference)?.id;
      expect(transferId, `transfert ${reference} introuvable`).toBeTruthy();

      const afterA = await invariants.stock.snapshot({ agencyId: agencyAId, articleId: article.articleId });
      const afterB = await invariants.stock.snapshot({ agencyId: agencyBId, articleId: article.articleId });

      expect(afterA.warehouse.onHandQuantity - beforeA.warehouse.onHandQuantity).toBe(-6);
      expect(afterB.warehouse.onHandQuantity - beforeB.warehouse.onHandQuantity).toBe(6);
      expect(afterA.warehouse.inTransitQuantity).toBe(beforeA.warehouse.inTransitQuantity);
      expect(afterA.warehouse.ledgerCount - beforeA.warehouse.ledgerCount).toBeGreaterThanOrEqual(1);
      expect(afterB.warehouse.ledgerCount - beforeB.warehouse.ledgerCount).toBeGreaterThanOrEqual(1);

      const pdf = await fetchBinary(`/api/v2/warehouse-stocks/transfers/${transferId}/pdf`, adminAuth.token);
      await transferUi.downloadPdf(reference);
      expect(pdf.status).toBe(200);
      expect(pdf.contentType.toLowerCase()).toContain('pdf');
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('inter-agency transfer with arrival discrepancy debits shipped qty and credits counted qty', async () => {
      const adminAuth = await signInAs('admin');
      await ensureStockOnAgency(adminAuth.token, agencyAId, articleId, 10);

      const beforeA = await invariants.stock.snapshot({ agencyId: agencyAId, articleId });
      const beforeB = await invariants.stock.snapshot({ agencyId: agencyBId, articleId });

      const createRes = await rawApi<{ id: number; items?: Array<{ id: number }> }>('/api/v2/warehouse-stocks/transfers', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          sourceAgencyId: agencyAId,
          targetAgencyId: agencyBId,
          note: 'E2E discrepancy transfer',
          items: [{ articleId, quantity: 4 }],
        },
      });
      expect(createRes.status).toBe(201);
      const created = unwrapData<{ id: number; items?: Array<{ id: number }> }>(createRes.data);
      const transferId = created.id;

      const detailRes = await rawApi<{ items: Array<{ id: number; articleId: number }> }>(
        `/api/v2/warehouse-stocks/transfers/${transferId}`,
        { token: adminAuth.token },
      );
      expect(detailRes.ok).toBe(true);
      const itemId = unwrapData<{ items: Array<{ id: number }> }>(detailRes.data).items[0]!.id;

      expect((await rawApi(`/api/v2/warehouse-stocks/transfers/${transferId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
      expect((await rawApi(`/api/v2/warehouse-stocks/transfers/${transferId}/ship`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);

      const recRes = await rawApi(`/api/v2/warehouse-stocks/transfers/${transferId}/receive`, {
        method: 'POST',
        token: adminAuth.token,
        body: { lines: [{ itemId, quantityReceived: 3, reason: '1 colis manquant' }] },
      });
      expect(recRes.ok, `discrepancy receive failed: ${recRes.status} ${recRes.text}`).toBe(true);

      const afterA = await invariants.stock.snapshot({ agencyId: agencyAId, articleId });
      const afterB = await invariants.stock.snapshot({ agencyId: agencyBId, articleId });
      expect(afterA.warehouse.onHandQuantity - beforeA.warehouse.onHandQuantity).toBe(-4);
      // Business rule: destination receives the full shipped qty; the missing unit is held in a dispute reservation
      expect(afterB.warehouse.onHandQuantity - beforeB.warehouse.onHandQuantity).toBe(4);
      expect(afterB.warehouse.reservedQuantity - beforeB.warehouse.reservedQuantity).toBe(1);
      expect(afterB.warehouse.availableQuantity - beforeB.warehouse.availableQuantity).toBe(3);
      const finalTransfer = await rawApi<{ status: string }>(`/api/v2/warehouse-stocks/transfers/${transferId}`, { token: adminAuth.token });
      expect(unwrapData<{ status: string }>(finalTransfer.data).status).toBe('RECEIVED_WITH_DISCREPANCY');
    });

    test('SPOT StockCount with freeze=true blocks movements (ACID), approves count, and exports PDF/XLSX', async () => {
      const adminAuth = await signInAs('admin');
      await ensureStockOnAgency(adminAuth.token, agencyBId, articleId, 5);
      // Comme à l'écran, on travaille dans l'agence comptée. Avec une autre agence de travail, le stock
      // théorique relevé au comptage est celui de cette autre agence (faux écart).
      const inCountedAgency = { 'X-Agency-Id': String(agencyBId) };

      const beforeFreeze = await invariants.stock.snapshot({ agencyId: agencyBId, articleId });

      const countCreate = await rawApi<{ id: number }>('/api/v2/stock/counts', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          agencyId: agencyBId,
          type: 'SPOT',
          blind: false,
          recount: false,
          freeze: true,
          articleIds: [articleId],
          notes: 'E2E frozen spot count',
        },
      });
      expect(countCreate.status, `count create failed: ${countCreate.status} ${countCreate.text}`).toBe(201);
      const countId = unwrapData<{ id: number }>(countCreate.data).id;

      const startRes = await rawApi(`/api/v2/stock/counts/${countId}/start`, {
        method: 'POST',
        token: adminAuth.token,
        headers: inCountedAgency,
      });
      expect(startRes.ok, `count start failed: ${startRes.status} ${startRes.text}`).toBe(true);

      // Freeze guard: attempting outbound transfer from agencyB on frozen article MUST fail with 0 delta
      const frozenTransfer = await rawApi<{ id: number }>('/api/v2/warehouse-stocks/transfers', {
        method: 'POST',
        token: adminAuth.token,
        body: { sourceAgencyId: agencyBId, targetAgencyId: agencyAId, items: [{ articleId, quantity: 1 }] },
      });
      if (frozenTransfer.ok) {
        const tId = unwrapData<{ id: number }>(frozenTransfer.data).id;
        await rawApi(`/api/v2/warehouse-stocks/transfers/${tId}/validate`, { method: 'POST', token: adminAuth.token, headers: inCountedAgency });
        const beforeShip = await invariants.stock.snapshot({ agencyId: agencyBId, articleId });
        const shipFrozen = await rawApi(`/api/v2/warehouse-stocks/transfers/${tId}/ship`, {
          method: 'POST',
          token: adminAuth.token,
          headers: inCountedAgency,
        });
        expect(shipFrozen.status).toBeGreaterThanOrEqual(400);
        await invariants.stock.assertUnchanged(beforeShip);
        await rawApi(`/api/v2/warehouse-stocks/transfers/${tId}/cancel`, { method: 'POST', token: adminAuth.token, headers: inCountedAgency });
      }

      // Count physical lines matching exact onHand
      const linesRes = await rawApi(`/api/v2/stock/counts/${countId}/lines?size=50`, { token: adminAuth.token });
      expect(linesRes.ok).toBe(true);
      const lines = unwrapList<{ id: number; articleId: number }>(linesRes.data);
      expect(lines.length).toBeGreaterThan(0);

      for (const line of lines) {
        const qty = line.articleId === articleId ? beforeFreeze.warehouse.onHandQuantity : 0;
        const recLine = await rawApi(`/api/v2/stock/counts/${countId}/lines/${line.id}/count`, {
          method: 'PUT',
          token: adminAuth.token,
          headers: inCountedAgency,
          body: { round: 1, quantity: qty, note: 'E2E count OK' },
        });
        expect(recLine.ok, `record count failed: ${recLine.status} ${recLine.text}`).toBe(true);
      }

      expect((await rawApi(`/api/v2/stock/counts/${countId}/finish-counting`, { method: 'POST', token: adminAuth.token, headers: inCountedAgency })).ok).toBe(true);
      const gesAuth = await signInAs('gestionnaire');
      const submitRes = await rawApi(`/api/v2/stock/counts/${countId}/submit`, { method: 'POST', token: gesAuth.token, headers: inCountedAgency });
      expect(submitRes.ok, `count submit failed: ${submitRes.status} ${submitRes.text}`).toBe(true);
      // SoD: the submitter cannot approve their own count
      const selfApprove = await rawApi(`/api/v2/stock/counts/${countId}/approve`, { method: 'POST', token: gesAuth.token, headers: inCountedAgency });
      expect(selfApprove.status).toBe(400);
      const approveRes = await rawApi(`/api/v2/stock/counts/${countId}/approve`, { method: 'POST', token: adminAuth.token, headers: inCountedAgency });
      expect(approveRes.ok, `count approve failed: ${approveRes.status} ${approveRes.text}`).toBe(true);

      const countPdf = await fetchBinary(`/api/v2/stock/counts/${countId}/pdf`, adminAuth.token);
      expect(countPdf.status).toBe(200);
      expect(countPdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      const countXlsx = await fetchBinary(`/api/v2/stock/counts/${countId}/report.xlsx`, adminAuth.token);
      expect(countXlsx.status).toBe(200);
      expect(countXlsx.bytes.length).toBeGreaterThan(0);
    });

    test('ensures current stock period and verifies checklist, valuation, PDF and XLSX exports', async () => {
      const adminAuth = await signInAs('admin');
      const periodRes = await rawApi<{ id: number }>(`/api/v2/stock/periods/current?agencyId=${agencyBId}`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(periodRes.ok, `ensure current period failed: ${periodRes.status} ${periodRes.text}`).toBe(true);
      const periodId = unwrapData<{ id: number }>(periodRes.data).id;

      expect((await rawApi(`/api/v2/stock/periods/${periodId}/checklist`, { token: adminAuth.token })).ok).toBe(true);
      expect((await rawApi(`/api/v2/stock/periods/${periodId}/valuation`, { token: adminAuth.token })).ok).toBe(true);

      const openPdf = await fetchBinary(`/api/v2/stock/periods/${periodId}/report.pdf`, adminAuth.token);
      expect(openPdf.status).toBe(400);

      const startClosing = await rawApi(`/api/v2/stock/periods/${periodId}/start-closing`, { method: 'POST', token: adminAuth.token });
      const closeRes = startClosing.ok
        ? await rawApi(`/api/v2/stock/periods/${periodId}/close`, { method: 'POST', token: adminAuth.token })
        : startClosing;
      expect(closeRes.ok, `period close failed: ${closeRes.status} ${closeRes.text}`).toBe(true);
      {
        const pdf = await fetchBinary(`/api/v2/stock/periods/${periodId}/report.pdf`, adminAuth.token);
        expect(pdf.status).toBe(200);
        expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
        const xlsx = await fetchBinary(`/api/v2/stock/periods/${periodId}/report.xlsx`, adminAuth.token);
        expect(xlsx.status).toBe(200);
        expect(xlsx.bytes.length).toBeGreaterThan(0);
        const reopen = await rawApi(`/api/v2/stock/periods/${periodId}/reopen`, {
          method: 'POST', token: adminAuth.token, body: { reason: 'E2E reopen after report check' },
        });
        expect(reopen.ok, `reopen failed: ${reopen.status} ${reopen.text}`).toBe(true);
      }
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects self-transfer, over-stock transfer, and commercial access with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const beforeA = await invariants.stock.snapshot({ agencyId: agencyAId, articleId });

      const selfTx = await rawApi('/api/v2/warehouse-stocks/transfers', {
        method: 'POST',
        token: adminAuth.token,
        body: { sourceAgencyId: agencyAId, targetAgencyId: agencyAId, items: [{ articleId, quantity: 1 }] },
      });
      expect(selfTx.status).toBeGreaterThanOrEqual(400);

      const overTx = await rawApi<{ id: number }>('/api/v2/warehouse-stocks/transfers', {
        method: 'POST',
        token: adminAuth.token,
        body: { sourceAgencyId: agencyAId, targetAgencyId: agencyBId, items: [{ articleId, quantity: 999999 }] },
      });
      if (overTx.ok) {
        const id = unwrapData<{ id: number }>(overTx.data).id;
        const valFail = await rawApi(`/api/v2/warehouse-stocks/transfers/${id}/validate`, {
          method: 'POST',
          token: adminAuth.token,
        });
        expect(valFail.status).toBeGreaterThanOrEqual(400);
      } else {
        expect(overTx.status).toBeGreaterThanOrEqual(400);
      }

      const forbiddenTx = await rawApi('/api/v2/warehouse-stocks/transfers', {
        method: 'POST',
        token: commercialAuth.token,
        body: { sourceAgencyId: agencyAId, targetAgencyId: agencyBId, items: [{ articleId, quantity: 1 }] },
      });
      expect([401, 403]).toContain(forbiddenTx.status);

      const forbiddenCount = await rawApi('/api/v2/stock/counts', {
        method: 'POST',
        token: commercialAuth.token,
        body: { agencyId: agencyAId, type: 'SPOT', articleIds: [articleId] },
      });
      expect([401, 403]).toContain(forbiddenCount.status);

      const forbiddenPeriod = await rawApi(`/api/v2/stock/periods/current?agencyId=${agencyAId}`, {
        method: 'POST',
        token: commercialAuth.token,
      });
      expect([401, 403]).toContain(forbiddenPeriod.status);

      await invariants.stock.assertUnchanged(beforeA);
    });
  });
});
