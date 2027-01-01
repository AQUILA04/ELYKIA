import { expect, test } from '@playwright/test';
import { API_URL, SEED_PASS, ADMIN_PASS, signIn, unwrap, unwrapList, api, seedCommercialCredit, loginCommercial, runSync } from './helpers/commercial';

test.describe('Layer 3 Mobile — Commercial Offline-First & Sync Contract @layer-3', () => {
  test('logs in, records a recovery offline, syncs, and the server keeps the collection', async ({ page, context }) => {
    test.setTimeout(240_000);
    let offline = false;
    await page.route('http://192.168.1.72:8081/**', async (route) => {
      // route.fetch contourne context.setOffline : sans ce garde, le ping santé reste « en ligne ».
      if (offline) {
        await route.abort('internetdisconnected');
        return;
      }
      const targetUrl = route.request().url().replace('http://192.168.1.72:8081', API_URL);
      const response = await route.fetch({ url: targetUrl });
      await route.fulfill({ response });
    });

    const seeded = await seedCommercialCredit();
    const before = await api(`/api/v1/credits/${seeded.creditId}`, (await signIn('COM020')).token);
    expect(before.ok, before.text).toBe(true);
    const paidBefore = Number(unwrap<Record<string, unknown>>(before.data)['totalAmountPaid'] ?? 0);

    await loginCommercial(page);
    const commercial = await signIn('COM020');
    const desk = await api('/api/v1/cash-desks/is-opened', commercial.token);
    if (unwrap<boolean>(desk.data) !== true) {
      const opened = await api('/api/v1/cash-desks/open', commercial.token);
      expect(opened.ok, `ouverture caisse COM020: ${opened.status} ${opened.text}`).toBe(true);
    }
    await runSync(page);

    offline = true;
    await context.setOffline(true);
    // Le bandeau ne se recalcule qu'à l'entrée du tableau de bord (ping toutes les 3 h sinon).
    await page.getByText('Clients', { exact: true }).click();
    await page.getByText('Tableau de Bord').click();
    await expect(page.getByText('Hors ligne')).toBeVisible({ timeout: 15_000 });

    await page.getByTestId('e2e-action-recovery').click();
    await page.getByRole('button', { name: 'Sélectionner un Client' }).click();
    await page.locator('ion-searchbar input[placeholder="Rechercher un client actif..."]').fill(seeded.lastName);
    await page.locator('.client-item', { hasText: seeded.lastName }).first().click();
    await page.getByRole('button', { name: 'Sélectionner ce crédit' }).click();
    await page.locator('.mise-chip').first().click();
    await page.getByRole('spinbutton').fill('200');
    await page.getByRole('button', { name: 'CONFIRMER LE RECOUVREMENT' }).click();
    const dayStart = page.getByText('Avant d\'enregistrer votre première opération de la journée');
    await expect(dayStart).toBeVisible({ timeout: 15_000 });
    const password = page.locator('#consent-password input');
    await password.click();
    await password.pressSequentially(SEED_PASS, { delay: 15 });
    await expect(password).toHaveValue(SEED_PASS);
    await page.locator('ion-modal').filter({ has: page.locator('#consent-password') }).getByRole('button', { name: 'Continuer' }).click();
    await expect(page.getByText('Code à recopier')).toBeVisible({ timeout: 10_000 });
    const dayCode = (await page.locator('.challenge-code').last().innerText()).trim();
    const codeInput = page.locator('#consent-code input');
    await codeInput.click();
    await codeInput.pressSequentially(dayCode, { delay: 15 });
    await page.locator('ion-modal ion-checkbox').last().click({ force: true });
    await page.getByRole('button', { name: 'Démarrer mes opérations' }).click();
    await expect(page.getByText('Code à recopier')).toHaveCount(0, { timeout: 10_000 });
    const amountModal = page.getByText('Confirmation du montant de l\'opération');
    await expect(amountModal.or(page.getByText('Aperçu du reçu'))).toBeVisible({ timeout: 15_000 });
    if (await amountModal.isVisible().catch(() => false)) {
      const calculated = (await page.locator('.amount-value').innerText()).replace(/[^\d]/g, '');
      const amountInput = page.locator('ion-modal.amount-confirmation-modal ion-input input:not(.cloned-input)');
      await amountInput.click();
      await amountInput.pressSequentially(calculated, { delay: 15 });
      await page.locator('ion-modal.amount-confirmation-modal').getByRole('button', { name: 'Confirmer' }).click();
    }
    await expect(page.getByText('Aperçu du reçu')).toBeVisible({ timeout: 20_000 });
    await page.getByRole('button', { name: 'FERMER' }).click();
    await expect(page.getByText('Aperçu du reçu')).toHaveCount(0, { timeout: 10_000 });

    offline = false;
    await context.setOffline(false);
    // L'écran de recouvrement n'a pas d'onglets : le retour ramène au tableau de bord sans recharger la session.
    await page.locator('ion-toolbar ion-buttons[slot="start"] ion-button').click({ timeout: 10_000 });
    await page.getByText('Tableau de Bord').click({ timeout: 10_000 });
    await expect(page.getByTestId('e2e-action-recovery')).toBeVisible({ timeout: 15_000 });
    await runSync(page);

    const after = await api(`/api/v1/credits/${seeded.creditId}`, (await signIn('manager', ADMIN_PASS)).token);
    expect(after.ok, after.text).toBe(true);
    const paidAfter = Number(unwrap<Record<string, unknown>>(after.data)['totalAmountPaid'] ?? 0);
    expect(paidAfter).toBeGreaterThan(paidBefore);
  });

  test('enforces RBAC: commercial cannot access admin/gestionnaire endpoints from mobile', async () => {
    const comAuth = await signIn('COM020', SEED_PASS);

    const forbiddenStock = await fetch(`${API_URL}/api/v2/stock/purchase-orders`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect([401, 403]).toContain(forbiddenStock.status);

    const catalog = await fetch(`${API_URL}/api/v1/articles/enabled?page=0&size=1&sort=commercialName,asc`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect(catalog.ok, `catalogue: ${catalog.status}`).toBe(true);
    const catalogBody = unwrap<{ content?: Array<Record<string, unknown>> }>(await catalog.json());
    const article = catalogBody.content?.[0];
    if (article) {
      expect(article).toHaveProperty('commercialName');
      expect(article).toHaveProperty('unitsPerPackage');
    }

    const forbiddenPayroll = await fetch(`${API_URL}/api/v2/payroll/runs`, {
      headers: { Authorization: `Bearer ${comAuth.token}` },
    });
    expect([401, 403]).toContain(forbiddenPayroll.status);

    const pricing = await api('/api/v2/tontine/pricing', comAuth.token);
    expect(pricing.ok, `tontine pricing: ${pricing.status} ${pricing.text}`).toBe(true);

    const rejections = await api('/api/v2/tontine/sync-rejections?unresolvedOnly=true&size=5', comAuth.token);
    expect(rejections.ok, `tontine sync rejections: ${rejections.status} ${rejections.text}`).toBe(true);

    const settle = await api('/api/v2/tontine/members/1/settle-without-delivery', comAuth.token, {
      method: 'POST',
      body: JSON.stringify({ reason: 'tentative commercial' }),
    });
    expect([401, 403]).toContain(settle.status);
  });

  test('une collecte tontine saisie hors ligne garde sa date à la synchronisation', async () => {
    const admin = await signIn('manager', ADMIN_PASS);
    const commercial = await signIn('COM020');
    const { clientId } = await seedCommercialCredit();
    // La session annuelle est close en fin d'année : le scénario ouvre la sienne pour tourner à toute date.
    const day = (offset: number) => new Date(Date.now() + offset * 86_400_000).toISOString().slice(0, 10);
    const tag = `MOB-${Date.now()}`;
    const session = await api('/api/v2/tontine/sessions', admin.token, {
      method: 'POST',
      body: JSON.stringify({ name: `Tontine ${tag}`, code: tag, startDate: day(-7), endDate: day(90) }),
    });
    expect(session.status, `session: ${session.status} ${session.text}`).toBe(201);
    const enroll = await api('/api/v1/tontines/members', admin.token, {
      method: 'POST',
      body: JSON.stringify({ sessionId: unwrap<{ id: number }>(session.data).id, clientId, frequency: 'DAILY', amount: 500 }),
    });
    expect(enroll.ok, `enroll: ${enroll.status} ${enroll.text}`).toBe(true);
    const memberId = unwrap<{ id: number }>(enroll.data).id;

    const boot = await api('/api/v2/mobile/sync/bootstrap?entityType=TONTINE_MEMBER&afterId=0&limit=200&snapshotCursor=0', commercial.token);
    const member = unwrap<{ items: Array<{ uid: string; serverId: number }> }>(boot.data).items
      .find((item) => item.serverId === memberId);
    expect(member, boot.text).toBeTruthy();

    const capturedOn = new Date(Date.now() - 86_400_000).toISOString().slice(0, 10);
    const push = await api('/api/v2/mobile/sync/push', commercial.token, {
      method: 'POST',
      body: JSON.stringify({
        deviceId: 'e2e-offline-date',
        mutations: [{
          mutationId: crypto.randomUUID(),
          aggregateType: 'TONTINE_COLLECTION',
          aggregateUid: crypto.randomUUID(),
          operation: 'CREATE',
          payload: {
            tontineMemberUid: member!.uid,
            amount: 500,
            cotisationDate: capturedOn,
            receivedOn: capturedOn,
            collectionDate: `${capturedOn}T12:00:00.000Z`,
          },
          dirtyFields: [],
          baseServerSeq: null,
          operationConsentCode: null,
        }],
      }),
    });
    expect(push.ok, push.text).toBe(true);

    const collections = await api(`/api/v2/tontine/collections?memberId=${memberId}&size=5`, admin.token);
    const rows = unwrapList<{ cotisationDate: string; receivedOn: string }>(collections.data);
    expect(rows[0]?.cotisationDate, collections.text).toBe(capturedOn);
    expect(rows[0]?.receivedOn).toBe(capturedOn);
  });
});
