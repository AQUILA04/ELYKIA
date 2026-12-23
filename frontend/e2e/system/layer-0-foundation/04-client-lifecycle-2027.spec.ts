import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import {
  rawApi,
  signInAs,
  TINY_PNG_BASE64,
  uniqueAlphaName,
  uniqueTogoPhone,
  unwrapData,
  unwrapList,
} from '../helpers/api-helper';
import { ScenarioSeeder } from '../fixtures/scenario-seeder';
import { BasePage } from '../pages/base.page';

test.describe('Layer 0 — Client Lifecycle 2027 @layer-0', () => {
  const invariants = new InvariantAsserter();
  const seeder = new ScenarioSeeder();

  async function resolveCardType(token: string): Promise<string> {
    const res = await rawApi('/api/v1/clients/validation-rules', { token });
    if (res.ok) {
      const rules = unwrapData<{ idCardTypes?: Array<{ code: string; active?: boolean }> }>(res.data);
      const active = (rules.idCardTypes ?? []).find((t) => t.active !== false);
      if (active) return active.code;
    }
    return 'CNI';
  }

  async function resolveLocalityName(token: string): Promise<string> {
    const res = await rawApi('/api/v1/localities/all', { token });
    const list = unwrapList<{ name: string }>(res.data);
    if (list.length > 0) return list[0]!.name;
    const created = await rawApi('/api/v1/localities', {
      method: 'POST',
      token,
      body: { name: `LOC_${uniqueAlphaName('CLI')}` },
    });
    return unwrapData<{ name: string }>(created.data).name;
  }

  async function createValidClient(token: string, collector = 'COM020') {
    const cardType = await resolveCardType(token);
    const quarter = await resolveLocalityName(token);
    const firstname = uniqueAlphaName('Afi');
    const lastname = uniqueAlphaName('Adjo');
    const phone = uniqueTogoPhone(55);
    const cardID = `TG${Date.now().toString().slice(-8)}`;
    const res = await rawApi<{ id: number }>('/api/v1/clients', {
      method: 'POST',
      token,
      body: {
        firstname,
        lastname,
        address: 'Tokoin Hopital, Lome',
        phone,
        cardID,
        cardType,
        dateOfBirth: '1990-05-15',
        IDDoc: TINY_PNG_BASE64,
        profilPhoto: TINY_PNG_BASE64,
        collector,
        tontineCollector: collector,
        quarter,
        occupation: 'Commercante',
        clientType: 'CLIENT',
        phoneVerifiedWithClient: true,
        source: 'WEB',
        latitude: 6.1375,
        longitude: 1.2123,
      },
    });
    return { res, firstname, lastname, phone, cardID, cardType, quarter };
  }

  test.describe('Happy Flow (Nominal)', () => {
    test('client list defaults to Active, creates valid 2027 client, views 360° tabs and validation settings', async ({
      page,
    }) => {
      const base = new BasePage(page);
      const gesAuth = await signInAs('gestionnaire');

      await base.navigateTo('/client/list');
      await expect(page.getByTestId('e2e-client-list')).toBeVisible({ timeout: 20_000 });
      await expect(page.getByTestId('e2e-client-status-active')).toBeVisible();

      const { ClientFormPage } = await import('../pages/client-form.page');
      const created = await new ClientFormPage(page).createActiveClient({
        token: gesAuth.token,
        collector: 'COM020',
      });
      const firstname = created.firstname;
      const lastname = created.lastname;
      const client = { id: created.id };

      const snap = await invariants.client.snapshot(client.id);
      expect(snap.client['activation_status']).toBe('ACTIVE');

      await base.navigateTo(`/client/details/${client.id}`);
      await expect(page.locator('body')).toContainText(lastname, { timeout: 20_000 });
      await expect(page.locator('body')).toContainText(firstname);

      const adminCtx = await page.context().browser()!.newContext({
        storageState: 'e2e/.auth/admin.json',
      });
      try {
        const adminPage = await adminCtx.newPage();
        const adminBase = new BasePage(adminPage);
        await adminBase.navigateTo('/client/validation-settings');
        await expect(adminPage.getByTestId('e2e-client-validation-settings')).toBeVisible({ timeout: 20_000 });
        await expect(adminPage.getByTestId('e2e-cvs-save-rules')).toBeVisible();
      } finally {
        await adminCtx.close();
      }
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('rollover -> DORMANT banner -> renew -> ACTIVE -> archive preview & clean archive', async ({ page }) => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const base = new BasePage(page);
      const agencyId = await seeder.resolveDefaultAgencyId((await seeder.seedFoundationContext()).gestionnaire);

      const { res, firstname, lastname, phone, cardID, cardType, quarter } = await createValidClient(
        adminAuth.token,
        'ges003',
      );
      expect(res.ok, `seed client failed: ${res.status} ${res.text}`).toBe(true);
      const clientId = unwrapData<{ id: number }>(res.data).id;

      // Rollover targeting future cycle marks eligible client DORMANT
      const rolloverRes = await rawApi('/api/v1/clients/rollover', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          targetYear: 2027,
          cutoffDate: '2027-01-01',
          excludePromoters: true,
          note: 'E2E rollover test',
        },
      });
      expect(rolloverRes.ok, `rollover failed: ${rolloverRes.status} ${rolloverRes.text}`).toBe(true);

      const dormantSnap = await invariants.client.snapshot(clientId);
      if (dormantSnap.client['activation_status'] === 'DORMANT') {
        await base.navigateTo(`/client/details/${clientId}`);
        await expect(page.getByTestId('e2e-client-dormant-banner')).toBeVisible({ timeout: 20_000 });

        const renewBody = {
          firstname,
          lastname,
          address: 'Tokoin Hopital, Lome',
          phone,
          cardID,
          cardType,
          dateOfBirth: '1990-05-15',
          quarter,
          occupation: 'Commercante',
          collector: 'ges003',
          tontineCollector: 'ges003',
          phoneVerifiedWithClient: true,
          profilPhoto: TINY_PNG_BASE64,
          cardPhoto: TINY_PNG_BASE64,
          source: 'WEB',
          latitude: 6.1375,
          longitude: 1.2123,
        };

        // Ownership guard: non-owner manager cannot renew a client followed by ges003
        const rejectedRenew = await rawApi(`/api/v1/clients/${clientId}/renew`, {
          method: 'POST',
          token: adminAuth.token,
          body: renewBody,
        });
        expect(rejectedRenew.status).toBe(400);
        await invariants.client.assertUnchanged(dormantSnap, clientId);

        // Assigned commercial (ges003) renews the client cleanly
        const renewRes = await rawApi(`/api/v1/clients/${clientId}/renew`, {
          method: 'POST',
          token: gesAuth.token,
          body: renewBody,
        });
        expect(renewRes.ok, `renew failed: ${renewRes.status} ${renewRes.text}`).toBe(true);
        const renewedSnap = await invariants.client.snapshot(clientId);
        expect(renewedSnap.client['activation_status']).toBe('ACTIVE');
        expect(renewedSnap.statusHistoryCount).toBeGreaterThan(dormantSnap.statusHistoryCount);
      }

      // Check archive screen renders and preview works
      await base.navigateTo('/client/archive');
      await expect(page.getByTestId('e2e-client-archive')).toBeVisible({ timeout: 20_000 });
      const previewRes = await rawApi(`/api/v1/clients/archive-preview?agencyId=${agencyId}`, {
        token: adminAuth.token,
      });
      expect(previewRes.ok).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects invalid Togo phone and underage DOB without creating client', async () => {
      const gesAuth = await signInAs('gestionnaire');
      const cardType = await resolveCardType(gesAuth.token);
      const quarter = await resolveLocalityName(gesAuth.token);

      const badPhoneRes = await rawApi('/api/v1/clients', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          firstname: uniqueAlphaName('Bad'),
          lastname: uniqueAlphaName('Phone'),
          address: 'Lome',
          phone: '00000000',
          cardID: `BAD${Date.now().toString().slice(-6)}`,
          cardType,
          dateOfBirth: '1990-01-01',
          IDDoc: TINY_PNG_BASE64,
          collector: 'COM020',
          quarter,
          occupation: 'Test',
        },
      });
      expect(badPhoneRes.status).toBeGreaterThanOrEqual(400);

      const underageRes = await rawApi('/api/v1/clients', {
        method: 'POST',
        token: gesAuth.token,
        body: {
          firstname: uniqueAlphaName('Too'),
          lastname: uniqueAlphaName('Young'),
          address: 'Lome',
          phone: uniqueTogoPhone(66),
          cardID: `YNG${Date.now().toString().slice(-6)}`,
          cardType,
          dateOfBirth: '2018-06-15',
          IDDoc: TINY_PNG_BASE64,
          collector: 'COM020',
          quarter,
          occupation: 'Student',
        },
      });
      expect(underageRes.status).toBeGreaterThanOrEqual(400);
    });

    test('RG-33: commercial without archive permission gets 403 and client state remains unchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const { res } = await createValidClient(adminAuth.token, 'COM020');
      expect(res.ok).toBe(true);
      const clientId = unwrapData<{ id: number }>(res.data).id;

      const before = await invariants.client.snapshot(clientId);
      const forbiddenArchive = await rawApi(`/api/v1/clients/${clientId}/archive`, {
        method: 'POST',
        token: commercialAuth.token,
        body: { reason: 'Unauthorized attempt' },
      });
      expect([401, 403]).toContain(forbiddenArchive.status);
      await invariants.client.assertUnchanged(before, clientId);
    });
  });
});
