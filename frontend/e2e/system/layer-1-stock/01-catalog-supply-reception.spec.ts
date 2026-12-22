import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { ScenarioSeeder } from '../fixtures/scenario-seeder';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { API_URL } from '../../fixtures/test-data';
import { BasePage } from '../pages/base.page';

async function fetchPdfBytes(path: string, token: string): Promise<{ status: number; contentType: string; bytes: Buffer }> {
  const res = await fetch(`${API_URL}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const arr = await res.arrayBuffer();
  return {
    status: res.status,
    contentType: res.headers.get('content-type') ?? '',
    bytes: Buffer.from(arr),
  };
}

test.describe('Layer 1 — Catalog, Suppliers, PO & Receptions v2 @layer-1', () => {
  const invariants = new InvariantAsserter();
  const seeder = new ScenarioSeeder();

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

  async function resolveAgencyAndArticle(token: string): Promise<{ agencyId: number; articleId: number; unitPrice: number }> {
    const agencyRes = await rawApi('/api/v1/agencies', { token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    const defaultAgency = agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!;

    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${defaultAgency.id}&size=20`, { token });
    expect(artRes.ok, `articles/enabled failed: ${artRes.status} ${artRes.text}`).toBe(true);
    const articles = unwrapList<{ id: number; purchasePrice?: number }>(artRes.data);
    expect(articles.length).toBeGreaterThan(0);
    const art = articles[0]!;
    return {
      agencyId: defaultAgency.id,
      articleId: art.id,
      unitPrice: art.purchasePrice && art.purchasePrice > 0 ? art.purchasePrice : 12000,
    };
  }

  async function createSupplier(token: string, suffix: string): Promise<{ id: number; name: string }> {
    const code = `SUP_${suffix}`;
    const name = `Fournisseur E2E ${suffix}`;
    const res = await rawApi<{ id: number; name: string }>('/api/v2/stock/suppliers', {
      method: 'POST',
      token,
      body: {
        code,
        name,
        contactName: 'Kofi E2E',
        phone: '+22890001122',
        defaultLeadTimeDays: 5,
        active: true,
      },
    });
    expect(res.ok, `supplier create failed: ${res.status} ${res.text}`).toBe(true);
    return unwrapData<{ id: number; name: string }>(res.data);
  }

  test.describe('Happy Flow (Nominal)', () => {
    test('renders Stock v2 catalog/supply screens and completes Supplier → PO → Reception v2 with ACID cascade and PDFs', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const { agencyId, articleId, unitPrice } = await resolveAgencyAndArticle(adminAuth.token);
      const base = new BasePage(page);

      // Verify core Stock v2 screens load without fatal error
      for (const route of ['/stock/reappro', '/stock/receptions', '/stock/magasin', '/stock/journal', '/stock/lot-traceability']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const suffix = `${Date.now().toString().slice(-6)}`;
      const supplier = await createSupplier(adminAuth.token, suffix);

      // Create & progress PO with Segregation of Duties: ges003 submits, admin approves & sends
      const poRes = await rawApi<{ id: number; reference: string }>('/api/v2/stock/purchase-orders', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          agencyId,
          supplierId: supplier.id,
          notes: `E2E PO ${suffix}`,
          lines: [{ articleId, quantityOrdered: 25, unitPrice }],
        },
      });
      expect(poRes.status, `PO create failed: ${poRes.status} ${poRes.text}`).toBe(201);
      const po = unwrapData<{ id: number; reference: string }>(poRes.data);

      const submitPo = await rawApi(`/api/v2/stock/purchase-orders/${po.id}/submit`, {
        method: 'POST',
        token: gesAuth.token,
      });
      expect(submitPo.ok, `PO submit failed: ${submitPo.status} ${submitPo.text}`).toBe(true);

      // SoD check: submitter cannot approve own PO
      const selfApprove = await rawApi(`/api/v2/stock/purchase-orders/${po.id}/approve`, {
        method: 'POST',
        token: gesAuth.token,
      });
      expect(selfApprove.status).toBe(400);

      for (const action of ['approve', 'send']) {
        const tRes = await rawApi(`/api/v2/stock/purchase-orders/${po.id}/${action}`, {
          method: 'POST',
          token: adminAuth.token,
        });
        expect(tRes.ok, `PO ${action} failed: ${tRes.status} ${tRes.text}`).toBe(true);
      }

      const poPdf = await fetchPdfBytes(`/api/v2/stock/purchase-orders/${po.id}/pdf`, adminAuth.token);
      expect(poPdf.status).toBe(200);
      expect(poPdf.contentType.toLowerCase()).toContain('pdf');
      expect(poPdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      // Snapshot before Reception v2 validation
      const before = await invariants.stock.snapshot({ agencyId, articleId });

      // Create & submit Reception v2 as ges003 (maker)
      const recCreate = await rawApi<{ id: number; reference: string; lines?: Array<{ id: number; itemId?: number; articleId: number }> }>(
        '/api/v2/stock/receptions',
        {
          method: 'POST',
          token: gesAuth.token,
          body: {
            agencyId,
            purchaseOrderId: po.id,
            supplierId: supplier.id,
            deliveryNoteNumber: `BL-${suffix}`,
            invoiceNumber: `FA-${suffix}`,
            lines: [{ articleId, quantityReceived: 25, quantityRejected: 0, unitPrice }],
          },
        },
      );
      expect(recCreate.ok, `reception create failed: ${recCreate.status} ${recCreate.text}`).toBe(true);
      const rec = unwrapData<{ id?: number; reference?: string; header?: { id: number; reference: string } }>(recCreate.data);
      const recId = (rec.header?.id ?? rec.id)!;
      const recRef = (rec.header?.reference ?? rec.reference)!;

      const subRes = await rawApi(`/api/v2/stock/receptions/${recId}/submit`, {
        method: 'POST',
        token: gesAuth.token,
      });
      expect(subRes.ok, `reception submit failed: ${subRes.status} ${subRes.text}`).toBe(true);

      // SoD check: maker cannot validate own reception; ACID state stays unchanged
      const selfVal = await rawApi(`/api/v2/stock/receptions/${recId}/validate`, {
        method: 'POST',
        token: gesAuth.token,
      });
      expect(selfVal.status).toBe(400);
      await invariants.stock.assertUnchanged(before);

      const previewRes = await rawApi(`/api/v2/stock/receptions/${recId}/validation-preview`, {
        token: adminAuth.token,
      });
      expect(previewRes.ok, `validation-preview failed: ${previewRes.status} ${previewRes.text}`).toBe(true);

      const valRes = await rawApi(`/api/v2/stock/receptions/${recId}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(valRes.ok, `reception validate failed: ${valRes.status} ${valRes.text}`).toBe(true);

      // Pilier 6 ACID cascade assertion
      await invariants.stock.assertReceptionCascade(before, 25);

      // Verify Reception PDF
      const recPdf = await fetchPdfBytes(`/api/v2/stock/receptions/${recId}/pdf`, adminAuth.token);
      expect(recPdf.status).toBe(200);
      expect(recPdf.contentType.toLowerCase()).toContain('pdf');
      expect(recPdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      // Verify reception appears in UI
      await base.navigateTo('/stock/receptions');
      await expect(page.locator('body')).toContainText(recRef, { timeout: 20_000 });
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('partial free reception with rejected units adds only accepted quantity to warehouse stock', async () => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const { agencyId, articleId, unitPrice } = await resolveAgencyAndArticle(adminAuth.token);
      const suffix = `P${Date.now().toString().slice(-6)}`;
      const supplier = await createSupplier(adminAuth.token, suffix);

      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const recCreate = await rawApi<{ id?: number; header?: { id: number } }>('/api/v2/stock/receptions', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          agencyId,
          supplierId: supplier.id,
          deliveryNoteNumber: `BL-${suffix}`,
          lines: [
            {
              articleId,
              quantityReceived: 10,
              quantityRejected: 3,
              rejectionReason: 'Colis abîmé à la livraison',
              unitPrice,
            },
          ],
        },
      });
      expect(recCreate.ok, `partial reception create failed: ${recCreate.status} ${recCreate.text}`).toBe(true);
      const recData = unwrapData<{ id?: number; header?: { id: number } }>(recCreate.data);
      const recId = (recData.header?.id ?? recData.id)!;

      const subRes = await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token });
      expect(subRes.ok, `submit failed: ${subRes.status} ${subRes.text}`).toBe(true);

      const valRes = await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token: adminAuth.token });
      expect(valRes.ok, `validate failed: ${valRes.status} ${valRes.text}`).toBe(true);

      // 10 gross delivered - 3 rejected = 7 net accepted units enter warehouse stock
      await invariants.stock.assertReceptionCascade(before, 7);
    });

    test('refusing a submitted reception leaves warehouse stock and ledger strictly unchanged (ACID)', async () => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const { agencyId, articleId, unitPrice } = await resolveAgencyAndArticle(adminAuth.token);
      const suffix = `R${Date.now().toString().slice(-6)}`;
      const supplier = await createSupplier(adminAuth.token, suffix);

      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const recCreate = await rawApi<{ id?: number; header?: { id: number } }>('/api/v2/stock/receptions', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          agencyId,
          supplierId: supplier.id,
          deliveryNoteNumber: `BL-${suffix}`,
          lines: [{ articleId, quantityReceived: 7, quantityRejected: 0, unitPrice }],
        },
      });
      expect(recCreate.ok).toBe(true);
      const recData = unwrapData<{ id?: number; header?: { id: number } }>(recCreate.data);
      const recId = (recData.header?.id ?? recData.id)!;

      const subRes = await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token });
      expect(subRes.ok).toBe(true);

      const refuseRes = await rawApi(`/api/v2/stock/receptions/${recId}/refuse`, {
        method: 'POST',
        token: adminAuth.token,
        body: { reason: 'Non conforme au bon de commande' },
      });
      expect(refuseRes.ok, `refuse failed: ${refuseRes.status} ${refuseRes.text}`).toBe(true);

      await invariants.stock.assertUnchanged(before);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects invalid PO (zero quantity / empty lines) and denies commercial write with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const { agencyId, articleId, unitPrice } = await resolveAgencyAndArticle(adminAuth.token);
      const suffix = `E${Date.now().toString().slice(-6)}`;
      const supplier = await createSupplier(adminAuth.token, suffix);

      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const emptyPo = await rawApi('/api/v2/stock/purchase-orders', {
        method: 'POST',
        token: adminAuth.token,
        body: { agencyId, supplierId: supplier.id, lines: [] },
      });
      expect(emptyPo.status).toBeGreaterThanOrEqual(400);

      const zeroQtyPo = await rawApi('/api/v2/stock/purchase-orders', {
        method: 'POST',
        token: adminAuth.token,
        body: { agencyId, supplierId: supplier.id, lines: [{ articleId, quantityOrdered: 0, unitPrice }] },
      });
      expect(zeroQtyPo.status).toBeGreaterThanOrEqual(400);

      const forbiddenPo = await rawApi('/api/v2/stock/purchase-orders', {
        method: 'POST',
        token: commercialAuth.token,
        body: { agencyId, supplierId: supplier.id, lines: [{ articleId, quantityOrdered: 5, unitPrice }] },
      });
      expect([401, 403]).toContain(forbiddenPo.status);

      const forbiddenRec = await rawApi('/api/v2/stock/receptions', {
        method: 'POST',
        token: commercialAuth.token,
        body: { agencyId, supplierId: supplier.id, lines: [{ articleId, quantityReceived: 5, quantityRejected: 0, unitPrice }] },
      });
      expect([401, 403]).toContain(forbiddenRec.status);

      await invariants.stock.assertUnchanged(before);
    });
  });

  test.afterAll(async () => {
    await seeder.control.resetClock().catch(() => undefined);
  });
});
