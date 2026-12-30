import path from 'node:path';
import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, resolveDefaultAgencyAndArticle, restockWarehouse, signInAs, uniqueAlphaName, uniqueTogoPhone, unwrapData, unwrapList } from '../helpers/api-helper';
import { ScenarioSeeder } from '../fixtures/scenario-seeder';
import { BasePage } from '../pages/base.page';
import { StaffPage } from '../pages/staff.page';

const adminState = path.resolve(__dirname, '../../.auth/admin.json');
const gestionnaireState = path.resolve(__dirname, '../../.auth/gestionnaire.json');

test.describe('Layer 0 — Organization & Staff @layer-0', () => {
  test.use({ storageState: adminState });

  test('working agency selector is present for an administrator', async ({ page }) => {
    await page.goto('/home');
    await expect(page.getByTestId('e2e-agency-selector')).toBeVisible();
  });

  test('manager of two agencies sees stock and tontine lists change with the shell selector', async ({ browser }) => {
    const adminAuth = await signInAs('admin');
    // La nouvelle agence n'a pas de stock : l'agence par défaut doit en avoir pour que les deux listes diffèrent.
    const stocked = await resolveDefaultAgencyAndArticle(adminAuth.token);
    await restockWarehouse(adminAuth.token, stocked.agencyId, stocked.articleId, 5, stocked.unitPrice, 'SEL');
    const code = `G15${Date.now().toString().slice(-5)}`;
    const agencyRes = await rawApi<{ id: number; name?: string }>('/api/v1/agencies', {
      method: 'POST',
      token: adminAuth.token,
      body: { name: `Agence ${code}`, code, phone: uniqueTogoPhone(41) },
    });
    expect(agencyRes.ok, `agency create failed: ${agencyRes.status} ${agencyRes.text}`).toBe(true);
    const agency = unwrapData<{ id: number; name?: string }>(agencyRes.data);

    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 60 * 86_400_000).toISOString().slice(0, 10);
    const sessionName = `Session ${code}`;
    const sessionRes = await rawApi('/api/v2/tontine/sessions', {
      method: 'POST',
      token: adminAuth.token,
      headers: { 'X-Agency-Id': String(agency.id) },
      body: { name: sessionName, code: `S-${code}`, startDate: today, endDate },
    });
    expect(sessionRes.status, `session create failed: ${sessionRes.status} ${sessionRes.text}`).toBe(201);

    const gesCtx = await browser.newContext({ storageState: gestionnaireState });
    const gesPage = await gesCtx.newPage();
    try {
      await gesPage.goto('/home');
      const selector = gesPage.getByTestId('e2e-agency-selector');
      await expect(selector).toBeVisible({ timeout: 20_000 });
      await selector.selectOption(String(agency.id));
      await expect(selector).toHaveValue(String(agency.id), { timeout: 20_000 });

      await gesPage.goto('/tontine/sessions');
      await expect(gesPage.getByTestId('e2e-tontine-sessions')).toBeVisible({ timeout: 20_000 });
      await expect(gesPage.getByTestId('e2e-tontine-sessions')).toContainText(sessionName, { timeout: 20_000 });

      await gesPage.goto('/stock/magasin');
      await expect(gesPage.getByTestId('e2e-warehouse-stock-list')).toBeVisible({ timeout: 20_000 });
      await expect(gesPage.getByTestId('e2e-warehouse-stock-list')).not.toContainText('Chargement du stock', { timeout: 20_000 });
      const secondAgencyStock = await gesPage.getByTestId('e2e-warehouse-stock-list').innerText();

      await selector.selectOption(String(stocked.agencyId));
      await expect(gesPage.getByTestId('e2e-agency-selector')).toHaveValue(String(stocked.agencyId), { timeout: 20_000 });
      await gesPage.goto('/tontine/sessions');
      await expect(gesPage.getByTestId('e2e-tontine-sessions')).toBeVisible({ timeout: 20_000 });
      await expect(gesPage.getByTestId('e2e-tontine-sessions')).not.toContainText(sessionName);

      await gesPage.goto('/stock/magasin');
      await expect(gesPage.getByTestId('e2e-warehouse-stock-list')).toBeVisible({ timeout: 20_000 });
      await expect(gesPage.getByTestId('e2e-warehouse-stock-list')).not.toContainText('Chargement du stock', { timeout: 20_000 });
      const firstAgencyStock = await gesPage.getByTestId('e2e-warehouse-stock-list').innerText();
      expect(firstAgencyStock).not.toEqual(secondAgencyStock);
    } finally {
      await gesCtx.close();
    }
  });

  test('user form offers OAuth2 unlink and the API clears the link', async ({ page }) => {
    const adminAuth = await signInAs('admin');
    const usersRes = await rawApi('/api/v1/users/all', { token: adminAuth.token });
    expect(usersRes.ok, `users list failed: ${usersRes.status} ${usersRes.text}`).toBe(true);
    const users = unwrapList<{ id: number; username?: string }>(usersRes.data);
    const target = users.find((user) => user.username && user.username !== 'admin') ?? users[0];
    expect(target?.id).toBeTruthy();

    const unlinkRes = await rawApi(`/api/v1/users/${target!.id}/oauth2-link`, {
      method: 'DELETE',
      token: adminAuth.token,
    });
    expect(unlinkRes.ok, `oauth2 unlink failed: ${unlinkRes.status} ${unlinkRes.text}`).toBe(true);

    const detailRes = await rawApi<{ data?: { oauth2Linked?: boolean } }>(`/api/v1/users/${target!.id}`, {
      token: adminAuth.token,
    });
    expect(detailRes.ok).toBe(true);
    expect(unwrapData<{ oauth2Linked?: boolean }>(detailRes.data).oauth2Linked).toBe(false);

    await page.goto(`/user/details/${target!.id}`);
    await expect(page.getByTestId('e2e-user-oauth2-link')).toBeVisible({ timeout: 20_000 });
    await expect(page.getByTestId('e2e-user-oauth2-link')).toContainText('Non liée');
  });

  const invariants = new InvariantAsserter();
  const seeder = new ScenarioSeeder();

  async function resolveStaffRefs(token: string): Promise<{ jobRoleCode: string; contractTypeCode: string }> {
    const refsRes = await rawApi<{ jobRoles: Array<{ code: string }>; contractTypes: Array<{ code: string }> }>(
      '/api/v2/staff/references',
      { token },
    );
    expect(refsRes.ok, `staff references failed: ${refsRes.status} ${refsRes.text}`).toBe(true);
    const refs = unwrapData<{ jobRoles: Array<{ code: string }>; contractTypes: Array<{ code: string }> }>(refsRes.data);
    return {
      jobRoleCode: refs.jobRoles?.[0]?.code ?? 'COMMERCIAL',
      contractTypeCode: refs.contractTypes?.find((c) => c.code === 'CDD')?.code ?? refs.contractTypes?.[0]?.code ?? 'CDD',
    };
  }

  async function createStaffMember(
    token: string,
    agencyId: number,
    jobRoleCode: string,
    firstPrefix: string,
    lastPrefix: string,
    phoneOffset: number,
  ): Promise<{ id: number }> {
    const staffRes = await rawApi<{ id: number }>('/api/v2/staff', {
      method: 'POST',
      token,
      body: {
        matricule: `E2E${Date.now().toString().slice(-6)}${phoneOffset}`,
        agencyId,
        firstName: uniqueAlphaName(firstPrefix),
        lastName: uniqueAlphaName(lastPrefix),
        gender: 'MALE',
        phoneNumber: uniqueTogoPhone(phoneOffset),
        jobRoleCode,
        hireDate: '2026-01-10',
        preferredPaymentMode: 'CASH',
      },
    });
    expect(staffRes.ok, `staff create failed: ${staffRes.status} ${staffRes.text}`).toBe(true);
    return unwrapData<{ id: number }>(staffRes.data);
  }

  async function createContract(
    token: string,
    staffId: number,
    contractTypeCode: string,
    jobRoleCode: string,
    startDate: string,
    endDate: string,
    notes: string,
    headers?: Record<string, string>,
  ) {
    return rawApi<{ id: number; status?: string }>(`/api/v2/staff/${staffId}/contracts`, {
      method: 'POST',
      token,
      headers,
      body: {
        contractTypeCode,
        jobRoleCode,
        remunerationMode: 'FIXED_ONLY',
        baseSalary: 150000,
        startDate,
        endDate,
        noticePeriodDays: 30,
        notes,
      },
    });
  }

  test.describe('Happy Flow (Nominal)', () => {
    test('creates a locality in UI, verifies persistence, and creates staff member + contract with ACID check', async ({
      browser,
      page,
    }) => {
      const gesCtx = await browser.newContext({ storageState: gestionnaireState });
      const gesPage = await gesCtx.newPage();
      const gesBase = new BasePage(gesPage);
      const locName = `SYS_${uniqueAlphaName('LOC')}`;

      try {
        await gesBase.navigateTo('/locality/list');
        await expect(gesPage.getByTestId('e2e-locality-list')).toBeVisible({ timeout: 20_000 });
        await gesPage.getByTestId('e2e-locality-add-btn').click();

        await expect(gesPage.getByTestId('e2e-locality-form')).toBeVisible({ timeout: 15_000 });
        await gesPage.getByTestId('e2e-locality-name').fill(locName);
        await gesPage.getByTestId('e2e-locality-submit').click();

        await expect(gesPage.getByTestId('e2e-locality-list')).toBeVisible({ timeout: 15_000 });
        await gesPage.getByTestId('e2e-locality-search').fill(locName);
        await expect(gesPage.locator('table')).toContainText(locName, { timeout: 15_000 });
      } finally {
        await gesCtx.close();
      }

      const adminAuth = await signInAs('admin');
      const firstName = uniqueAlphaName('Jean');
      const lastName = uniqueAlphaName('Koffi');
      const staffUi = new StaffPage(page);
      await staffUi.createCollaborator(firstName, lastName, uniqueTogoPhone(11));

      const listed = await rawApi('/api/v2/staff', { token: adminAuth.token });
      expect(listed.ok, `staff list failed: ${listed.status} ${listed.text}`).toBe(true);
      const members = unwrapList<{ id: number; lastName?: string; firstName?: string; fullName?: string }>(listed.data);
      const staff = members.find((m) => (m.lastName ?? m.fullName ?? '').includes(lastName) || (m.fullName ?? '').includes(lastName));
      expect(staff?.id, `collaborateur ${lastName} introuvable`).toBeTruthy();

      const before = await invariants.payroll.snapshot({ staffMemberId: staff!.id });
      await staffUi.createAndActivateContract(lastName, 150000, '2026-02-01');
      const after = await invariants.payroll.snapshot({ staffMemberId: staff!.id });
      expect(after.contractCount - before.contractCount).toBe(1);

      await new BasePage(page).navigateTo('/equipe/personnel');
      await expect(page.locator('body')).toContainText(lastName, { timeout: 20_000 });
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('creates agency, validates contract, suspends/reactivates staff, and scans alerts via mutable clock', async () => {
      const adminAuth = await signInAs('admin');
      const code = `E2E${Date.now().toString().slice(-5)}`;
      const agencyRes = await rawApi<{ id: number }>('/api/v1/agencies', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          name: `Agence ${code}`,
          code,
          phone: uniqueTogoPhone(22),
        },
      });
      expect(agencyRes.ok, `agency create failed: ${agencyRes.status} ${agencyRes.text}`).toBe(true);
      const agency = unwrapData<{ id: number }>(agencyRes.data);

      const { jobRoleCode, contractTypeCode } = await resolveStaffRefs(adminAuth.token);
      const staff = await createStaffMember(adminAuth.token, agency.id, jobRoleCode, 'Paul', 'Mensah', 22);
      // Le contrat appartient à la nouvelle agence : c'est elle qui doit être l'agence de travail (L4-02).
      const inNewAgency = { 'X-Agency-Id': String(agency.id) };
      const contractRes = await createContract(adminAuth.token, staff.id, contractTypeCode, jobRoleCode, '2026-03-01', '2026-08-31', 'E2E lifecycle contract', inNewAgency);
      expect(contractRes.ok, `contract create failed: ${contractRes.status} ${contractRes.text}`).toBe(true);
      const contract = unwrapData<{ id: number }>(contractRes.data);

      const validateRes = await rawApi(`/api/v2/staff/contracts/${contract.id}/validate`, {
        method: 'POST',
        token: adminAuth.token,
        headers: inNewAgency,
      });
      expect(validateRes.ok, `contract validate failed: ${validateRes.status} ${validateRes.text}`).toBe(true);

      const suspendRes = await rawApi(`/api/v2/staff/${staff.id}/suspend`, {
        method: 'POST',
        token: adminAuth.token,
        headers: inNewAgency,
        body: { reason: 'E2E suspension test' },
      });
      expect(suspendRes.ok).toBe(true);

      const reactivateRes = await rawApi(`/api/v2/staff/${staff.id}/reactivate`, {
        method: 'POST',
        token: adminAuth.token,
        headers: inNewAgency,
        body: { reason: 'E2E reactivation test' },
      });
      expect(reactivateRes.ok).toBe(true);

      try {
        await seeder.control.setClock('2026-12-16T09:00:00Z');
        const scanRes = await rawApi('/api/v2/staff/alerts/scan', {
          method: 'POST',
          token: adminAuth.token,
        });
        expect(scanRes.ok).toBe(true);
      } finally {
        await seeder.control.resetClock();
      }
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects overlapping contract dates with ACID assertUnchanged and denies commercial access (403)', async () => {
      const adminAuth = await signInAs('admin');
      const agencyId = await seeder.resolveDefaultAgencyId((await seeder.seedFoundationContext()).gestionnaire);

      const { jobRoleCode, contractTypeCode } = await resolveStaffRefs(adminAuth.token);
      const staff = await createStaffMember(adminAuth.token, agencyId, jobRoleCode, 'Kodjo', 'Amegah', 33);
      const c1 = await createContract(adminAuth.token, staff.id, contractTypeCode, jobRoleCode, '2026-01-01', '2026-12-31', 'First active contract');
      expect(c1.ok).toBe(true);
      const c1Data = unwrapData<{ id: number }>(c1.data);
      const val = await rawApi(`/api/v2/staff/contracts/${c1Data.id}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(val.ok).toBe(true);

      const overlapDraft = await rawApi<{ id: number; status?: string }>(`/api/v2/staff/${staff.id}/contracts`, {
        method: 'POST',
        token: adminAuth.token,
        body: {
          contractTypeCode,
          jobRoleCode,
          remunerationMode: 'FIXED_ONLY',
          baseSalary: 110000,
          startDate: '2026-06-01',
          endDate: '2027-03-01',
        },
      });
      expect(overlapDraft.ok, `overlap draft create failed: ${overlapDraft.status} ${overlapDraft.text}`).toBe(true);
      const c2Data = unwrapData<{ id: number; status?: string }>(overlapDraft.data);
      const beforeValidate = await invariants.payroll.snapshot({ staffMemberId: staff.id });
      const validateOverlapRes = await rawApi(`/api/v2/staff/contracts/${c2Data.id}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(validateOverlapRes.status).toBeGreaterThanOrEqual(400);
      await invariants.payroll.assertUnchanged(beforeValidate, { staffMemberId: staff.id });

      const commercialAuth = await signInAs('commercial');
      const forbiddenRes = await rawApi('/api/v2/staff', {
        method: 'POST',
        token: commercialAuth.token,
        body: { firstName: 'Hack', lastName: 'User', agencyId },
      });
      expect([401, 403]).toContain(forbiddenRes.status);
    });
  });
});
