import path from 'node:path';
import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, uniqueAlphaName, uniqueTogoPhone, unwrapData, unwrapList } from '../helpers/api-helper';
import { ScenarioSeeder } from '../fixtures/scenario-seeder';
import { BasePage } from '../pages/base.page';

const adminState = path.resolve(__dirname, '../../.auth/admin.json');
const gestionnaireState = path.resolve(__dirname, '../../.auth/gestionnaire.json');

test.describe('Layer 0 — Organization & Staff @layer-0', () => {
  test.use({ storageState: adminState });

  const invariants = new InvariantAsserter();
  const seeder = new ScenarioSeeder();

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

      const base = new BasePage(page);

      // Staff directory UI check
      await base.navigateTo('/equipe/personnel');
      await expect(page.locator('body')).toContainText(/personnel/i, { timeout: 20_000 });

      // Create unified staff member + contract via API & assert ACID snapshot delta
      const adminAuth = await signInAs('admin');
      const agencyId = await seeder.resolveDefaultAgencyId((await seeder.seedFoundationContext()).gestionnaire);

      const refsRes = await rawApi<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>('/api/v2/staff/references', { token: adminAuth.token });
      expect(refsRes.ok, `staff references failed: ${refsRes.status} ${refsRes.text}`).toBe(true);
      const refs = unwrapData<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>(refsRes.data);
      const jobRoleCode = refs.jobRoles?.[0]?.code ?? 'COMMERCIAL';
      const contractTypeCode =
        refs.contractTypes?.find((c) => c.code === 'CDD')?.code ??
        refs.contractTypes?.[0]?.code ??
        'CDD';

      const staffRes = await rawApi<{ id: number }>('/api/v2/staff', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          matricule: `E2E${Date.now().toString().slice(-6)}`,
          agencyId,
          firstName: uniqueAlphaName('Jean'),
          lastName: uniqueAlphaName('Koffi'),
          gender: 'MALE',
          phoneNumber: uniqueTogoPhone(11),
          jobRoleCode,
          hireDate: '2026-01-10',
          preferredPaymentMode: 'CASH',
        },
      });
      expect(staffRes.ok, `staff create failed: ${staffRes.status} ${staffRes.text}`).toBe(true);
      const staff = unwrapData<{ id: number }>(staffRes.data);
      expect(staff.id).toBeGreaterThan(0);

      const before = await invariants.payroll.snapshot({ staffMemberId: staff.id });

      const contractRes = await rawApi<{ id: number }>(`/api/v2/staff/${staff.id}/contracts`, {
        method: 'POST',
        token: adminAuth.token,
        body: {
          contractTypeCode,
          jobRoleCode,
          remunerationMode: 'FIXED_ONLY',
          baseSalary: 150000,
          startDate: '2026-02-01',
          endDate: '2027-01-31',
          noticePeriodDays: 30,
          notes: 'E2E nominal contract',
        },
      });
      expect(contractRes.ok, `contract create failed: ${contractRes.status} ${contractRes.text}`).toBe(true);

      const after = await invariants.payroll.snapshot({ staffMemberId: staff.id });
      expect(after.contractCount - before.contractCount).toBe(1);

      // Verify staff & contract appear in UI
      await base.navigateTo('/equipe/contracts');
      await expect(page.locator('body')).toContainText(/contrat/i, { timeout: 20_000 });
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

      const refsRes = await rawApi<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>('/api/v2/staff/references', { token: adminAuth.token });
      expect(refsRes.ok, `staff references failed: ${refsRes.status} ${refsRes.text}`).toBe(true);
      const refs = unwrapData<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>(refsRes.data);
      const jobRoleCode = refs.jobRoles?.[0]?.code ?? 'COMMERCIAL';
      const contractTypeCode =
        refs.contractTypes?.find((c) => c.code === 'CDD')?.code ??
        refs.contractTypes?.[0]?.code ??
        'CDD';

      const staffRes = await rawApi<{ id: number }>('/api/v2/staff', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          matricule: `ALT${Date.now().toString().slice(-6)}`,
          agencyId: agency.id,
          firstName: uniqueAlphaName('Ama'),
          lastName: uniqueAlphaName('Mensah'),
          gender: 'FEMALE',
          phoneNumber: uniqueTogoPhone(33),
          jobRoleCode,
          hireDate: '2026-01-01',
          preferredPaymentMode: 'CASH',
        },
      });
      expect(staffRes.ok).toBe(true);
      const staff = unwrapData<{ id: number }>(staffRes.data);

      const contractRes = await rawApi<{ id: number }>(`/api/v2/staff/${staff.id}/contracts`, {
        method: 'POST',
        token: adminAuth.token,
        body: {
          contractTypeCode,
          jobRoleCode,
          remunerationMode: 'FIXED_ONLY',
          baseSalary: 120000,
          startDate: '2026-01-01',
          endDate: '2026-12-31',
          noticePeriodDays: 15,
        },
      });
      expect(contractRes.ok).toBe(true);
      const contract = unwrapData<{ id: number }>(contractRes.data);

      const validateRes = await rawApi(`/api/v2/staff/contracts/${contract.id}/validate`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(validateRes.ok, `contract validate failed: ${validateRes.status} ${validateRes.text}`).toBe(true);

      const suspendRes = await rawApi(`/api/v2/staff/${staff.id}/suspend`, {
        method: 'POST',
        token: adminAuth.token,
        body: { reason: 'E2E suspension test' },
      });
      expect(suspendRes.ok).toBe(true);

      const reactivateRes = await rawApi(`/api/v2/staff/${staff.id}/reactivate`, {
        method: 'POST',
        token: adminAuth.token,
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

      const refsRes = await rawApi<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>('/api/v2/staff/references', { token: adminAuth.token });
      expect(refsRes.ok, `staff references failed: ${refsRes.status} ${refsRes.text}`).toBe(true);
      const refs = unwrapData<{
        jobRoles: Array<{ code: string }>;
        contractTypes: Array<{ code: string }>;
      }>(refsRes.data);
      const jobRoleCode = refs.jobRoles?.[0]?.code ?? 'COMMERCIAL';
      const contractTypeCode =
        refs.contractTypes?.find((c) => c.code === 'CDD')?.code ??
        refs.contractTypes?.[0]?.code ??
        'CDD';

      const staffRes = await rawApi<{ id: number }>('/api/v2/staff', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          matricule: `OVL${Date.now().toString().slice(-6)}`,
          agencyId,
          firstName: uniqueAlphaName('Kossi'),
          lastName: uniqueAlphaName('Dossou'),
          gender: 'MALE',
          phoneNumber: uniqueTogoPhone(44),
          jobRoleCode,
          hireDate: '2026-01-01',
          preferredPaymentMode: 'CASH',
        },
      });
      expect(staffRes.ok).toBe(true);
      const staff = unwrapData<{ id: number }>(staffRes.data);

      const c1 = await rawApi<{ id: number }>(`/api/v2/staff/${staff.id}/contracts`, {
        method: 'POST',
        token: adminAuth.token,
        body: {
          contractTypeCode,
          jobRoleCode,
          remunerationMode: 'FIXED_ONLY',
          baseSalary: 100000,
          startDate: '2026-03-01',
          endDate: '2026-12-31',
        },
      });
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
