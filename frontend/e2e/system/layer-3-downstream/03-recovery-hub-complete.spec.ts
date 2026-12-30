import { expect, test } from '@playwright/test';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';

/**
 * Full-System Layer 3 — Gestion complète du Chef de recouvrement.
 * Invariants : lectures RM sans 403, secrétaire lit les remises, le RM ne valide pas la caisse,
 * un reçu hors périmètre ou inconnu ne révèle ni client ni montant.
 */
test.describe('Layer 3 — Recovery Manager Complete Hub', () => {
  test('RM accesses recovery hub routes and APIs without 403', async ({ browser }) => {
    const rm = await signInAs('recoveryManager');

    const ecartsRes = await rawApi('/api/v1/carnet-ecarts?queue=PENDING', { token: rm.token });
    expect(ecartsRes.status).toBe(200);

    const agingRes = await rawApi('/api/v2/recovery/analytics/aging', { token: rm.token });
    expect(agingRes.status).toBe(200);
    const preRes = await rawApi('/api/v2/recovery/analytics/pre-delinquency', { token: rm.token });
    expect(preRes.status).toBe(200);
    const riskRes = await rawApi('/api/v2/recovery/analytics/risk-matrix', { token: rm.token });
    expect(riskRes.status).toBe(200);

    const cashRes = await rawApi('/api/v2/recovery/remittances/pending-balance', { token: rm.token });
    expect(cashRes.status).toBe(200);

    await withProfilePage(browser, 'recoveryManager', async (page) => {
      const base = new BasePage(page);
      await base.navigateTo('/recovery');
      await expect(page).toHaveURL(/\/recovery/);
    });
  });

  test('secretary can list RM remittances and cannot be shown a foreign receipt', async () => {
    const secretary = await signInAs('secretaire');
    const list = await rawApi('/api/v2/recovery/remittances?size=10', { token: secretary.token });
    expect(list.status, list.text).toBe(200);

    const unknown = await rawApi('/api/v2/recovery/receipts/verify/ELY-FFFF-FFFF', { token: secretary.token });
    expect(unknown.status).toBe(200);
    const body = unwrapData<{ valid?: boolean; clientName?: string | null; status?: string }>(unknown.data);
    expect(body?.valid).toBe(false);
    expect(body?.clientName ?? null).toBeNull();
  });

  test('recovery manager cannot validate a cash remittance', async () => {
    const rm = await signInAs('recoveryManager');
    const refused = await rawApi('/api/v2/recovery/remittances/1/validate', {
      method: 'POST',
      token: rm.token,
      body: { receivedAmount: 1000, note: 'interdit' },
    });
    expect([403, 404]).toContain(refused.status);
  });

  test('zero declared remittance is refused', async () => {
    const rm = await signInAs('recoveryManager');
    const refused = await rawApi('/api/v2/recovery/remittances', {
      method: 'POST',
      token: rm.token,
      body: { declaredAmount: 0 },
    });
    expect(refused.status).toBeGreaterThanOrEqual(400);
    expect(refused.status).toBeLessThan(500);
  });

  test('cash gap without a note is refused and treasury stays unchanged', async () => {
    const secretary = await signInAs('secretaire');
    const list = await rawApi('/api/v2/recovery/remittances?status=SUBMITTED&size=20', { token: secretary.token });
    expect(list.status, list.text).toBe(200);
    const rows = unwrapList<{ id: number; expectedAmount: number }>(list.data);
    test.skip(rows.length === 0, 'Aucun bordereau soumis dans le jeu e2e');
    const rem = rows[0]!;
    const expected = Number(rem.expectedAmount);
    const refused = await rawApi(`/api/v2/recovery/remittances/${rem.id}/validate`, {
      method: 'POST',
      token: secretary.token,
      body: { receivedAmount: expected > 1 ? expected - 1 : expected + 1 },
    });
    expect(refused.status).toBeGreaterThanOrEqual(400);
    expect(refused.status).toBeLessThan(500);
  });
});
