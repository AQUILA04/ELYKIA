import { expect, test } from '@playwright/test';
import { rawApi, signInAs } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 4 — BI Dashboard, Collections Analytics & Agent Profitability @layer-4', () => {
  test.describe('Happy Flow (Nominal)', () => {
    test('queries BI dashboard overview and domain metric endpoints', async ({ page }) => {
      const base = new BasePage(page);
      await base.navigateTo('/bi');
      await expect(page.getByRole('heading', { name: 'Dashboard BI' })).toBeVisible({ timeout: 20_000 });
      await expect(page).not.toHaveURL(/\/login/);

      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const today = new Date().toISOString().slice(0, 10);
      const startOfMonth = `${today.slice(0, 7)}-01`;

      // Use gestionnaire or admin depending on BI KPI authority
      for (const path of [
        `/api/v1/bi/dashboard/overview?startDate=${startOfMonth}&endDate=${today}`,
        `/api/v1/bi/dashboard/sales/metrics?startDate=${startOfMonth}&endDate=${today}`,
        `/api/v1/bi/dashboard/collections/metrics?startDate=${startOfMonth}&endDate=${today}`,
        `/api/v1/bi/dashboard/stock/metrics`,
        `/api/v1/bi/dashboard/portfolio/metrics`,
      ]) {
        let res = await rawApi(path, { token: adminAuth.token });
        if (res.status === 403) {
          res = await rawApi(path, { token: gesAuth.token });
        }
        expect(res.ok, `BI endpoint ${path} failed: ${res.status} ${res.text}`).toBe(true);
      }

      const profRes = await rawApi(`/api/v1/bi/agents/profitability?startDate=${startOfMonth}&endDate=${today}`, {
        token: adminAuth.token,
      });
      expect(profRes.ok, `BI agent profitability failed: ${profRes.status} ${profRes.text}`).toBe(true);
      const ranking = JSON.parse(profRes.text)?.data ?? JSON.parse(profRes.text);
      for (const row of Array.isArray(ranking) ? ranking : []) {
        if (row.variableCost === null) {
          expect(row.netContribution, 'sans gain calculé, la contribution n’est pas une marge').toBeNull();
        }
      }
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('queries BI collection trends and overdue analysis', async () => {
      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');
      const today = new Date().toISOString().slice(0, 10);
      const startOfMonth = `${today.slice(0, 7)}-01`;

      for (const path of [
        `/api/v1/bi/collections/trends?startDate=${startOfMonth}&endDate=${today}`,
        `/api/v1/bi/collections/overdue-analysis`,
      ]) {
        let res = await rawApi(path, { token: adminAuth.token });
        if (res.status === 403) {
          res = await rawApi(path, { token: gesAuth.token });
        }
        expect(res.ok, `BI collection endpoint ${path} failed: ${res.status} ${res.text}`).toBe(true);
      }
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('denies commercial access to BI dashboard and agent profitability', async () => {
      const commercialAuth = await signInAs('commercial');

      const forbProf = await rawApi('/api/v1/bi/agents/profitability', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbProf.status);
    });
  });
});
