import { test, expect } from '@playwright/test';
import { loginAsCommercialLive } from '../../fixtures/live-auth';

test.describe('Contestation d’un gain @mobile @august-2026 @regression', () => {
  test('PAY-DSP-01 le commercial ouvre sa rémunération et la saisie de contestation', async ({ page }) => {
    test.setTimeout(180_000);
    const today = new Date().toISOString().slice(0, 10);

    await page.route('**/api/v2/payroll/my-remuneration**', async (route) => {
      const url = route.request().url();
      const body = url.includes('/disputes')
        ? (route.request().method() === 'POST' ? { id: 1 } : [])
        : {
          staffMemberId: 1, matricule: 'E2E', fullName: 'Commercial E2E', payrollMonth: today.slice(0, 7),
          baseSalary: 0, variableEarningsMtd: 1000, payslips: [], scaleRules: [],
          dailyEarnings: [{ id: 30, businessDate: today, grossVariable: 1000, adjustmentsTotal: 0, netVariable: 1000, status: 'FROZEN' }],
        };
      await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    });
    await page.route('**/api/v2/staff/my-profile', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ member: { id: 1, matricule: 'E2E', fullName: 'Commercial E2E', status: 'ACTIVE' }, activeContract: null }),
      });
    });

    await loginAsCommercialLive(page);
    await page.goto('/my-remuneration');

    await page.getByTestId('e2e-payroll-dispute-30').click();
    await expect(page.getByTestId('e2e-payroll-dispute-form')).toBeVisible();
  });
});
