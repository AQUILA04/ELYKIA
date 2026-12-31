import { workingAgencyHeader } from '../../../frontend/e2e/fixtures/working-agency';
import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';
const ADMIN_PASS = process.env['E2E_ADMIN_PASSWORD'] ?? SEED_PASS;

async function signIn(username: string, password = SEED_PASS): Promise<{ token: string; roles: string[] }> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return {
    token: String(inner['accessToken'] ?? inner['token']),
    roles: Array.isArray(inner['roles']) ? (inner['roles'] as string[]) : [],
  };
}

function unwrap<T>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in (payload as Record<string, unknown>)) {
    const inner = (payload as { data: T }).data;
    if (inner !== undefined) return inner;
  }
  return payload as T;
}

function unwrapList<T>(payload: unknown): T[] {
  const inner = unwrap<unknown>(payload);
  if (Array.isArray(inner)) return inner as T[];
  if (inner && typeof inner === 'object' && 'content' in (inner as Record<string, unknown>)) {
    const content = (inner as Record<string, unknown>)['content'];
    if (Array.isArray(content)) return content as T[];
  }
  return [];
}

async function api(path: string, token: string, init: RequestInit = {}): Promise<{ ok: boolean; status: number; data: unknown; text: string }> {
  const write = !!init.method && init.method !== 'GET';
  const res = await fetch(`${API_URL}${path}`, {
    ...init,
    headers: {
      ...(write ? await workingAgencyHeader(API_URL, token) : {}),
      Authorization: `Bearer ${token}`,
      ...(init.body && !(init.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
      ...(init.headers ?? {}),
    },
  });
  const text = await res.text();
  let data: unknown = text;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { ok: res.ok, status: res.status, data, text };
}

/** Prépare un client + crédit INPROGRESS du commercial COM020 (la couche 3 CI part d'une base vide). */
async function seedCommercialCredit(): Promise<{ clientId: number; lastName: string; creditId: number }> {
  const admin = await signIn('manager', ADMIN_PASS);
  const ges = await signIn('ges003', process.env['E2E_GES003_PASSWORD'] ?? SEED_PASS);

  await api('/api/v1/accounting-days/open', admin.token, { method: 'POST' });

  const agencies = unwrapList<{ id: number; code?: string }>((await api('/api/v1/agencies?page=0&size=50', admin.token)).data);
  const agency = agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0];
  expect(agency?.id, 'agency DEFAULT introuvable').toBeTruthy();
  const agencyId = agency!.id;
  const articlesRes = await api(`/api/v1/articles/enabled?agencyId=${agencyId}&size=20`, admin.token);
  expect(articlesRes.ok, articlesRes.text).toBe(true);
  const articles = unwrapList<{ id: number; purchasePrice?: number }>(articlesRes.data);
  const article = articles[0];
  expect(article?.id, 'aucun article actif pour l’agence').toBeTruthy();

  const rules = unwrap<{ idCardTypes?: Array<{ code: string; active?: boolean }> }>(
    (await api('/api/v1/clients/validation-rules', admin.token)).data,
  );
  const cardType = rules.idCardTypes?.find((t) => t.active !== false)?.code ?? 'CNI';
  const locs = unwrap<Array<{ name: string }>>((await api('/api/v1/localities/all', admin.token)).data);
  let quarter = locs[0]?.name;
  if (!quarter) {
    const createdLoc = await api('/api/v1/localities', admin.token, {
      method: 'POST',
      body: JSON.stringify({ name: `LOC_MOB_${Date.now().toString().slice(-4)}` }),
    });
    quarter = unwrap<{ name: string }>(createdLoc.data).name;
  }

  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  let seed = Date.now();
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += letters[seed % letters.length];
    seed = Math.floor(seed / letters.length);
  }
  const lastName = `Mob${suffix}`;
  const phone = `90${String(Date.now()).slice(-6)}`;
  const cardID = `TG${Date.now().toString().slice(-8)}`;
  const tinyPng = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
  const clientRes = await api('/api/v1/clients', admin.token, {
    method: 'POST',
    body: JSON.stringify({
      firstname: 'Kofi',
      lastname: lastName,
      address: 'Tokoin, Lome',
      phone,
      cardID,
      cardType,
      dateOfBirth: '1990-05-15',
      IDDoc: tinyPng,
      profilPhoto: tinyPng,
      collector: 'COM020',
      tontineCollector: 'COM020',
      quarter,
      occupation: 'Commercant',
      clientType: 'CLIENT',
      phoneVerifiedWithClient: true,
      source: 'WEB',
      latitude: 6.1375,
      longitude: 1.2123,
    }),
  });
  expect(clientRes.ok, `client seed failed: ${clientRes.status} ${clientRes.text}`).toBe(true);
  const createdClient = unwrap<{ id: number; activationStatus?: string }>(clientRes.data);
  const clientId = createdClient.id;
  let activationStatus = createdClient.activationStatus;
  if (!activationStatus) {
    activationStatus = unwrap<{ activationStatus?: string }>((await api(`/api/v1/clients/${clientId}`, admin.token)).data).activationStatus;
  }
  if (activationStatus === 'DORMANT') {
    const commercial = await signIn('COM020');
    const renew = await api(`/api/v1/clients/${clientId}/renew`, commercial.token, {
      method: 'POST',
      body: JSON.stringify({
        firstname: 'Kofi',
        lastname: lastName,
        address: 'Tokoin, Lome',
        phone,
        cardID,
        cardType,
        dateOfBirth: '1990-05-15',
        quarter,
        occupation: 'Commercant',
        collector: 'COM020',
        tontineCollector: 'COM020',
        phoneVerifiedWithClient: true,
        profilPhoto: tinyPng,
        cardPhoto: tinyPng,
        source: 'WEB',
        latitude: 6.1375,
        longitude: 1.2123,
      }),
    });
    expect(renew.ok, `client renew failed: ${renew.status} ${renew.text}`).toBe(true);
  }

  const acc = await api('/api/v1/accounts', admin.token, {
    method: 'POST',
    body: JSON.stringify({ clientId, accountBalance: 50000 }),
  });
  const accId = unwrap<{ id: number }>(acc.data).id;
  if (accId) {
    await api(`/api/v1/accounts/activate/${accId}`, admin.token, { method: 'POST' });
  }

  const sup = await api('/api/v2/stock/suppliers', ges.token, {
    method: 'POST',
    body: JSON.stringify({
      code: `MOB-${Date.now().toString().slice(-6)}`,
      name: `Fournisseur Mobile ${Date.now().toString().slice(-4)}`,
      defaultLeadTimeDays: 1,
      active: true,
    }),
  });
  const supplierId = unwrap<{ id: number }>(sup.data).id;
  const rec = await api('/api/v2/stock/receptions', ges.token, {
    method: 'POST',
    body: JSON.stringify({
      agencyId,
      supplierId,
      deliveryNoteNumber: `BL-MOB-${Date.now().toString().slice(-5)}`,
      lines: [{ articleId: article.id, quantityReceived: 8, quantityRejected: 0, unitPrice: article.purchasePrice || 100 }],
    }),
  });
  const recPayload = unwrap<{ header?: { id: number }; id?: number }>(rec.data);
  const recId = recPayload.header?.id ?? recPayload.id!;
  expect((await api(`/api/v2/stock/receptions/${recId}/submit`, ges.token, { method: 'POST' })).ok).toBe(true);
  expect((await api(`/api/v2/stock/receptions/${recId}/validate`, admin.token, { method: 'POST' })).ok).toBe(true);

  const req = await api('/api/v2/commercial-stock-requests', admin.token, {
    method: 'POST',
    body: JSON.stringify({
      agencyId,
      commercialUsername: 'COM020',
      activityType: 'CREDIT',
      items: [{ articleId: article.id, quantity: 4 }],
    }),
  });
  const reqId = unwrap<{ id: number }>(req.data).id;
  expect((await api(`/api/v2/commercial-stock-requests/${reqId}/validate`, admin.token, { method: 'POST' })).ok).toBe(true);
  const prep = unwrap<{ lines: Array<{ itemId?: number; id?: number }> }>(
    (await api(`/api/v2/commercial-stock-requests/${reqId}/preparation`, admin.token)).data,
  );
  const itemId = prep.lines[0]!.itemId ?? prep.lines[0]!.id;
  expect(
    (
      await api(`/api/v2/commercial-stock-requests/${reqId}/prepare`, admin.token, {
        method: 'POST',
        body: JSON.stringify({ lines: [{ itemId, quantityPrepared: 4 }] }),
      })
    ).ok,
  ).toBe(true);
  expect(
    (
      await api(`/api/v2/commercial-stock-requests/${reqId}/hand-over`, admin.token, {
        method: 'POST',
        body: JSON.stringify({ receivedBy: 'COM020' }),
      })
    ).ok,
  ).toBe(true);

  const today = new Date().toISOString().slice(0, 10);
  const endDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
  const creditRes = await api('/api/v1/credits', admin.token, {
    method: 'POST',
    body: JSON.stringify({
      clientId,
      beginDate: today,
      expectedEndDate: endDate,
      type: 'CREDIT',
      advance: 0,
      articles: [{ articleId: article.id, quantity: 1 }],
    }),
  });
  expect(creditRes.ok, `credit seed failed: ${creditRes.status} ${creditRes.text}`).toBe(true);
  const creditId = unwrap<{ id: number }>(creditRes.data).id;
  expect((await api(`/api/v1/credits/validate/${creditId}`, admin.token, { method: 'PATCH' })).ok).toBe(true);
  expect((await api(`/api/v1/credits/start/${creditId}?distribution=false`, admin.token, { method: 'PATCH' })).ok).toBe(true);

  return { clientId, lastName, creditId };
}

async function loginCommercial(page: import('@playwright/test').Page): Promise<void> {
  await page.goto('/');
  await page.waitForLoadState('domcontentloaded');
  await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });
  const username = page.locator('#login-username input, #login-username');
  await expect(page.locator('#login-username')).toBeVisible({ timeout: 20_000 });
  await page.locator('#login-username input').fill('COM020').catch(async () => {
    await username.fill('COM020');
  });
  await page.locator('#login-password input').fill(SEED_PASS).catch(async () => {
    await page.locator('#login-password').fill(SEED_PASS);
  });
  await page.getByRole('button', { name: 'SE CONNECTER', exact: true }).click();
  const recovery = page.getByTestId('e2e-action-recovery');
  const incomplete = page.getByRole('button', { name: 'Continuer' });
  await expect(recovery.or(incomplete)).toBeVisible({ timeout: 60_000 });
  if (await incomplete.isVisible().catch(() => false)) {
    await incomplete.click();
  }
  await expect(recovery).toBeVisible({ timeout: 45_000 });
}

async function runSync(page: import('@playwright/test').Page): Promise<void> {
  // La carte de synchro pulse en continu : Playwright n'obtient jamais un clic « stable ».
  await page.locator('.sync-button').evaluate((el: HTMLElement) => el.click());
  await expect(page).toHaveURL(/sync/, { timeout: 15_000 });
  const openCash = page.getByRole('button', { name: 'Ouvrir la caisse' });
  if (await openCash.isVisible({ timeout: 5_000 }).catch(() => false)) {
    await page.locator('ion-button', { hasText: 'Ouvrir la caisse' }).click({ force: true });
    const confirm = page.locator('ion-alert').getByRole('button', { name: 'Ouvrir la caisse' });
    await expect(confirm).toBeVisible({ timeout: 10_000 });
    await confirm.click();
    await expect(page.getByText('Caisse fermée')).toHaveCount(0, { timeout: 20_000 });
  }
  const start = page.getByRole('button', { name: 'Démarrer la synchronisation' });
  await expect(start).toBeVisible({ timeout: 20_000 });
  // ion-button + carte animée : le clic Playwright n'atteint pas toujours le handler Angular.
  await start.evaluate((el: HTMLElement) => el.click());
  // Rien à envoyer : la synchro se termine sans demander de consentement.
  const consent = page.getByText('Avant d\'envoyer vos données vers le serveur');
  await expect(consent.or(page.getByText('Synchronisation réussie'))).toBeVisible({ timeout: 30_000 });
  if (!(await consent.isVisible())) {
    await page.getByRole('button', { name: 'Retour' }).click();
    return;
  }
  await page.locator('ion-modal ion-input input').first().fill(SEED_PASS);
  await page.locator('ion-modal ion-button', { hasText: 'Continuer' }).evaluate((el: HTMLElement) => el.click());
  const code = (await page.locator('ion-modal .challenge-code').innerText()).trim();
  await page.locator('ion-modal ion-input input').first().fill(code);
  await page.locator('ion-modal ion-checkbox').click({ force: true });
  const success = page.getByText('Synchronisation réussie');
  const successBefore = await success.count();
  await page.locator('ion-modal ion-button', { hasText: 'Lancer la synchronisation' }).evaluate((el: HTMLElement) => el.click());
  // Une synchro très courte peut finir avant l'observation de « en cours ».
  // Un ancien « réussie » resté dans le cache Ionic ne doit pas valider le nouveau passage.
  const running = page.getByRole('heading', { name: 'Synchronisation en cours' });
  let sawRunning = false;
  await expect.poll(async () => {
    if (await page.getByRole('heading', { name: 'Erreur de synchronisation' }).count()) return 'error';
    if (await running.isVisible().catch(() => false)) {
      sawRunning = true;
      return 'running';
    }
    const successNow = await success.count();
    if (sawRunning && successNow > 0) return 'done';
    if (!sawRunning && successBefore === 0 && successNow > 0) return 'done';
    if (!sawRunning && successBefore > 0 && successNow > successBefore) return 'done';
    return 'pending';
  }, { timeout: 90_000 }).toBe('done');
  const back = page.getByRole('button', { name: 'Retour' });
  if (await back.isVisible().catch(() => false)) {
    await back.click();
  }
}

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
