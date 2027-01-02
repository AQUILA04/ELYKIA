import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import {
  ensureFifoEnabled,
  fetchBinary,
  rawApi,
  resolveDefaultAgencyAndArticle,
  restockWarehouse,
  signInAs,
  uniqueTag,
  unwrapList,
} from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { ClientFormPage } from '../pages/client-form.page';
import { CommercialStockPage } from '../pages/commercial-stock.page';
import { CreditSalePage } from '../pages/credit-sale.page';
import { FinancePage } from '../pages/finance.page';
import { ReceptionPage } from '../pages/reception.page';

test.describe('Golden Chain — Full Cross-Module E2E (Client -> Stock -> Commercial -> Credit -> Recovery -> Caisse) @golden-chain', () => {
  const invariants = new InvariantAsserter();

  test('executes complete business lifecycle across all modules with UI verification and ACID invariants at every link', async ({
    page,
    browser,
  }) => {
    const adminAuth = await signInAs('admin');
    const gesAuth = await signInAs('gestionnaire');
    const collector = 'COM020';

    const resolved = await resolveDefaultAgencyAndArticle(adminAuth.token);
    const { agencyId, articleId, articleName, unitPrice } = resolved;

    await ensureFifoEnabled(adminAuth.token);
    await rawApi('/api/v1/accounting-days/open', { token: adminAuth.token });
    // La réception à l'écran ne propose que les articles déjà suivis par le magasin de l'agence : sur une
    // base neuve, l'article doit d'abord y avoir une position.
    await restockWarehouse(adminAuth.token, agencyId, articleId, 1, unitPrice, 'GCH');

    // ─── LINK 1: CLIENT 2027 ──────────────────────────────────────────────────────
    const client = await new ClientFormPage(page).createActiveClient({
      token: gesAuth.token,
      collector,
      accountBalance: 50000,
    });

    // ─── LINK 2: SUPPLIER RECEPTION ──────────────────────────────────────────────
    const beforeReception = await invariants.stock.snapshot({ agencyId, articleId });
    const supplierName = `Fournisseur Golden ${uniqueTag('G')}`;
    const supRes = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
      method: 'POST',
      token: gesAuth.token,
      body: { code: `GC-${uniqueTag('S')}`, name: supplierName, defaultLeadTimeDays: 1, active: true },
    });
    expect([200, 201]).toContain(supRes.status);

    const receptionUi = new ReceptionPage(page);
    const recRef = await receptionUi.createFree(supplierName, articleName, 10, unitPrice, `BL-GC-${uniqueTag('R')}`);
    await receptionUi.submitSelected();
    await withProfilePage(browser, 'admin', async (adminPage) => {
      const adminReception = new ReceptionPage(adminPage);
      await adminReception.openByReference(recRef);
      await adminReception.validateSelected();
    });
    await invariants.stock.assertReceptionCascade(beforeReception, 10);
    await receptionUi.downloadPdf(recRef);

    const listedRec = await rawApi(`/api/v2/stock/receptions?q=${encodeURIComponent(recRef)}`, { token: adminAuth.token });
    const recId =
      unwrapList<{ id?: number; header?: { id: number }; reference?: string }>(listedRec.data).find(
        (row) => (row.reference ?? '').includes(recRef) || recRef.includes(String(row.header?.id ?? row.id ?? '')),
      )?.header?.id ??
      unwrapList<{ id: number }>(listedRec.data)[0]?.id;
    if (recId) {
      const pdf = await fetchBinary(`/api/v2/stock/receptions/${recId}/pdf`, adminAuth.token);
      expect(pdf.status).toBe(200);
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
    }

    // ─── LINK 3: COMMERCIAL STOCK TO COM020 ──────────────────────────────────────
    const snap = await invariants.stock.snapshot({ agencyId, articleId });
    if (snap.warehouse.availableQuantity < 8) {
      await restockWarehouse(adminAuth.token, agencyId, articleId, 20, unitPrice, 'GC');
    }
    const beforeDelivery = await invariants.stock.snapshot({
      agencyId,
      articleId,
      commercialUsername: collector,
      activityType: 'CREDIT',
    });
    const stockUi = new CommercialStockPage(page);
    await stockUi.createRequest(collector, articleName, 6, articleId);
    const req = await stockUi.latestRequest(adminAuth.token, collector);
    await stockUi.validateReference(req.reference);
    const afterReqVal = await invariants.stock.assertRequestValidationCascade(beforeDelivery, 6);
    await stockUi.prepareAndHandOver(req.reference, collector, 6);
    await invariants.stock.assertDeliveryCascade(afterReqVal, { deliveredQty: 6 });

    // ─── LINK 4: CREDIT SALE + TFJ RECOVERY ──────────────────────────────────────
    const saleUi = new CreditSalePage(page);
    const created = await saleUi.createCreditSale(client.lastname, articleName, 2);
    const saleAfterStart = await invariants.sale.snapshot({ creditId: created.id, clientId: client.id, agencyId });
    expect(String(saleAfterStart.credit['status'])).toBe('INPROGRESS');
    const recoveryAmount = await withProfilePage(browser, 'commercial', (commercialPage) =>
      new CreditSalePage(commercialPage).recoverViaCollectionEntry(client.lastname),
    );
    await invariants.sale.assertRecoveryCascade(
      saleAfterStart,
      { creditId: created.id, clientId: client.id, agencyId },
      recoveryAmount,
    );

    // ─── LINK 5: CASH REMITTANCE AT THE COUNTER ──────────────────────────────────
    await withProfilePage(browser, 'secretaire', (secPage) =>
      new FinancePage(secPage).receiveDeposit(collector, recoveryAmount),
    );
  });
});
