import { randomBytes } from 'node:crypto';
import { deflateSync, crc32 } from 'node:zlib';
import { expect, Page, test } from '@playwright/test';
import { openAgency } from './helpers/agency';
import { API_URL, seedClientWithPhone } from './helpers/customer-e2e-helper';
import { onboardCustomerViaUi, rewriteCustomerApi } from './helpers/customer-ui-auth';

/** Image de taille réaliste : le serveur refuse les photos trop petites. */
function photo() {
  const chunk = (type: string, data: Buffer) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const out = Buffer.alloc(body.length + 8);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc32(body), body.length + 4);
    return out;
  };
  const header = Buffer.from([0, 0, 0, 64, 0, 0, 0, 64, 8, 2, 0, 0, 0]);
  const rows = Buffer.concat(Array.from({ length: 64 }, () => Buffer.concat([Buffer.from([0]), randomBytes(192)])));
  return {
    name: 'photo.png',
    mimeType: 'image/png',
    buffer: Buffer.concat([
      Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
      chunk('IHDR', header), chunk('IDAT', deflateSync(rows)), chunk('IEND', Buffer.alloc(0)),
    ]),
  };
}

async function fill(page: Page, testId: string, value: string) {
  const input = page.locator(`[data-testid="${testId}"]:visible input.native-input:not(.cloned-input)`);
  await input.fill(value);
  await input.blur();
}

async function lastOtp(phone: string): Promise<string> {
  const res = await fetch(`${API_URL}/api/e2e-control/otp/last?phone=${encodeURIComponent(`+228${phone}`)}`);
  return (await res.json()).code;
}

test.describe('Layer 3 Customer-Space — une journée de client @layer-3', () => {
  test.describe.configure({ mode: 'serial' });

  let page: Page;
  let agency: Awaited<ReturnType<typeof openAgency>>;
  let phone = '';
  let clientId = 0;
  const pageErrors: string[] = [];

  test.beforeAll(async ({ browser }, info) => {
    const context = await browser.newContext({
      ...info.project.use,
      geolocation: { latitude: 6.1375, longitude: 1.2123 },
      permissions: ['geolocation'],
    });
    page = await context.newPage();
    page.setDefaultTimeout(30_000);
    page.on('pageerror', (error) => pageErrors.push(error.message));
    await rewriteCustomerApi(page);
    agency = await openAgency();
    await agency.openTontineSession();
    ({ phone, clientId } = await seedClientWithPhone(agency.manager, '92'));
  });

  test.afterAll(async () => page.context().close());
  test.afterEach(() => expect(pageErrors).toEqual([]));

  test('commande refusée puis acceptée, livrée et visible dans les achats', async () => {
    test.setTimeout(240_000);
    await onboardCustomerViaUi(page, phone, '2580', 'mobile');

    const login = await (await fetch(`${API_URL}/api/customer/auth/login`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, pin: '2580' }),
    })).json();
    const catalogue = await (await fetch(`${API_URL}/api/customer/articles?size=200`, {
      headers: { Authorization: `Bearer ${login.accessToken ?? login.token}` },
    })).json();
    const article = (catalogue.content ?? catalogue.data ?? catalogue)
      .find((a: any) => a.creditSalePrice > 1000 && a.creditSalePrice < 10000);
    await agency.supply(Number(article.id), phone);
    // Solde trop faible pour la commande : le serveur doit la refuser.
    await agency.openAccount(clientId, `E2E${phone}`, 100);

    await page.goto('/catalog');
    await page.getByTestId('e2e-catalog-search').fill(article.commercialName || article.name);
    await page.getByTestId(`e2e-catalog-add-${article.id}`).click();
    await page.getByTestId('e2e-catalog-cart-btn').click();
    await page.getByTestId('e2e-cart-submit').click();
    await expect(page.getByText('dépasse le montant autorisé')).toBeVisible();
    await expect(page).toHaveURL(/\/cart$/);
    await expect(page.getByTestId(`e2e-cart-line-${article.id}`)).toBeVisible();

    const account = (await agency.call(`/api/v1/clients/${clientId}`)).accountId;
    await agency.call(`/api/v1/accounts/${account}`, 'PUT', {
      id: account, clientId, accountNumber: `E2E${phone}`, accountBalance: 100000, status: 'ACTIF',
    });
    await page.getByTestId('e2e-cart-submit').click();
    await expect(page.getByTestId('e2e-order-reference')).toHaveText(/^CMD-\d+$/);
    const orderId = Number((await page.getByTestId('e2e-order-reference').innerText()).replace('CMD-', ''));

    // Le client suit sa commande à chaque geste de l'agence.
    await page.getByTestId('e2e-order-follow').click();
    await page.getByTestId(`e2e-order-row-${orderId}`).click();
    await expect(page.getByTestId('e2e-order-status')).toHaveText('En attente');

    await agency.call('/api/v1/orders/status', 'PATCH', { orderIds: [orderId], newStatus: 'ACCEPTED' });
    await page.reload();
    await expect(page.getByTestId('e2e-order-status')).toHaveText(/Acceptée|Prête/);
    await expect(page.getByTestId('e2e-order-steps')).toContainText("Acceptée par l'agence");
    await agency.call(`/api/v1/orders/${orderId}/sell`, 'POST');
    await page.reload();
    await expect(page.getByTestId('e2e-order-status')).toHaveText('Livrée');
    await expect(page.getByTestId('e2e-order-steps')).toContainText('Livrée');
    await page.goto('/purchases');
    await page.locator('[data-testid^="e2e-purchase-row-"]:visible').first().click();
    const total = article.creditSalePrice;
    await expect(page.getByText(`0/${Math.ceil(total / 200)} mises`)).toBeVisible();
  });

  test('paiement déclaré, validé par l’agence et déduit du reste à payer', async () => {
    await page.locator('ion-button:visible, a:visible', { hasText: 'Payer 1 mise' }).first().click();
    await page.locator('input[type="file"]').first().setInputFiles(photo());
    await fill(page, 'e2e-payment-phone', '90112233');
    await fill(page, 'e2e-payment-amount', '200');
    await fill(page, 'e2e-payment-reference', `TX-${phone}`);
    await page.getByTestId('e2e-payment-submit').click();
    await expect(page.getByTestId('e2e-payment-success')).toBeVisible();

    const pending = await agency.call('/api/v1/customer-mobile-money-submissions?size=50');
    const mine = (pending.content ?? pending).find((s: any) => s.clientId === clientId);
    await agency.call(`/api/v1/customer-mobile-money-submissions/${mine.id}/validate`, 'POST');
    await page.goto('/purchases');
    await page.locator('[data-testid^="e2e-purchase-row-"]:visible').first().click();
    await expect(page.getByText(/^1\/\d+ mises$/)).toBeVisible();
  });

  test('tontine demandée, acceptée puis cotisée', async () => {
    await page.goto('/tontines/join');
    await page.getByTestId('e2e-tontine-stake-200').click();
    await page.getByTestId('e2e-tontine-join-submit').click();
    await expect(page.getByTestId('e2e-tontine-join-success')).toBeVisible();

    const requests = await agency.call('/api/v2/tontine/membership-requests?status=PENDING&size=50');
    const mine = (requests.content ?? requests).find((r: any) => r.clientId === clientId);
    await agency.call(`/api/v2/tontine/membership-requests/${mine.id}/decision`, 'POST',
      { approve: true, assignedCommercialUsername: 'ges003' });

    await page.goto('/tontines');
    await page.getByTestId('e2e-tontine-pay-btn').click();
    await page.locator('input[type="file"]').first().setInputFiles(photo());
    const inputs = page.locator('ion-input:visible input.native-input:not(.cloned-input)');
    await expect(inputs.first()).toBeVisible();
    for (let i = 0; i < (await inputs.count()); i++) {
      if (await inputs.nth(i).inputValue()) continue;
      const type = await inputs.nth(i).getAttribute('type');
      await inputs.nth(i).fill(type === 'number' ? '200' : type === 'tel' ? '90112233' : `TT-${phone}`);
    }
    await page.locator('ion-button:visible', { hasText: 'Soumettre' }).click();
    await expect(page.getByText('Paiement soumis !')).toBeVisible();

    const pending = await agency.call('/api/v1/customer-tontine-mm-submissions?size=50');
    const payment = (pending.content ?? pending).find((s: any) => s.clientId === clientId);
    await agency.call(`/api/v1/customer-tontine-mm-submissions/${payment.id}/validate`, 'POST');
    await page.goto('/tontines');
    await page.locator('[data-testid^="e2e-tontine-row-"]:visible').first().click();
    await expect(page.getByText(/1 collecte · 200 FCFA/)).toBeVisible();
    await page.goto('/notifications');
    await expect(page.getByText('Cotisation validée')).toBeVisible();
  });

  test('code secret oublié puis reconnexion', async () => {
    await page.goto('/profile');
    await page.getByText('Se déconnecter').last().click();
    await fill(page, 'e2e-auth-phone-input', phone);
    await page.getByTestId('e2e-auth-phone-submit').click();
    await fill(page, 'e2e-auth-pin-input', '9999');
    await page.getByTestId('e2e-auth-pin-submit').click();
    await expect(page.getByText('Code PIN incorrect.')).toBeVisible();
    await page.getByTestId('e2e-auth-forgot-pin').click();
    await expect(page.getByTestId('e2e-auth-otp-input')).toBeVisible();
    await fill(page, 'e2e-auth-otp-input', await lastOtp(phone));
    await page.getByTestId('e2e-auth-otp-submit').click();
    await fill(page, 'e2e-auth-reset-pin-input', '3691');
    await fill(page, 'e2e-auth-reset-pin-confirm', '3691');
    await page.getByTestId('e2e-auth-reset-pin-submit').click();
    await expect(page.getByTestId('e2e-home-page')).toBeVisible();
  });

  test('un visiteur s’inscrit et comprend que son compte est en attente', async () => {
    await page.context().clearCookies();
    await page.evaluate(() => { localStorage.clear(); sessionStorage.clear(); });
    const newPhone = `93${phone.slice(2)}`;
    await page.goto('/auth');
    await fill(page, 'e2e-auth-phone-input', newPhone);
    await page.getByTestId('e2e-auth-phone-submit').click();
    await page.getByRole('checkbox').or(page.locator('ion-checkbox')).first().click();
    await page.locator('ion-button:visible, button:visible', { hasText: /^\s*Continuer\s*$/ }).last().click();
    await expect(page.getByTestId('e2e-auth-otp-input')).toBeVisible();
    await fill(page, 'e2e-auth-otp-input', await lastOtp(newPhone));
    await page.getByTestId('e2e-auth-otp-submit').click();

    const chooser = page.waitForEvent('filechooser');
    await page.getByTestId('e2e-auth-register-photo-btn').click();
    await (await chooser).setFiles(photo());
    await fill(page, 'e2e-auth-register-firstname', 'Visiteur');
    await fill(page, 'e2e-auth-register-lastname', 'Nouveau');
    await fill(page, 'e2e-auth-register-address', 'Tokoin, Lome');
    await fill(page, 'e2e-auth-register-dob', '1990-05-12');
    await fill(page, 'e2e-auth-register-occupation', 'Commercante');
    await page.locator('.locality-trigger:visible').click();
    await page.locator('.locality-sheet__option:visible').first().click();
    await page.getByTestId('e2e-auth-register-continue').click();
    await fill(page, 'e2e-auth-register-pin', '1593');
    await fill(page, 'e2e-auth-register-pin-confirm', '1593');
    await page.getByTestId('e2e-auth-register-submit').click();
    await expect(page.getByText('Compte en attente de validation').first()).toBeVisible();

    await page.goto('/orders');
    await expect(page.getByTestId('e2e-orders-empty')).toBeVisible();
    await page.goto('/tontines');
    await expect(page.getByTestId('e2e-tontines-error')).toContainText('en attente de validation');
    await page.goto('/catalog');
    await expect(page.getByTestId('e2e-catalog-error')).toContainText('en attente de validation');
  });
});
