import { expect, Page, test } from '@playwright/test';
import { api, loginCommercial, routeBackend, runSync, seedCommercialCredit, signIn, unwrap, unwrapList, ADMIN_PASS, SEED_PASS } from './helpers/commercial';

/** Plusieurs sessions de tontine la même année : le commercial travaille dans celle qu'il a choisie. */
test.describe('Layer 3 Mobile — Tontine multi-session @layer-3', () => {
  test.describe.configure({ mode: 'serial' });

  let page: Page;
  let setOffline: (value: boolean) => Promise<void>;
  let first: { clientId: number; lastName: string };
  let second: { clientId: number; lastName: string };
  let extra: { id: number; name: string };

  async function confirmDayIfAsked() {
    const gate = page.locator('ion-modal').filter({ hasText: 'Démarrage des opérations' });
    const asked = await gate.locator('input').first().waitFor({ timeout: 4_000 }).then(() => true, () => false);
    if (!asked) return;
    await gate.locator('input').fill(SEED_PASS);
    await gate.getByRole('button', { name: 'CONTINUER' }).click();
    const codeField = gate.locator('input[placeholder^="Ex."]');
    await codeField.fill((await codeField.getAttribute('placeholder'))!.replace('Ex. ', ''));
    await gate.locator('ion-checkbox').click();
    await gate.getByRole('button', { name: /Démarrer mes opérations/i }).click();
    await expect(gate).toBeHidden({ timeout: 30_000 });
  }

  const dashboard = () => page.locator('app-tontine-dashboard');
  const sessionSwitch = () => dashboard().locator('.session-switch');

  async function serverMembers(sessionId: number) {
    const manager = await signIn('manager', ADMIN_PASS);
    const found = await api(`/api/v1/tontines/sessions/${sessionId}/members?size=100`, manager.token);
    expect(found.status, found.text).toBe(200);
    return unwrapList<{ client?: { id: number }; clientId?: number; totalContribution?: number }>(found.data);
  }

  test.beforeAll(async ({ browser }, info) => {
    test.setTimeout(240_000);
    const context = await browser.newContext({
      ...info.project.use,
      geolocation: { latitude: 6.1375, longitude: 1.2123 },
      permissions: ['geolocation'],
    });
    page = await context.newPage();
    page.setDefaultTimeout(30_000);
    setOffline = await routeBackend(page);

    first = await seedCommercialCredit();
    second = await seedCommercialCredit();
    const manager = await signIn('manager', ADMIN_PASS);
    const current = unwrap<{ startDate: string }>((await api('/api/v1/tontines/sessions/current', manager.token)).data);
    const start = new Date().toISOString().slice(0, 10);
    const end = new Date(Date.now() + 60 * 86_400_000).toISOString().slice(0, 10);
    await api('/api/v1/tontines/sessions/current', manager.token, {
      method: 'PUT', body: JSON.stringify({ startDate: current.startDate, endDate: end }),
    });
    const created = await api('/api/v2/tontine/sessions', manager.token, {
      method: 'POST', body: JSON.stringify({ name: `Rentree ${Date.now() % 100000}`, startDate: start, endDate: end }),
    });
    expect(created.status, created.text).toBe(201);
    extra = unwrap<{ id: number; name: string }>(created.data);
    const member = await api('/api/v1/tontines/members', manager.token, {
      method: 'POST', body: JSON.stringify({ sessionId: extra.id, clientId: first.clientId, frequency: 'DAILY', amount: 500 }),
    });
    expect(member.status, member.text).toBe(201);
    await loginCommercial(page);
  });

  test.afterAll(async () => page.context().close());

  test('la session choisie reste courante après la fiche d’un membre', async () => {
    await page.getByTestId('e2e-action-tontine').click();
    await expect(sessionSwitch()).toContainText('Session annuelle');
    await sessionSwitch().click();
    await page.locator('ion-action-sheet').getByRole('button', { name: extra.name }).click();
    await expect(sessionSwitch()).toContainText(extra.name);
    await dashboard().getByText('Tous', { exact: true }).click();
    await expect(dashboard()).toContainText('En cours');
    await dashboard().getByText(first.lastName, { exact: false }).first().click();
    await expect(page.locator('app-member-detail')).toContainText('Quotidien');
    await page.goBack();
    await expect(sessionSwitch()).toContainText(extra.name);
  });

  test('inscription et cotisation hors ligne dans la session choisie', async () => {
    test.setTimeout(240_000);
    await setOffline(true);
    await dashboard().locator('ion-fab-button').click();
    const registration = page.locator('app-member-registration');
    await registration.locator('.client-selector-card').click();
    // Le commercial peut avoir beaucoup de clients : on cherche, comme sur le terrain.
    await page.locator('ion-modal ion-searchbar input').fill(second.lastName);
    await page.locator('ion-modal').getByText(second.lastName, { exact: false }).first().click();
    await registration.locator('ion-input[formcontrolname="amount"] input').fill('500');
    await registration.locator('ion-footer ion-button').click();
    await confirmDayIfAsked();
    await page.locator('ion-alert').getByRole('button', { name: 'OK' }).click();

    await expect(sessionSwitch()).toContainText(extra.name);
    await dashboard().getByText(second.lastName, { exact: false }).first().click();
    await page.getByTestId('e2e-member-record-collection').click();
    const collection = page.locator('app-collection-recording');
    await collection.getByTestId('e2e-tontine-collection-amount').locator('input').fill('500');
    await collection.getByTestId('e2e-tontine-collection-submit').click();
    await confirmDayIfAsked();
    const modal = page.locator('ion-modal').filter({ hasText: 'Confirmation du montant' });
    await modal.locator('input').fill('500');
    await modal.getByRole('button', { name: 'Confirmer' }).click();
    await page.locator('ion-modal').filter({ hasText: 'REÇU TONTINE' }).getByRole('button', { name: /fermer/i }).last().click();

    await setOffline(false);
    await page.locator('app-member-detail ion-header ion-button').first().click();
    await expect(sessionSwitch()).toContainText(extra.name);
    await page.getByTestId('e2e-tab-dashboard').evaluate((el: HTMLElement) => el.click());
    await runSync(page);
    await expect.poll(async () => (await serverMembers(extra.id)).length, { timeout: 60_000 }).toBe(2);
  });

  test('retour à l’annuelle, puis les deux inscriptions au rapport du jour', async () => {
    await page.getByTestId('e2e-tab-dashboard').evaluate((el: HTMLElement) => el.click());
    await page.getByTestId('e2e-action-tontine').click();
    await expect(sessionSwitch()).toContainText(extra.name);
    await sessionSwitch().click();
    await page.locator('ion-action-sheet').getByRole('button', { name: /Session annuelle/ }).click();
    await expect(sessionSwitch()).toContainText('Session annuelle');
    await expect(dashboard()).not.toContainText(second.lastName);

    // Le rapport du jour reprend les inscriptions de toutes les sessions.
    await page.goBack();
    await expect(page.getByTestId('e2e-action-new-client')).toBeVisible({ timeout: 15_000 });
    await page.locator('.action-card:visible').filter({ hasText: /Rapport/i }).click();
    const report = page.locator('app-rapport-journalier');
    await report.locator('ion-segment-button[value="tontine-membres"]').click();
    await expect(report).toContainText(second.lastName);
  });
});
