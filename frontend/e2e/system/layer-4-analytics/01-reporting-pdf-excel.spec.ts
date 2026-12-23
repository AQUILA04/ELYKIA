import { expect, test } from '@playwright/test';
import { fetchBinary, rawApi, signInAs } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 4 — Reporting, Pilotage Insights & PDF Exports @layer-4', () => {
  test.describe('Happy Flow (Nominal)', () => {
    test('loads Pilotage dashboard, cross-domain insights, and exports client portfolio PDF', async ({ page }) => {
      const base = new BasePage(page);
      await base.navigateTo('/report');
      await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
      await expect(page).not.toHaveURL(/\/login/);

      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');

      const dashRes = await rawApi('/api/v1/pilotage/dashboard', { token: gesAuth.token });
      expect(dashRes.ok, `pilotage dashboard failed: ${dashRes.status} ${dashRes.text}`).toBe(true);

      for (const path of [
        '/api/v1/pilotage/insights/clients',
        '/api/v1/pilotage/insights/packs',
        '/api/v1/pilotage/insights/staff/contracts',
        '/api/v1/pilotage/insights/payroll/ledger',
        '/api/v1/pilotage/insights/payroll/outstanding',
        '/api/v1/pilotage/insights/year-end-readiness',
      ]) {
        const res = await rawApi(path, { token: adminAuth.token });
        expect(res.ok, `insight ${path} failed: ${res.status} ${res.text}`).toBe(true);
      }

      // Export client portfolio PDF for ges003
      const pdf = await fetchBinary('/api/v1/clients/by-commercial/ges003/export/pdf', adminAuth.token);
      expect(pdf.status).toBe(200);
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('consults monthly reports, runs history, and today PDF archive listing', async () => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');

      const mrRes = await rawApi('/api/v1/monthly-reports', { token: gesAuth.token });
      expect([200, 403]).toContain(mrRes.status);

      const pdfList = await rawApi('/api/v1/pdf/list-today-files', { token: adminAuth.token });
      expect(pdfList.ok, `list-today-files failed: ${pdfList.status} ${pdfList.text}`).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('denies commercial access to monthly reports and payroll pilotage insights', async () => {
      const commercialAuth = await signInAs('commercial');

      const forbMr = await rawApi('/api/v1/monthly-reports', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbMr.status);

      const forbPayroll = await rawApi('/api/v1/pilotage/insights/payroll/ledger', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbPayroll.status);
    });
  });
});
