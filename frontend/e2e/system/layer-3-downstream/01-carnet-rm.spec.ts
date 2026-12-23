import { expect, test } from '@playwright/test';
import { fetchBinary, rawApi, signInAs, unwrapData } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';

test.describe('Layer 3 — Carnet Écarts & Recovery Manager Field Operations @layer-3', () => {
  test.describe('Happy Flow (Nominal)', () => {
    test('renders Carnet Écarts UI and runs RM Board -> Field Plan -> Offline Pack -> Close -> Report PDF', async ({
      page,
      browser,
    }) => {
      const base = new BasePage(page);
      await base.navigateTo('/carnet-ecarts');
      await expect(page.getByRole('heading', { name: 'Écarts de carnet' })).toBeVisible({ timeout: 20_000 });
      await expect(page).not.toHaveURL(/\/login/);
      await withProfilePage(browser, 'recoveryManager', async (rmPage) => {
        await new BasePage(rmPage).navigateTo('/report/daily/recovery');
        await expect(rmPage.getByTestId('e2e-report-recovery')).toBeVisible({ timeout: 20_000 });
      });

      const rmAuth = await signInAs('recoveryManager');
      const today = new Date().toISOString().slice(0, 10);

      // 1. Recovery Board & collector stats
      const boardRes = await rawApi(`/api/v1/recovery-manager/board?startDate=${today}&endDate=${today}`, { token: rmAuth.token });
      expect(boardRes.ok, `RM board failed: ${boardRes.status} ${boardRes.text}`).toBe(true);

      const statsRes = await rawApi('/api/v1/recovery-manager/field-plans/collector-stats', { token: rmAuth.token });
      expect(statsRes.ok, `collector-stats failed: ${statsRes.status} ${statsRes.text}`).toBe(true);

      // 2. Create field day plan for today
      const planRes = await rawApi<{ id: number }>('/api/v1/recovery-manager/field-plans', {
        method: 'POST',
        token: rmAuth.token,
        body: {
          planDate: today,
          commercialUsernames: ['COM020'],
          quarters: ['Tokoin'],
        },
      });
      expect([200, 201], `create field plan failed: ${planRes.status} ${planRes.text}`).toContain(planRes.status);
      const planId = unwrapData<{ id: number }>(planRes.data).id;
      expect(planId).toBeGreaterThan(0);

      // 3. Read today's plan + offline pack
      const todayRes = await rawApi('/api/v1/recovery-manager/field-plans/today', { token: rmAuth.token });
      expect(todayRes.ok, `field-plans/today failed: ${todayRes.status} ${todayRes.text}`).toBe(true);

      const packRes = await rawApi(`/api/v1/recovery-manager/field-plans/${planId}/offline-pack`, {
        token: rmAuth.token,
      });
      expect(packRes.ok, `offline-pack failed: ${packRes.status} ${packRes.text}`).toBe(true);

      // 4. Close field plan
      const closeRes = await rawApi(`/api/v1/recovery-manager/field-plans/${planId}/close`, {
        method: 'POST',
        token: rmAuth.token,
      });
      expect(closeRes.ok, `close field plan failed: ${closeRes.status} ${closeRes.text}`).toBe(true);

      // 5. RM report PDF
      const pdf = await fetchBinary(
        `/api/v1/recovery-manager/report/pdf?startDate=${today}&endDate=${today}`,
        rmAuth.token,
      );
      expect(pdf.status).toBe(200);
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('consults Carnet Écarts register, RM summary/activity reports, and monthly recovery rate KPI', async () => {
      const adminAuth = await signInAs('admin');
      const rmAuth = await signInAs('recoveryManager');
      const today = new Date().toISOString().slice(0, 10);

      const ecartsRes = await rawApi('/api/v1/carnet-ecarts', { token: adminAuth.token });
      expect(ecartsRes.ok, `carnet-ecarts list failed: ${ecartsRes.status} ${ecartsRes.text}`).toBe(true);

      const summaryRes = await rawApi(
        `/api/v1/recovery-manager/report/summary?startDate=${today}&endDate=${today}`,
        { token: rmAuth.token },
      );
      expect(summaryRes.ok, `RM summary failed: ${summaryRes.status} ${summaryRes.text}`).toBe(true);

      const kpiRes = await rawApi('/api/v1/recovery-manager/kpi/monthly-recovery-rate', { token: rmAuth.token });
      expect(kpiRes.ok, `RM monthly KPI failed: ${kpiRes.status} ${kpiRes.text}`).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('denies commercial access to Recovery Manager field-plans and Carnet Écarts actions', async () => {
      const commercialAuth = await signInAs('commercial');
      const today = new Date().toISOString().slice(0, 10);

      const forbStats = await rawApi('/api/v1/recovery-manager/field-plans/collector-stats', {
        token: commercialAuth.token,
      });
      expect([401, 403]).toContain(forbStats.status);

      const forbPlan = await rawApi('/api/v1/recovery-manager/field-plans', {
        method: 'POST',
        token: commercialAuth.token,
        body: { planDate: today, commercialUsernames: ['COM020'], quarters: ['Tokoin'] },
      });
      expect([401, 403]).toContain(forbPlan.status);

      const forbEcart = await rawApi('/api/v1/carnet-ecarts/999999/revert', {
        method: 'POST',
        token: commercialAuth.token,
        body: { reason: 'Unauthorized revert' },
      });
      expect([401, 403]).toContain(forbEcart.status);
    });
  });
});
