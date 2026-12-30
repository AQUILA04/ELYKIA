import { expect, test } from '@playwright/test';
import { loginAsGestionnaire } from '../../fixtures/auth';

test.describe('Avenants au contrat', () => {
  test('le gestionnaire ouvre les avenants d\'un contrat actif', async ({ page }) => {
    await page.route('**/api/v2/staff/contracts**', async (route) => {
      const body = route.request().url().includes('/amendments')
        ? []
        : [{ id: 9, contractNumber: 'CTR-E2E', staffMemberId: 1, status: 'ACTIVE', baseSalary: 100000, startDate: '2026-01-01' }];
      await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    });

    await loginAsGestionnaire(page);
    await page.goto('/equipe/contracts');
    await page.getByTestId('e2e-amendments-9').click();
    await expect(page.getByTestId('e2e-amendments')).toContainText('Aucun avenant');
  });
});
