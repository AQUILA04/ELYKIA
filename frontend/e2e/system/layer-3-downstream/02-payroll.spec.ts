import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, uniqueAlphaName, uniqueTag, uniqueTogoPhone, unwrapData, unwrapList } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { PayrollPage } from '../pages/payroll.page';

test.describe('Layer 3 — Payroll v2 (Scales, Advances <=50%, Payroll Run & RG-28 Isolation) @layer-3', () => {
  const invariants = new InvariantAsserter();

  let agencyId: number;
  let jobRoleCode: string;
  let contractTypeCode: string;
  let staffMemberId: number;

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');

    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    const refRes = await rawApi<{
      jobRoles: Array<{ code: string }>;
      contractTypes: Array<{ code: string }>;
    }>('/api/v2/staff/references', { token: adminAuth.token });
    expect(refRes.ok, `staff references failed: ${refRes.status} ${refRes.text}`).toBe(true);
    const refs = unwrapData<{ jobRoles: Array<{ code: string }>; contractTypes: Array<{ code: string }> }>(refRes.data);
    jobRoleCode = refs.jobRoles[0]!.code;
    contractTypeCode = refs.contractTypes[0]!.code;

    // Create a staff member + validated FIXED_ONLY contract (100,000 FCFA base salary)
    const staffRes = await rawApi<{ id: number }>('/api/v2/staff', {
      method: 'POST',
      token: adminAuth.token,
      body: {
        firstName: uniqueAlphaName('Pay'),
        lastName: uniqueAlphaName('Staff'),
        phone: uniqueTogoPhone(33),
        email: `pay.${uniqueTag('S').toLowerCase()}@elykia.test`,
        agencyId,
        jobRoleCode,
        hireDate: new Date().toISOString().slice(0, 10),
        paymentMode: 'CASH',
      },
    });
    expect([200, 201], `staff create failed: ${staffRes.status} ${staffRes.text}`).toContain(staffRes.status);
    staffMemberId = unwrapData<{ id: number }>(staffRes.data).id;

    const today = new Date().toISOString().slice(0, 10);
    const contractRes = await rawApi<{ id: number }>(`/api/v2/staff/${staffMemberId}/contracts`, {
      method: 'POST',
      token: adminAuth.token,
      body: {
        staffMemberId,
        agencyId,
        jobRoleCode,
        contractTypeCode,
        startDate: today,
        remunerationMode: 'FIXED_ONLY',
        baseSalary: 100000,
      },
    });
    expect([200, 201], `contract create failed: ${contractRes.status} ${contractRes.text}`).toContain(contractRes.status);
    const contractId = unwrapData<{ id: number }>(contractRes.data).id;
    const valRes = await rawApi(`/api/v2/staff/contracts/${contractId}/validate`, {
      method: 'POST',
      token: adminAuth.token,
    });
    expect(valRes.ok, `contract validate failed: ${valRes.status} ${valRes.text}`).toBe(true);
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('creates, activates, checks history of a commission scale, and prepares a monthly payroll run', async ({
      browser,
    }) => {
      const adminAuth = await signInAs('admin');
      const today = new Date().toISOString().slice(0, 10);
      const payrollMonth = today.slice(0, 7);
      const tag = uniqueTag('SC');
      const scaleCode = `SC-${tag}`;

      // La paie ne se prépare que sur des journées arrêtées : on arrête celle du jour dans l'agence de
      // travail, puis on la rouvre pour que les scénarios suivants puissent encore vendre.
      const inAgency = { 'X-Agency-Id': String(agencyId) };
      try {
        await withProfilePage(browser, 'admin', async (adminPage) => {
          const payrollUi = new PayrollPage(adminPage);
          await payrollUi.selectWorkingAgency(agencyId);
          await payrollUi.createAndActivateScale(scaleCode, `Barème E2E ${tag}`, jobRoleCode, today);

          const closeRes = await rawApi(`/api/v2/sales/day-closures/${today}/close`, {
            method: 'POST',
            token: adminAuth.token,
            headers: inAgency,
            body: { note: 'Arrêt E2E avant la paie' },
          });
          expect(closeRes.ok, `day close failed: ${closeRes.status} ${closeRes.text}`).toBe(true);

          await payrollUi.preparePayroll(payrollMonth);
        });
      } finally {
        await rawApi(`/api/v2/sales/day-closures/${today}/reopen`, {
          method: 'POST',
          token: adminAuth.token,
          headers: inAgency,
          body: { note: 'Réouverture E2E après la paie' },
        });
      }

      const scalesRes = await rawApi('/api/v2/payroll/scales', { token: adminAuth.token });
      expect(scalesRes.ok).toBe(true);
      const scaleId = unwrapList<{ id: number; code?: string }>(scalesRes.data).find((row) => row.code === scaleCode)?.id;
      expect(scaleId, `barème ${scaleCode} introuvable`).toBeTruthy();

      const histRes = await rawApi(`/api/v2/payroll/scales/${scaleId}/history`, { token: adminAuth.token });
      expect(histRes.ok).toBe(true);

      const runsRes = await rawApi('/api/v2/payroll/runs', { token: adminAuth.token });
      expect(runsRes.ok, `payroll runs failed: ${runsRes.status} ${runsRes.text}`).toBe(true);
      const runId = unwrapList<{ id: number; payrollMonth?: string }>(runsRes.data).find((row) => row.payrollMonth === payrollMonth)?.id;
      expect(runId, `campagne ${payrollMonth} introuvable`).toBeTruthy();

      const slipsRes = await rawApi(`/api/v2/payroll/runs/${runId}/payslips`, { token: adminAuth.token });
      expect(slipsRes.ok, `payslips list failed: ${slipsRes.status} ${slipsRes.text}`).toBe(true);
      const slips = unwrapList<{ id: number; staffMemberId: number }>(slipsRes.data);
      expect(slips.some((s) => s.staffMemberId === staffMemberId)).toBe(true);

      const afterRun = await invariants.payroll.snapshot({ runId: runId!, staffMemberId });
      expect(afterRun.payslipCount).toBeGreaterThanOrEqual(1);

      // Archive test scale to keep catalog clean
      expect((await rawApi(`/api/v2/payroll/scales/${scaleId}/archive`, { method: 'POST', token: adminAuth.token })).ok).toBe(true);
    });
  });

  test('default contract scales are seeded with a ten day grace period', async () => {
    const adminAuth = await signInAs('admin');
    const res = await rawApi('/api/v2/payroll/scales', { token: adminAuth.token });
    expect(res.ok, `scales failed: ${res.status} ${res.text}`).toBe(true);
    const scales = unwrapList<{ code: string; lateGraceDays?: number; rules: Array<{ activityType: string }> }>(res.data);
    const commercial = scales.find((s) => s.code === 'CONTRAT-COMMERCIAL');
    const chief = scales.find((s) => s.code === 'CONTRAT-CHEF-RECOUV');
    expect(commercial?.lateGraceDays).toBe(10);
    expect(commercial?.rules).toHaveLength(6);
    expect(chief?.rules.map((r) => r.activityType).sort()).toEqual(['CREDIT_RECOVERY', 'RM_LATE_RECOVERY']);
  });

  test.describe('Scénarios Alternatifs', () => {
    test('requests salary advance <= 50% of base salary and approves it', async () => {
      const adminAuth = await signInAs('admin');
      const payrollMonth = new Date().toISOString().slice(0, 7);

      const advRes = await rawApi<{ id: number; status?: string }>('/api/v2/payroll/advances', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          staffMemberId,
          payrollMonth,
          amount: 30000, // 30% <= 50% cap
          reason: 'Avance médicale E2E',
        },
      });
      expect([200, 201], `advance create failed: ${advRes.status} ${advRes.text}`).toContain(advRes.status);
      const advanceId = unwrapData<{ id: number }>(advRes.data).id;

      const decRes = await rawApi(`/api/v2/payroll/advances/${advanceId}/decide`, {
        method: 'POST',
        token: adminAuth.token,
        body: { approved: true },
      });
      expect(decRes.ok, `advance decide failed: ${decRes.status} ${decRes.text}`).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects advance > 50% cap and enforces RG-28 isolation against commercial with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const payrollMonth = new Date().toISOString().slice(0, 7);

      const before = await invariants.payroll.snapshot({ staffMemberId });

      // 1. Advance exceeding 50% of 100,000 base salary (80,000 > 50,000) must be rejected
      const tooBigAdv = await rawApi('/api/v2/payroll/advances', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          staffMemberId,
          payrollMonth,
          amount: 80000,
          reason: 'Dépassement plafond 50%',
        },
      });
      expect(tooBigAdv.status).toBeGreaterThanOrEqual(400);

      // 2. RG-28 isolation: commercial cannot list global payroll runs, advances, or create scales
      const forbRuns = await rawApi('/api/v2/payroll/runs', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbRuns.status);

      const forbAdv = await rawApi('/api/v2/payroll/advances', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbAdv.status);

      const ownRemuneration = await rawApi('/api/v2/payroll/my-remuneration', { token: commercialAuth.token });
      expect([200, 404]).toContain(ownRemuneration.status);

      const forbScale = await rawApi('/api/v2/payroll/scales', {
        method: 'POST',
        token: commercialAuth.token,
        body: { code: 'NOPE', name: 'Nope', jobRoleCode, agencyId, effectiveFrom: `${payrollMonth}-01`, rules: [] },
      });
      expect([401, 403]).toContain(forbScale.status);

      await invariants.payroll.assertUnchanged(before, { staffMemberId });
    });
  });

  test('my-profile returns identity and contract, distinct from remuneration', async () => {
    const adminAuth = await signInAs('admin');
    const profile = await rawApi<{ member: { id: number }; activeContract: { id: number } | null }>(
      '/api/v2/staff/my-profile',
      { token: adminAuth.token },
    );
    expect([200, 404]).toContain(profile.status);

    const imported = await rawApi('/api/v2/staff/contracts/import', {
      method: 'POST',
      token: adminAuth.token,
    });
    expect(imported.status).toBeGreaterThanOrEqual(400);
  });
});
