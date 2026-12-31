import { expect, Page, test } from '@playwright/test';
import { randomBytes } from 'crypto';
import { crc32, deflateSync } from 'zlib';
import { api, loginCommercial, routeBackend, runSync, seedCommercialCredit, signIn, unwrap, unwrapList, ADMIN_PASS, SEED_PASS } from './helpers/commercial';

/** Une journée de commercial, enchaînée à l'écran dans la même application : chaque étape s'appuie sur la précédente. */
/** Une image PNG de taille réaliste : le serveur ignore les fichiers de moins d'environ 1 Ko. */
const PHOTO = noisePng(64);

function noisePng(side: number): Buffer {
  const chunk = (type: string, data: Buffer) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const out = Buffer.alloc(8 + body.length);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc32(body), 4 + body.length);
    return out;
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(side, 0);
  header.writeUInt32BE(side, 4);
  header.set([8, 2, 0, 0, 0], 8);
  const pixels = randomBytes(side * (side * 3 + 1));
  for (let row = 0; row < side; row++) pixels[row * (side * 3 + 1)] = 0;
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', header),
    chunk('IDAT', deflateSync(pixels)),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

const suffix = Array.from(String(Date.now()).slice(-6), (d) => 'ABCDEFGHIJ'[Number(d)]).join('');
const client = { firstname: 'Ama', lastname: `Jour${suffix}`, phone: `91${String(Date.now()).slice(-6)}`, card: `TG${String(Date.now()).slice(-8)}` };

async function takePhoto(page: Page, button: import('@playwright/test').Locator): Promise<void> {
  const chooser = page.waitForEvent('filechooser', { timeout: 15_000 });
  await button.click();
  await (await chooser).setFiles({ name: 'photo.png', mimeType: 'image/png', buffer: PHOTO });
}

/** Retour à l'accueil, quel que soit l'écran courant. */
async function home(page: Page) {
  await page.getByTestId('e2e-tab-dashboard').evaluate((el: HTMLElement) => el.click());
  await expect(page.getByTestId('e2e-action-new-client')).toBeVisible({ timeout: 15_000 });
}

/** Mot de passe demandé avant la première opération de la journée, saisi par de vrais clics. */
async function confirmDay(page: Page) {
  const gate = page.locator('ion-modal').filter({ hasText: 'Démarrage des opérations' });
  await gate.locator('input').click({ timeout: 10_000 });
  await gate.locator('input').fill(SEED_PASS);
  await gate.getByRole('button', { name: 'CONTINUER' }).click({ timeout: 10_000 });
  // Le code à recopier est aussi rappelé dans le champ (« Ex. XXXXXX »).
  const codeField = gate.locator('input[placeholder^="Ex."]');
  const code = (await codeField.getAttribute('placeholder', { timeout: 10_000 }))!.replace('Ex. ', '');
  await codeField.fill(code);
  await gate.locator('ion-checkbox').click();
  await gate.getByRole('button', { name: /Démarrer mes opérations/i }).click({ timeout: 10_000 });
  await expect(gate).toBeHidden({ timeout: 30_000 });
}

/** Le montant de l'opération est ressaisi pour la valider. */
async function confirmAmount(page: Page) {
  const modal = page.locator('ion-modal').filter({ hasText: 'Confirmation du montant' });
  const field = modal.locator('input');
  await field.fill((await field.getAttribute('placeholder'))!.replace(/\D/g, ''), { timeout: 15_000 });
  await modal.getByRole('button', { name: 'Confirmer' }).click();
  await expect(modal).toBeHidden({ timeout: 30_000 });
}

/** Le mot de passe du jour n'est demandé qu'à la première opération après la connexion. */
async function confirmDayIfAsked(page: Page) {
  const asked = await page.getByRole('button', { name: 'Démarrer mes opérations' }).waitFor({ timeout: 4_000 })
    .then(() => true, () => false);
  if (asked) await confirmDay(page);
}

/** Ventes du nouveau client connues du serveur. */
async function serverSales() {
  const manager = await signIn('manager', ADMIN_PASS);
  const found = await api('/api/v1/credits?page=0&size=100&sort=id,desc', manager.token);
  return unwrapList<{ id: number; totalAmount: number; totalAmountRemaining: number; client?: { id: number; lastname: string } }>(found.data)
    .filter((credit) => credit.client?.lastname.toLowerCase() === client.lastname.toLowerCase());
}

/** La session annuelle finit le 30 novembre : sa fin est repoussée pour que la journée tourne à toute date. */
async function openTontineSession() {
  const manager = await signIn('manager', ADMIN_PASS);
  const current = await api('/api/v1/tontines/sessions/current', manager.token);
  expect(current.status, current.text).toBe(200);
  const session = unwrap<{ startDate: string }>(current.data);
  const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
  const updated = await api('/api/v1/tontines/sessions/current', manager.token, {
    method: 'PUT',
    body: JSON.stringify({ startDate: session.startDate, endDate }),
  });
  expect(updated.status, updated.text).toBe(200);
}

test.describe('Layer 3 Mobile — Journée complète d’un commercial @layer-3', () => {
  test.describe.configure({ mode: 'serial' });

  let page: Page;
  let setOffline: (value: boolean) => Promise<void>;
  const syncProblems: string[] = [];

  test.beforeAll(async ({ browser }, info) => {
    const context = await browser.newContext({
      ...info.project.use,
      geolocation: { latitude: 6.1375, longitude: 1.2123 },
      permissions: ['geolocation'],
    });
    page = await context.newPage();
    // La fenêtre caméra web ne se pilote pas : sans elle, Capacitor passe par un choix de fichier.
    await page.addInitScript(() => {
      const get = customElements.get.bind(customElements);
      customElements.get = (name: string) => (/^pwa-(camera|action)/.test(name) ? undefined : get(name));
    });
    page.on('console', (message) => {
      if (/SyncEngine.*failed|constraint failed|within a transaction|no such column|datatype mismatch/i.test(message.text())) {
        syncProblems.push(message.text().slice(0, 300));
      }
    });
    setOffline = await routeBackend(page);
    await seedCommercialCredit();
    await openTontineSession();
  });

  test.afterAll(async () => page.context().close());

  test.afterEach(() => expect(syncProblems).toEqual([]));

  test('matin : connexion et première synchronisation', async () => {
    test.setTimeout(240_000);
    await loginCommercial(page);
    const commercial = await signIn('COM020');
    if (unwrap<boolean>((await api('/api/v1/cash-desks/is-opened', commercial.token)).data) !== true) {
      await api('/api/v1/cash-desks/open', commercial.token);
    }
    await runSync(page);
  });

  test('nouveau client saisi hors ligne, avec ses photos et sa position', async () => {
    test.setTimeout(240_000);
    await setOffline(true);
    await page.getByTestId('e2e-action-new-client').click();
    const form = page.locator('app-new-client');
    await takePhoto(page, form.getByText('Prendre une photo', { exact: true }));
    await form.locator('ion-input[formControlName="firstname"] input').fill(client.firstname);
    await form.locator('ion-input[formControlName="lastname"] input').fill(client.lastname);
    await form.locator('ion-input[formControlName="dateOfBirth"] input').fill('1990-05-15');
    await form.locator('ion-input[formControlName="occupation"] input').fill('Commercant');
    await form.locator('ion-input[formControlName="phone"] input').fill(client.phone);
    await form.locator('ion-select[formControlName="cardType"]').click();
    await page.locator('ion-popover ion-item').first().click();
    await form.locator('ion-input[formControlName="cardID"] input').fill(client.card);
    await takePhoto(page, form.getByText('Prendre une photo de la pièce'));
    // Dépôt à l'ouverture : le serveur limite le crédit à six fois ce solde.
    await form.locator('ion-input[formControlName="balance"] input').fill('100000');
    await form.locator('ion-input[formControlName="address"] input').fill('Tokoin, Lome');
    await form.locator('ion-input[formControlName="quarter"]').click();
    await page.locator('ion-modal ion-item[button], ion-modal ion-list ion-item').first().click();
    // Saisie manuelle : la lecture du GPS se vérifie sur téléphone.
    await form.locator('.gps-toggle', { hasText: 'Saisie manuelle' }).locator('ion-toggle').click();
    await form.locator('ion-input[formControlName="latitude"] input').fill('6.1375');
    await form.locator('ion-input[formControlName="longitude"] input').fill('1.2123');
    await page.getByTestId('e2e-new-client-submit').click();
    await expect(page.getByText('Client enregistré avec succès')).toBeVisible({ timeout: 30_000 });
    await page.locator('ion-alert').getByRole('button', { name: 'OK' }).click();
    await expect(page.locator('ion-alert')).toHaveCount(0, { timeout: 10_000 });
  });

  test('retour du réseau : le client part au serveur avec ses deux photos', async () => {
    test.setTimeout(240_000);
    await setOffline(false);
    await page.getByTestId('e2e-tab-dashboard').evaluate((el: HTMLElement) => el.click());
    await expect(page.getByTestId('e2e-action-new-client')).toBeVisible({ timeout: 15_000 });
    await runSync(page);

    const manager = await signIn('manager', ADMIN_PASS);
    const found = await api(`/api/v1/clients?username=COM020&page=0&size=200&sort=id,desc`, manager.token);
    const row = unwrapList<{ id: number; lastname: string }>(found.data).find((c) => c.lastname.toLowerCase() === client.lastname.toLowerCase());
    expect(row, `client absent du serveur : ${found.status} ${found.text.slice(0, 200)}`).toBeTruthy();
    await expect
      .poll(async () => {
        const size = async (kind: string) => (await api(`/api/v1/clients/${kind}/${row!.id}`, manager.token)).text.length > 5_000;
        return [await size('card-photo'), await size('profil-photo')];
      }, { timeout: 30_000, message: 'photos reçues par le serveur [pièce, profil]' })
      .toEqual([true, true]);
  });

  test('vente à crédit au nouveau client', async () => {
    test.setTimeout(240_000);
    await home(page);
    await page.locator('.action-card').first().click();
    const sale = page.locator('app-new-distribution');
    await sale.locator('.select-client-button').click();
    await page.locator('ion-modal').getByText(client.lastname, { exact: false }).first().click();
    for (let unit = 0; unit < 4; unit++) await sale.locator('.qty-btn').nth(1).click();
    await sale.locator('.confirm-button').click();
    await page.getByRole('button', { name: 'OK', exact: true }).click();
    await confirmDay(page);
    await confirmAmount(page);
    await expect.poll(() => serverSales(), { timeout: 45_000, message: 'vente reçue par le serveur' }).toHaveLength(1);
    await expect(page.getByText('Aperçu du Reçu')).toBeVisible({ timeout: 20_000 });
    await page.getByRole('button', { name: 'FERMER' }).click();
    await expect(page).toHaveURL(/tabs\/distributions$/, { timeout: 20_000 });
  });

  test('encaissement hors ligne avec un trop-perçu, puis envoi : le reliquat n’est compté qu’une fois', async () => {
    test.setTimeout(240_000);
    await home(page);
    await setOffline(true);
    await page.getByTestId('e2e-action-recovery').click();
    await page.getByRole('button', { name: 'Sélectionner un Client' }).click();
    await page.locator('ion-searchbar input[placeholder="Rechercher un client actif..."]').fill(client.lastname);
    await page.locator('.client-item', { hasText: client.lastname.toUpperCase() }).or(page.locator('.client-item', { hasText: client.lastname })).first().click();
    await page.getByRole('button', { name: 'Sélectionner ce crédit' }).click();
    await page.locator('.mise-chip').first().click();
    const recovery = page.locator('app-recovery');
    const amount = 200; // une mise ; le client remet 100 de plus
    await recovery.locator('.received-input-item input').fill(String(amount + 100));
    await page.getByRole('button', { name: 'CONFIRMER LE RECOUVREMENT' }).click();
    await confirmAmount(page);
    await expect(page.getByText('Aperçu du Reçu')).toBeVisible({ timeout: 30_000 });
    await page.getByRole('button', { name: 'FERMER' }).click();

    await setOffline(false);
    await recovery.locator('ion-header ion-button').first().click();
    await home(page);
    await runSync(page);
    const manager = await signIn('manager', ADMIN_PASS);
    const sale = (await serverSales())[0];
    await expect
      .poll(async () => (await serverSales())[0].totalAmount - (await serverSales())[0].totalAmountRemaining,
        { timeout: 45_000, message: 'encaissement reçu par le serveur' })
      .toBe(amount);
    // 100 remis en trop : le serveur doit les compter une seule fois.
    const reliquats = await api('/api/v1/mobiles/reliquats?commercial=COM020&page=0&size=100', manager.token);
    const rows = unwrapList<{ clientId: number; totalAmount: number }>(reliquats.data)
      .filter((row) => row.clientId === sale.client!.id);
    expect(rows.map((row) => row.totalAmount)).toEqual([100]);
  });

  test('commande du nouveau client', async () => {
    test.setTimeout(120_000);
    await page.getByTestId('e2e-tab-dashboard').evaluate((el: HTMLElement) => el.click());
    await page.getByText('Distributions', { exact: true }).last().click();
    await page.getByText('Nouvelle Commande').click();
    const order = page.locator('app-new-order');
    await order.locator('.select-client-button').click();
    await page.locator('ion-modal').getByText(client.lastname, { exact: false }).first().click();
    await order.locator('.qty-btn').nth(1).click();
    await order.locator('ion-footer ion-button').first().click();
    await confirmAmount(page);
    const manager = await signIn('manager', ADMIN_PASS);
    await expect.poll(async () => {
      const found = await api(`/api/v1/orders/by-client/${(await serverSales())[0].client!.id}`, manager.token);
      return unwrapList(found.data).length;
    }, { timeout: 60_000 }).toBe(1);
    const total = page.locator('app-receipt-order-lines .grand b');
    await expect(total).toHaveCSS('color', 'rgb(255, 255, 255)');
    await page.locator('ion-modal').getByRole('button', { name: /fermer/i }).last().click();
    await expect(page).toHaveURL(/tabs\/orders$/);
  });

  test('tontine hors ligne : inscription du nouveau client et première cotisation, puis envoi', async () => {
    test.setTimeout(240_000);
    await home(page);
    await setOffline(true);
    await page.getByTestId('e2e-action-tontine').click({ timeout: 15_000 });
    await expect(page.locator('app-tontine-dashboard')).toContainText('Session annuelle');
    await page.locator('app-tontine-dashboard ion-fab-button').click({ timeout: 15_000 });

    const registration = page.locator('app-member-registration');
    await registration.locator('.client-selector-card').click();
    await page.locator('ion-modal').getByText(client.lastname, { exact: false }).first().click();
    await registration.locator('ion-input[formcontrolname="amount"] input').fill('500');
    await registration.locator('ion-footer ion-button').click();
    await confirmDayIfAsked(page);
    await page.locator('ion-alert').getByRole('button', { name: 'OK' }).click();

    // La cotisation s'enchaîne sur le membre qui n'existe encore que sur le téléphone.
    const dashboard = page.locator('app-tontine-dashboard');
    await dashboard.getByText('Tous', { exact: true }).click();
    await expect(dashboard).toContainText('Quotidien');
    await dashboard.getByText(client.lastname, { exact: false }).first().click();
    await page.getByTestId('e2e-member-record-collection').click();
    const collection = page.locator('app-collection-recording');
    await collection.getByTestId('e2e-tontine-collection-amount').locator('input').fill('500');
    await collection.getByTestId('e2e-tontine-collection-submit').click();
    await confirmDayIfAsked(page);
    await confirmAmount(page);
    const receipt = page.locator('ion-modal').filter({ hasText: 'REÇU TONTINE' });
    await expect(receipt).toContainText('Quotidien');
    await receipt.getByRole('button', { name: /fermer/i }).last().click();

    await setOffline(false);
    await page.locator('app-member-detail ion-header ion-button').first().click();
    await page.locator('app-tontine-dashboard button[aria-label="Retour"]').click();
    await home(page);
    await runSync(page);

    const manager = await signIn('manager', ADMIN_PASS);
    await expect.poll(async () => {
      const found = await api('/api/v1/tontines/members?page=0&size=100&sort=id,desc', manager.token);
      return unwrapList<{ totalContribution: number; client?: { lastname: string } }>(found.data)
        .filter((member) => member.client?.lastname.toLowerCase() === client.lastname.toLowerCase())
        .map((member) => member.totalContribution);
    }, { timeout: 60_000 }).toEqual([500]);
    expect(syncProblems).toEqual([]);
  });

  test('demande de stock livrée par le magasin, puis rapport du jour', async () => {
    test.setTimeout(240_000);
    await home(page);
    // La carte « Stock » dépend d'un interrupteur Firebase, fermé en web : l'écran est ouvert par son adresse.
    await page.evaluate(() => {
      history.pushState({}, '', '/tabs/stock');
      dispatchEvent(new PopStateEvent('popstate'));
    });
    await page.locator('#fab-new-standard-request').click({ timeout: 15_000 });
    const form = page.locator('app-stock-operation-create');
    await form.locator('.add-article-btn').click();
    // Dans les données de test, le magasin n'a que des SUPER 8.
    await page.locator('ion-modal ion-searchbar input').fill('SUPER 8');
    const article = page.locator('ion-modal ion-item').filter({ hasText: /Dispo magasin : [1-9]/ }).first();
    await expect(article).toBeVisible({ timeout: 15_000 });
    await article.click();
    await form.locator('.submit-btn').click();

    const manager = await signIn('manager', ADMIN_PASS);
    let requestId = 0;
    await expect.poll(async () => {
      const found = await api('/api/v2/commercial-stock-requests?page=0&size=100', manager.token);
      const mine = unwrapList<{ id: number; status: string; commercialUsername: string }>(found.data)
        .filter((request) => request.commercialUsername?.toUpperCase() === 'COM020' && request.status === 'CREATED');
      requestId = mine[0]?.id ?? 0;
      return mine.length;
    }, { timeout: 60_000 }).toBeGreaterThan(0);
    for (const step of ['validate', 'deliver']) {
      const done = await api(`/api/v2/commercial-stock-requests/${requestId}/${step}`, manager.token, { method: 'POST' });
      expect(done.status, `${step} ${done.text}`).toBe(200);
    }

    await home(page);
    await page.locator('.action-card').filter({ hasText: /Rapport/i }).click();
    const report = page.locator('app-rapport-journalier');
    // D'autres parcours peuvent avoir saisi le même jour : les compteurs sont au moins à un.
    await expect(report).toContainText(/[1-9]\d* recouvrements/, { timeout: 15_000 });
    await expect(report).toContainText(/[1-9]\d* collectes/);
    await expect(report).toContainText('Reliquats conservés');
  });
});

