import { expect, Page, test } from '@playwright/test';
import { randomBytes } from 'crypto';
import { crc32, deflateSync } from 'zlib';
import { api, loginCommercial, routeBackend, runSync, seedCommercialCredit, signIn, unwrap, unwrapList, ADMIN_PASS } from './helpers/commercial';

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
      if (/SyncEngine.*failed|constraint failed|no such column|datatype mismatch/i.test(message.text())) {
        syncProblems.push(message.text().slice(0, 300));
      }
    });
    setOffline = await routeBackend(page);
    await seedCommercialCredit();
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
});
