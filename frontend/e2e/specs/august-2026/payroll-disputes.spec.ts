import { expect, test } from '@playwright/test';
import { loginAsGestionnaire } from '../../fixtures/auth';

test.describe('Contestations de gains', () => {
  test('la file de décision du gestionnaire s\'ouvre', async ({ page }) => {
    await loginAsGestionnaire(page);
    await page.goto('/equipe/remuneration/disputes');
    await expect(page.getByRole('heading', { name: 'Contestations de gains' })).toBeVisible();
  });
});
