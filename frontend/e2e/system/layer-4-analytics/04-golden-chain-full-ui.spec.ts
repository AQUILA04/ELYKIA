import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import {
  createE2eClient,
  fetchBinary,
  rawApi,
  signInAs,
  uniqueTag,
  unwrapData,
  unwrapList,
} from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

const API_BASE = process.env['E2E_API_URL'] ?? 'http://localhost:8081';

test.describe('Golden Chain — Full Cross-Module E2E (Client -> Stock -> Commercial -> Credit -> Recovery -> Tontine -> Finance) @golden-chain', () => {
  const invariants = new InvariantAsserter();

  test('executes complete business lifecycle across all modules with UI verification and ACID invariants at every link', async ({
    page,
  }) => {
    const adminAuth = await signInAs('admin');
    const gesAuth = await signInAs('gestionnaire');
    const secAuth = await signInAs('secretaire');
    const base = new BasePage(page);

    // 0. Resolve DEFAULT agency, cheapest article & ensure FIFO valuation + accounting day
    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    const agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    const fifoStatus = await rawApi<{ fifoEnabled?: boolean }>('/api/v1/stock/fifo/valuation', { token: adminAuth.token });
    const fifoEnabled = fifoStatus.ok ? unwrapData<{ fifoEnabled?: boolean }>(fifoStatus.data).fifoEnabled : false;
    if (!fifoEnabled) {
      const pRes = await rawApi<{ id: number; key: string; value: string; description?: string }>(
        '/api/parameters/key/ENABLED_FIFO_STOCK_VALUATION',
        { token: adminAuth.token },
      );
      if (pRes.ok) {
        const p = unwrapData<{ id: number; key: string; value: string; description?: string }>(pRes.data);
        if (p.value !== 'true') {
          await rawApi(`/api/parameters/${p.id}`, {
            method: 'PUT',
            token: adminAuth.token,
            body: { key: p.key, value: 'true', description: p.description ?? '' },
          });
        }
      }
      await rawApi('/api/v1/stock/fifo/activate', { method: 'POST', token: adminAuth.token });
    }
    await rawApi('/api/v1/accounting-days/open', { token: adminAuth.token });

    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyId}&size=50`, { token: adminAuth.token });
    expect(artRes.ok).toBe(true);
    const articles = unwrapList<{ id: number; purchasePrice?: number; sellingPrice?: number; creditSalePrice?: number }>(
      artRes.data,
    );
    const chosen = [...articles]
      .sort((a, b) => Number(a.creditSalePrice ?? a.sellingPrice ?? 999999) - Number(b.creditSalePrice ?? b.sellingPrice ?? 999999))
      .find((a) => Number(a.creditSalePrice ?? a.sellingPrice ?? 0) > 0)!;
    const articleId = chosen.id;
    const unitPrice = chosen.purchasePrice && chosen.purchasePrice > 0 ? chosen.purchasePrice : 100;

    // ─── LINK 1: CLIENT 2027 + ACTIVATED CAUTION ACCOUNT ──────────────────────────
    const client = await createE2eClient(adminAuth.token, 'ges003');
    const accRes = await rawApi<{ id: number }>('/api/v1/accounts', {
      method: 'POST',
      token: adminAuth.token,
      body: { clientId: client.id, accountBalance: 50000 },
    });
    expect([200, 201]).toContain(accRes.status);
    const accId = unwrapData<{ id: number }>(accRes.data).id;
    expect((await rawApi(`/api/v1/accounts/activate/${accId}`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);

    await base.navigateTo('/clients');
    await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
    await expect(page).not.toHaveURL(/\/login/);

    // ─── LINK 2: SUPPLIER RECEPTION (WAREHOUSE +10 ACID CASCADE) ──────────────────
    const beforeReception = await invariants.stock.snapshot({ agencyId, articleId });
    const supRes = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
      method: 'POST',
      token: gesAuth.token,
      body: { code: `GC-${uniqueTag('S')}`, name: `Fournisseur Golden ${uniqueTag('G')}`, defaultLeadTimeDays: 1, active: true },
    });
    expect([200, 201]).toContain(supRes.status);
    const supplierId = unwrapData<{ id: number }>(supRes.data).id;

    const recCreate = await rawApi<{ header?: { id: number; reference?: string }; id?: number }>('/api/v2/stock/receptions', {
      method: 'POST',
      token: gesAuth.token,
      body: {
        agencyId,
        supplierId,
        deliveryNoteNumber: `BL-GC-${uniqueTag('R')}`,
        lines: [{ articleId, quantityReceived: 10, quantityRejected: 0, unitPrice, priceComment: 'Golden Chain' }],
      },
    });
    expect([200, 201]).toContain(recCreate.status);
    const recPayload = unwrapData<{ header?: { id: number; reference?: string }; id?: number }>(recCreate.data);
    const recId = recPayload.header?.id ?? recPayload.id!;
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token })).ok).toBe(true);
    expect((await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);

    await invariants.stock.assertReceptionCascade(beforeReception, 10);

    await base.navigateTo('/stock/receptions');
    await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });

    // ─── LINK 3: COMMERCIAL STOCK REQUEST -> DELIVER (AGENCY -4 / COM +4 ACID) ────
    const beforeDelivery = await invariants.stock.snapshot({
      agencyId,
      articleId,
      commercialUsername: 'COM020',
      activityType: 'CREDIT',
    });
    const reqRes = await rawApi<{ id: number; items?: Array<{ id: number }> }>('/api/v2/commercial-stock-requests', {
      method: 'POST',
      token: adminAuth.token,
      body: { agencyId, commercialUsername: 'COM020', activityType: 'CREDIT', items: [{ articleId, quantity: 4 }] },
    });
    expect(reqRes.status).toBe(201);
    const reqId = unwrapData<{ id: number }>(reqRes.data).id;

    expect((await rawApi(`/api/v2/commercial-stock-requests/${reqId}/validate`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
    const afterReqVal = await invariants.stock.assertRequestValidationCascade(beforeDelivery, 4);

    const prepView = await rawApi<{ lines: Array<{ itemId?: number; id?: number }> }>(
      `/api/v2/commercial-stock-requests/${reqId}/preparation`,
      { token: adminAuth.token },
    );
    expect(prepView.ok).toBe(true);
    const prepItems = unwrapData<{ lines: Array<{ itemId?: number; id?: number }> }>(prepView.data).lines;
    const itemId = prepItems[0]!.itemId ?? prepItems[0]!.id!;

    expect(
      (
        await rawApi(`/api/v2/commercial-stock-requests/${reqId}/prepare`, {
          method: 'POST',
          token: adminAuth.token,
          body: { lines: [{ itemId, quantityPrepared: 4 }] },
        })
      ).ok,
    ).toBe(true);
    expect(
      (
        await rawApi(`/api/v2/commercial-stock-requests/${reqId}/hand-over`, {
          method: 'POST',
          token: adminAuth.token,
          body: { receivedBy: 'COM020' },
        })
      ).ok,
    ).toBe(true);

    await invariants.stock.assertDeliveryCascade(afterReqVal, { deliveredQty: 4 });

    // ─── LINK 4: CREDIT SALE -> START (FIFO DEBIT) -> RECOVERY BATCH ACID ─────────
    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
    const stockBeforeCredit = await invariants.stock.snapshot({ agencyId, articleId });

    const creditRes = await rawApi<{ id: number; totalAmount?: number; dailyStake?: number }>('/api/v1/credits', {
      method: 'POST',
      token: adminAuth.token,
      body: {
        clientId: client.id,
        beginDate: today,
        expectedEndDate: endDate,
        type: 'CREDIT',
        creditPurpose: 'PERSONAL',
        advance: 0,
        articles: [{ articleId, quantity: 2 }],
      },
    });
    expect(creditRes.ok, `Golden Chain credit failed: ${creditRes.status} ${creditRes.text}`).toBe(true);
    const credit = unwrapData<{ id: number; totalAmount?: number; dailyStake?: number }>(creditRes.data);
    expect((await rawApi(`/api/v1/credits/validate/${credit.id}`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);
    expect((await rawApi(`/api/v1/credits/start/${credit.id}?distribution=false`, { method: 'PATCH', token: adminAuth.token })).ok).toBe(true);

    const stockAfterCredit = await invariants.stock.snapshot({ agencyId, articleId });
    expect(stockAfterCredit.warehouse.onHandQuantity - stockBeforeCredit.warehouse.onHandQuantity).toBe(-2);

    const saleBeforeRec = await invariants.sale.snapshot({ creditId: credit.id, clientId: client.id, agencyId });
    const totalAmt = Number(saleBeforeRec.credit['total_amount'] ?? credit.totalAmount ?? 100);
    const recAmount = Math.max(10, Math.min(totalAmt, Math.round(Number(credit.dailyStake ?? totalAmt / 2))));
    const batchRes = await rawApi('/api/v1/credits/recoveries/batch', {
      method: 'POST',
      token: adminAuth.token,
      body: {
        collector: 'ges003',
        source: 'WEB_TFJ_BATCH',
        recoveries: [{ creditId: credit.id, clientId: client.id, amount: recAmount, recoveryId: `GC-REC-${uniqueTag('B')}` }],
      },
    });
    expect(batchRes.ok).toBe(true);
    await invariants.sale.assertRecoveryCascade(saleBeforeRec, { creditId: credit.id, clientId: client.id, agencyId }, recAmount);

    await base.navigateTo('/sales/list');
    await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });

    // ─── LINK 5: TONTINE ENROLLMENT + COLLECTION ACID + RECEIPT PDF ───────────────
    const sessionTag = uniqueTag('GCT');
    const sessRes = await rawApi<{ id: number }>('/api/v2/tontine/sessions', {
      method: 'POST',
      token: adminAuth.token,
      body: {
        name: `Golden Tontine ${sessionTag}`,
        code: `GC-${sessionTag}`,
        startDate: today,
        endDate: new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10),
      },
    });
    expect(sessRes.status).toBe(201);
    const sessionId = unwrapData<{ id: number }>(sessRes.data).id;

    const enrollRes = await rawApi<{ id: number }>('/api/v1/tontines/members', {
      method: 'POST',
      token: adminAuth.token,
      body: { clientId: client.id, sessionId, frequency: 'DAILY', amount: 1000 },
    });
    expect(enrollRes.status).toBe(201);
    const memberId = unwrapData<{ id: number }>(enrollRes.data).id;

    const beforeTontine = await invariants.tontine.snapshot({ sessionId, memberId, clientId: client.id });
    const colRes = await rawApi<{ id: number }>('/api/v2/tontine/collections', {
      method: 'POST',
      token: adminAuth.token,
      body: { memberId, amount: 2000, reference: `GC-TC-${sessionTag}`, cotisationDate: today, receivedOn: today },
    });
    expect(colRes.status).toBe(201);
    const colId = unwrapData<{ id: number }>(colRes.data).id;
    await invariants.tontine.assertCollectionCascade(beforeTontine, { sessionId, memberId, clientId: client.id }, 2000);

    const receiptPdf = await fetchBinary(`/api/v2/tontine/collections/${colId}/receipt`, adminAuth.token);
    expect(receiptPdf.status).toBe(200);
    expect(receiptPdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

    // ─── LINK 6: FINANCE EXPENSE + ACID SNAPSHOT + UI CHECK ───────────────────────
    const typesRes = await rawApi('/api/v2/finance/expense-types', { token: adminAuth.token });
    expect(typesRes.ok).toBe(true);
    const expenseTypeId = unwrapList<{ id: number }>(typesRes.data)[0]!.id;

    const beforeFin = await invariants.finance.snapshot({ agencyId, businessDate: today });
    const form = new FormData();
    form.append(
      'request',
      new Blob(
        [
          JSON.stringify({
            expenseTypeId,
            amount: 1500,
            expenseDate: today,
            beneficiary: 'Golden Chain Provider',
            description: 'Dépense Golden Chain E2E',
            accountKind: 'GUICHET',
            receiptReference: `GC-FIN-${sessionTag}`,
          }),
        ],
        { type: 'application/json' },
      ),
    );
    const payRes = await fetch(`${API_BASE}/api/v2/finance/expenses`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${secAuth.token}` },
      body: form,
    });
    expect(payRes.ok, `Golden Chain expense failed: ${payRes.status} ${await payRes.text()}`).toBe(true);
    const afterFin = await invariants.finance.snapshot({ agencyId, businessDate: today });
    expect(afterFin.expenseCount - beforeFin.expenseCount).toBe(1);
    expect(afterFin.expenseSum - beforeFin.expenseSum).toBeCloseTo(1500, 2);

    await base.navigateTo('/finance');
    await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
  });
});
